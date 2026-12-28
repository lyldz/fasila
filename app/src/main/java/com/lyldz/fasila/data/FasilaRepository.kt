package com.lyldz.fasila.data

import com.lyldz.fasila.core.FastingEngine
import com.lyldz.fasila.core.FastingMood
import com.lyldz.fasila.core.FastingProtocol
import com.lyldz.fasila.core.SessionKind
import com.lyldz.fasila.core.SolarCalculator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.coroutineContext
import java.time.Instant
import java.time.ZoneId
import kotlin.math.abs

data class EndFastOutcome(
    val finished: SessionEntity,
    val autoEatingSessionId: Long?
)

enum class AdjustStartResult {
    OK,
    INVALID_TIME,
    OVERLAP
}

/** Geçmişe manuel eklenen/düzenlenen bir orucun makul üst sınırı (7 gün). */
private const val MAX_PAST_SESSION_MS = 168L * 3_600_000L

internal fun SessionEntity.targetEpochMs(settings: FasilaSettings, zoneId: ZoneId): Long {
    val storedTargetMs = startEpochMs + targetMinutes * 60_000L
    if (protocolId != FastingProtocol.CIRCADIAN.id || !settings.protocol.isCircadian) return storedTargetMs
    // Sirkadiyen oturum, başladığı ham güneş penceresine aitse hedefi pencerenin gerçek sınırına
    // (gün doğuşu/gün batımı) çek. Dakikaya yuvarlanmış hedef ile sınır arasındaki fark < 60 sn'dir;
    // daha büyük fark (ör. elle uzatılmış hedef) korunur.
    val fasting = phaseType == SessionKind.FASTING.name
    val schedule = SolarCalculator.scheduleAt(
        nowEpochMs = startEpochMs,
        latitude = settings.latitude,
        longitude = settings.longitude,
        zoneId = zoneId,
        sunsetOffsetMin = settings.sunsetOffsetMin,
        sunriseOffsetMin = settings.sunriseOffsetMin
    )
    if (fasting != schedule.isCurrentlyFastingWindow) return storedTargetMs
    val windowEndMs = schedule.windowEndMs
    return if (abs(windowEndMs - storedTargetMs) < 60_000L) windowEndMs else storedTargetMs
}

/** Yeniden girişli (reentrant) küresel yazma kilidi: sürece ait tüm FasilaRepository örnekleri için tek kilit. */
private val repoWriteMutex = Mutex()

private class RepoLockHeld : AbstractCoroutineContextElement(Key) {
    companion object Key : CoroutineContext.Key<RepoLockHeld>
}

private suspend fun <T> locked(block: suspend () -> T): T =
    if (coroutineContext[RepoLockHeld] != null) {
        block()
    } else {
        repoWriteMutex.withLock { withContext(RepoLockHeld()) { block() } }
    }

class FasilaRepository(
    private val dao: FasilaDao,
    val settingsStore: SettingsStore
) {
    val settingsFlow: Flow<FasilaSettings> = settingsStore.settingsFlow
    val activeSessionFlow: Flow<SessionEntity?> = dao.observeActiveSession()
    val completedFastsFlow: Flow<List<SessionEntity>> = dao.observeCompletedFasts()
    val restDaysFlow: Flow<List<RestDayEntity>> = dao.observeRestDays()

    suspend fun getActiveSession(): SessionEntity? = dao.getActiveSession()

    suspend fun startFast(
        startEpochMs: Long = System.currentTimeMillis(),
        source: Int = SessionEntity.SOURCE_APP,
        zoneId: ZoneId = ZoneId.systemDefault()
    ) = locked<SessionEntity> {
        val settings = settingsStore.current()
        val current = dao.getActiveSession()
        if (current?.phaseType == SessionKind.FASTING.name) return@locked current
        val start = if (current != null) startEpochMs.coerceAtLeast(current.startEpochMs + 1L)
        else startEpochMs
        val targetMin = FastingEngine.targetMinutesForFast(
            protocol = settings.protocol,
            customFastHours = settings.customFastHours,
            startEpochMs = start,
            latitude = settings.latitude,
            longitude = settings.longitude,
            zoneId = zoneId,
            sunriseOffsetMin = settings.sunriseOffsetMin,
            sunsetOffsetMin = settings.sunsetOffsetMin
        )
        val entity = SessionEntity(
            startEpochMs = start,
            endEpochMs = null,
            targetMinutes = targetMin,
            protocolId = settings.protocolId,
            phaseType = SessionKind.FASTING.name,
            completedTarget = false,
            source = source
        )
        val id = checkNotNull(dao.transitionSession(current?.copy(endEpochMs = start), entity))
        return@locked entity.copy(id = id)
    }

    suspend fun endActiveFast(
        endEpochMs: Long = System.currentTimeMillis(),
        mood: FastingMood? = null,
        note: String? = null,
        source: Int = SessionEntity.SOURCE_APP,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): SessionEntity? = endActiveFastWithOutcome(endEpochMs, mood, note, source, zoneId)?.finished

    suspend fun endActiveFastWithOutcome(
        endEpochMs: Long = System.currentTimeMillis(),
        mood: FastingMood? = null,
        note: String? = null,
        source: Int = SessionEntity.SOURCE_APP,
        zoneId: ZoneId = ZoneId.systemDefault()
    ) = locked<EndFastOutcome?> {
        val active = dao.getActiveSession() ?: return@locked null
        if (active.phaseType != SessionKind.FASTING.name) return@locked null
        val nowMs = System.currentTimeMillis()
        // D-08: İlk dakikada bile gelecek bitiş üretme; süre en az 1 sn, bitiş en fazla now.
        val desiredEnd = endEpochMs.coerceAtLeast(active.startEpochMs + 60_000L)
        val safeEnd = minOf(desiredEnd, nowMs).coerceAtLeast(active.startEpochMs + 1_000L)

        val settings = settingsStore.current()
        // Kullanıcı bu orucu "Geri Al" ile yeniden açmışsa, elle bitirince yeniden açma işareti kalkar.
        if (active.id == settings.circadianReopenedSessionId) {
            settingsStore.update { it.copy(circadianReopenedSessionId = -1L) }
        }
        val targetEndMs = active.targetEpochMs(settings, zoneId)
        val reached = safeEnd >= targetEndMs
        val cleanNote = note?.trim()?.take(300)?.ifEmpty { null }
        val finished = active.copy(
            endEpochMs = safeEnd,
            mood = mood?.id,
            note = cleanNote,
            completedTarget = reached
        )
        // Y-08: Ayarlar sirkadiyen ise aktif oturumun protokolü ne olursa olsun sirkadiyen semantiği
        // uygulanır: yeme oturumu açılmaz; erken bitirmede gerçek sonraki gün doğuşuna kadar atlanır.
        // Sync, yeme/oruç oturumunu latestEnd clamp ile doğru başlatır.
        if (settings.protocol.isCircadian) {
            if (!reached) {
                val skipUntilMs = SolarCalculator.scheduleAt(
                    nowEpochMs = safeEnd,
                    latitude = settings.latitude,
                    longitude = settings.longitude,
                    zoneId = zoneId,
                    sunsetOffsetMin = settings.sunsetOffsetMin,
                    sunriseOffsetMin = settings.sunriseOffsetMin
                ).windowEndMs
                settingsStore.update { it.copy(circadianSkippedUntilMs = skipUntilMs) }
            }
            dao.upsertSession(finished)
            return@locked EndFastOutcome(finished = finished, autoEatingSessionId = null)
        }

        // D-09: Ayarlar sirkadiyen değilse aktif oturum CIRCADIAN olsa bile normal otomatik yeme dalı.
        val eating = if (settings.autoEatingWindow) {
            val eatTargetMin = FastingEngine.targetMinutesForEating(
                protocol = settings.protocol,
                customEatHours = settings.customEatHours,
                startEpochMs = safeEnd,
                latitude = settings.latitude,
                longitude = settings.longitude,
                zoneId = zoneId,
                sunsetOffsetMin = settings.sunsetOffsetMin,
                sunriseOffsetMin = settings.sunriseOffsetMin
            )
            SessionEntity(
                startEpochMs = safeEnd,
                targetMinutes = eatTargetMin,
                protocolId = settings.protocolId,
                phaseType = SessionKind.EATING.name,
                source = source
            )
        } else null
        val eatId = dao.transitionSession(finished, eating)
        return@locked EndFastOutcome(finished = finished, autoEatingSessionId = eatId)
    }

    suspend fun undoLastFastEnd(outcome: EndFastOutcome) = locked<Boolean> {
        val existing = dao.getSessionById(outcome.finished.id) ?: return@locked false
        if (existing != outcome.finished) return@locked false
        val active = dao.getActiveSession()
        val settings = settingsStore.current()
        val restored = existing.copy(
            endEpochMs = null,
            mood = null,
            note = null,
            completedTarget = false
        )
        if (settings.protocol.isCircadian) {
            // O-03: Sync'in otomatik açtığı oturum (başlangıcı biten orucun bitişiyle aynı) silinir;
            // başka bir oturum aktifse geri alma güvenle reddedilir. Aktif yoksa (erken bitirme/skip) yalnız oruç geri açılır.
            if (active != null && active.startEpochMs != existing.endEpochMs) return@locked false
            // Normal (hedefi dolmuş) bitişte sync aynı orucu hemen yeniden kapatmasın diye
            // oturum "geri alınmış" işaretlenir; erken bitirmede hedef hâlâ gelecekte olduğu için gerek yok.
            val targetEndMs = existing.targetEpochMs(settings, ZoneId.systemDefault())
            val reopenedId = if ((existing.endEpochMs ?: 0L) >= targetEndMs) existing.id else -1L
            settingsStore.update {
                it.copy(circadianSkippedUntilMs = 0L, circadianReopenedSessionId = reopenedId)
            }
            dao.restoreFast(restored, active?.id)
            return@locked true
        }
        // Non-sirkadiyen: mevcut davranış korunur.
        if (active?.id != outcome.autoEatingSessionId) return@locked false
        if (active != null && (active.phaseType != SessionKind.EATING.name ||
                active.startEpochMs != existing.endEpochMs)
        ) return@locked false
        if (existing.protocolId == FastingProtocol.CIRCADIAN.id) {
            settingsStore.update { it.copy(circadianSkippedUntilMs = 0L) }
        }
        dao.restoreFast(restored, outcome.autoEatingSessionId)
        return@locked true
    }

    suspend fun stopEatingWindow(endEpochMs: Long = System.currentTimeMillis()) = locked<Unit> {
        val active = dao.getActiveSession() ?: return@locked
        if (active.phaseType == SessionKind.EATING.name) {
            val nowMs = System.currentTimeMillis()
            val desiredEnd = endEpochMs.coerceAtLeast(active.startEpochMs + 60_000L)
            val safeEnd = minOf(desiredEnd, nowMs).coerceAtLeast(active.startEpochMs + 1_000L)
            dao.upsertSession(active.copy(endEpochMs = safeEnd))
        }
    }

    suspend fun adjustActiveStart(newStartEpochMs: Long, zoneId: ZoneId = ZoneId.systemDefault()): Boolean =
        adjustActiveStartResult(newStartEpochMs, zoneId) == AdjustStartResult.OK

    suspend fun adjustActiveStartResult(
        newStartEpochMs: Long,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): AdjustStartResult = locked {
        val active = dao.getActiveSession() ?: return@locked AdjustStartResult.INVALID_TIME
        val now = System.currentTimeMillis()
        val validated = FastingEngine.validateRetroactiveStart(newStartEpochMs, now)
            ?: return@locked AdjustStartResult.INVALID_TIME
        if (active.phaseType == SessionKind.FASTING.name &&
            hasFastingOverlap(validated, active.endEpochMs ?: Long.MAX_VALUE, excludeId = active.id)
        ) {
            return@locked AdjustStartResult.OVERLAP
        }
        val settings = settingsStore.current()
        val proto = FastingProtocol.fromId(active.protocolId)
        val newTarget = if (active.phaseType == SessionKind.FASTING.name) {
            FastingEngine.targetMinutesForFast(
                protocol = proto,
                customFastHours = settings.customFastHours,
                startEpochMs = validated,
                latitude = settings.latitude,
                longitude = settings.longitude,
                zoneId = zoneId,
                sunriseOffsetMin = settings.sunriseOffsetMin,
                sunsetOffsetMin = settings.sunsetOffsetMin
            )
        } else {
            active.targetMinutes
        }
        dao.upsertSession(active.copy(startEpochMs = validated, targetMinutes = newTarget))
        AdjustStartResult.OK
    }

    suspend fun extendActiveTarget(extraMinutes: Int) = locked<Boolean> {
        val active = dao.getActiveSession() ?: return@locked false
        val addMin = extraMinutes.coerceIn(5, 240)
        val updated = active.copy(targetMinutes = (active.targetMinutes + addMin).coerceAtMost(168 * 60))
        dao.upsertSession(updated)
        return@locked true
    }

    suspend fun switchProtocol(
        protocol: FastingProtocol,
        customFastHours: Int? = null,
        customEatHours: Int? = null,
        applyToCurrent: Boolean = false,
        zoneId: ZoneId = ZoneId.systemDefault(),
        nowMs: Long = System.currentTimeMillis()
    ) = locked<Unit> {
        settingsStore.update { cur ->
            cur.copy(
                protocolId = protocol.id,
                customFastHours = customFastHours ?: cur.customFastHours,
                customEatHours = customEatHours ?: cur.customEatHours,
                circadianSkippedUntilMs = 0L,
                circadianReopenedSessionId = -1L
            )
        }
        if (protocol.isCircadian) {
            val active = dao.getActiveSession()
            if (active != null && active.protocolId != FastingProtocol.CIRCADIAN.id) {
                // Y-02: "sonraki oruca uygula" aktif oturumu bırakır; kilit UI/aksiyon düzeltmeleriyle çözülür.
                if (!applyToCurrent) return@locked
                // Y-07: Eski oturum now'da kapanır; sync, latestEnd clamp sayesinde yeni oturumu now'dan
                // (veya en azından eski bitişten) başlatır; geçmişe dönük çakışma oluşmaz.
                val closeEndMs = nowMs.coerceAtLeast(active.startEpochMs + 1_000L)
                val switchedSettings = settingsStore.current()
                val closedCompleted = if (active.phaseType == SessionKind.FASTING.name) {
                    closeEndMs >= active.targetEpochMs(switchedSettings, zoneId)
                } else {
                    active.completedTarget
                }
                dao.upsertSession(active.copy(endEpochMs = closeEndMs, completedTarget = closedCompleted))
                val syncNowMs = maxOf(nowMs, closeEndMs)
                syncCircadianState(nowEpochMs = syncNowMs, zoneId = zoneId)
                return@locked
            }
            // Aktif oturum yoksa veya zaten sirkadiyen ise ekstra dönüşüm yapma; sync'e bırak.
            syncCircadianState(nowEpochMs = nowMs, zoneId = zoneId)
            return@locked
        }

        // Sirkadiyen dışı protokole geçiş: mevcut davranış korunur.
        val active = dao.getActiveSession() ?: return@locked
        if (!applyToCurrent) {
            if (active.protocolId == FastingProtocol.CIRCADIAN.id && active.phaseType == SessionKind.EATING.name) {
                val closeEndMs = nowMs.coerceAtLeast(active.startEpochMs + 1_000L)
                dao.upsertSession(active.copy(endEpochMs = closeEndMs))
            }
            return@locked
        }
        val settings = settingsStore.current()
        val newTarget = if (active.phaseType == SessionKind.FASTING.name) {
            FastingEngine.targetMinutesForFast(
                protocol = protocol,
                customFastHours = settings.customFastHours,
                startEpochMs = active.startEpochMs,
                latitude = settings.latitude,
                longitude = settings.longitude,
                zoneId = zoneId,
                sunriseOffsetMin = settings.sunriseOffsetMin,
                sunsetOffsetMin = settings.sunsetOffsetMin
            )
        } else {
            FastingEngine.targetMinutesForEating(
                protocol = protocol,
                customEatHours = settings.customEatHours,
                startEpochMs = active.startEpochMs,
                latitude = settings.latitude,
                longitude = settings.longitude,
                zoneId = zoneId,
                sunsetOffsetMin = settings.sunsetOffsetMin,
                sunriseOffsetMin = settings.sunriseOffsetMin
            )
        }
        dao.upsertSession(active.copy(protocolId = protocol.id, targetMinutes = newTarget))
    }

    /**
     * Sirkadiyen mod aktifken konuma ve güneş saatlerine göre oruç/yeme penceresini
     * otomatik olarak başlatır, süresi dolan gece oruçlarını (gecikmiş/atlanmış geçişler dâhil)
     * geçmişe ve seriye işler. Tekrarlı çağrılar idempotenttir.
     */
    suspend fun syncCircadianState(
        nowEpochMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ) = locked<Boolean> {
        var settings = settingsStore.current()
        if (!settings.onboarded || !settings.protocol.isCircadian) return@locked false

        if (settings.circadianSkippedUntilMs > 0L && nowEpochMs >= settings.circadianSkippedUntilMs) {
            settingsStore.update { it.copy(circadianSkippedUntilMs = 0L) }
            settings = settings.copy(circadianSkippedUntilMs = 0L)
        }

        val sched = SolarCalculator.scheduleAt(
            nowEpochMs = nowEpochMs,
            latitude = settings.latitude,
            longitude = settings.longitude,
            zoneId = zoneId,
            sunsetOffsetMin = settings.sunsetOffsetMin,
            sunriseOffsetMin = settings.sunriseOffsetMin
        )
        val todayEpoch = Instant.ofEpochMilli(nowEpochMs).atZone(zoneId).toLocalDate().toEpochDay()
        val isRestToday = dao.isRestDay(todayEpoch)

        val active = dao.getActiveSession()
        if (active != null && active.protocolId != FastingProtocol.CIRCADIAN.id) {
            // Y-02: sirkadiyen olmayan oturum aktifken senkron çalışmaz; UI/aksiyon tarafı oturumu kapatınca açılır.
            return@locked false
        }

        var finished: SessionEntity? = null
        if (active != null) {
            val targetEndMs = active.targetEpochMs(settings, zoneId)
            val activeIsFasting = active.phaseType == SessionKind.FASTING.name
            // O-03: "Geri Al" ile yeniden açılan tamamlanmış sirkadiyen oruç, kullanıcı elle bitirene
            // kadar otomatik olarak yeniden kapatılmaz (aksi hâlde undo bir sonraki sync'te kaybolur).
            if (activeIsFasting && active.id == settings.circadianReopenedSessionId) {
                return@locked false
            }
            val samePhase = activeIsFasting == sched.isCurrentlyFastingWindow
            if (nowEpochMs >= targetEndMs) {
                finished = active.copy(
                    endEpochMs = targetEndMs,
                    completedTarget = activeIsFasting
                )
            } else if (!samePhase) {
                // Faz uyuşmazlığı (gece aktif EATING / gündüz aktif FASTING): sessizce bırakma; oturumu
                // ait olduğu güneş sınırında (veya başlangıçtan en az 1 sn sonra, en fazla now) kapat.
                val boundaryMs = sched.windowStartMs
                val endMs = minOf(nowEpochMs, maxOf(boundaryMs, active.startEpochMs + 1_000L))
                    .coerceAtLeast(active.startEpochMs + 1_000L)
                finished = active.copy(
                    endEpochMs = endMs,
                    completedTarget = activeIsFasting && endMs >= targetEndMs
                )
            } else {
                val windowStartDay = Instant.ofEpochMilli(sched.windowStartMs).atZone(zoneId)
                    .toLocalDate().toEpochDay()
                val windowEndDay = Instant.ofEpochMilli(sched.windowEndMs).atZone(zoneId)
                    .toLocalDate().toEpochDay()
                val restBlocksFasting = isRestToday ||
                    dao.isRestDay(windowStartDay) || dao.isRestDay(windowEndDay)
                if (restBlocksFasting && activeIsFasting) {
                    dao.deleteSession(active.id)
                    return@locked true
                }
                val expectedMin = ((sched.windowEndMs - active.startEpochMs) / 60_000L)
                    .toInt().coerceIn(60, 24 * 60)
                if (abs(expectedMin - active.targetMinutes) > 1) {
                    dao.upsertSession(active.copy(targetMinutes = expectedMin))
                    return@locked true
                }
                return@locked false
            }
        }

        if (finished != null) {
            dao.upsertSession(finished)
            backfillCompletedFasts(
                fromMs = finished.endEpochMs!!,
                toMs = nowEpochMs,
                settings = settings,
                zoneId = zoneId
            )
        }

        val windowStartDay = Instant.ofEpochMilli(sched.windowStartMs).atZone(zoneId)
            .toLocalDate().toEpochDay()
        val windowEndDay = Instant.ofEpochMilli(sched.windowEndMs).atZone(zoneId)
            .toLocalDate().toEpochDay()
        val restBlocksFasting = isRestToday ||
            dao.isRestDay(windowStartDay) || dao.isRestDay(windowEndDay)

        if (sched.isCurrentlyFastingWindow &&
            (restBlocksFasting || nowEpochMs < settings.circadianSkippedUntilMs)
        ) {
            return@locked finished != null
        }

        // Y-07: Yeni oturum pencere başlangıcından değil, yalnızca bu pencereyle kesişen bitmiş
        // oturumların en son bitişinden (veya en fazla now'dan) başlar; böylece eski/yeni oturumlar
        // çakışmaz. Gelecekteki alakasız bir oturum (ör. saat geri alımından kalan EATING kaydı)
        // mevcut pencereyi kilitlemez. Pencereyle kesişen bir oturum now'un ötesine uzanıyorsa
        // (saat kayması/gecikmeli kapanış) pencere zaten kapsanmıştır; çakışan ikinci oruç açma.
        val latestEnd = dao.latestEndedAtMsInWindow(sched.windowStartMs, sched.windowEndMs)
        val startMs = when {
            latestEnd == null || latestEnd <= sched.windowStartMs -> sched.windowStartMs
            latestEnd <= nowEpochMs -> latestEnd
            else -> return@locked finished != null
        }
        val targetMin = ((sched.windowEndMs - startMs) / 60_000L).toInt().coerceIn(60, 24 * 60)
        val nextKind = if (sched.isCurrentlyFastingWindow) SessionKind.FASTING else SessionKind.EATING
        dao.upsertSession(
            SessionEntity(
                startEpochMs = startMs,
                targetMinutes = targetMin,
                protocolId = FastingProtocol.CIRCADIAN.id,
                phaseType = nextKind.name
            )
        )
        return@locked true
    }

    /** [fromMs, toMs] aralığındaki tamamlanmış gece oruçlarını rest/skip/duplikasyon kurallarıyla ekler. */
    private suspend fun backfillCompletedFasts(
        fromMs: Long,
        toMs: Long,
        settings: FasilaSettings,
        zoneId: ZoneId
    ) {
        val windows = SolarCalculator.fastingWindowsBetween(
            fromMs = fromMs,
            toMs = toMs,
            latitude = settings.latitude,
            longitude = settings.longitude,
            zoneId = zoneId,
            sunsetOffsetMin = settings.sunsetOffsetMin,
            sunriseOffsetMin = settings.sunriseOffsetMin
        )
        for (window in windows) {
            val startDay = Instant.ofEpochMilli(window.startEpochMs).atZone(zoneId)
                .toLocalDate().toEpochDay()
            val endDay = Instant.ofEpochMilli(window.endEpochMs).atZone(zoneId)
                .toLocalDate().toEpochDay()
            if (dao.isRestDay(startDay) || dao.isRestDay(endDay)) continue
            if (window.endEpochMs <= settings.circadianSkippedUntilMs) continue
            if (dao.countCompletedFast(window.startEpochMs, window.endEpochMs) > 0) continue
            val targetMin = ((window.endEpochMs - window.startEpochMs) / 60_000L)
                .toInt().coerceIn(60, 24 * 60)
            dao.upsertSession(
                SessionEntity(
                    startEpochMs = window.startEpochMs,
                    endEpochMs = window.endEpochMs,
                    targetMinutes = targetMin,
                    protocolId = FastingProtocol.CIRCADIAN.id,
                    phaseType = SessionKind.FASTING.name,
                    completedTarget = true,
                    source = SessionEntity.SOURCE_APP
                )
            )
        }
    }

    /** [startEpochMs, endEpochMs] aralığı başka bir oruç kaydıyla (aktif dâhil) kesişiyor mu. */
    private suspend fun hasFastingOverlap(
        startEpochMs: Long,
        endEpochMs: Long,
        excludeId: Long?
    ): Boolean = dao.getAllSessions().any { session ->
        session.id != excludeId &&
            session.phaseType == SessionKind.FASTING.name &&
            session.startEpochMs < endEpochMs &&
            (session.endEpochMs ?: Long.MAX_VALUE) > startEpochMs
    }

    suspend fun addManualPastFast(
        startEpochMs: Long,
        endEpochMs: Long,
        protocolId: String,
        targetMinutes: Int,
        mood: FastingMood? = null,
        note: String? = null
    ) = locked<Unit> {
        val nowMs = System.currentTimeMillis()
        if (startEpochMs <= 0L || startEpochMs > Long.MAX_VALUE - MAX_PAST_SESSION_MS) return@locked
        if (endEpochMs <= startEpochMs || endEpochMs > nowMs) return@locked
        if (endEpochMs - startEpochMs > MAX_PAST_SESSION_MS) return@locked
        if (hasFastingOverlap(startEpochMs, endEpochMs, excludeId = null)) return@locked
        val target = targetMinutes.coerceIn(60, 168 * 60)
        val reached = (endEpochMs - startEpochMs) >= target * 60_000L
        dao.upsertSession(
            SessionEntity(
                startEpochMs = startEpochMs,
                endEpochMs = endEpochMs,
                targetMinutes = target,
                protocolId = FastingProtocol.fromId(protocolId).id,
                phaseType = SessionKind.FASTING.name,
                mood = mood?.id,
                note = note?.trim()?.take(300)?.ifEmpty { null },
                completedTarget = reached,
                source = SessionEntity.SOURCE_MANUAL
            )
        )
    }

    suspend fun updatePastFast(
        id: Long,
        startEpochMs: Long,
        endEpochMs: Long,
        protocolId: String,
        targetMinutes: Int,
        mood: FastingMood? = null,
        note: String? = null
    ) = locked<Unit> {
        val existing = dao.getSessionById(id) ?: return@locked
        // Aktif (bitmemiş) oturum geçmiş düzenlemesiyle değiştirilmez.
        if (existing.endEpochMs == null) return@locked
        val nowMs = System.currentTimeMillis()
        if (startEpochMs <= 0L || startEpochMs > Long.MAX_VALUE - MAX_PAST_SESSION_MS) return@locked
        if (endEpochMs <= startEpochMs || endEpochMs > nowMs) return@locked
        if (endEpochMs - startEpochMs > MAX_PAST_SESSION_MS) return@locked
        if (hasFastingOverlap(startEpochMs, endEpochMs, excludeId = id)) return@locked
        val target = targetMinutes.coerceIn(60, 168 * 60)
        val reached = (endEpochMs - startEpochMs) >= target * 60_000L
        dao.upsertSession(
            existing.copy(
                startEpochMs = startEpochMs,
                endEpochMs = endEpochMs,
                protocolId = FastingProtocol.fromId(protocolId).id,
                targetMinutes = target,
                mood = mood?.id,
                note = note?.trim()?.take(300)?.ifEmpty { null },
                completedTarget = reached
            )
        )
    }

    suspend fun deletePastFast(id: Long) = locked<Unit> {
        dao.deleteSession(id)
    }

    suspend fun toggleRestDay(epochDay: Long, isRest: Boolean, note: String? = null) = locked<Unit> {
        if (isRest) {
            dao.upsertRestDay(
                RestDayEntity(
                    epochDay = epochDay,
                    note = note?.trim()?.take(200)?.ifEmpty { null },
                    createdAtMs = System.currentTimeMillis()
                )
            )
        } else {
            dao.deleteRestDay(epochDay)
        }
        val settings = settingsStore.current()
        if (settings.protocol.isCircadian) {
            val todayEpoch = Instant.ofEpochMilli(System.currentTimeMillis())
                .atZone(ZoneId.systemDefault())
                .toLocalDate()
                .toEpochDay()
            if (epochDay == todayEpoch) {
                if (isRest) {
                    val active = dao.getActiveSession()
                    if (active != null && active.protocolId == FastingProtocol.CIRCADIAN.id && active.phaseType == SessionKind.FASTING.name) {
                        dao.deleteSession(active.id)
                        if (active.id == settings.circadianReopenedSessionId) {
                            settingsStore.update { it.copy(circadianReopenedSessionId = -1L) }
                        }
                    }
                } else {
                    settingsStore.update { it.copy(circadianSkippedUntilMs = 0L) }
                    syncCircadianState()
                }
            }
        }
    }

    suspend fun exportBackupJson(): String = locked {
        val settings = settingsStore.current()
        val sessions = dao.getAllSessions()
        val restDays = dao.getAllRestDays()
        Backup.exportJson(settings, sessions, restDays)
    }

    suspend fun importBackupJson(raw: String): Boolean {
        val payload = withContext(Dispatchers.Default) { Backup.importJson(raw) } ?: return false
        return locked {
            // Cihaza özel alanlar içe aktarılan ayarlarda sıfırlanır (yeni cihazda klasör yeniden seçilmeli).
            val cleanPayload = payload.copy(
                settings = payload.settings.copy(
                    autoBackupEnabled = false,
                    autoBackupTreeUri = "",
                    lastAutoBackupOkMs = 0L,
                    lastAutoBackupAttemptMs = 0L,
                    lastAutoBackupError = "",
                    lastAlertedSessionId = -1L,
                    lastAlertedTargetMs = 0L,
                    circadianSkippedUntilMs = 0L,
                    circadianReopenedSessionId = -1L
                )
            )
            dao.replaceAll(cleanPayload.sessions, cleanPayload.restDays) {
                settingsStore.replace(cleanPayload.settings)
            }
            true
        }
    }
}

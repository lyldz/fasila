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

internal fun SessionEntity.targetEpochMs(settings: FasilaSettings, zoneId: ZoneId): Long {
    val storedTargetMs = startEpochMs + targetMinutes * 60_000L
    if (protocolId != FastingProtocol.CIRCADIAN.id || !settings.protocol.isCircadian) return storedTargetMs
    // Older sessions store whole minutes. Recover the exact solar boundary for an aligned window.
    val schedule = SolarCalculator.scheduleAt(
        storedTargetMs, settings.latitude, settings.longitude, zoneId,
        settings.sunsetOffsetMin, settings.sunriseOffsetMin
    )
    val fasting = phaseType == SessionKind.FASTING.name
    return if (fasting == schedule.isCurrentlyFastingWindow && startEpochMs == schedule.windowStartMs &&
        schedule.windowEndMs - storedTargetMs in 1L until 60_000L
    ) schedule.windowEndMs else storedTargetMs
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
            sunriseOffsetMin = settings.sunriseOffsetMin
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
        val safeEnd = endEpochMs.coerceAtLeast(active.startEpochMs + 60_000L)

        val settings = settingsStore.current()
        val targetEndMs = active.targetEpochMs(settings, zoneId)
        val reached = safeEnd >= targetEndMs
        val cleanNote = note?.trim()?.take(300)?.ifEmpty { null }
        val finished = active.copy(
            endEpochMs = safeEnd,
            mood = mood?.id,
            note = cleanNote,
            completedTarget = reached
        )
        // B-01: Sirkadiyen gece orucu erken bitirilince gün doğumuna kadar yeniden başlamasın
        // ve gece ortasında hatalı yeme penceresi açılmasın.
        if (active.protocolId == FastingProtocol.CIRCADIAN.id) {
            if (safeEnd < targetEndMs) {
                settingsStore.update { it.copy(circadianSkippedUntilMs = targetEndMs) }
            }
            dao.upsertSession(finished)
            return@locked EndFastOutcome(finished = finished, autoEatingSessionId = null)
        }

        val eating = if (settings.autoEatingWindow) {
            val eatTargetMin = FastingEngine.targetMinutesForEating(
                protocol = settings.protocol,
                customEatHours = settings.customEatHours,
                startEpochMs = safeEnd,
                latitude = settings.latitude,
                longitude = settings.longitude,
                zoneId = zoneId,
                sunsetOffsetMin = settings.sunsetOffsetMin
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
        if (active?.id != outcome.autoEatingSessionId) return@locked false
        if (active != null && (active.phaseType != SessionKind.EATING.name ||
                active.startEpochMs != existing.endEpochMs)
        ) return@locked false
        if (existing.protocolId == FastingProtocol.CIRCADIAN.id) {
            settingsStore.update { it.copy(circadianSkippedUntilMs = 0L) }
        }
        dao.restoreFast(
            existing.copy(
                endEpochMs = null,
                mood = null,
                note = null,
                completedTarget = false
            ),
            outcome.autoEatingSessionId
        )
        return@locked true
    }

    suspend fun stopEatingWindow(endEpochMs: Long = System.currentTimeMillis()) = locked<Unit> {
        val active = dao.getActiveSession() ?: return@locked
        if (active.phaseType == SessionKind.EATING.name) {
            dao.upsertSession(active.copy(endEpochMs = endEpochMs.coerceAtLeast(active.startEpochMs + 60_000L)))
        }
    }

    suspend fun adjustActiveStart(newStartEpochMs: Long, zoneId: ZoneId = ZoneId.systemDefault()) = locked<Boolean> {
        val active = dao.getActiveSession() ?: return@locked false
        val now = System.currentTimeMillis()
        val validated = FastingEngine.validateRetroactiveStart(newStartEpochMs, now) ?: return@locked false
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
                sunriseOffsetMin = settings.sunriseOffsetMin
            )
        } else {
            active.targetMinutes
        }
        dao.upsertSession(active.copy(startEpochMs = validated, targetMinutes = newTarget))
        return@locked true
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
        zoneId: ZoneId = ZoneId.systemDefault()
    ) = locked<Unit> {
        settingsStore.update { cur ->
            cur.copy(
                protocolId = protocol.id,
                customFastHours = customFastHours ?: cur.customFastHours,
                customEatHours = customEatHours ?: cur.customEatHours,
                circadianSkippedUntilMs = 0L
            )
        }
        if (protocol.isCircadian) {
            val active = dao.getActiveSession()
            if (active != null && applyToCurrent && active.protocolId != FastingProtocol.CIRCADIAN.id) {
                val nowMs = System.currentTimeMillis()
                dao.upsertSession(active.copy(endEpochMs = nowMs.coerceAtLeast(active.startEpochMs + 60_000L)))
            }
            syncCircadianState(zoneId = zoneId)
            return@locked
        }

        val active = dao.getActiveSession() ?: return@locked
        if (!applyToCurrent) {
            if (active.protocolId == FastingProtocol.CIRCADIAN.id && active.phaseType == SessionKind.EATING.name) {
                val nowMs = System.currentTimeMillis()
                dao.upsertSession(active.copy(endEpochMs = nowMs.coerceAtLeast(active.startEpochMs + 60_000L)))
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
                sunriseOffsetMin = settings.sunriseOffsetMin
            )
        } else {
            FastingEngine.targetMinutesForEating(
                protocol = protocol,
                customEatHours = settings.customEatHours,
                startEpochMs = active.startEpochMs,
                latitude = settings.latitude,
                longitude = settings.longitude,
                zoneId = zoneId,
                sunsetOffsetMin = settings.sunsetOffsetMin
            )
        }
        dao.upsertSession(active.copy(protocolId = protocol.id, targetMinutes = newTarget))
    }

    /**
     * Sirkadiyen mod aktifken konuma ve güneş saatlerine göre oruç/yeme penceresini
     * otomatik olarak başlatır, süresi dolan gece orucunu geçmişe ve seriye işler.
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

        var finished: SessionEntity? = null
        val active = dao.getActiveSession()

        if (active != null) {
            if (active.protocolId != FastingProtocol.CIRCADIAN.id) {
                return@locked false
            }
            val targetEndMs = active.targetEpochMs(settings, zoneId)
            if (nowEpochMs >= targetEndMs) {
                finished = active.copy(
                    endEpochMs = targetEndMs,
                    completedTarget = active.phaseType == SessionKind.FASTING.name
                )
            } else {
                if (isRestToday && active.phaseType == SessionKind.FASTING.name) {
                    dao.deleteSession(active.id)
                    return@locked true
                }
                val samePhase = (active.phaseType == SessionKind.FASTING.name) == sched.isCurrentlyFastingWindow
                if (samePhase) {
                    val expectedMin = ((sched.windowEndMs - active.startEpochMs) / 60_000L).toInt().coerceIn(60, 24 * 60)
                    if (abs(expectedMin - active.targetMinutes) > 1) {
                        dao.upsertSession(active.copy(targetMinutes = expectedMin))
                        return@locked true
                    }
                }
                return@locked false
            }
        }

        if (sched.isCurrentlyFastingWindow && (isRestToday || nowEpochMs < settings.circadianSkippedUntilMs)) {
            if (finished != null) dao.upsertSession(finished)
            return@locked finished != null
        }

        val targetMin = ((sched.windowEndMs - sched.windowStartMs) / 60_000L).toInt().coerceIn(60, 24 * 60)
        val nextKind = if (sched.isCurrentlyFastingWindow) SessionKind.FASTING else SessionKind.EATING
        dao.transitionSession(
            finished,
            SessionEntity(
                startEpochMs = sched.windowStartMs,
                targetMinutes = targetMin,
                protocolId = FastingProtocol.CIRCADIAN.id,
                phaseType = nextKind.name
            )
        )
        return@locked true
    }

    suspend fun addManualPastFast(
        startEpochMs: Long,
        endEpochMs: Long,
        protocolId: String,
        targetMinutes: Int,
        mood: FastingMood? = null,
        note: String? = null
    ) = locked<Unit> {
        val safeEnd = endEpochMs.coerceAtLeast(startEpochMs + 30 * 60_000L)
        val reached = (safeEnd - startEpochMs) >= targetMinutes * 60_000L
        dao.upsertSession(
            SessionEntity(
                startEpochMs = startEpochMs,
                endEpochMs = safeEnd,
                targetMinutes = targetMinutes.coerceIn(60, 168 * 60),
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
        mood: FastingMood? = null,
        note: String? = null
    ) = locked<Unit> {
        val existing = dao.getSessionById(id) ?: return@locked
        val safeEnd = endEpochMs.coerceAtLeast(startEpochMs + 60_000L)
        val reached = (safeEnd - startEpochMs) >= existing.targetMinutes * 60_000L
        dao.upsertSession(
            existing.copy(
                startEpochMs = startEpochMs,
                endEpochMs = safeEnd,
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
                    }
                } else {
                    settingsStore.update { it.copy(circadianSkippedUntilMs = 0L) }
                    syncCircadianState()
                }
            }
        }
    }

    suspend fun exportBackupJson(): String {
        val settings = settingsStore.current()
        val sessions = dao.getAllSessions()
        val restDays = dao.getAllRestDays()
        return Backup.exportJson(settings, sessions, restDays)
    }

    suspend fun importBackupJson(raw: String): Boolean {
        val payload = withContext(Dispatchers.Default) { Backup.importJson(raw) } ?: return false
        return locked {
            dao.replaceAll(payload.sessions, payload.restDays) {
                settingsStore.replace(payload.settings)
            }
            true
        }
    }
}

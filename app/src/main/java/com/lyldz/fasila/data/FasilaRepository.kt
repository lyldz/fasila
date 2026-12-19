package com.lyldz.fasila.data

import com.lyldz.fasila.core.FastingEngine
import com.lyldz.fasila.core.FastingMood
import com.lyldz.fasila.core.FastingProtocol
import com.lyldz.fasila.core.SessionKind
import com.lyldz.fasila.core.SolarCalculator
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
        if (current != null) {
            dao.upsertSession(current.copy(endEpochMs = startEpochMs.coerceAtLeast(current.startEpochMs + 60_000L)))
        }
        val targetMin = FastingEngine.targetMinutesForFast(
            protocol = settings.protocol,
            customFastHours = settings.customFastHours,
            startEpochMs = startEpochMs,
            latitude = settings.latitude,
            longitude = settings.longitude,
            zoneId = zoneId,
            sunriseOffsetMin = settings.sunriseOffsetMin
        )
        val entity = SessionEntity(
            startEpochMs = startEpochMs,
            endEpochMs = null,
            targetMinutes = targetMin,
            protocolId = settings.protocolId,
            phaseType = SessionKind.FASTING.name,
            completedTarget = false,
            source = source
        )
        val id = dao.upsertSession(entity)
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
        val safeEnd = endEpochMs.coerceAtLeast(active.startEpochMs + 60_000L)
        if (active.phaseType == SessionKind.EATING.name) {
            dao.upsertSession(active.copy(endEpochMs = safeEnd))
            return@locked null
        }

        val targetEndMs = active.startEpochMs + active.targetMinutes * 60_000L
        val reached = (safeEnd - active.startEpochMs) >= active.targetMinutes * 60_000L
        val cleanNote = note?.trim()?.take(300)?.ifEmpty { null }
        val finished = active.copy(
            endEpochMs = safeEnd,
            mood = mood?.id,
            note = cleanNote,
            completedTarget = reached
        )
        dao.upsertSession(finished)

        // B-01: Sirkadiyen gece orucu erken bitirilince gün doğumuna kadar yeniden başlamasın
        // ve gece ortasında hatalı yeme penceresi açılmasın.
        if (active.protocolId == FastingProtocol.CIRCADIAN.id) {
            if (safeEnd < targetEndMs) {
                settingsStore.update { it.copy(circadianSkippedUntilMs = targetEndMs) }
            }
            return@locked EndFastOutcome(finished = finished, autoEatingSessionId = null)
        }

        val settings = settingsStore.current()
        var eatId: Long? = null
        if (settings.autoEatingWindow) {
            val eatTargetMin = FastingEngine.targetMinutesForEating(
                protocol = settings.protocol,
                customEatHours = settings.customEatHours,
                startEpochMs = safeEnd,
                latitude = settings.latitude,
                longitude = settings.longitude,
                zoneId = zoneId,
                sunsetOffsetMin = settings.sunsetOffsetMin
            )
            eatId = dao.upsertSession(
                SessionEntity(
                    startEpochMs = safeEnd,
                    endEpochMs = null,
                    targetMinutes = eatTargetMin,
                    protocolId = settings.protocolId,
                    phaseType = SessionKind.EATING.name,
                    completedTarget = false,
                    source = source
                )
            )
        }
        return@locked EndFastOutcome(finished = finished, autoEatingSessionId = eatId)
    }

    suspend fun undoLastFastEnd(outcome: EndFastOutcome) = locked<Boolean> {
        val existing = dao.getSessionById(outcome.finished.id) ?: return@locked false
        if (outcome.autoEatingSessionId != null) {
            dao.deleteSession(outcome.autoEatingSessionId)
        }
        if (existing.protocolId == FastingProtocol.CIRCADIAN.id) {
            settingsStore.update { it.copy(circadianSkippedUntilMs = 0L) }
        }
        dao.upsertSession(
            existing.copy(
                endEpochMs = null,
                mood = null,
                note = null,
                completedTarget = false
            )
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
        val isRestToday = dao.getAllRestDays().any { it.epochDay == todayEpoch }

        var changed = false
        var active = dao.getActiveSession()

        if (active != null) {
            if (active.protocolId != FastingProtocol.CIRCADIAN.id) {
                return@locked false
            }
            val targetEndMs = active.startEpochMs + active.targetMinutes * 60_000L
            if (nowEpochMs >= targetEndMs) {
                if (active.phaseType == SessionKind.FASTING.name) {
                    dao.upsertSession(active.copy(endEpochMs = targetEndMs, completedTarget = true))
                } else {
                    dao.upsertSession(active.copy(endEpochMs = targetEndMs))
                }
                active = null
                changed = true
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

        if (active == null) {
            val targetMin = ((sched.windowEndMs - sched.windowStartMs) / 60_000L).toInt().coerceIn(60, 24 * 60)
            if (sched.isCurrentlyFastingWindow) {
                if (isRestToday || nowEpochMs < settings.circadianSkippedUntilMs) {
                    return@locked changed
                }
                dao.upsertSession(
                    SessionEntity(
                        startEpochMs = sched.windowStartMs,
                        endEpochMs = null,
                        targetMinutes = targetMin,
                        protocolId = FastingProtocol.CIRCADIAN.id,
                        phaseType = SessionKind.FASTING.name,
                        completedTarget = false,
                        source = SessionEntity.SOURCE_APP
                    )
                )
                changed = true
            } else {
                dao.upsertSession(
                    SessionEntity(
                        startEpochMs = sched.windowStartMs,
                        endEpochMs = null,
                        targetMinutes = targetMin,
                        protocolId = FastingProtocol.CIRCADIAN.id,
                        phaseType = SessionKind.EATING.name,
                        completedTarget = false,
                        source = SessionEntity.SOURCE_APP
                    )
                )
                changed = true
            }
        }
        return@locked changed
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

    suspend fun importBackupJson(raw: String) = locked<Boolean> {
        val payload = Backup.importJson(raw) ?: return@locked false
        dao.replaceAll(payload.sessions, payload.restDays)
        settingsStore.replace(payload.settings)
        return@locked true
    }
}

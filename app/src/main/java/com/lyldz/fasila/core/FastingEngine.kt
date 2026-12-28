package com.lyldz.fasila.core

import java.time.ZoneId

enum class SessionKind {
    FASTING,
    EATING
}

enum class FastingMood(val id: String, val label: String) {
    CALM("CALM", "Dingin"),
    ENERGETIC("ENERGETIC", "Enerjik"),
    NORMAL("NORMAL", "Normal"),
    TOUGH("TOUGH", "Zorlandım");

    companion object {
        fun fromId(id: String?): FastingMood? =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) }
    }
}

data class ActiveSessionState(
    val id: Long,
    val kind: SessionKind,
    val protocolId: String,
    val startEpochMs: Long,
    val targetMinutes: Int
)

data class ActiveTimerSnapshot(
    val kind: SessionKind?,
    val protocol: FastingProtocol,
    val startEpochMs: Long,
    val targetEndEpochMs: Long,
    val targetMinutes: Int,
    val elapsedMs: Long,
    val remainingMs: Long,
    val overtimeMs: Long,
    val isTargetReached: Boolean,
    val progressFraction: Float,
    val currentPhase: MetabolicPhase?,
    val nextPhase: MetabolicPhase?,
    val msUntilNextPhase: Long?
)

object FastingEngine {

    const val MIN_RETROACTIVE_MS: Long = 1000L * 60L * 60L * 72L // En fazla 72 saat geriye düzeltme

    fun targetMinutesForFast(
        protocol: FastingProtocol,
        customFastHours: Int,
        startEpochMs: Long,
        latitude: Double,
        longitude: Double,
        zoneId: ZoneId,
        sunriseOffsetMin: Int,
        sunsetOffsetMin: Int = 0
    ): Int {
        if (protocol.isCircadian) {
            val endMs = SolarCalculator.nextFastingTargetMs(
                startEpochMs = startEpochMs,
                latitude = latitude,
                longitude = longitude,
                zoneId = zoneId,
                sunriseOffsetMin = sunriseOffsetMin,
                sunsetOffsetMin = sunsetOffsetMin
            )
            return (((endMs - startEpochMs) / 60_000L).toInt()).coerceIn(60, 24 * 60)
        }
        val hours = if (protocol == FastingProtocol.CUSTOM) {
            customFastHours.coerceIn(1, 168)
        } else {
            protocol.defaultFastHours
        }
        return hours * 60
    }

    fun targetMinutesForEating(
        protocol: FastingProtocol,
        customEatHours: Int,
        startEpochMs: Long,
        latitude: Double,
        longitude: Double,
        zoneId: ZoneId,
        sunsetOffsetMin: Int,
        sunriseOffsetMin: Int = 0
    ): Int {
        if (protocol.isCircadian) {
            val endMs = SolarCalculator.nextEatingTargetMs(
                startEpochMs = startEpochMs,
                latitude = latitude,
                longitude = longitude,
                zoneId = zoneId,
                sunsetOffsetMin = sunsetOffsetMin,
                sunriseOffsetMin = sunriseOffsetMin
            )
            return (((endMs - startEpochMs) / 60_000L).toInt()).coerceIn(60, 24 * 60)
        }
        val hours = if (protocol == FastingProtocol.CUSTOM) {
            customEatHours.coerceIn(1, 24)
        } else {
            protocol.defaultEatHours
        }
        return hours * 60
    }

    fun snapshot(
        active: ActiveSessionState?,
        protocolFallback: FastingProtocol,
        nowEpochMs: Long
    ): ActiveTimerSnapshot {
        if (active == null) {
            return ActiveTimerSnapshot(
                kind = null,
                protocol = protocolFallback,
                startEpochMs = nowEpochMs,
                targetEndEpochMs = nowEpochMs,
                targetMinutes = 0,
                elapsedMs = 0L,
                remainingMs = 0L,
                overtimeMs = 0L,
                isTargetReached = false,
                progressFraction = 0f,
                currentPhase = null,
                nextPhase = null,
                msUntilNextPhase = null
            )
        }

        val targetMs = active.targetMinutes.coerceAtLeast(1) * 60_000L
        val targetEndMs = active.startEpochMs + targetMs
        val elapsedMs = (nowEpochMs - active.startEpochMs).coerceAtLeast(0L)
        val remainingMs = (targetEndMs - nowEpochMs).coerceAtLeast(0L)
        val overtimeMs = (nowEpochMs - targetEndMs).coerceAtLeast(0L)
        val isReached = nowEpochMs >= targetEndMs
        val progress = (elapsedMs.toDouble() / targetMs.toDouble()).toFloat().coerceIn(0f, 1f)

        val currentPhase = if (active.kind == SessionKind.FASTING) {
            MetabolicPhase.atElapsedMs(elapsedMs)
        } else null
        val nextPhase = currentPhase?.let { MetabolicPhase.nextPhaseAfter(it) }
        val msUntilNext = if (active.kind == SessionKind.FASTING) {
            MetabolicPhase.msUntilNextPhase(elapsedMs)
        } else null

        return ActiveTimerSnapshot(
            kind = active.kind,
            protocol = FastingProtocol.fromId(active.protocolId),
            startEpochMs = active.startEpochMs,
            targetEndEpochMs = targetEndMs,
            targetMinutes = active.targetMinutes,
            elapsedMs = elapsedMs,
            remainingMs = remainingMs,
            overtimeMs = overtimeMs,
            isTargetReached = isReached,
            progressFraction = progress,
            currentPhase = currentPhase,
            nextPhase = nextPhase,
            msUntilNextPhase = msUntilNext
        )
    }

    fun validateRetroactiveStart(proposedStartMs: Long, nowEpochMs: Long): Long? {
        if (proposedStartMs > nowEpochMs) return null
        val minAllowed = nowEpochMs - MIN_RETROACTIVE_MS
        return proposedStartMs.coerceAtLeast(minAllowed)
    }
}

package com.lyldz.fasila

import com.lyldz.fasila.core.ActiveSessionState
import com.lyldz.fasila.core.FastingEngine
import com.lyldz.fasila.core.FastingProtocol
import com.lyldz.fasila.core.MetabolicPhase
import com.lyldz.fasila.core.SessionKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId

class FastingEngineAndPhaseTest {

    private val hourMs = 3_600_000L

    @Test
    fun allSixMetabolicPhaseBoundariesAreExact() {
        assertEquals(MetabolicPhase.DIGESTION, MetabolicPhase.atElapsedMs(0L))
        assertEquals(MetabolicPhase.DIGESTION, MetabolicPhase.atElapsedMs(3 * hourMs + 59 * 60_000L))
        assertEquals(MetabolicPhase.BLOOD_SUGAR_BALANCE, MetabolicPhase.atElapsedMs(4 * hourMs))
        assertEquals(MetabolicPhase.FAT_BURNING, MetabolicPhase.atElapsedMs(12 * hourMs))
        assertEquals(MetabolicPhase.MILD_KETOSIS, MetabolicPhase.atElapsedMs(16 * hourMs))
        assertEquals(MetabolicPhase.AUTOPHAGY_START, MetabolicPhase.atElapsedMs(18 * hourMs))
        assertEquals(MetabolicPhase.DEEP_RENEWAL, MetabolicPhase.atElapsedMs(24 * hourMs))
        assertEquals(MetabolicPhase.DEEP_RENEWAL, MetabolicPhase.atElapsedMs(40 * hourMs))
        assertNull(MetabolicPhase.nextPhaseAfter(MetabolicPhase.DEEP_RENEWAL))
    }

    @Test
    fun overtimeCountsUpAfterTargetReached() {
        val start = 1_700_000_000_000L
        val session = ActiveSessionState(
            id = 1L,
            kind = SessionKind.FASTING,
            protocolId = FastingProtocol.P16_8.id,
            startEpochMs = start,
            targetMinutes = 16 * 60
        )

        val midSnap = FastingEngine.snapshot(session, FastingProtocol.P16_8, start + 13 * hourMs)
        assertFalse(midSnap.isTargetReached)
        assertEquals(0L, midSnap.overtimeMs)
        assertEquals(3 * hourMs, midSnap.remainingMs)
        assertEquals(MetabolicPhase.FAT_BURNING, midSnap.currentPhase)

        val overSnap = FastingEngine.snapshot(session, FastingProtocol.P16_8, start + 17 * hourMs)
        assertTrue(overSnap.isTargetReached)
        assertEquals(0L, overSnap.remainingMs)
        assertEquals(1 * hourMs, overSnap.overtimeMs)
        assertEquals(1f, overSnap.progressFraction, 0.001f)
        assertEquals(MetabolicPhase.MILD_KETOSIS, overSnap.currentPhase)
    }

    @Test
    fun eatingWindowHasNoMetabolicPhaseAndRetroactiveStartRejectsFuture() {
        val now = 1_700_100_000_000L
        assertNull(FastingEngine.validateRetroactiveStart(now + 60_000L, now))
        val clamped = FastingEngine.validateRetroactiveStart(now - 200 * hourMs, now)!!
        assertEquals(now - FastingEngine.MIN_RETROACTIVE_MS, clamped)

        val eatSession = ActiveSessionState(
            id = 2L,
            kind = SessionKind.EATING,
            protocolId = FastingProtocol.P16_8.id,
            startEpochMs = now - 2 * hourMs,
            targetMinutes = 8 * 60
        )
        val eatSnap = FastingEngine.snapshot(eatSession, FastingProtocol.P16_8, now)
        assertNull(eatSnap.currentPhase)
        assertEquals(6 * hourMs, eatSnap.remainingMs)
    }

    @Test
    fun customAndCircadianTargetMinutesWork() {
        val zone = ZoneId.of("Europe/Istanbul")
        val customMin = FastingEngine.targetMinutesForFast(
            protocol = FastingProtocol.CUSTOM,
            customFastHours = 19,
            startEpochMs = 1_700_000_000_000L,
            latitude = 41.0082,
            longitude = 28.9784,
            zoneId = zone,
            sunriseOffsetMin = 0
        )
        assertEquals(19 * 60, customMin)

        val circMin = FastingEngine.targetMinutesForFast(
            protocol = FastingProtocol.CIRCADIAN,
            customFastHours = 16,
            startEpochMs = 1_700_000_000_000L,
            latitude = 41.0082,
            longitude = 28.9784,
            zoneId = zone,
            sunriseOffsetMin = 0
        )
        assertTrue(circMin in 60..(24 * 60))
    }
}

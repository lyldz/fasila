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
import java.time.LocalDate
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

    @Test
    fun circadianTargetsUseRawSolarWindowWithExtremeOffsets() {
        val zone = ZoneId.of("Europe/Istanbul")
        val lat = 41.0082
        val lon = 28.9784
        val day = LocalDate.of(2026, 6, 21)
        val sunsetOff = 120
        val sunriseOff = -120
        val solar = com.lyldz.fasila.core.SolarCalculator.calculate(day, lat, lon, zone)
        val nextSolar = com.lyldz.fasila.core.SolarCalculator.calculate(day.plusDays(1), lat, lon, zone)
        val adjustedSunset = solar.sunsetEpochMs + sunsetOff * 60_000L
        val adjustedNextSunrise = nextSolar.sunriseEpochMs + sunriseOff * 60_000L
        val windowMin = ((adjustedNextSunrise - adjustedSunset) / 60_000L).toInt()
        // O-01 örneği: İstanbul 21 Haziran, sunset +120 / sunrise -120 -> 292 dk (8 saat tabanı yok).
        assertEquals(292, windowMin)
        assertTrue(adjustedNextSunrise < adjustedSunset + 8 * hourMs)

        val schedule = com.lyldz.fasila.core.SolarCalculator.scheduleAt(
            nowEpochMs = adjustedSunset + 60_000L,
            latitude = lat,
            longitude = lon,
            zoneId = zone,
            sunsetOffsetMin = sunsetOff,
            sunriseOffsetMin = sunriseOff,
        )
        assertTrue(schedule.isCurrentlyFastingWindow)
        assertEquals(adjustedSunset, schedule.windowStartMs)
        assertEquals(adjustedNextSunrise, schedule.windowEndMs)
        assertEquals(windowMin, ((schedule.windowEndMs - schedule.windowStartMs) / 60_000L).toInt())

        // Gece başlangıcında hedef = aynı pencerenin bitişi; FastingEngine ile aynı süre.
        assertEquals(
            adjustedNextSunrise,
            com.lyldz.fasila.core.SolarCalculator.nextFastingTargetMs(
                adjustedSunset, lat, lon, zone,
                sunriseOffsetMin = sunriseOff, sunsetOffsetMin = sunsetOff,
            ),
        )
        assertEquals(
            windowMin,
            FastingEngine.targetMinutesForFast(
                protocol = FastingProtocol.CIRCADIAN,
                customFastHours = 16,
                startEpochMs = adjustedSunset,
                latitude = lat,
                longitude = lon,
                zoneId = zone,
                sunriseOffsetMin = sunriseOff,
                sunsetOffsetMin = sunsetOff,
            ),
        )

        // Gündüz: nextFastingTargetMs sıradaki gece penceresinin bitişini (ertesi gün doğuşu), nextEatingTargetMs bugünkü gün batımını verir.
        val dayNoon = day.atTime(13, 0).atZone(zone).toInstant().toEpochMilli()
        assertEquals(
            adjustedNextSunrise,
            com.lyldz.fasila.core.SolarCalculator.nextFastingTargetMs(
                dayNoon, lat, lon, zone,
                sunriseOffsetMin = sunriseOff, sunsetOffsetMin = sunsetOff,
            ),
        )
        assertEquals(
            adjustedSunset,
            com.lyldz.fasila.core.SolarCalculator.nextEatingTargetMs(
                dayNoon, lat, lon, zone,
                sunsetOffsetMin = sunsetOff, sunriseOffsetMin = sunriseOff,
            ),
        )

        // Gece: nextEatingTargetMs sıradaki yeme penceresinin bitişini (ertesi gün batımı) verir.
        val tomorrowAdjustedSunset =
            com.lyldz.fasila.core.SolarCalculator.calculate(day.plusDays(1), lat, lon, zone).sunsetEpochMs +
                sunsetOff * 60_000L
        assertEquals(
            tomorrowAdjustedSunset,
            com.lyldz.fasila.core.SolarCalculator.nextEatingTargetMs(
                adjustedSunset + 60_000L, lat, lon, zone,
                sunsetOffsetMin = sunsetOff, sunriseOffsetMin = sunriseOff,
            ),
        )
        val eatWindowMin = ((tomorrowAdjustedSunset - adjustedNextSunrise) / 60_000L).toInt()
        assertEquals(
            eatWindowMin,
            FastingEngine.targetMinutesForEating(
                protocol = FastingProtocol.CIRCADIAN,
                customEatHours = 12,
                startEpochMs = adjustedNextSunrise,
                latitude = lat,
                longitude = lon,
                zoneId = zone,
                sunsetOffsetMin = sunsetOff,
                sunriseOffsetMin = sunriseOff,
            ),
        )
    }
}

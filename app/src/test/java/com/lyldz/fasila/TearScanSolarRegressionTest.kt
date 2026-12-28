package com.lyldz.fasila

import com.lyldz.fasila.core.CircadianWeekCalculator
import com.lyldz.fasila.core.SolarCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Tear Pass 1-2 bulguları: BUG-1, BUG-2, BUG-3. */
class TearScanSolarRegressionTest {

    private val utc = ZoneId.of("UTC")
    private val oslo = ZoneId.of("Europe/Oslo")
    private val istanbul = ZoneId.of("Europe/Istanbul")
    private val minWindow = 60_000L

    @Test
    fun scheduleAtEquatorLongitudeBoundaryNeverStartsInFutureOrFallsBackToPolar() {
        val now = 1_704_067_200_000L // 2024-01-01T00:00:00Z
        val calc = SolarCalculator.calculate(LocalDate.of(2024, 1, 1), 0.0, 89.9, utc)
        assertFalse("Ekvatorda kutup fallback'i olmamalı", calc.isPolarFallback)
        assertTrue(calc.sunriseEpochMs < calc.sunsetEpochMs)
        assertTrue(calc.sunsetEpochMs - calc.sunriseEpochMs <= 24 * 3_600_000L)

        val sched = SolarCalculator.scheduleAt(now, 0.0, 89.9, utc)
        assertTrue("windowStartMs=${sched.windowStartMs} now=$now", sched.windowStartMs <= now)
        assertTrue("windowEndMs=${sched.windowEndMs} now=$now", sched.windowEndMs > now)
        assertTrue(sched.windowEndMs - sched.windowStartMs >= minWindow)
    }

    @Test
    fun scheduleAtMatchedHighLatitudeWithOffsetsContainsNow() {
        val now = 1_781_560_830_000L // 2026-06-16T00:00:30+02:00, Oslo
        val sched = SolarCalculator.scheduleAt(
            nowEpochMs = now,
            latitude = 65.0,
            longitude = 15.2,
            zoneId = oslo,
            sunsetOffsetMin = 120,
            sunriseOffsetMin = -120
        )
        assertTrue("windowStartMs=${sched.windowStartMs} now=$now", sched.windowStartMs <= now)
        assertTrue("windowEndMs=${sched.windowEndMs} now=$now", sched.windowEndMs > now)
        assertTrue(sched.windowEndMs - sched.windowStartMs >= minWindow)
    }

    @Test
    fun upcomingWeekSubPolarShortNightOffsetsStayOrderedWithAtLeastOneMinute() {
        val now = LocalDate.of(2026, 6, 15).atTime(12, 0).atZone(oslo).toInstant().toEpochMilli()
        for ((sunsetOff, sunriseOff) in listOf(120 to 0, 120 to -120, -120 to 120)) {
            val week = CircadianWeekCalculator.upcomingWeek(
                nowEpochMs = now,
                latitude = 65.0,
                longitude = 15.2,
                zoneId = oslo,
                sunsetOffsetMin = sunsetOff,
                sunriseOffsetMin = sunriseOff,
                days = 7
            )
            assertEquals(7, week.size)
            for (i in week.indices) {
                val day = week[i]
                assertTrue("sunset>sunrise off=$sunsetOff/$sunriseOff day=$i", day.sunsetEpochMs > day.sunriseEpochMs)
                assertTrue("fastEnd>sunset off=$sunsetOff/$sunriseOff day=$i", day.fastEndSunriseEpochMs > day.sunsetEpochMs)
                assertTrue("fastMinutes>=1 off=$sunsetOff/$sunriseOff day=$i", day.fastMinutes >= 1)
                assertEquals(
                    (day.fastEndSunriseEpochMs - day.sunsetEpochMs) / 60_000L,
                    day.fastMinutes.toLong()
                )
                if (i > 0) {
                    assertEquals(week[i - 1].fastEndSunriseEpochMs, day.sunriseEpochMs)
                }
            }
        }
    }

    @Test
    fun solarNoonAndElevationHandleNonFiniteCoordinatesWithoutCrashOrNaN() {
        val date = LocalDate.of(2026, 6, 15)
        for (lon in listOf(Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY)) {
            val noon = SolarCalculator.solarNoonMs(date, lon, istanbul)
            assertEquals(date, Instant.ofEpochMilli(noon).atZone(istanbul).toLocalDate())
        }
        for ((lat, lon) in listOf(
            Double.NaN to Double.NaN,
            Double.NaN to 29.0,
            41.0 to Double.NaN,
            Double.POSITIVE_INFINITY to 29.0,
            41.0 to Double.NEGATIVE_INFINITY
        )) {
            val elevation = SolarCalculator.solarElevationDeg(1_781_560_830_000L, lat, lon)
            assertTrue("elevation finite olmalı: $elevation", elevation.isFinite())
            assertTrue("elevation aralığı: $elevation", elevation in -90.0..90.0)
        }
    }
}

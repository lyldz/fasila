package com.lyldz.fasila

import com.lyldz.fasila.core.CircadianWeekCalculator
import com.lyldz.fasila.core.SolarCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class CircadianWeekCalculatorTest {
    private val zone = ZoneId.of("Europe/Istanbul")
    private val lat = 39.9334
    private val lon = 32.8597

    @Test
    fun returnsSevenConsecutiveDaysFromLocalToday() {
        val day = LocalDate.of(2026, 6, 15)
        val now =
            day
                .atTime(10, 0)
                .atZone(zone)
                .toInstant()
                .toEpochMilli()
        val week = CircadianWeekCalculator.upcomingWeek(now, lat, lon, zone)

        assertEquals(7, week.size)
        assertEquals(day, week.first().date)
        assertEquals(day.plusDays(6), week.last().date)
        for (i in 0 until 6) {
            assertEquals(week[i].date.plusDays(1), week[i + 1].date)
            assertTrue(week[i].sunriseEpochMs < week[i].sunsetEpochMs)
            assertTrue(week[i].fastMinutes in 480..1020)
        }
    }

    @Test
    fun appliesSunriseAndSunsetOffsets() {
        val day = LocalDate.of(2026, 6, 15)
        val now =
            day
                .atTime(10, 0)
                .atZone(zone)
                .toInstant()
                .toEpochMilli()
        val base = CircadianWeekCalculator.upcomingWeek(now, lat, lon, zone).first()
        val shifted =
            CircadianWeekCalculator
                .upcomingWeek(
                    now,
                    lat,
                    lon,
                    zone,
                    sunsetOffsetMin = 20,
                    sunriseOffsetMin = -15,
                ).first()
        val solar0 = SolarCalculator.calculate(day, lat, lon, zone)
        val solar1 = SolarCalculator.calculate(day.plusDays(1), lat, lon, zone)

        assertEquals(base.sunriseEpochMs - 15 * 60_000L, shifted.sunriseEpochMs)
        assertEquals(base.sunsetEpochMs + 20 * 60_000L, shifted.sunsetEpochMs)
        assertEquals(solar1.sunriseEpochMs - 15 * 60_000L, shifted.fastEndSunriseEpochMs)
        assertEquals(
            ((solar1.sunriseEpochMs - 15 * 60_000L) - (solar0.sunsetEpochMs + 20 * 60_000L)) / 60_000L,
            shifted.fastMinutes.toLong(),
        )
        assertEquals(
            (shifted.fastEndSunriseEpochMs - shifted.sunsetEpochMs) / 60_000L,
            shifted.fastMinutes.toLong(),
        )
    }

    @Test
    fun returnsEmptyForNonPositiveDayCount() {
        val now = 1_798_362_000_000L
        assertTrue(CircadianWeekCalculator.upcomingWeek(now, lat, lon, zone, days = 0).isEmpty())
    }
}

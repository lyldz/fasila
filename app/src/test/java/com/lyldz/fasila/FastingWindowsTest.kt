package com.lyldz.fasila

import com.lyldz.fasila.core.SolarCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class FastingWindowsTest {
    private val zone = ZoneId.of("Europe/Istanbul")
    private val lat = 39.9334
    private val lon = 32.8597
    private val hourMs = 3_600_000L

    private fun dayMs(date: LocalDate, hour: Int, minute: Int = 0): Long =
        date.atTime(hour, minute).atZone(zone).toInstant().toEpochMilli()

    private fun solar(date: LocalDate) = SolarCalculator.calculate(date, lat, lon, zone)

    @Test
    fun windowsAreChronologicalWithInclusiveStartAndRequireCompletedEnd() {
        val d0 = LocalDate.of(2026, 6, 15)
        val from = solar(d0).sunsetEpochMs
        val now = dayMs(d0.plusDays(3), 9, 0)
        val windows = SolarCalculator.fastingWindowsBetween(from, now, lat, lon, zone)

        assertEquals(3, windows.size)
        for (i in 0..2) {
            val d = d0.plusDays(i.toLong())
            assertEquals(solar(d).sunsetEpochMs, windows[i].startEpochMs)
            assertEquals(solar(d.plusDays(1)).sunriseEpochMs, windows[i].endEpochMs)
            if (i > 0) assertTrue(windows[i - 1].endEpochMs < windows[i].startEpochMs)
        }
        // fromMs == pencerenin başlangıcı dâhil (ilk pencere alınır).
        assertEquals(1, SolarCalculator.fastingWindowsBetween(from, solar(d0.plusDays(1)).sunriseEpochMs, lat, lon, zone).size)
        // Bitiş toMs'ten sonra olan pencere alınmaz.
        assertTrue(
            SolarCalculator.fastingWindowsBetween(
                from, solar(d0.plusDays(1)).sunriseEpochMs - 1L, lat, lon, zone
            ).isEmpty()
        )
        // Ters/boş aralıkta boş liste.
        assertTrue(SolarCalculator.fastingWindowsBetween(now, from, lat, lon, zone).isEmpty())
    }

    @Test
    fun windowsApplyOffsetsAndMatchScheduleWindow() {
        val d0 = LocalDate.of(2026, 6, 15)
        val sunsetOff = 20
        val sunriseOff = -15
        val start = solar(d0).sunsetEpochMs + sunsetOff * 60_000L
        val end = solar(d0.plusDays(1)).sunriseEpochMs + sunriseOff * 60_000L
        val windows = SolarCalculator.fastingWindowsBetween(
            fromMs = start,
            toMs = end,
            latitude = lat,
            longitude = lon,
            zoneId = zone,
            sunsetOffsetMin = sunsetOff,
            sunriseOffsetMin = sunriseOff,
        )
        assertEquals(1, windows.size)
        assertEquals(start, windows[0].startEpochMs)
        assertEquals(end, windows[0].endEpochMs)
        val schedule = SolarCalculator.scheduleAt(
            start + 60_000L, lat, lon, zone, sunsetOffsetMin = sunsetOff, sunriseOffsetMin = sunriseOff
        )
        assertEquals(schedule.windowStartMs, windows[0].startEpochMs)
        assertEquals(schedule.windowEndMs, windows[0].endEpochMs)
    }

    @Test
    fun windowsAreLimitedToLastSevenDaysAndMaxWindowCount() {
        val d0 = LocalDate.of(2026, 6, 15)
        val now = dayMs(d0.plusDays(9), 9, 0)
        val from = dayMs(d0, 0, 0)
        val sevenDayWindows = SolarCalculator.fastingWindowsBetween(from, now, lat, lon, zone)
        // En eski 2 gece 7 günlük sınıra düşer; d0+2..d0+8 geceleri (7 adet) kalır.
        assertEquals(7, sevenDayWindows.size)
        assertEquals(solar(d0.plusDays(2)).sunsetEpochMs, sevenDayWindows.first().startEpochMs)
        assertEquals(solar(d0.plusDays(9)).sunriseEpochMs, sevenDayWindows.last().endEpochMs)
        assertTrue(now - sevenDayWindows.first().startEpochMs <= 7L * 24 * hourMs + 23 * hourMs)

        val lastThree = SolarCalculator.fastingWindowsBetween(from, now, lat, lon, zone, maxWindows = 3)
        assertEquals(3, lastThree.size)
        assertEquals(solar(d0.plusDays(6)).sunsetEpochMs, lastThree.first().startEpochMs)
        assertEquals(solar(d0.plusDays(9)).sunriseEpochMs, lastThree.last().endEpochMs)
        assertTrue(SolarCalculator.fastingWindowsBetween(from, now, lat, lon, zone, maxWindows = 0).isEmpty())
    }
}

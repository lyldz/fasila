package com.lyldz.fasila

import com.lyldz.fasila.core.SolarCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Faz 4: kutup, NaN, 29 Şubat, DST, gece yarısı sürekliliği, güney yarımküre. */
class SolarEdgeCasesTest {
    private val oslo = ZoneId.of("Europe/Oslo")
    private val ankara = ZoneId.of("Europe/Istanbul")
    private val berlin = ZoneId.of("Europe/Berlin")
    private val hourMs = 3_600_000L

    @Test
    fun polarMidnightSunNeverCrashesAndStaysOrdered() {
        // Tromsø, 21 Haziran: gün batmaz
        val t = SolarCalculator.calculate(LocalDate.of(2026, 6, 21), 69.65, 18.96, oslo)
        assertTrue(t.sunsetEpochMs > t.sunriseEpochMs)
        assertTrue(t.isPolarFallback)
    }

    @Test
    fun polarNightStaysOrdered() {
        // Tromsø, 21 Aralık: gün doğmaz
        val t = SolarCalculator.calculate(LocalDate.of(2026, 12, 21), 69.65, 18.96, oslo)
        assertTrue(t.sunsetEpochMs > t.sunriseEpochMs)
        assertTrue(t.isPolarFallback)
    }

    @Test
    fun nanAndInfiniteCoordinatesDoNotProduceGarbage() {
        val date = LocalDate.of(2026, 6, 15)
        val noon = date.atTime(12, 0).atZone(ankara).toInstant().toEpochMilli()
        for ((lat, lon) in listOf(Double.NaN to Double.NaN, Double.NaN to 30.0, 40.0 to Double.NaN)) {
            val t = SolarCalculator.calculate(date, lat, lon, ankara)
            assertTrue("sıra bozuk lat=$lat lon=$lon", t.sunsetEpochMs > t.sunriseEpochMs)
            // Sonuç makul bir aralıkta kalmalı (yerel gün ± 1 gün)
            assertTrue(kotlin.math.abs(t.sunriseEpochMs - noon) < 36 * hourMs)
            assertTrue(kotlin.math.abs(t.sunsetEpochMs - noon) < 36 * hourMs)
        }
    }

    @Test
    fun poleLatitudeClampedWithoutNaN() {
        for (lat in listOf(90.0, -90.0, 89.95)) {
            val t = SolarCalculator.calculate(LocalDate.of(2026, 3, 20), lat, 0.0, ZoneId.of("UTC"))
            assertTrue(t.sunsetEpochMs > t.sunriseEpochMs)
        }
    }

    @Test
    fun leapDayFebruary29() {
        val d = LocalDate.of(2028, 2, 29)
        val prev = SolarCalculator.calculate(d.minusDays(1), 39.93, 32.86, ankara)
        val leap = SolarCalculator.calculate(d, 39.93, 32.86, ankara)
        val next = SolarCalculator.calculate(d.plusDays(1), 39.93, 32.86, ankara)
        assertFalse(leap.isPolarFallback)
        assertEquals(d, Instant.ofEpochMilli(leap.sunriseEpochMs).atZone(ankara).toLocalDate())
        assertEquals(d, Instant.ofEpochMilli(leap.sunsetEpochMs).atZone(ankara).toLocalDate())
        assertTrue(prev.sunriseEpochMs < leap.sunriseEpochMs && leap.sunriseEpochMs < next.sunriseEpochMs)
        // ardışık gün doğumları ~24 saat arayla
        assertTrue(kotlin.math.abs(next.sunriseEpochMs - leap.sunriseEpochMs - 24 * hourMs) < 5 * 60_000L)
    }

    @Test
    fun dstSpringForwardDayInBerlin() {
        val d = LocalDate.of(2026, 3, 29) // 02:00 -> 03:00
        val t = SolarCalculator.calculate(d, 52.52, 13.40, berlin)
        assertFalse(t.isPolarFallback)
        assertEquals(d, Instant.ofEpochMilli(t.sunriseEpochMs).atZone(berlin).toLocalDate())
        assertEquals(d, Instant.ofEpochMilli(t.sunsetEpochMs).atZone(berlin).toLocalDate())
        val dayLenH = (t.sunsetEpochMs - t.sunriseEpochMs) / hourMs.toDouble()
        assertTrue("gün uzunluğu $dayLenH", dayLenH in 12.0..13.5)
        // Yerel doğuş 06:00 civarı (CEST), 05:00 değil
        val h = Instant.ofEpochMilli(t.sunriseEpochMs).atZone(berlin).hour
        assertTrue("doğuş saati $h", h in 6..7)
    }

    @Test
    fun dstFallBackDayInBerlin() {
        val d = LocalDate.of(2026, 10, 25) // 03:00 -> 02:00
        val t = SolarCalculator.calculate(d, 52.52, 13.40, berlin)
        assertEquals(d, Instant.ofEpochMilli(t.sunriseEpochMs).atZone(berlin).toLocalDate())
        val dayLenH = (t.sunsetEpochMs - t.sunriseEpochMs) / hourMs.toDouble()
        assertTrue("gün uzunluğu $dayLenH", dayLenH in 9.0..10.5)
    }

    @Test
    fun scheduleIsContinuousAcrossMidnight() {
        val d = LocalDate.of(2026, 6, 15)
        val before = d.atTime(23, 59, 59).atZone(ankara).toInstant().toEpochMilli()
        val after = d.plusDays(1).atTime(0, 0, 1).atZone(ankara).toInstant().toEpochMilli()
        val a = SolarCalculator.scheduleAt(before, 39.93, 32.86, ankara)
        val b = SolarCalculator.scheduleAt(after, 39.93, 32.86, ankara)
        assertTrue(a.isCurrentlyFastingWindow)
        assertTrue(b.isCurrentlyFastingWindow)
        assertEquals(a.windowStartMs, b.windowStartMs)
        assertEquals(a.windowEndMs, b.windowEndMs)
    }

    @Test
    fun scheduleAcrossDstNightKeepsSaneWindow() {
        val before = LocalDate.of(2026, 3, 28).atTime(23, 0).atZone(berlin).toInstant().toEpochMilli()
        val s = SolarCalculator.scheduleAt(before, 52.52, 13.40, berlin)
        assertTrue(s.isCurrentlyFastingWindow)
        val lenH = (s.windowEndMs - s.windowStartMs) / hourMs.toDouble()
        assertTrue("pencere $lenH sa", lenH in 10.0..14.0)
    }

    @Test
    fun southernHemisphereSydney() {
        val syd = ZoneId.of("Australia/Sydney")
        val d = LocalDate.of(2026, 12, 21)
        val t = SolarCalculator.calculate(d, -33.87, 151.21, syd)
        assertFalse(t.isPolarFallback)
        val dayLenH = (t.sunsetEpochMs - t.sunriseEpochMs) / hourMs.toDouble()
        assertTrue("gün uzunluğu $dayLenH", dayLenH in 14.0..15.2)
    }
}

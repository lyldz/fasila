package com.lyldz.fasila

import com.lyldz.fasila.core.SolarCalculator
import com.lyldz.fasila.core.TwilightKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import kotlin.math.abs

/** Güneş öğlesi, alacakaranlık ve yükseklik: referanslar zaman denklemi ve geometriden (±2 dk). */
class SolarExtrasTest {

    private val utc = ZoneOffset.UTC
    private val min = 60_000L

    private fun utcMinutes(ms: Long): Double {
        val t = Instant.ofEpochMilli(ms).atZone(utc).toLocalTime()
        return t.toSecondOfDay() / 60.0
    }

    @Test
    fun solarNoonAtGreenwichFollowsEquationOfTime() {
        // 3 Kasım: zaman denklemi ≈ +16.4 dk -> öğle ≈ 11:43.6 UTC
        val nov = SolarCalculator.solarNoonMs(LocalDate.of(2026, 11, 3), 0.0, utc)
        assertEquals(11 * 60 + 43.6, utcMinutes(nov), 2.0)
        // 11 Şubat: ≈ -14.2 dk -> öğle ≈ 12:14.2 UTC
        val feb = SolarCalculator.solarNoonMs(LocalDate.of(2026, 2, 11), 0.0, utc)
        assertEquals(12 * 60 + 14.2, utcMinutes(feb), 2.0)
    }

    @Test
    fun solarNoonShiftsWithLongitudeAndRespectsDst() {
        // Berlin (13.405°D), DST'nin başladığı gün 29 Mart 2026: öğle ≈ 13:11 CEST
        val berlin = ZoneId.of("Europe/Berlin")
        val noon = SolarCalculator.solarNoonMs(LocalDate.of(2026, 3, 29), 13.405, berlin)
        val local = Instant.ofEpochMilli(noon).atZone(berlin).toLocalTime()
        assertTrue(local.isAfter(LocalTime.of(13, 8)) && local.isBefore(LocalTime.of(13, 14)))
    }

    @Test
    fun civilTwilightPrecedesSunriseAboutTwentyOneMinutesAtEquatorEquinox() {
        val date = LocalDate.of(2026, 3, 20)
        val sun = SolarCalculator.calculate(date, 0.0, 0.0, utc)
        val civil = SolarCalculator.twilight(date, 0.0, 0.0, utc, TwilightKind.CIVIL)
        val diffMin = (sun.sunriseEpochMs - civil.dawnEpochMs!!) / min.toDouble()
        assertEquals(20.7, diffMin, 2.0)
        val duskDiff = (civil.duskEpochMs!! - sun.sunsetEpochMs) / min.toDouble()
        assertEquals(20.7, duskDiff, 2.0)
    }

    @Test
    fun twilightKindsAreOrderedAstronomicalNauticalCivil() {
        val date = LocalDate.of(2026, 9, 23)
        val c = SolarCalculator.twilight(date, 41.0, 29.0, utc, TwilightKind.CIVIL).dawnEpochMs!!
        val n = SolarCalculator.twilight(date, 41.0, 29.0, utc, TwilightKind.NAUTICAL).dawnEpochMs!!
        val a = SolarCalculator.twilight(date, 41.0, 29.0, utc, TwilightKind.ASTRONOMICAL).dawnEpochMs!!
        assertTrue(a < n && n < c)
        val sun = SolarCalculator.calculate(date, 41.0, 29.0, utc).sunriseEpochMs
        assertTrue(c < sun)
    }

    @Test
    fun astronomicalTwilightAbsentInMidsummerAtHighLatitude() {
        val t = SolarCalculator.twilight(
            LocalDate.of(2026, 6, 21), 69.65, 18.96, ZoneId.of("Europe/Oslo"), TwilightKind.ASTRONOMICAL
        )
        assertNull(t.dawnEpochMs)
        assertNull(t.duskEpochMs)
        // Aynı gün öğle yine de tanımlı
        assertNotNull(SolarCalculator.solarNoonMs(LocalDate.of(2026, 6, 21), 18.96, ZoneId.of("Europe/Oslo")))
    }

    @Test
    fun elevationAtSolarNoonMatchesLatitudeAndDeclination() {
        // İstanbul 21 Haziran: 90 - 41.01 + 23.44 ≈ 72.4°
        val zone = ZoneId.of("Europe/Istanbul")
        val noon = SolarCalculator.solarNoonMs(LocalDate.of(2026, 6, 21), 28.9784, zone)
        assertEquals(72.4, SolarCalculator.solarElevationDeg(noon, 41.0082, 28.9784), 0.5)
        // 21 Aralık: 90 - 41.01 - 23.44 ≈ 25.5°
        val winterNoon = SolarCalculator.solarNoonMs(LocalDate.of(2026, 12, 21), 28.9784, zone)
        assertEquals(25.5, SolarCalculator.solarElevationDeg(winterNoon, 41.0082, 28.9784), 0.5)
    }

    @Test
    fun elevationAtSunriseAndSunsetIsMinusZeroPointEightThirtyThree() {
        val zone = ZoneId.of("Europe/Istanbul")
        val sun = SolarCalculator.calculate(LocalDate.of(2026, 4, 10), 41.0082, 28.9784, zone)
        assertEquals(-0.833, SolarCalculator.solarElevationDeg(sun.sunriseEpochMs, 41.0082, 28.9784), 0.2)
        assertEquals(-0.833, SolarCalculator.solarElevationDeg(sun.sunsetEpochMs, 41.0082, 28.9784), 0.2)
    }

    @Test
    fun elevationIsNegativeAtLocalMidnight() {
        val zone = ZoneId.of("Europe/Istanbul")
        val midnight = LocalDate.of(2026, 4, 10).atStartOfDay(zone).toInstant().toEpochMilli()
        assertTrue(abs(SolarCalculator.solarElevationDeg(midnight, 41.0082, 28.9784)) > 10.0)
        assertTrue(SolarCalculator.solarElevationDeg(midnight, 41.0082, 28.9784) < 0.0)
    }
}

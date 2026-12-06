package com.lyldz.fasila

import com.lyldz.fasila.core.SolarCalculator
import com.lyldz.fasila.core.TurkeyCities
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

class SolarCalculatorTest {

    private val trZone = ZoneId.of("Europe/Istanbul")

    @Test
    fun all81ProvincesPresentAndUnique() {
        assertEquals(81, TurkeyCities.all.size)
        assertEquals(81, TurkeyCities.all.map { it.name }.distinct().size)
        assertEquals("İstanbul", TurkeyCities.defaultCity.name)
    }

    @Test
    fun istanbulSummerAndWinterSolsticeAreAccurate() {
        val ist = TurkeyCities.defaultCity
        // 21 Haziran: İstanbul gün doğumu ~05:32 TRT, gün batımı ~20:41 TRT
        val summer = SolarCalculator.calculate(LocalDate.of(2026, 6, 21), ist.latitude, ist.longitude, trZone)
        val summerSr = Instant.ofEpochMilli(summer.sunriseEpochMs).atZone(trZone).toLocalTime()
        val summerSs = Instant.ofEpochMilli(summer.sunsetEpochMs).atZone(trZone).toLocalTime()
        assertFalse(summer.isPolarFallback)
        assertTrue("Summer sunrise $summerSr", summerSr.isAfter(LocalTime.of(5, 20)) && summerSr.isBefore(LocalTime.of(5, 45)))
        assertTrue("Summer sunset $summerSs", summerSs.isAfter(LocalTime.of(20, 30)) && summerSs.isBefore(LocalTime.of(20, 55)))

        // 21 Aralık: İstanbul gün doğumu ~08:25 TRT, gün batımı ~17:37 TRT
        val winter = SolarCalculator.calculate(LocalDate.of(2026, 12, 21), ist.latitude, ist.longitude, trZone)
        val winterSr = Instant.ofEpochMilli(winter.sunriseEpochMs).atZone(trZone).toLocalTime()
        val winterSs = Instant.ofEpochMilli(winter.sunsetEpochMs).atZone(trZone).toLocalTime()
        assertTrue("Winter sunrise $winterSr", winterSr.isAfter(LocalTime.of(8, 12)) && winterSr.isBefore(LocalTime.of(8, 38)))
        assertTrue("Winter sunset $winterSs", winterSs.isAfter(LocalTime.of(17, 25)) && winterSs.isBefore(LocalTime.of(17, 50)))
    }

    @Test
    fun easternCityHasEarlierSolarEventsThanWesternCity() {
        val erzurum = TurkeyCities.findByName("Erzurum")!!
        val izmir = TurkeyCities.findByName("İzmir")!!
        val date = LocalDate.of(2026, 3, 21)

        val east = SolarCalculator.calculate(date, erzurum.latitude, erzurum.longitude, trZone)
        val west = SolarCalculator.calculate(date, izmir.latitude, izmir.longitude, trZone)

        assertTrue(east.sunriseEpochMs < west.sunriseEpochMs)
        assertTrue(east.sunsetEpochMs < west.sunsetEpochMs)
    }

    @Test
    fun circadianScheduleSwitchesAtSunsetAndSunriseWithOffsets() {
        val ist = TurkeyCities.defaultCity
        val day = LocalDate.of(2026, 4, 10)
        val baseSolar = SolarCalculator.calculate(day, ist.latitude, ist.longitude, trZone)

        // Öğle vakti -> yeme penceresi
        val noon = day.atTime(13, 0).atZone(trZone).toInstant().toEpochMilli()
        val noonSched = SolarCalculator.scheduleAt(noon, ist.latitude, ist.longitude, trZone, sunsetOffsetMin = -15, sunriseOffsetMin = 30)
        assertFalse(noonSched.isCurrentlyFastingWindow)
        assertEquals(baseSolar.sunriseEpochMs + 30 * 60_000L, noonSched.todaySunriseMs)
        assertEquals(baseSolar.sunsetEpochMs - 15 * 60_000L, noonSched.todaySunsetMs)

        // Gece 22:00 -> oruç penceresi
        val night = day.atTime(22, 0).atZone(trZone).toInstant().toEpochMilli()
        val nightSched = SolarCalculator.scheduleAt(night, ist.latitude, ist.longitude, trZone, sunsetOffsetMin = -15, sunriseOffsetMin = 30)
        assertTrue(nightSched.isCurrentlyFastingWindow)
        assertEquals(baseSolar.sunsetEpochMs - 15 * 60_000L, nightSched.windowStartMs)
        assertTrue(nightSched.windowEndMs > night)
    }

    @Test
    fun nearestCityResolvesClosestProvince() {
        val nearKonya = TurkeyCities.nearest(38.28, 31.91) // Ilgın/Konya civarı
        assertEquals("Konya", nearKonya.name)
    }
}

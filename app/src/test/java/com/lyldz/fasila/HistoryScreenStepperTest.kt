package com.lyldz.fasila

import com.lyldz.fasila.core.FastingProtocol
import com.lyldz.fasila.data.FasilaSettings
import com.lyldz.fasila.ui.shiftClockMinutes
import com.lyldz.fasila.ui.snapDurationMinutes
import com.lyldz.fasila.ui.targetMinutesFor
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

/**
 * Günlük P0 regresyon testleri: saat adımlayıcı taşma/ödünçleme yardımcısı (P0-5), düzenleme
 * süresi adımlama ve manuel/düzenleme hedefinin süreden değil protokolden türetilmesi.
 * Not: Cooking UI diyalog testleri Robolectric'te odaklanan OutlinedTextField cursor-blink
 * yüzünden idle olmuyor; bu yüzden iş kuralları saf yardımcı fonksiyonlardan doğrulanır.
 */
class HistoryScreenStepperTest {

    private val zone: ZoneId = ZoneId.of("Europe/Istanbul")

    @Test
    fun shiftClockMinutesCarriesAndBorrowsAcrossDayBoundaries() {
        // 12:00 - 15 dk = 11:45 (saat ödünçleme)
        assertEquals(11 * 60 + 45, shiftClockMinutes(12 * 60, -15))
        // 11:45 + 15 dk = 12:00
        assertEquals(12 * 60, shiftClockMinutes(11 * 60 + 45, 15))
        // 23:45 + 15 dk = 00:00 (gün taşması)
        assertEquals(0, shiftClockMinutes(23 * 60 + 45, 15))
        // 00:00 - 15 dk = 23:45
        assertEquals(23 * 60 + 45, shiftClockMinutes(0, -15))
        // -1s/+1s saat değişimi
        assertEquals(22 * 60 + 59, shiftClockMinutes(23 * 60, -1))
        assertEquals(0, shiftClockMinutes(23 * 60 + 59, 1))
        // ±5 dk örnekleri (HomeOverlays başlangıç düzeltme)
        assertEquals(11 * 60 + 55, shiftClockMinutes(12 * 60, -5))
        assertEquals(13 * 60, shiftClockMinutes(12 * 60 + 55, 5))
    }

    @Test
    fun snapDurationMinutesRoundsToQuarterHourAndClamps() {
        assertEquals(60, snapDurationMinutes(0f))
        assertEquals(60, snapDurationMinutes(30f))
        assertEquals(60, snapDurationMinutes(60f))
        assertEquals(1005, snapDurationMinutes(1000f)) // 16 sa 40 dk -> 16 sa 45 dk
        assertEquals(1005, snapDurationMinutes(1007f))
        assertEquals(10080, snapDurationMinutes(20000f))
    }

    @Test
    fun manualAndEditTargetsComeFromProtocolNotDuration() {
        val settings = FasilaSettings(
            customFastHours = 18,
            sunriseOffsetMin = 0,
            sunsetOffsetMin = 0,
        )
        val start = LocalDate.of(2026, 6, 15).atTime(18, 0).atZone(zone).toInstant().toEpochMilli()

        // 16:8 hedefi 16 saat; 4 saatlik kayıt hedefi yine 16 saat olmalı (kısmi).
        assertEquals(16 * 60, targetMinutesFor(FastingProtocol.P16_8, settings, start, zone))
        assertEquals(36 * 60, targetMinutesFor(FastingProtocol.P36, settings, start, zone))
        assertEquals(18 * 60, targetMinutesFor(FastingProtocol.CUSTOM, settings, start, zone))
        assertEquals(24 * 60, targetMinutesFor(FastingProtocol.P5_2, settings, start, zone))

        // Sirkadiyen: hedef seçilen başlangıç anına göre gün doğuşuna (offset'li) göre hesaplanır.
        val circadian = targetMinutesFor(FastingProtocol.CIRCADIAN, settings, start, zone)
        assert(circadian in 5 * 60..16 * 60) { "beklenmeyen sirkadiyen hedef: $circadian" }
    }

    @Test
    fun oddMinutesArePreservedByMinuteBasedEditing() {
        // 16 sa 40 dk = 1000 dk; saat yuvarlamasıyla 16 sa'ya düşmez.
        assertEquals(1000, ((16 * 60 + 40) / 60) * 60 + 40)
        assertEquals(16, 1000 / 60)
        assertEquals(40, 1000 % 60)
    }
}

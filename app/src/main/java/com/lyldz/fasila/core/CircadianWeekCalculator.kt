package com.lyldz.fasila.core

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

data class CircadianWeekDay(
    val date: LocalDate,
    val sunriseEpochMs: Long,
    val sunsetEpochMs: Long,
    val fastMinutes: Int,
    /** O gecenin orucunun bittiği ertesi gün doğuşu (ofsetli). */
    val fastEndSunriseEpochMs: Long,
)

/** Sirkadiyen 7 günlük pencere: bugünden başlayarak gün doğumu, gün batımı ve gece orucu süresi. */
object CircadianWeekCalculator {
    fun upcomingWeek(
        nowEpochMs: Long,
        latitude: Double,
        longitude: Double,
        zoneId: ZoneId,
        sunsetOffsetMin: Int = 0,
        sunriseOffsetMin: Int = 0,
        days: Int = 7,
    ): List<CircadianWeekDay> {
        if (days <= 0) return emptyList()
        val today = Instant.ofEpochMilli(nowEpochMs).atZone(zoneId).toLocalDate()
        val sunsetOffMs = sunsetOffsetMin.coerceIn(-120, 120) * 60_000L
        val sunriseOffMs = sunriseOffsetMin.coerceIn(-120, 120) * 60_000L
        // Önceki günü de hesapla ki ilk günün doğuşu önceki geceyle aynı sıra kuralına uysun.
        val solar =
            (-1..days).map { offset ->
                SolarCalculator.calculate(today.plusDays(offset.toLong()), latitude, longitude, zoneId)
            }

        // scheduleAt ile aynı kural: sınırlar kronolojik ve her pencere en az 1 dakika.
        // Sub-polar kısa gecelerde ofsetlerle ters dönen pencereler 0 dk/negatif olamaz.
        val previousDay = solar[0]
        val previousDaySunset = maxOf(
            previousDay.sunsetEpochMs + sunsetOffMs,
            previousDay.sunriseEpochMs + sunriseOffMs + 60_000L
        )
        var currentSunrise = maxOf(
            solar[1].sunriseEpochMs + sunriseOffMs,
            previousDaySunset + 60_000L
        )

        return (0 until days).map { i ->
            val solarDay = solar[i + 1]
            val sunset = maxOf(
                solarDay.sunsetEpochMs + sunsetOffMs,
                currentSunrise + 60_000L
            )
            val nextSunrise = maxOf(
                solar[i + 2].sunriseEpochMs + sunriseOffMs,
                sunset + 60_000L
            )
            val day = CircadianWeekDay(
                date = solarDay.date,
                sunriseEpochMs = currentSunrise,
                sunsetEpochMs = sunset,
                fastMinutes = ((nextSunrise - sunset) / 60_000L).coerceAtLeast(1L).toInt(),
                fastEndSunriseEpochMs = nextSunrise,
            )
            currentSunrise = nextSunrise
            day
        }
    }
}

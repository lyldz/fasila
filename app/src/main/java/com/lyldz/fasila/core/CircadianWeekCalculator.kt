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
        val solar =
            (0..days).map { offset ->
                SolarCalculator.calculate(today.plusDays(offset.toLong()), latitude, longitude, zoneId)
            }
        return (0 until days).map { i ->
            val sunrise = solar[i].sunriseEpochMs + sunriseOffMs
            val sunset = solar[i].sunsetEpochMs + sunsetOffMs
            val nextSunrise = solar[i + 1].sunriseEpochMs + sunriseOffMs
            CircadianWeekDay(
                date = solar[i].date,
                sunriseEpochMs = sunrise,
                sunsetEpochMs = sunset,
                fastMinutes = ((nextSunrise - sunset) / 60_000L).coerceAtLeast(0L).toInt(),
                fastEndSunriseEpochMs = nextSunrise,
            )
        }
    }
}

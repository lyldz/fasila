package com.lyldz.fasila.core

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

data class WeekDayBar(val date: LocalDate, val minutes: Int, val isToday: Boolean)

data class WeeklyConsistency(val days: List<WeekDayBar>, val averageMinutes: Int)

object WeeklyConsistencyCalculator {

    /**
     * İçinde bulunulan haftanın (Pzt-Paz) her günü için biten oruçların toplam süresi.
     * Bir oruç, BİTTİĞİ güne yazılır (StatsCalculator ile aynı kural). Ortalama yalnız oruç olan günler üzerindendir.
     */
    fun compute(records: List<CompletedFastRecord>, today: LocalDate, zoneId: ZoneId): WeeklyConsistency {
        val monday = today.with(DayOfWeek.MONDAY)
        val totals = LongArray(7)
        for (rec in records) {
            val day = Instant.ofEpochMilli(rec.endEpochMs).atZone(zoneId).toLocalDate()
            val idx = java.time.temporal.ChronoUnit.DAYS.between(monday, day).toInt()
            if (idx in 0..6 && rec.durationMinutes > 0) totals[idx] += rec.durationMinutes.toLong()
        }
        val days = (0..6).map { i ->
            val d = monday.plusDays(i.toLong())
            WeekDayBar(d, totals[i].coerceAtMost(Int.MAX_VALUE.toLong()).toInt(), d == today)
        }
        val nonZero = days.filter { it.minutes > 0 }
        val avg = if (nonZero.isEmpty()) 0 else nonZero.sumOf { it.minutes.toLong() }.div(nonZero.size).toInt()
        return WeeklyConsistency(days, avg)
    }
}

package com.lyldz.fasila.core

import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import kotlin.math.roundToInt

enum class StreakRule(val id: String, val label: String) {
    TARGET_100("TARGET_100", "%100"),
    TARGET_80("TARGET_80", "%80"),
    MIN_12H("MIN_12H", "En az 12s");

    companion object {
        fun fromId(id: String?): StreakRule =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: TARGET_100
    }
}

enum class DayHeatStatus {
    NONE,
    PARTIAL,
    COMPLETED,
    REST_DAY
}

data class CompletedFastRecord(
    val id: Long,
    val startEpochMs: Long,
    val endEpochMs: Long,
    val targetMinutes: Int,
    val protocolId: String
) {
    val durationMinutes: Int
        get() = ((endEpochMs - startEpochMs).coerceAtLeast(0L) / 60_000L).toInt()
}

data class FastingStats(
    val activeStreak: Int,
    val longestStreak: Int,
    val weeklyAverageMinutes: Int,
    val monthlyAverageMinutes: Int,
    val totalCompletedCount: Int,
    val totalFastingHours: Int
)

object StatsCalculator {

    fun isQualifiedCompleted(
        record: CompletedFastRecord,
        rule: StreakRule
    ): Boolean {
        val dur = record.durationMinutes
        val target = record.targetMinutes.coerceAtLeast(60)
        return when (rule) {
            StreakRule.TARGET_100 -> dur >= target
            StreakRule.TARGET_80 -> dur >= (target * 0.8).roundToInt()
            StreakRule.MIN_12H -> dur >= 12 * 60
        }
    }

    fun calculate(
        records: List<CompletedFastRecord>,
        restEpochDays: Set<Long>,
        rule: StreakRule,
        today: LocalDate,
        zoneId: ZoneId
    ): FastingStats {
        if (records.isEmpty()) {
            return FastingStats(
                activeStreak = 0,
                longestStreak = 0,
                weeklyAverageMinutes = 0,
                monthlyAverageMinutes = 0,
                totalCompletedCount = 0,
                totalFastingHours = 0
            )
        }

        val completedDaySet = mutableSetOf<Long>()
        var totalCompletedCount = 0
        var totalMinutesAll = 0L

        val weekStartMs = today.minusDays(6).atStartOfDay(zoneId).toInstant().toEpochMilli()
        val monthStartMs = today.minusDays(29).atStartOfDay(zoneId).toInstant().toEpochMilli()
        var weekSumMin = 0L
        var weekCount = 0
        var monthSumMin = 0L
        var monthCount = 0

        for (rec in records) {
            val dur = rec.durationMinutes
            if (dur <= 0) continue
            totalMinutesAll += dur

            val endDay = Instant.ofEpochMilli(rec.endEpochMs).atZone(zoneId).toLocalDate().toEpochDay()
            if (isQualifiedCompleted(rec, rule)) {
                completedDaySet.add(endDay)
                totalCompletedCount++
            }
            if (rec.endEpochMs >= weekStartMs) {
                weekSumMin += dur
                weekCount++
            }
            if (rec.endEpochMs >= monthStartMs) {
                monthSumMin += dur
                monthCount++
            }
        }

        // En uzun ve aktif seri (Mola / Joker günü köprüleme destekli: mola günleri seriyi bozmaz)
        val todayEpoch = today.toEpochDay()
        val earliestDay = (completedDaySet + restEpochDays).minOrNull() ?: todayEpoch

        var longestStreak = 0
        var currentRun = 0
        for (day in earliestDay..todayEpoch) {
            when {
                completedDaySet.contains(day) -> {
                    currentRun++
                    if (currentRun > longestStreak) longestStreak = currentRun
                }
                restEpochDays.contains(day) -> {
                    // Mola günü seriyi kırmaz, ama yeni gün eklemez (köprü kurar).
                }
                else -> {
                    currentRun = 0
                }
            }
        }

        // Aktif seri: bugün tamamlanmamışsa dünden geriye doğru sayılır (bugün henüz devam ediyor olabilir).
        var activeStreak = 0
        var cursor = todayEpoch
        if (!completedDaySet.contains(cursor) && !restEpochDays.contains(cursor)) {
            cursor -= 1L
        }
        while (cursor >= earliestDay) {
            when {
                completedDaySet.contains(cursor) -> {
                    activeStreak++
                    cursor--
                }
                restEpochDays.contains(cursor) -> {
                    cursor--
                }
                else -> break
            }
        }

        return FastingStats(
            activeStreak = activeStreak,
            longestStreak = longestStreak,
            weeklyAverageMinutes = if (weekCount > 0) (weekSumMin / weekCount).toInt() else 0,
            monthlyAverageMinutes = if (monthCount > 0) (monthSumMin / monthCount).toInt() else 0,
            totalCompletedCount = totalCompletedCount,
            totalFastingHours = (totalMinutesAll / 60L).toInt()
        )
    }

    fun monthlyHeatmap(
        month: YearMonth,
        records: List<CompletedFastRecord>,
        restEpochDays: Set<Long>,
        rule: StreakRule,
        zoneId: ZoneId
    ): Map<LocalDate, DayHeatStatus> {
        val map = LinkedHashMap<LocalDate, DayHeatStatus>(month.lengthOfMonth())
        for (dayOfMonth in 1..month.lengthOfMonth()) {
            val date = month.atDay(dayOfMonth)
            val epochDay = date.toEpochDay()
            if (restEpochDays.contains(epochDay)) {
                map[date] = DayHeatStatus.REST_DAY
            } else {
                map[date] = DayHeatStatus.NONE
            }
        }

        for (rec in records) {
            if (rec.durationMinutes <= 0) continue
            val endDate = Instant.ofEpochMilli(rec.endEpochMs).atZone(zoneId).toLocalDate()
            if (endDate.year == month.year && endDate.month == month.month) {
                val qualified = isQualifiedCompleted(rec, rule)
                val existing = map[endDate] ?: DayHeatStatus.NONE
                if (qualified) {
                    map[endDate] = DayHeatStatus.COMPLETED
                } else if (existing == DayHeatStatus.NONE) {
                    map[endDate] = DayHeatStatus.PARTIAL
                }
            }
        }
        return map
    }
}

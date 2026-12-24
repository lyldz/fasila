package com.lyldz.fasila

import com.lyldz.fasila.core.CompletedFastRecord
import com.lyldz.fasila.core.DayHeatStatus
import com.lyldz.fasila.core.StatsCalculator
import com.lyldz.fasila.core.StreakRule
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

class StatsCalculatorTest {

    private val zone = ZoneId.of("Europe/Istanbul")

    private fun fastEndingOn(date: LocalDate, durationHours: Int, targetHours: Int = 16): CompletedFastRecord {
        val endMs = date.atTime(12, 0).atZone(zone).toInstant().toEpochMilli()
        val startMs = endMs - durationHours * 3_600_000L
        return CompletedFastRecord(
            id = endMs,
            startEpochMs = startMs,
            endEpochMs = endMs,
            targetMinutes = targetHours * 60,
            protocolId = "16:8"
        )
    }

    @Test
    fun streakRespectsThresholdsAndRestDayBridging() {
        val today = LocalDate.of(2026, 5, 10)
        val records = listOf(
            fastEndingOn(today.minusDays(4), 16, 16), // 1. gün tamam
            fastEndingOn(today.minusDays(3), 16, 16), // 2. gün tamam
            // today - 2: Mola / Joker günü!
            fastEndingOn(today.minusDays(1), 13, 16), // %81 (TARGET_100 için değil, TARGET_80 & MIN_12H için tamam)
            fastEndingOn(today, 16, 16)               // bugün tamam
        )
        val restDays = setOf(today.minusDays(2).toEpochDay())

        val strictStats = StatsCalculator.calculate(records, restDays, StreakRule.TARGET_100, today, zone)
        assertEquals(1, strictStats.activeStreak)
        assertEquals(2, strictStats.longestStreak)
        assertEquals(3, strictStats.totalCompletedCount)

        val flexibleStats = StatsCalculator.calculate(records, restDays, StreakRule.TARGET_80, today, zone)
        assertEquals(4, flexibleStats.activeStreak)
        assertEquals(4, flexibleStats.longestStreak)
        assertEquals(4, flexibleStats.totalCompletedCount)
    }

    @Test
    fun monthlyHeatmapReflectsCompletedPartialAndRestDays() {
        val month = YearMonth.of(2026, 5)
        val records = listOf(
            fastEndingOn(LocalDate.of(2026, 5, 1), 16, 16),
            fastEndingOn(LocalDate.of(2026, 5, 2), 9, 16)
        )
        val restDays = setOf(LocalDate.of(2026, 5, 3).toEpochDay())

        val heatmap = StatsCalculator.monthlyHeatmap(month, records, restDays, StreakRule.TARGET_100, zone)
        assertEquals(31, heatmap.size)
        assertEquals(DayHeatStatus.COMPLETED, heatmap[LocalDate.of(2026, 5, 1)])
        assertEquals(DayHeatStatus.PARTIAL, heatmap[LocalDate.of(2026, 5, 2)])
        assertEquals(DayHeatStatus.REST_DAY, heatmap[LocalDate.of(2026, 5, 3)])
        assertEquals(DayHeatStatus.NONE, heatmap[LocalDate.of(2026, 5, 4)])
    }

    @Test
    fun sparseHistorySeparatesStreaksAcrossEmptyDays() {
        val today = LocalDate.of(2026, 5, 10)
        val records = listOf(fastEndingOn(today.minusDays(2), 16), fastEndingOn(today, 16))
        val restDays = setOf(LocalDate.MIN.toEpochDay(), today.minusDays(1).toEpochDay())
        val stats = StatsCalculator.calculate(records, restDays, StreakRule.TARGET_100, today, zone)
        assertEquals(2, stats.longestStreak)
        assertEquals(2, stats.activeStreak)
    }
}

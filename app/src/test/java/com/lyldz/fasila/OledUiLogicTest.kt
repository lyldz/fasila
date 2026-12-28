package com.lyldz.fasila

import androidx.compose.ui.graphics.Color
import com.lyldz.fasila.core.BurnIn
import com.lyldz.fasila.core.CompletedFastRecord
import com.lyldz.fasila.core.PhaseGroup
import com.lyldz.fasila.core.WeeklyConsistencyCalculator
import com.lyldz.fasila.ui.theme.DarkCircadian
import com.lyldz.fasila.ui.theme.LightCircadian
import com.lyldz.fasila.ui.theme.Oklab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.pow

class OledUiLogicTest {

    private val zone = ZoneId.of("Europe/Istanbul")
    private val h = 3_600_000L

    // --- Oklab ---
    @Test
    fun oklabEndpointsAndMidpoint() {
        val a = Color(0xFFE8845A)
        val b = Color(0xFFF2B56B)
        assertEquals(a, Oklab.lerp(a, b, 0f))
        assertEquals(b, Oklab.lerp(a, b, 1f))
        val mid = Oklab.lerp(Color.Black, Color.White, 0.5f)
        // Oklab'da siyah-beyaz ortası sRGB ≈ 0.39 (sRGB lerp'in 0.5'inden koyu, algısal orta)
        assertTrue(mid.red in 0.35f..0.45f)
    }

    @Test
    fun oklabKeepsHueBetweenWarmColorsWithoutMuddyDip() {
        val mid = Oklab.lerp(Color(0xFFE8845A), Color(0xFFF2B56B), 0.5f)
        assertTrue(mid.red > mid.green && mid.green > mid.blue)
    }

    // --- Evre grupları ---
    @Test
    fun phaseGroupsMapByFixedHours() {
        assertEquals("Sindirim", PhaseGroup.EARLY.title)
        assertEquals("Kan Şekeri Dengesi", PhaseGroup.FAT_BURN.title)
        assertEquals("Derinleşen Açlık", PhaseGroup.DEEP.title)
        assertEquals(PhaseGroup.EARLY, PhaseGroup.atElapsedMs(0))
        assertEquals(PhaseGroup.EARLY, PhaseGroup.atElapsedMs(4 * h - 1))
        assertEquals(PhaseGroup.FAT_BURN, PhaseGroup.atElapsedMs(4 * h))
        assertEquals(PhaseGroup.FAT_BURN, PhaseGroup.atElapsedMs(6 * h + 42 * 60_000L))
        assertEquals(PhaseGroup.DEEP, PhaseGroup.atElapsedMs(12 * h))
        assertEquals(PhaseGroup.DEEP, PhaseGroup.atElapsedMs(40 * h))
    }

    @Test
    fun phaseSpanFollowsTarget() {
        assertEquals(16, PhaseGroup.spanHours(12 * 60))
        assertEquals(16, PhaseGroup.spanHours(16 * 60))
        assertEquals(36, PhaseGroup.spanHours(36 * 60))
        assertEquals(37, PhaseGroup.spanHours(36 * 60 + 1))
        assertEquals(36, PhaseGroup.endHour(PhaseGroup.DEEP, 36 * 60))
        assertEquals(12, PhaseGroup.endHour(PhaseGroup.FAT_BURN, 36 * 60))
    }

    // --- Haftalık tutarlılık ---
    private fun rec(day: LocalDate, hour: Int, minutes: Int): CompletedFastRecord {
        val end = day.atTime(hour, 0).atZone(zone).toInstant().toEpochMilli()
        return CompletedFastRecord(1, end - minutes * 60_000L, end, 16 * 60, "16:8")
    }

    @Test
    fun weeklyBarsAreMondayBasedAndAverageSkipsEmptyDays() {
        val today = LocalDate.of(2026, 12, 19) // Cumartesi
        val w = WeeklyConsistencyCalculator.compute(
            listOf(
                rec(LocalDate.of(2026, 12, 14), 12, 16 * 60), // Pzt
                rec(LocalDate.of(2026, 12, 17), 12, 14 * 60), // Per
                rec(LocalDate.of(2026, 12, 13), 12, 20 * 60)  // önceki Pazar: hafta dışı
            ),
            today, zone
        )
        assertEquals(7, w.days.size)
        assertEquals(LocalDate.of(2026, 12, 14), w.days.first().date)
        assertEquals(16 * 60, w.days[0].minutes)
        assertEquals(14 * 60, w.days[3].minutes)
        assertTrue(w.days[5].isToday)
        assertEquals(15 * 60, w.averageMinutes)
    }

    @Test
    fun weeklyEmptyHasZeroAverage() {
        assertEquals(0, WeeklyConsistencyCalculator.compute(emptyList(), LocalDate.of(2026, 12, 19), zone).averageMinutes)
    }

    // --- Burn-in ---
    @Test
    fun burnInShiftStaysWithinBounds() {
        for (m in 0L..3000L) {
            val (x, y) = BurnIn.offsetDp(m * 60_000L)
            assertTrue(abs(x) <= BurnIn.MAX_SHIFT_DP && abs(y) <= BurnIn.MAX_SHIFT_DP)
        }
        // Aynı dakika içinde sabit
        assertEquals(BurnIn.offsetDp(120_000L), BurnIn.offsetDp(179_999L))
    }

    // --- Kontrast (WCAG) ---
    private fun lum(c: Color): Double {
        fun f(v: Float): Double = v.toDouble().let { if (it <= 0.03928) it / 12.92 else ((it + 0.055) / 1.055).pow(2.4) }
        return 0.2126 * f(c.red) + 0.7152 * f(c.green) + 0.0722 * f(c.blue)
    }

    private fun contrast(a: Color, b: Color): Double {
        val (hi, lo) = listOf(lum(a), lum(b)).sortedDescending()
        return (hi + 0.05) / (lo + 0.05)
    }

    @Test
    fun tokensMeetWcagAaForTextPairs() {
        for (t in listOf(DarkCircadian, LightCircadian)) {
            for (bg in listOf(t.bg, t.surface)) {
                assertTrue("text ${t.isDark}", contrast(t.text, bg) >= 4.5)
                assertTrue("muted ${t.isDark}", contrast(t.textMuted, bg) >= 4.5)
                assertTrue("ember ${t.isDark}", contrast(t.ember, bg) >= 4.5)
                assertTrue("amber ${t.isDark}", contrast(t.amber, bg) >= 4.5)
                assertTrue("eat ${t.isDark}", contrast(t.eat, bg) >= 4.5)
            }
            assertTrue("onAccent/ember ${t.isDark}", contrast(t.onAccent, t.ember) >= 4.5)
        }
    }
}

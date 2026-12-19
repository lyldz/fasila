package com.lyldz.fasila

import com.lyldz.fasila.core.TimeEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TimeEngineTest {

    @Test
    fun delayAlignsToNextSecondBoundary() {
        assertEquals(1_000L, TimeEngine.delayToNextSecond(5_000L))
        assertEquals(250L, TimeEngine.delayToNextSecond(5_750L))
        assertTrue(TimeEngine.delayToNextSecond(5_999L) >= 20L)
    }

    @Test
    fun delayAlignsToNextMinuteBoundary() {
        assertEquals(60_000L, TimeEngine.delayToNextMinute(120_000L))
        assertEquals(30_000L, TimeEngine.delayToNextMinute(150_000L))
    }

    @Test
    fun noJumpWhenWallAndMonotonicAdvanceTogether() {
        assertEquals(0L, TimeEngine.wallClockJumpMs(1_000L, 500L, 2_000L, 1_500L))
    }

    @Test
    fun detectsForwardAndBackwardWallClockJump() {
        // Duvar saati 1 saat ileri, monotonic 1 sn
        assertEquals(3_599_000L, TimeEngine.wallClockJumpMs(0L, 0L, 3_600_000L, 1_000L))
        // Duvar saati 10 dk geri
        assertEquals(-601_000L, TimeEngine.wallClockJumpMs(1_000_000L, 0L, 400_000L, 1_000L))
    }
}

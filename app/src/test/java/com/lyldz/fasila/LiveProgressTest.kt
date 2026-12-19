package com.lyldz.fasila

import android.content.Intent
import android.net.Uri
import com.lyldz.fasila.core.LiveProgress
import com.lyldz.fasila.ui.HomeIntents
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class LiveProgressTest {
    @Test
    fun fasting16hHasThreeSegments() {
        val s = LiveProgress.compute(true, 16 * 60, 5 * 3_600_000L)
        assertEquals(listOf(240, 480, 240), s.lengths)
        assertEquals(960, s.total)
        assertEquals(300, s.progress)
    }

    @Test
    fun shortFastDropsEmptySegments() {
        assertEquals(listOf(180), LiveProgress.compute(true, 180, 0).lengths)
        assertEquals(listOf(240, 120), LiveProgress.compute(true, 360, 0).lengths)
    }

    @Test
    fun longFastExtendsLastSegment() {
        assertEquals(listOf(240, 480, 1440), LiveProgress.compute(true, 36 * 60, 0).lengths)
    }

    @Test
    fun eatingWindowIsThirds() {
        val s = LiveProgress.compute(false, 8 * 60, 0)
        assertEquals(3, s.lengths.size)
        assertEquals(480, s.total)
    }

    @Test
    fun progressIsClamped() {
        assertEquals(960, LiveProgress.compute(true, 960, 99 * 3_600_000L).progress)
        assertEquals(0, LiveProgress.compute(true, 960, -5L).progress)
    }

    @Test
    fun deepLinkAndExtraOpenPhases() {
        assertTrue(HomeIntents.isOpenPhasesIntent(Intent().putExtra(HomeIntents.EXTRA_OPEN_PHASES, true)))
        assertTrue(HomeIntents.isOpenPhasesIntent(Intent(Intent.ACTION_VIEW, Uri.parse("fasila://phases"))))
        assertFalse(HomeIntents.isOpenPhasesIntent(Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com"))))
        assertFalse(HomeIntents.isOpenPhasesIntent(null))
    }
}

package com.lyldz.fasila

import com.lyldz.fasila.data.LocationRequests
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Tear Pass 4 bulgusu BUG-7: açık GPS isteği arka plan oto-GPS ile ezilmemeli. */
class TearScanGpsRequestsRegressionTest {

    @After
    fun cleanup() {
        LocationRequests.invalidate()
    }

    @Test
    fun autoGpsIsSkippedWhileExplicitRequestIsActive() {
        val explicit = LocationRequests.beginExplicit()
        assertNull(LocationRequests.beginAuto())
        assertTrue(LocationRequests.isCurrent(explicit))
    }

    @Test
    fun explicitGpsStillAppliesAfterAutoAttemptAndAutoCannotCancelIt() {
        val explicit = LocationRequests.beginExplicit()
        val auto = LocationRequests.beginAuto()
        assertNull(auto)
        var applied = false
        val result = LocationRequests.commit(explicit, "old") {
            applied = true
            "new"
        }
        assertTrue(applied)
        org.junit.Assert.assertEquals("new", result)
    }

    @Test
    fun finishingExplicitAllowsNextAutoAndManualChoiceInvalidatesBoth() {
        val explicit = LocationRequests.beginExplicit()
        LocationRequests.finishExplicit(explicit)
        val auto = LocationRequests.beginAuto()
        assertNotNull(auto)
        assertTrue(LocationRequests.isCurrent(auto!!))

        val explicit2 = LocationRequests.beginExplicit()
        assertFalse("Yeni açık istek bekleyen oto-GPS'yi eskitmeli", LocationRequests.isCurrent(auto))
        assertTrue(LocationRequests.isCurrent(explicit2))

        LocationRequests.invalidate()
        assertFalse(LocationRequests.isCurrent(explicit2))
        val auto2 = LocationRequests.beginAuto()
        assertNotNull(auto2)
        LocationRequests.invalidate()
        assertFalse(LocationRequests.isCurrent(auto2!!))
    }
}

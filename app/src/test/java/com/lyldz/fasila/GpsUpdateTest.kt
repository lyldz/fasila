package com.lyldz.fasila

import com.lyldz.fasila.data.FasilaSettings
import com.lyldz.fasila.data.ResolvedLocation
import org.junit.Assert.assertEquals
import org.junit.Test

class GpsUpdateTest {
    private val gps = FasilaSettings(onboarded = true, useGpsLocation = true, cityName = "Konya")
    private val fix = ResolvedLocation(38.28, 31.91, "Ilgın, Konya", districtResolved = true)

    @Test fun manualChoiceWhileFixPendingWins() {
        val manual = gps.copy(useGpsLocation = false, cityName = "Ankara", latitude = 39.93, longitude = 32.86)
        assertEquals(manual, manual.applyAutoLocation(fix, fix.displayName))
    }

    @Test fun gpsStillUpdatesDistrict() {
        assertEquals(gps.copy(cityName = fix.displayName, latitude = fix.latitude, longitude = fix.longitude),
            gps.applyAutoLocation(fix, fix.displayName))
    }
}

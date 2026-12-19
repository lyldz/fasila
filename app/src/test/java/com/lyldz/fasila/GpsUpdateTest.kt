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

    @Test fun reverseOrderResultsOlderRequestIsDropped() {
        val a = com.lyldz.fasila.data.LocationRequests.begin() // otomatik istek A
        val b = com.lyldz.fasila.data.LocationRequests.begin() // açık istek B (sonradan başladı)
        val fixA = ResolvedLocation(38.0, 32.0, "Konya", districtResolved = false)
        // B önce döner ve yazılır
        var s = com.lyldz.fasila.data.LocationRequests.commit(b, gps) { gps.applyAutoLocation(fix, fix.displayName) }
        assertEquals("Ilgın, Konya", s.cityName)
        // A sonradan döner: eski olduğu için atılmalı
        s = com.lyldz.fasila.data.LocationRequests.commit(a, s) { s.applyAutoLocation(fixA, fixA.displayName) }
        assertEquals("Ilgın, Konya", s.cityName)
        assertEquals(fix.latitude, s.latitude, 0.0)
    }

    @Test fun onboardingManualPickWhileGpsPendingWins() {
        val onboarding = FasilaSettings(onboarded = false, useGpsLocation = false, cityName = "Ankara", latitude = 39.93, longitude = 32.86)
        val token = com.lyldz.fasila.data.LocationRequests.begin() // GPS bekleniyor
        com.lyldz.fasila.data.LocationRequests.invalidate() // kullanıcı şehir seçti
        val after = com.lyldz.fasila.data.LocationRequests.commit(token, onboarding) {
            onboarding.copy(useGpsLocation = true, cityName = fix.displayName, latitude = fix.latitude, longitude = fix.longitude)
        }
        assertEquals(onboarding, after)
        assertEquals(false, com.lyldz.fasila.data.LocationRequests.isCurrent(token))
    }

    @Test fun permissionReturnAfterManualPickIsIgnored() {
        val permToken = com.lyldz.fasila.data.LocationRequests.begin() // izin penceresi açıldı
        assertEquals(true, com.lyldz.fasila.data.LocationRequests.isCurrent(permToken))
        com.lyldz.fasila.data.LocationRequests.invalidate() // izin beklerken şehir seçildi
        assertEquals(false, com.lyldz.fasila.data.LocationRequests.isCurrent(permToken))
    }

    @Test fun latestRequestStillApplies() {
        val t = com.lyldz.fasila.data.LocationRequests.begin()
        val s = com.lyldz.fasila.data.LocationRequests.commit(t, gps) { gps.applyAutoLocation(fix, fix.displayName) }
        assertEquals("Ilgın, Konya", s.cityName)
    }
}

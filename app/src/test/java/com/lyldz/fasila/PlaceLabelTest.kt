package com.lyldz.fasila

import com.lyldz.fasila.data.AddressParts
import com.lyldz.fasila.data.LocationHelper
import org.junit.Assert.assertEquals
import org.junit.Test

class PlaceLabelTest {
    @Test
    fun subAdminAreaBecomesDistrict() {
        val r = LocationHelper.labelFromParts(listOf(AddressParts("Konya", "Ilgın", null)), "Konya")
        assertEquals("Konya · Ilgın" to true, r)
    }

    @Test
    fun localityUsedWhenSubAdminMissing() {
        val r = LocationHelper.labelFromParts(listOf(AddressParts("Konya", null, "Ilgın")), "Konya")
        assertEquals("Konya · Ilgın" to true, r)
    }

    @Test
    fun laterResultFillsMissingDistrict() {
        val r = LocationHelper.labelFromParts(
            listOf(AddressParts("Konya", null, null), AddressParts("Konya", "Ilgın İlçesi", null)),
            "Konya"
        )
        assertEquals("Konya · Ilgın" to true, r)
    }

    @Test
    fun localityEqualToProvinceIsNotDistrict() {
        val r = LocationHelper.labelFromParts(listOf(AddressParts("Ankara", null, "Ankara")), "Ankara")
        assertEquals("Ankara" to false, r)
    }

    @Test
    fun emptyFallsBackToNearestProvince() {
        assertEquals("Konya" to false, LocationHelper.labelFromParts(emptyList(), "Konya"))
    }
}

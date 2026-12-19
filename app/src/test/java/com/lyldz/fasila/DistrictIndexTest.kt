package com.lyldz.fasila

import com.lyldz.fasila.core.DistrictIndex
import com.lyldz.fasila.core.TurkeyCities
import com.lyldz.fasila.data.LocationHelper
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DistrictIndexTest {
    private val index: DistrictIndex by lazy {
        val f = File("src/main/assets/${DistrictIndex.ASSET_NAME}")
        assertTrue("asset yok: ${f.absolutePath}", f.exists())
        DistrictIndex.parse(f.readLines(Charsets.UTF_8).asSequence())
    }

    @Test
    fun listIsComplete() {
        assertTrue("ilçe sayısı: ${index.size}", index.size in 900..1000)
    }

    @Test
    fun ilginResolvesToKonya() {
        assertEquals("Ilgın, Konya", DistrictIndex.labelFor(index, 38.28, 31.91))
    }

    @Test
    fun odunpazariResolvesToEskisehir() {
        assertEquals("Odunpazarı, Eskişehir", DistrictIndex.labelFor(index, 39.77, 30.52))
    }

    @Test
    fun farAwayCoordinateHasNoDistrict() {
        assertNull(DistrictIndex.labelFor(index, 52.52, 13.40)) // Berlin
        assertNull(index.nearest(0.0, 0.0))
    }

    @Test
    fun everyProvinceNameMatchesTurkeyCities() {
        val names = TurkeyCities.all.map { it.name }.toSet()
        val provinces = File("src/main/assets/${DistrictIndex.ASSET_NAME}").readLines(Charsets.UTF_8)
            .filter { !it.startsWith("#") && it.isNotBlank() }.map { it.split('\t')[1] }.toSet()
        assertEquals(names, provinces)
    }

    @Test
    fun nearestHasDistance() {
        val n = index.nearest(38.2776, 31.9106)
        assertNotNull(n)
        assertTrue(n!!.distanceKm < 5.0)
    }

    @Test
    fun coordinateLabelUsesDotDecimal() {
        assertEquals("52.52, 13.40", LocationHelper.coordinateLabel(52.5200, 13.4050))
    }
}

package com.lyldz.fasila

import com.lyldz.fasila.core.TurkeyCities
import com.lyldz.fasila.data.LocationHelper
import com.lyldz.fasila.data.Updater
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.security.MessageDigest

class TurkeyCitiesAndUpdaterTest {

    @Test
    fun turkishInsensitiveCitySearchFindsExpectedProvinces() {
        assertTrue(TurkeyCities.search("istanbul").any { it.name == "İstanbul" })
        assertTrue(TurkeyCities.search("izmir").any { it.name == "İzmir" })
        assertTrue(TurkeyCities.search("sanliurfa").any { it.name == "Şanlıurfa" })
        assertTrue(TurkeyCities.search("corum").any { it.name == "Çorum" })
        assertTrue(TurkeyCities.search("igdir").any { it.name == "Iğdır" })
        assertTrue(TurkeyCities.search("SIRNAK").any { it.name == "Şırnak" })
        assertTrue(TurkeyCities.search("mugla").any { it.name == "Muğla" })
        assertTrue(TurkeyCities.search("kahramanmaras").any { it.name == "Kahramanmaraş" })
        assertEquals(81, TurkeyCities.search("   ").size)
    }

    @Test
    fun locationPlaceFormatterBuildsProvinceAndDistrictCleanly() {
        assertEquals(
            "Konya · Ilgın",
            LocationHelper.formatPlaceLabel("Konya İli", "Ilgın İlçesi", "Konya")
        )
        assertEquals(
            "İstanbul",
            LocationHelper.formatPlaceLabel("İstanbul", "İstanbul", "İstanbul")
        )
        assertEquals(
            "Ankara",
            LocationHelper.formatPlaceLabel(null, null, "Ankara")
        )
    }

    @Test
    fun sha256ParserAndDigestVerifyMatchKnownContent() {
        val sample = "fasila-v0.3.0-integrity-check"
        val tmp = File.createTempFile("fasila-sha-test", ".bin")
        try {
            tmp.writeText(sample)
            val expected = MessageDigest.getInstance("SHA-256")
                .digest(sample.toByteArray())
                .joinToString("") { "%02x".format(it) }

            assertEquals(expected, Updater.computeSha256(tmp))
            assertEquals(expected, Updater.parseExpectedSha256("$expected  app-release.apk\n"))
            assertEquals(expected, Updater.parseExpectedSha256(expected.uppercase()))
            assertNull(Updater.parseExpectedSha256("not-a-sha256"))
        } finally {
            tmp.delete()
        }
    }
}

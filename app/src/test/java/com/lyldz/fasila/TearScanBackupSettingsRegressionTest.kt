package com.lyldz.fasila

import com.lyldz.fasila.data.Backup
import com.lyldz.fasila.data.FasilaSettings
import com.lyldz.fasila.data.optStringOrNull
import com.lyldz.fasila.data.optStringSafe
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Tear Pass 3 bulguları: BUG-4, BUG-9 ve AOSP org.json null savunması. */
class TearScanBackupSettingsRegressionTest {

    private fun payloadWithSchema(schemaLiteral: String): String =
        """{"app":"fasila","schemaVersion":$schemaLiteral,"settings":{},"sessions":[],"restDays":[]}"""

    @Test
    fun sanitizedNormalizesNegativeZeroCoordinatesToPositiveZero() {
        val clean = FasilaSettings(latitude = -0.0, longitude = -0.0).sanitized()
        val positiveZero = java.lang.Double.doubleToRawLongBits(0.0)
        assertEquals(positiveZero, java.lang.Double.doubleToRawLongBits(clean.latitude))
        assertEquals(positiveZero, java.lang.Double.doubleToRawLongBits(clean.longitude))
        assertEquals(clean, clean.sanitized())
    }

    @Test
    fun importJsonRejectsNonIntegerOrStringSchemaVersion() {
        assertNull(Backup.importJson(payloadWithSchema("1.9")))
        assertNull(Backup.importJson(payloadWithSchema("\"1\"")))
        assertNull(Backup.importJson(payloadWithSchema("1.0")))
        assertNull(Backup.importJson(payloadWithSchema("true")))
        assertNull(Backup.importJson(payloadWithSchema("null")))
        assertNull(Backup.importJson(payloadWithSchema("2")))
        assertNotNull(Backup.importJson(payloadWithSchema("1")))
    }

    @Test
    fun importJsonTreatsExplicitJsonNullStringFieldsAsMissing() {
        val raw = """
            {
              "app": "fasila",
              "schemaVersion": 1,
              "settings": {
                "protocolId": null,
                "streakRuleId": null,
                "cityName": null,
                "alertSoundModeId": null,
                "themeModeId": null
              },
              "sessions": [{
                "startEpochMs": 1000,
                "endEpochMs": 2000,
                "targetMinutes": 60,
                "protocolId": null,
                "phaseType": null,
                "mood": null,
                "note": null
              }],
              "restDays": [{"epochDay": 20500, "note": null}]
            }
        """.trimIndent()
        val payload = Backup.importJson(raw, nowMs = 10_000L)
        assertNotNull(payload)
        payload!!
        assertNotEquals("null", payload.settings.cityName)
        assertEquals(FasilaSettings().cityName, payload.settings.cityName)
        assertNotEquals("null", payload.settings.protocolId)
        assertNotEquals("null", payload.settings.streakRuleId)
        assertNotEquals("null", payload.settings.alertSoundModeId)
        assertNotEquals("null", payload.settings.themeModeId)
        assertNull(payload.sessions.single().note)
        assertNull(payload.sessions.single().mood)
        assertNotEquals("null", payload.sessions.single().protocolId)
        assertEquals("FASTING", payload.sessions.single().phaseType)
        assertNull(payload.restDays.single().note)
    }

    @Test
    fun optStringHelpersDoNotLeakJsonNullLiteral() {
        val obj = JSONObject("""{"a":null,"b":"deger"}""")
        assertNull(obj.optStringOrNull("a"))
        assertNull(obj.optStringOrNull("eksik"))
        assertEquals("yedek", obj.optStringSafe("a", "yedek"))
        assertEquals("yedek", obj.optStringSafe("eksik", "yedek"))
        assertEquals("deger", obj.optStringOrNull("b"))
        assertTrue(obj.optStringSafe("b", "yedek") == "deger")
    }
}

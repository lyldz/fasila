package com.lyldz.fasila

import com.lyldz.fasila.core.FastingMood
import com.lyldz.fasila.core.FastingProtocol
import com.lyldz.fasila.core.SessionKind
import com.lyldz.fasila.core.StreakRule
import com.lyldz.fasila.data.AlertSoundMode
import com.lyldz.fasila.data.Backup
import com.lyldz.fasila.data.FasilaSettings
import com.lyldz.fasila.data.RestDayEntity
import com.lyldz.fasila.data.SessionEntity
import com.lyldz.fasila.data.ThemeMode
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsAndBackupTest {

    private fun payloadJson(
        sessions: JSONArray = JSONArray(),
        restDays: JSONArray = JSONArray(),
        settings: JSONObject = JSONObject()
    ): String =
        JSONObject()
            .put("app", "fasila")
            .put("schemaVersion", 1)
            .put("settings", settings)
            .put("sessions", sessions)
            .put("restDays", restDays)
            .toString()

    @Test
    fun settingsSanitizedClampsExtremeAndInvalidValues() {
        val dirty = FasilaSettings(
            protocolId = "NON_EXISTENT",
            customFastHours = 999,
            customEatHours = -5,
            streakRuleId = "INVALID",
            cityName = "   ",
            latitude = Double.NaN,
            longitude = 300.0,
            sunsetOffsetMin = 400,
            sunriseOffsetMin = -400,
            alertSoundModeId = "BEEP_BOOP",
            snoozeMinutes = 1,
            fullScreenKeepScreenSec = 3,
            fullScreenAutoCloseMin = 99,
            themeModeId = "NEON",
            lastUpdateCheckMs = -10L,
            circadianSkippedUntilMs = -99L
        )
        val clean = dirty.sanitized()
        assertEquals(FastingProtocol.P16_8.id, clean.protocolId)
        assertEquals(168, clean.customFastHours)
        assertEquals(1, clean.customEatHours)
        assertEquals(StreakRule.TARGET_100.id, clean.streakRuleId)
        assertEquals("İstanbul", clean.cityName)
        assertEquals(41.0082, clean.latitude, 0.01)
        assertEquals(180.0, clean.longitude, 0.001)
        assertEquals(120, clean.sunsetOffsetMin)
        assertEquals(-120, clean.sunriseOffsetMin)
        assertEquals(AlertSoundMode.SOUND_VIBRATE.id, clean.alertSoundModeId)
        assertEquals(5, clean.snoozeMinutes)
        assertEquals(15, clean.fullScreenKeepScreenSec)
        assertEquals(30, clean.fullScreenAutoCloseMin)
        assertEquals(ThemeMode.SYSTEM.id, clean.themeModeId)
        assertEquals(0L, clean.lastUpdateCheckMs)
        assertEquals(0L, clean.circadianSkippedUntilMs)
    }

    @Test
    fun newSettingsAreSanitizedAndBackupDefaultsStayCompatible() {
        val clean = FasilaSettings(
            eatEndReminderMinutes = 45,
            autoBackupEnabled = true,
            autoBackupTreeUri = "   "
        ).sanitized()
        assertEquals(30, clean.eatEndReminderMinutes)
        assertFalse(clean.autoBackupEnabled)
        assertEquals("", clean.autoBackupTreeUri)
    }

    @Test
    fun settingsSanitizedPreservesDistrictLabelUpTo64Chars() {
        val ilgin = FasilaSettings(cityName = "Konya · Ilgın").sanitized()
        assertEquals("Konya · Ilgın", ilgin.cityName)
    }

    @Test
    fun backupRoundTripPreservesSettingsSessionsAndRestDays() {
        val settings = FasilaSettings(
            protocolId = FastingProtocol.CIRCADIAN.id,
            cityName = "Konya · Ilgın",
            latitude = 38.2804,
            longitude = 31.9142,
            useGpsLocation = true,
            sunsetOffsetMin = -15,
            sunriseOffsetMin = 20,
            fullScreenOnFastEnd = true,
            fullScreenOnEatEnd = false,
            alertSoundModeId = AlertSoundMode.VIBRATE_ONLY.id,
            ongoingCountdownMode = true,
            fullScreenKeepScreenSec = 90,
            fullScreenAutoCloseMin = 10,
            autoUpdateCheck = false,
            themeModeId = ThemeMode.DARK.id,
            eatEndReminderEnabled = true,
            eatEndReminderMinutes = 15,
            autoBackupEnabled = true,
            autoBackupTreeUri = "content://com.android.externalstorage.documents/tree/primary%3ADocuments%2FFasila",
            onboarded = true
        )
        val sessions = listOf(
            SessionEntity(
                id = 10L,
                startEpochMs = 1_700_000_000_000L,
                endEpochMs = 1_700_057_600_000L,
                targetMinutes = 16 * 60,
                protocolId = "16:8",
                phaseType = SessionKind.FASTING.name,
                mood = FastingMood.CALM.id,
                note = "Rahat geçti",
                completedTarget = true,
                source = SessionEntity.SOURCE_APP
            ),
            SessionEntity(
                id = 11L,
                startEpochMs = 1_700_080_000_000L,
                endEpochMs = null,
                targetMinutes = 14 * 60,
                protocolId = "CIRCADIAN",
                phaseType = SessionKind.FASTING.name
            )
        )
        val restDays = listOf(
            RestDayEntity(epochDay = 20500L, note = "Aile yemeği", createdAtMs = 1_700_090_000_000L)
        )

        val json = Backup.exportJson(settings, sessions, restDays, exportedAtMs = 1_700_100_000_000L)
        val restored = Backup.importJson(json)
        assertNotNull(restored)
        assertEquals("Konya · Ilgın", restored!!.settings.cityName)
        assertTrue(restored.settings.useGpsLocation)
        assertEquals(-15, restored.settings.sunsetOffsetMin)
        assertFalse(restored.settings.fullScreenOnEatEnd)
        assertEquals(AlertSoundMode.VIBRATE_ONLY.id, restored.settings.alertSoundModeId)
        assertTrue(restored.settings.ongoingCountdownMode)
        assertEquals(90, restored.settings.fullScreenKeepScreenSec)
        assertEquals(10, restored.settings.fullScreenAutoCloseMin)
        assertFalse(restored.settings.autoUpdateCheck)
        assertTrue(restored.settings.eatEndReminderEnabled)
        assertEquals(15, restored.settings.eatEndReminderMinutes)
        // Cihaza özel alanlar dışa aktarılmaz ve içe aktarımda varsayılana döner.
        assertFalse(restored.settings.autoBackupEnabled)
        assertEquals("", restored.settings.autoBackupTreeUri)
        assertEquals(0L, restored.settings.lastAutoBackupOkMs)
        assertEquals(0L, restored.settings.lastAutoBackupAttemptMs)
        assertEquals("", restored.settings.lastAutoBackupError)
        assertEquals(-1L, restored.settings.lastAlertedSessionId)
        assertEquals(0L, restored.settings.lastAlertedTargetMs)
        assertEquals(0L, restored.settings.circadianSkippedUntilMs)
        assertEquals(2, restored.sessions.size)
        assertEquals("Rahat geçti", restored.sessions[0].note)
        assertNull(restored.sessions[1].endEpochMs)
        assertEquals(1, restored.restDays.size)
        assertEquals(20500L, restored.restDays[0].epochDay)
    }

    @Test
    fun backupImportsLegacyV020PayloadWithoutErrors() {
        val legacyJson = """
            {
              "app": "fasila",
              "schemaVersion": 1,
              "settings": {
                "protocolId": "16:8",
                "weeklyRestLimit": 2,
                "allowSoundInDnd": true,
                "cityName": "Ankara"
              },
              "sessions": [],
              "restDays": []
            }
        """.trimIndent()
        val restored = Backup.importJson(legacyJson)
        assertNotNull(restored)
        assertEquals("Ankara", restored!!.settings.cityName)
        assertEquals(AlertSoundMode.SOUND_VIBRATE.id, restored.settings.alertSoundModeId)
        assertFalse(restored.settings.ongoingCountdownMode)
        assertTrue(restored.settings.autoUpdateCheck)
        assertFalse(restored.settings.eatEndReminderEnabled)
        assertEquals(30, restored.settings.eatEndReminderMinutes)
        assertFalse(restored.settings.autoBackupEnabled)
        assertEquals("", restored.settings.autoBackupTreeUri)
    }

    @Test
    fun backupRejectsInvalidOrForeignPayloads() {
        assertNull(Backup.importJson(""))
        assertNull(Backup.importJson("{not json"))
        assertNull(Backup.importJson("""{"app":"ab","schemaVersion":1}"""))
        assertNull(Backup.importJson("{}"))
        assertNull(Backup.importJson("""{"app":"fasila","schemaVersion":1,"settings":{}}"""))
        assertNull(Backup.importJson("""{"app":"fasila","schemaVersion":2,"settings":{},"sessions":[],"restDays":[]}"""))
        assertNotNull(Backup.importJson("""{"app":"fasila","schemaVersion":1,"settings":{},"sessions":[],"restDays":[]}"""))
    }

    @Test
    fun backupRejectsInvalidEndInsteadOfRestoringItAsActive() {
        val backup = """
            {"app":"fasila","schemaVersion":1,"settings":{},"restDays":[],
             "sessions":[{"startEpochMs":1700000000000,"endEpochMs":1699999999999}]}
        """.trimIndent()
        assertNull(Backup.importJson(backup))
    }

    @Test
    fun settingsSanitizedCleansDeviceSpecificBackupAndAlertFields() {
        val dirty = FasilaSettings(
            lastAutoBackupOkMs = -5L,
            lastAutoBackupAttemptMs = -7L,
            lastAutoBackupError = "permission<script>alert(1)</script>",
            lastAlertedSessionId = -99L,
            lastAlertedTargetMs = -3L
        ).sanitized()
        assertEquals(0L, dirty.lastAutoBackupOkMs)
        assertEquals(0L, dirty.lastAutoBackupAttemptMs)
        assertEquals("", dirty.lastAutoBackupError)
        assertEquals(-1L, dirty.lastAlertedSessionId)
        assertEquals(0L, dirty.lastAlertedTargetMs)
        assertEquals("write", FasilaSettings(lastAutoBackupError = " write ").sanitized().lastAutoBackupError)
        assertEquals("permission", FasilaSettings(lastAutoBackupError = "permission").sanitized().lastAutoBackupError)
    }

    @Test
    fun backupDoesNotExportDeviceSpecificFields() {
        val settings = FasilaSettings(
            autoBackupEnabled = true,
            autoBackupTreeUri = "content://device/tree",
            lastAutoBackupOkMs = 111L,
            lastAutoBackupAttemptMs = 222L,
            lastAutoBackupError = "write",
            lastAlertedSessionId = 333L,
            lastAlertedTargetMs = 444L,
            circadianSkippedUntilMs = 555L
        )
        val json = Backup.exportJson(settings, emptyList(), emptyList(), exportedAtMs = 1_700_000_000_000L)
        for (key in listOf(
            "autoBackupEnabled", "autoBackupTreeUri", "lastAutoBackupOkMs",
            "lastAutoBackupAttemptMs", "lastAutoBackupError", "lastAlertedSessionId",
            "lastAlertedTargetMs", "circadianSkippedUntilMs"
        )) {
            assertFalse("Cihaza özel alan export edilmemeli: $key", json.contains("\"$key\""))
        }
    }

    @Test
    fun backupRejectsFutureSessionsAndExcessiveEntryCounts() {
        val nowMs = 1_700_000_000_000L
        val futureEnd = payloadJson(
            sessions = JSONArray().put(
                JSONObject().put("startEpochMs", nowMs - 3_600_000L).put("endEpochMs", nowMs + 1L)
            )
        )
        assertNull(Backup.importJson(futureEnd, nowMs = nowMs))
        val futureStart = payloadJson(
            sessions = JSONArray().put(
                JSONObject().put("startEpochMs", nowMs + 1L).put("endEpochMs", JSONObject.NULL)
            )
        )
        assertNull(Backup.importJson(futureStart, nowMs = nowMs))
        val atNow = payloadJson(
            sessions = JSONArray().put(
                JSONObject().put("startEpochMs", nowMs - 3_600_000L).put("endEpochMs", nowMs)
            )
        )
        assertNotNull(Backup.importJson(atNow, nowMs = nowMs))

        val tooManySessions = JSONArray()
        repeat(Backup.MAX_SESSIONS + 1) { i ->
            tooManySessions.put(
                JSONObject().put("startEpochMs", 1_000L + i).put("endEpochMs", 2_000L + i)
            )
        }
        assertNull(Backup.importJson(payloadJson(sessions = tooManySessions), nowMs = nowMs))

        val tooManyRestDays = JSONArray()
        repeat(Backup.MAX_REST_DAYS + 1) { i ->
            tooManyRestDays.put(JSONObject().put("epochDay", i.toLong()))
        }
        assertNull(Backup.importJson(payloadJson(restDays = tooManyRestDays), nowMs = nowMs))
    }

    @Test
    fun backupRequiresAllSectionsEvenWhenTheyAreEmpty() {
        assertNull(Backup.importJson("{}"))
        assertNull(Backup.importJson("""{"app":"fasila","schemaVersion":1,"settings":{}}"""))
        assertNull(Backup.importJson("""{"app":"fasila","schemaVersion":1,"sessions":[],"restDays":[]}"""))
        assertNull(Backup.importJson("""{"app":"fasila","schemaVersion":1,"settings":{},"sessions":{},"restDays":[]}"""))
        assertNull(Backup.importJson("""{"app":"fasila","schemaVersion":1,"settings":{},"sessions":[],"restDays":null}"""))

        val emptyBackup = Backup.exportJson(FasilaSettings(), emptyList(), emptyList())
        val restored = Backup.importJson(emptyBackup)
        assertNotNull(restored)
        assertTrue(restored!!.sessions.isEmpty())
        assertTrue(restored.restDays.isEmpty())
    }

    @Test
    fun backupRejectsInvalidSessionEndInsteadOfRestoringAnActiveSession() {
        val invalidSessions = listOf(
            """{"startEpochMs":2000,"endEpochMs":1000}""",
            """{"startEpochMs":2000,"endEpochMs":2000}""",
            """{"startEpochMs":2000,"endEpochMs":"invalid"}""",
            """{"startEpochMs":2000}"""
        )
        for (session in invalidSessions) {
            val backup = """{"app":"fasila","schemaVersion":1,"settings":{},"sessions":[$session],"restDays":[]}"""
            assertNull(session, Backup.importJson(backup))
        }
    }

    @Test
    fun backupRejectsDuplicateRestDays() {
        val duplicate = """{"app":"fasila","schemaVersion":1,"settings":{},"sessions":[],"restDays":[{"epochDay":20500},{"epochDay":20500}]}"""
        assertNull(Backup.importJson(duplicate))
        val distinct = """{"app":"fasila","schemaVersion":1,"settings":{},"sessions":[],"restDays":[{"epochDay":20500},{"epochDay":20501}]}"""
        assertNotNull(Backup.importJson(distinct))
    }

    @Test
    fun backupRecomputesCompletedTargetFromDurationAndTarget() {
        val nowMs = 1_700_000_000_000L
        val hourMs = 3_600_000L
        val sessions = JSONArray()
            .put(
                // 4 saatlik kayıt 16:8 hedefiyle "tamamlandı" diye işaretlenmiş olsa bile tamamlanmamış sayılır.
                JSONObject()
                    .put("startEpochMs", nowMs - 4 * hourMs)
                    .put("endEpochMs", nowMs)
                    .put("targetMinutes", 960)
                    .put("protocolId", "16:8")
                    .put("completedTarget", true)
            )
            .put(
                // 16 saatlik kayıt 16:8 hedefiyle "tamamlanmadı" işaretlenmiş olsa bile tamamlanmış sayılır.
                JSONObject()
                    .put("startEpochMs", nowMs - 16 * hourMs)
                    .put("endEpochMs", nowMs)
                    .put("targetMinutes", 960)
                    .put("protocolId", "16:8")
                    .put("completedTarget", false)
            )
            .put(
                // 36s hedefi (2160 dk) 16 saatte tamamlanmaz.
                JSONObject()
                    .put("startEpochMs", nowMs - 16 * hourMs)
                    .put("endEpochMs", nowMs)
                    .put("targetMinutes", 2160)
                    .put("protocolId", "36s")
                    .put("completedTarget", true)
            )
        val restored = Backup.importJson(payloadJson(sessions = sessions), nowMs = nowMs)
        assertNotNull(restored)
        assertEquals(3, restored!!.sessions.size)
        assertFalse(restored.sessions[0].completedTarget)
        assertTrue(restored.sessions[1].completedTarget)
        assertFalse(restored.sessions[2].completedTarget)
    }

    @Test
    fun backupResetsCircadianSkipAndDeviceStateEvenIfPayloadContainsThem() {
        val nowMs = 1_700_000_000_000L
        val settings = JSONObject()
            .put("protocolId", "CIRCADIAN")
            .put("autoBackupEnabled", true)
            .put("autoBackupTreeUri", "content://other-device/tree")
            .put("lastAutoBackupOkMs", 5L)
            .put("lastAutoBackupAttemptMs", 6L)
            .put("lastAutoBackupError", "permission")
            .put("lastAlertedSessionId", 7L)
            .put("lastAlertedTargetMs", 8L)
            .put("circadianSkippedUntilMs", Long.MAX_VALUE)
        val restored = Backup.importJson(payloadJson(settings = settings), nowMs = nowMs)
        assertNotNull(restored)
        val s = restored!!.settings
        assertFalse(s.autoBackupEnabled)
        assertEquals("", s.autoBackupTreeUri)
        assertEquals(0L, s.lastAutoBackupOkMs)
        assertEquals(0L, s.lastAutoBackupAttemptMs)
        assertEquals("", s.lastAutoBackupError)
        assertEquals(-1L, s.lastAlertedSessionId)
        assertEquals(0L, s.lastAlertedTargetMs)
        assertTrue(s.circadianSkippedUntilMs <= nowMs + Backup.MAX_SKIP_AHEAD_MS)
        assertEquals(0L, s.circadianSkippedUntilMs)
    }
}

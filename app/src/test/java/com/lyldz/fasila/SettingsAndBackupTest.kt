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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsAndBackupTest {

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
        assertTrue(restored.settings.autoBackupEnabled)
        assertEquals(
            "content://com.android.externalstorage.documents/tree/primary%3ADocuments%2FFasila",
            restored.settings.autoBackupTreeUri
        )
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
}

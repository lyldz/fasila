package com.lyldz.fasila

import com.lyldz.fasila.core.FastingMood
import com.lyldz.fasila.core.FastingProtocol
import com.lyldz.fasila.core.SessionKind
import com.lyldz.fasila.core.StreakRule
import com.lyldz.fasila.data.Backup
import com.lyldz.fasila.data.FasilaSettings
import com.lyldz.fasila.data.RestDayEntity
import com.lyldz.fasila.data.SessionEntity
import com.lyldz.fasila.data.ThemeMode
import org.junit.Assert.assertEquals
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
            weeklyRestLimit = 10,
            cityName = "   ",
            latitude = Double.NaN,
            longitude = 300.0,
            sunsetOffsetMin = 400,
            sunriseOffsetMin = -400,
            snoozeMinutes = 1,
            themeModeId = "NEON"
        )
        val clean = dirty.sanitized()
        assertEquals(FastingProtocol.P16_8.id, clean.protocolId)
        assertEquals(168, clean.customFastHours)
        assertEquals(1, clean.customEatHours)
        assertEquals(StreakRule.TARGET_100.id, clean.streakRuleId)
        assertEquals(3, clean.weeklyRestLimit)
        assertEquals("İstanbul", clean.cityName)
        assertEquals(41.0082, clean.latitude, 0.01)
        assertEquals(180.0, clean.longitude, 0.001)
        assertEquals(120, clean.sunsetOffsetMin)
        assertEquals(-120, clean.sunriseOffsetMin)
        assertEquals(5, clean.snoozeMinutes)
        assertEquals(ThemeMode.SYSTEM.id, clean.themeModeId)
    }

    @Test
    fun backupRoundTripPreservesSettingsSessionsAndRestDays() {
        val settings = FasilaSettings(
            protocolId = FastingProtocol.CIRCADIAN.id,
            cityName = "Ankara",
            latitude = 39.9334,
            longitude = 32.8597,
            sunsetOffsetMin = -15,
            sunriseOffsetMin = 20,
            fullScreenOnFastEnd = true,
            fullScreenOnEatEnd = false,
            allowSoundInDnd = true,
            themeModeId = ThemeMode.DARK.id,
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
        assertEquals("Ankara", restored!!.settings.cityName)
        assertEquals(-15, restored.settings.sunsetOffsetMin)
        assertEquals(false, restored.settings.fullScreenOnEatEnd)
        assertEquals(true, restored.settings.allowSoundInDnd)
        assertEquals(2, restored.sessions.size)
        assertEquals("Rahat geçti", restored.sessions[0].note)
        assertNull(restored.sessions[1].endEpochMs)
        assertEquals(1, restored.restDays.size)
        assertEquals(20500L, restored.restDays[0].epochDay)
    }

    @Test
    fun backupRejectsInvalidOrForeignPayloads() {
        assertNull(Backup.importJson(""))
        assertNull(Backup.importJson("{not json"))
        assertNull(Backup.importJson("""{"app":"ab","schemaVersion":1}"""))
        assertTrue(Backup.importJson("""{"app":"fasila","schemaVersion":1,"settings":{}}""") != null)
    }
}

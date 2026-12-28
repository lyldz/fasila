package com.lyldz.fasila.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.lyldz.fasila.core.FastingProtocol
import com.lyldz.fasila.core.StreakRule
import com.lyldz.fasila.core.TurkeyCities
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

enum class ThemeMode(val id: String, val label: String) {
    SYSTEM("SYSTEM", "Sistem"),
    DARK("DARK", "Koyu"),
    LIGHT("LIGHT", "Açık");

    companion object {
        fun fromId(id: String?): ThemeMode =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: SYSTEM
    }
}

enum class AlertSoundMode(val id: String, val label: String) {
    SOUND_VIBRATE("SOUND_VIBRATE", "Sesli + Titreşim"),
    VIBRATE_ONLY("VIBRATE_ONLY", "Yalnızca Titreşim"),
    SILENT_VISUAL("SILENT_VISUAL", "Sessiz Görsel");

    companion object {
        fun fromId(id: String?): AlertSoundMode =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: SOUND_VIBRATE
    }
}

data class FasilaSettings(
    val protocolId: String = FastingProtocol.P16_8.id,
    val customFastHours: Int = 16,
    val customEatHours: Int = 8,
    val autoEatingWindow: Boolean = true,
    val streakRuleId: String = StreakRule.TARGET_100.id,
    val useGpsLocation: Boolean = false,
    val cityName: String = TurkeyCities.defaultCity.name,
    val latitude: Double = TurkeyCities.defaultCity.latitude,
    val longitude: Double = TurkeyCities.defaultCity.longitude,
    val sunsetOffsetMin: Int = 0,
    val sunriseOffsetMin: Int = 0,
    val fullScreenOnFastEnd: Boolean = true,
    val fullScreenOnEatEnd: Boolean = true,
    val alertSoundModeId: String = AlertSoundMode.SOUND_VIBRATE.id,
    val ongoingNotificationEnabled: Boolean = true,
    val ongoingCountdownMode: Boolean = false,
    val phaseNotificationsEnabled: Boolean = false,
    val preferExactAlarm: Boolean = true,
    val snoozeMinutes: Int = 30,
    val fullScreenKeepScreenSec: Int = 60,
    val fullScreenAutoCloseMin: Int = 5,
    val themeModeId: String = ThemeMode.SYSTEM.id,
    val showMoodAndNote: Boolean = true,
    val autoUpdateCheck: Boolean = true,
    val lastUpdateCheckMs: Long = 0L,
    val circadianSkippedUntilMs: Long = 0L,
    /** Normal bitişten sonra "Geri Al" ile yeniden açılan sirkadiyen oruç; sync bunu tekrar kapatmaz. Cihaza özel. */
    val circadianReopenedSessionId: Long = -1L,
    val eatEndReminderEnabled: Boolean = false,
    val eatEndReminderMinutes: Int = 30,
    val autoBackupEnabled: Boolean = false,
    val autoBackupTreeUri: String = "",
    val lastAutoBackupFastEndMs: Long = 0L,
    /** Son başarılı otomatik yedek anı. Cihaza özel; yedeğe yazılmaz. */
    val lastAutoBackupOkMs: Long = 0L,
    /** Son otomatik yedek deneme anı (başarılı ya da başarısız). Cihaza özel. */
    val lastAutoBackupAttemptMs: Long = 0L,
    /** "" (yok), "permission" veya "write". Cihaza özel. */
    val lastAutoBackupError: String = "",
    /** En son geçiş uyarısı gösterilen oturum ve hedef; tekrar uyarıyı önler. Cihaza özel. */
    val lastAlertedSessionId: Long = -1L,
    val lastAlertedTargetMs: Long = 0L,
    val onboarded: Boolean = false
) {
    val protocol: FastingProtocol get() = FastingProtocol.fromId(protocolId)
    val streakRule: StreakRule get() = StreakRule.fromId(streakRuleId)
    val themeMode: ThemeMode get() = ThemeMode.fromId(themeModeId)
    val alertSoundMode: AlertSoundMode get() = AlertSoundMode.fromId(alertSoundModeId)

    fun sanitized(): FasilaSettings {
        val validProtocol = FastingProtocol.fromId(protocolId).id
        val validRule = StreakRule.fromId(streakRuleId).id
        val validTheme = ThemeMode.fromId(themeModeId).id
        val validSoundMode = AlertSoundMode.fromId(alertSoundModeId).id
        val safeLat = if (latitude.isFinite()) {
            val v = latitude.coerceIn(-89.9, 89.9)
            if (v == 0.0) 0.0 else v
        } else TurkeyCities.defaultCity.latitude
        val safeLon = if (longitude.isFinite()) {
            val v = longitude.coerceIn(-180.0, 180.0)
            if (v == 0.0) 0.0 else v
        } else TurkeyCities.defaultCity.longitude
        val safeCity = cityName.trim().take(64).ifBlank { TurkeyCities.defaultCity.name }
        val safeTreeUri = autoBackupTreeUri.trim().take(2048)
        val safeBackupError = when (lastAutoBackupError.trim()) {
            "permission" -> "permission"
            "write" -> "write"
            else -> ""
        }
        return copy(
            protocolId = validProtocol,
            customFastHours = customFastHours.coerceIn(1, 168),
            customEatHours = customEatHours.coerceIn(1, 24),
            streakRuleId = validRule,
            cityName = safeCity,
            latitude = safeLat,
            longitude = safeLon,
            sunsetOffsetMin = sunsetOffsetMin.coerceIn(-120, 120),
            sunriseOffsetMin = sunriseOffsetMin.coerceIn(-120, 120),
            alertSoundModeId = validSoundMode,
            snoozeMinutes = snoozeMinutes.coerceIn(5, 120),
            fullScreenKeepScreenSec = fullScreenKeepScreenSec.coerceIn(15, 300),
            fullScreenAutoCloseMin = fullScreenAutoCloseMin.coerceIn(1, 30),
            themeModeId = validTheme,
            lastUpdateCheckMs = lastUpdateCheckMs.coerceAtLeast(0L),
            circadianSkippedUntilMs = circadianSkippedUntilMs.coerceAtLeast(0L),
            circadianReopenedSessionId = circadianReopenedSessionId.coerceAtLeast(-1L),
            eatEndReminderMinutes = if (eatEndReminderMinutes in setOf(15, 30, 60)) eatEndReminderMinutes else 30,
            autoBackupTreeUri = safeTreeUri,
            autoBackupEnabled = autoBackupEnabled && safeTreeUri.isNotBlank(),
            lastAutoBackupFastEndMs = lastAutoBackupFastEndMs.coerceAtLeast(0L),
            lastAutoBackupOkMs = lastAutoBackupOkMs.coerceAtLeast(0L),
            lastAutoBackupAttemptMs = lastAutoBackupAttemptMs.coerceAtLeast(0L),
            lastAutoBackupError = safeBackupError,
            lastAlertedSessionId = lastAlertedSessionId.coerceAtLeast(-1L),
            lastAlertedTargetMs = lastAlertedTargetMs.coerceAtLeast(0L)
        )
    }
}

private val Context.fasilaDataStore: DataStore<Preferences> by preferencesDataStore(name = "fasila_settings")

class SettingsStore(private val context: Context) {

    private object Keys {
        val PROTOCOL_ID = stringPreferencesKey("protocol_id")
        val CUSTOM_FAST_HOURS = intPreferencesKey("custom_fast_hours")
        val CUSTOM_EAT_HOURS = intPreferencesKey("custom_eat_hours")
        val AUTO_EATING_WINDOW = booleanPreferencesKey("auto_eating_window")
        val STREAK_RULE_ID = stringPreferencesKey("streak_rule_id")
        val USE_GPS_LOCATION = booleanPreferencesKey("use_gps_location")
        val CITY_NAME = stringPreferencesKey("city_name")
        val LATITUDE = doublePreferencesKey("latitude")
        val LONGITUDE = doublePreferencesKey("longitude")
        val SUNSET_OFFSET_MIN = intPreferencesKey("sunset_offset_min")
        val SUNRISE_OFFSET_MIN = intPreferencesKey("sunrise_offset_min")
        val FULLSCREEN_FAST_END = booleanPreferencesKey("fullscreen_fast_end")
        val FULLSCREEN_EAT_END = booleanPreferencesKey("fullscreen_eat_end")
        val ALERT_SOUND_MODE_ID = stringPreferencesKey("alert_sound_mode_id")
        val ONGOING_NOTIF = booleanPreferencesKey("ongoing_notif")
        val ONGOING_COUNTDOWN = booleanPreferencesKey("ongoing_countdown")
        val PHASE_NOTIFS = booleanPreferencesKey("phase_notifs")
        val PREFER_EXACT_ALARM = booleanPreferencesKey("prefer_exact_alarm")
        val SNOOZE_MINUTES = intPreferencesKey("snooze_minutes")
        val FS_KEEP_SCREEN_SEC = intPreferencesKey("fs_keep_screen_sec")
        val FS_AUTO_CLOSE_MIN = intPreferencesKey("fs_auto_close_min")
        val THEME_MODE_ID = stringPreferencesKey("theme_mode_id")
        val SHOW_MOOD_NOTE = booleanPreferencesKey("show_mood_note")
        val AUTO_UPDATE_CHECK = booleanPreferencesKey("auto_update_check")
        val LAST_UPDATE_CHECK_MS = longPreferencesKey("last_update_check_ms")
        val CIRCADIAN_SKIPPED_UNTIL_MS = longPreferencesKey("circadian_skipped_until_ms")
        val CIRCADIAN_REOPENED_SESSION_ID = longPreferencesKey("circadian_reopened_session_id")
        val EAT_END_REMINDER = booleanPreferencesKey("eat_end_reminder")
        val EAT_END_REMINDER_MINUTES = intPreferencesKey("eat_end_reminder_minutes")
        val AUTO_BACKUP_ENABLED = booleanPreferencesKey("auto_backup_enabled")
        val AUTO_BACKUP_TREE_URI = stringPreferencesKey("auto_backup_tree_uri")
        val LAST_AUTO_BACKUP_FAST_END_MS = longPreferencesKey("last_auto_backup_fast_end_ms")
        val LAST_AUTO_BACKUP_OK_MS = longPreferencesKey("last_auto_backup_ok_ms")
        val LAST_AUTO_BACKUP_ATTEMPT_MS = longPreferencesKey("last_auto_backup_attempt_ms")
        val LAST_AUTO_BACKUP_ERROR = stringPreferencesKey("last_auto_backup_error")
        val LAST_ALERTED_SESSION_ID = longPreferencesKey("last_alerted_session_id")
        val LAST_ALERTED_TARGET_MS = longPreferencesKey("last_alerted_target_ms")
        val ONBOARDED = booleanPreferencesKey("onboarded")
    }

    val settingsFlow: Flow<FasilaSettings> = context.fasilaDataStore.data.map { prefs ->
        fromPreferences(prefs)
    }

    suspend fun current(): FasilaSettings = settingsFlow.first()

    suspend fun update(transform: (FasilaSettings) -> FasilaSettings) {
        context.fasilaDataStore.edit { prefs ->
            val current = fromPreferences(prefs)
            var next = transform(current)
            // Klasör değişince veya otomatik yedek yeniden açılınca eski hata/backoff temizlenir.
            if (next.autoBackupTreeUri != current.autoBackupTreeUri ||
                (!current.autoBackupEnabled && next.autoBackupEnabled)
            ) {
                next = next.copy(lastAutoBackupError = "", lastAutoBackupAttemptMs = 0L)
            }
            val clean = next.sanitized()
            writePreferences(prefs, clean)
        }
    }

    suspend fun replace(settings: FasilaSettings) {
        val clean = settings.sanitized()
        context.fasilaDataStore.edit { prefs ->
            writePreferences(prefs, clean)
        }
    }

    suspend fun resetToDefaults(keepOnboarded: Boolean = true) {
        context.fasilaDataStore.edit { prefs ->
            val wasOnboarded = prefs[Keys.ONBOARDED] ?: false
            prefs.clear()
            writePreferences(prefs, FasilaSettings(onboarded = keepOnboarded && wasOnboarded))
        }
    }

    private fun fromPreferences(prefs: Preferences): FasilaSettings {
        val defaults = FasilaSettings()
        return FasilaSettings(
            protocolId = prefs[Keys.PROTOCOL_ID] ?: defaults.protocolId,
            customFastHours = prefs[Keys.CUSTOM_FAST_HOURS] ?: defaults.customFastHours,
            customEatHours = prefs[Keys.CUSTOM_EAT_HOURS] ?: defaults.customEatHours,
            autoEatingWindow = prefs[Keys.AUTO_EATING_WINDOW] ?: defaults.autoEatingWindow,
            streakRuleId = prefs[Keys.STREAK_RULE_ID] ?: defaults.streakRuleId,
            useGpsLocation = prefs[Keys.USE_GPS_LOCATION] ?: defaults.useGpsLocation,
            cityName = prefs[Keys.CITY_NAME] ?: defaults.cityName,
            latitude = prefs[Keys.LATITUDE] ?: defaults.latitude,
            longitude = prefs[Keys.LONGITUDE] ?: defaults.longitude,
            sunsetOffsetMin = prefs[Keys.SUNSET_OFFSET_MIN] ?: defaults.sunsetOffsetMin,
            sunriseOffsetMin = prefs[Keys.SUNRISE_OFFSET_MIN] ?: defaults.sunriseOffsetMin,
            fullScreenOnFastEnd = prefs[Keys.FULLSCREEN_FAST_END] ?: defaults.fullScreenOnFastEnd,
            fullScreenOnEatEnd = prefs[Keys.FULLSCREEN_EAT_END] ?: defaults.fullScreenOnEatEnd,
            alertSoundModeId = prefs[Keys.ALERT_SOUND_MODE_ID] ?: defaults.alertSoundModeId,
            ongoingNotificationEnabled = prefs[Keys.ONGOING_NOTIF] ?: defaults.ongoingNotificationEnabled,
            ongoingCountdownMode = prefs[Keys.ONGOING_COUNTDOWN] ?: defaults.ongoingCountdownMode,
            phaseNotificationsEnabled = prefs[Keys.PHASE_NOTIFS] ?: defaults.phaseNotificationsEnabled,
            preferExactAlarm = prefs[Keys.PREFER_EXACT_ALARM] ?: defaults.preferExactAlarm,
            snoozeMinutes = prefs[Keys.SNOOZE_MINUTES] ?: defaults.snoozeMinutes,
            fullScreenKeepScreenSec = prefs[Keys.FS_KEEP_SCREEN_SEC] ?: defaults.fullScreenKeepScreenSec,
            fullScreenAutoCloseMin = prefs[Keys.FS_AUTO_CLOSE_MIN] ?: defaults.fullScreenAutoCloseMin,
            themeModeId = prefs[Keys.THEME_MODE_ID] ?: defaults.themeModeId,
            showMoodAndNote = prefs[Keys.SHOW_MOOD_NOTE] ?: defaults.showMoodAndNote,
            autoUpdateCheck = prefs[Keys.AUTO_UPDATE_CHECK] ?: defaults.autoUpdateCheck,
            lastUpdateCheckMs = prefs[Keys.LAST_UPDATE_CHECK_MS] ?: defaults.lastUpdateCheckMs,
            circadianSkippedUntilMs = prefs[Keys.CIRCADIAN_SKIPPED_UNTIL_MS] ?: defaults.circadianSkippedUntilMs,
            circadianReopenedSessionId = prefs[Keys.CIRCADIAN_REOPENED_SESSION_ID] ?: defaults.circadianReopenedSessionId,
            eatEndReminderEnabled = prefs[Keys.EAT_END_REMINDER] ?: defaults.eatEndReminderEnabled,
            eatEndReminderMinutes = prefs[Keys.EAT_END_REMINDER_MINUTES] ?: defaults.eatEndReminderMinutes,
            autoBackupEnabled = prefs[Keys.AUTO_BACKUP_ENABLED] ?: defaults.autoBackupEnabled,
            autoBackupTreeUri = prefs[Keys.AUTO_BACKUP_TREE_URI] ?: defaults.autoBackupTreeUri,
            lastAutoBackupFastEndMs = prefs[Keys.LAST_AUTO_BACKUP_FAST_END_MS] ?: defaults.lastAutoBackupFastEndMs,
            lastAutoBackupOkMs = prefs[Keys.LAST_AUTO_BACKUP_OK_MS] ?: defaults.lastAutoBackupOkMs,
            lastAutoBackupAttemptMs = prefs[Keys.LAST_AUTO_BACKUP_ATTEMPT_MS] ?: defaults.lastAutoBackupAttemptMs,
            lastAutoBackupError = prefs[Keys.LAST_AUTO_BACKUP_ERROR] ?: defaults.lastAutoBackupError,
            lastAlertedSessionId = prefs[Keys.LAST_ALERTED_SESSION_ID] ?: defaults.lastAlertedSessionId,
            lastAlertedTargetMs = prefs[Keys.LAST_ALERTED_TARGET_MS] ?: defaults.lastAlertedTargetMs,
            onboarded = prefs[Keys.ONBOARDED] ?: defaults.onboarded
        ).sanitized()
    }

    private fun writePreferences(prefs: MutablePreferences, s: FasilaSettings) {
        prefs[Keys.PROTOCOL_ID] = s.protocolId
        prefs[Keys.CUSTOM_FAST_HOURS] = s.customFastHours
        prefs[Keys.CUSTOM_EAT_HOURS] = s.customEatHours
        prefs[Keys.AUTO_EATING_WINDOW] = s.autoEatingWindow
        prefs[Keys.STREAK_RULE_ID] = s.streakRuleId
        prefs[Keys.USE_GPS_LOCATION] = s.useGpsLocation
        prefs[Keys.CITY_NAME] = s.cityName
        prefs[Keys.LATITUDE] = s.latitude
        prefs[Keys.LONGITUDE] = s.longitude
        prefs[Keys.SUNSET_OFFSET_MIN] = s.sunsetOffsetMin
        prefs[Keys.SUNRISE_OFFSET_MIN] = s.sunriseOffsetMin
        prefs[Keys.FULLSCREEN_FAST_END] = s.fullScreenOnFastEnd
        prefs[Keys.FULLSCREEN_EAT_END] = s.fullScreenOnEatEnd
        prefs[Keys.ALERT_SOUND_MODE_ID] = s.alertSoundModeId
        prefs[Keys.ONGOING_NOTIF] = s.ongoingNotificationEnabled
        prefs[Keys.ONGOING_COUNTDOWN] = s.ongoingCountdownMode
        prefs[Keys.PHASE_NOTIFS] = s.phaseNotificationsEnabled
        prefs[Keys.PREFER_EXACT_ALARM] = s.preferExactAlarm
        prefs[Keys.SNOOZE_MINUTES] = s.snoozeMinutes
        prefs[Keys.FS_KEEP_SCREEN_SEC] = s.fullScreenKeepScreenSec
        prefs[Keys.FS_AUTO_CLOSE_MIN] = s.fullScreenAutoCloseMin
        prefs[Keys.THEME_MODE_ID] = s.themeModeId
        prefs[Keys.SHOW_MOOD_NOTE] = s.showMoodAndNote
        prefs[Keys.AUTO_UPDATE_CHECK] = s.autoUpdateCheck
        prefs[Keys.LAST_UPDATE_CHECK_MS] = s.lastUpdateCheckMs
        prefs[Keys.CIRCADIAN_SKIPPED_UNTIL_MS] = s.circadianSkippedUntilMs
        prefs[Keys.CIRCADIAN_REOPENED_SESSION_ID] = s.circadianReopenedSessionId
        prefs[Keys.EAT_END_REMINDER] = s.eatEndReminderEnabled
        prefs[Keys.EAT_END_REMINDER_MINUTES] = s.eatEndReminderMinutes
        prefs[Keys.AUTO_BACKUP_ENABLED] = s.autoBackupEnabled
        prefs[Keys.AUTO_BACKUP_TREE_URI] = s.autoBackupTreeUri
        prefs[Keys.LAST_AUTO_BACKUP_FAST_END_MS] = s.lastAutoBackupFastEndMs
        prefs[Keys.LAST_AUTO_BACKUP_OK_MS] = s.lastAutoBackupOkMs
        prefs[Keys.LAST_AUTO_BACKUP_ATTEMPT_MS] = s.lastAutoBackupAttemptMs
        prefs[Keys.LAST_AUTO_BACKUP_ERROR] = s.lastAutoBackupError
        prefs[Keys.LAST_ALERTED_SESSION_ID] = s.lastAlertedSessionId
        prefs[Keys.LAST_ALERTED_TARGET_MS] = s.lastAlertedTargetMs
        prefs[Keys.ONBOARDED] = s.onboarded
    }
}

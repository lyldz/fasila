package com.lyldz.fasila.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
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

data class FasilaSettings(
    val protocolId: String = FastingProtocol.P16_8.id,
    val customFastHours: Int = 16,
    val customEatHours: Int = 8,
    val autoEatingWindow: Boolean = true,
    val streakRuleId: String = StreakRule.TARGET_100.id,
    val weeklyRestLimit: Int = 1,
    val useGpsLocation: Boolean = false,
    val cityName: String = TurkeyCities.defaultCity.name,
    val latitude: Double = TurkeyCities.defaultCity.latitude,
    val longitude: Double = TurkeyCities.defaultCity.longitude,
    val sunsetOffsetMin: Int = 0,
    val sunriseOffsetMin: Int = 0,
    val fullScreenOnFastEnd: Boolean = true,
    val fullScreenOnEatEnd: Boolean = true,
    val allowSoundInDnd: Boolean = false,
    val ongoingNotificationEnabled: Boolean = true,
    val phaseNotificationsEnabled: Boolean = false,
    val preferExactAlarm: Boolean = true,
    val snoozeMinutes: Int = 30,
    val themeModeId: String = ThemeMode.SYSTEM.id,
    val showMoodAndNote: Boolean = true,
    val onboarded: Boolean = false
) {
    val protocol: FastingProtocol get() = FastingProtocol.fromId(protocolId)
    val streakRule: StreakRule get() = StreakRule.fromId(streakRuleId)
    val themeMode: ThemeMode get() = ThemeMode.fromId(themeModeId)

    fun sanitized(): FasilaSettings {
        val validProtocol = FastingProtocol.fromId(protocolId).id
        val validRule = StreakRule.fromId(streakRuleId).id
        val validTheme = ThemeMode.fromId(themeModeId).id
        val safeLat = if (latitude.isFinite()) latitude.coerceIn(-89.9, 89.9) else TurkeyCities.defaultCity.latitude
        val safeLon = if (longitude.isFinite()) longitude.coerceIn(-180.0, 180.0) else TurkeyCities.defaultCity.longitude
        val safeCity = cityName.trim().take(40).ifBlank { TurkeyCities.defaultCity.name }
        return copy(
            protocolId = validProtocol,
            customFastHours = customFastHours.coerceIn(1, 168),
            customEatHours = customEatHours.coerceIn(1, 24),
            streakRuleId = validRule,
            weeklyRestLimit = weeklyRestLimit.coerceIn(0, 3),
            cityName = safeCity,
            latitude = safeLat,
            longitude = safeLon,
            sunsetOffsetMin = sunsetOffsetMin.coerceIn(-120, 120),
            sunriseOffsetMin = sunriseOffsetMin.coerceIn(-120, 120),
            snoozeMinutes = snoozeMinutes.coerceIn(5, 120),
            themeModeId = validTheme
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
        val WEEKLY_REST_LIMIT = intPreferencesKey("weekly_rest_limit")
        val USE_GPS_LOCATION = booleanPreferencesKey("use_gps_location")
        val CITY_NAME = stringPreferencesKey("city_name")
        val LATITUDE = doublePreferencesKey("latitude")
        val LONGITUDE = doublePreferencesKey("longitude")
        val SUNSET_OFFSET_MIN = intPreferencesKey("sunset_offset_min")
        val SUNRISE_OFFSET_MIN = intPreferencesKey("sunrise_offset_min")
        val FULLSCREEN_FAST_END = booleanPreferencesKey("fullscreen_fast_end")
        val FULLSCREEN_EAT_END = booleanPreferencesKey("fullscreen_eat_end")
        val ALLOW_SOUND_DND = booleanPreferencesKey("allow_sound_dnd")
        val ONGOING_NOTIF = booleanPreferencesKey("ongoing_notif")
        val PHASE_NOTIFS = booleanPreferencesKey("phase_notifs")
        val PREFER_EXACT_ALARM = booleanPreferencesKey("prefer_exact_alarm")
        val SNOOZE_MINUTES = intPreferencesKey("snooze_minutes")
        val THEME_MODE_ID = stringPreferencesKey("theme_mode_id")
        val SHOW_MOOD_NOTE = booleanPreferencesKey("show_mood_note")
        val ONBOARDED = booleanPreferencesKey("onboarded")
    }

    val settingsFlow: Flow<FasilaSettings> = context.fasilaDataStore.data.map { prefs ->
        fromPreferences(prefs)
    }

    suspend fun current(): FasilaSettings = settingsFlow.first()

    suspend fun update(transform: (FasilaSettings) -> FasilaSettings) {
        context.fasilaDataStore.edit { prefs ->
            val next = transform(fromPreferences(prefs)).sanitized()
            writePreferences(prefs, next)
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
            weeklyRestLimit = prefs[Keys.WEEKLY_REST_LIMIT] ?: defaults.weeklyRestLimit,
            useGpsLocation = prefs[Keys.USE_GPS_LOCATION] ?: defaults.useGpsLocation,
            cityName = prefs[Keys.CITY_NAME] ?: defaults.cityName,
            latitude = prefs[Keys.LATITUDE] ?: defaults.latitude,
            longitude = prefs[Keys.LONGITUDE] ?: defaults.longitude,
            sunsetOffsetMin = prefs[Keys.SUNSET_OFFSET_MIN] ?: defaults.sunsetOffsetMin,
            sunriseOffsetMin = prefs[Keys.SUNRISE_OFFSET_MIN] ?: defaults.sunriseOffsetMin,
            fullScreenOnFastEnd = prefs[Keys.FULLSCREEN_FAST_END] ?: defaults.fullScreenOnFastEnd,
            fullScreenOnEatEnd = prefs[Keys.FULLSCREEN_EAT_END] ?: defaults.fullScreenOnEatEnd,
            allowSoundInDnd = prefs[Keys.ALLOW_SOUND_DND] ?: defaults.allowSoundInDnd,
            ongoingNotificationEnabled = prefs[Keys.ONGOING_NOTIF] ?: defaults.ongoingNotificationEnabled,
            phaseNotificationsEnabled = prefs[Keys.PHASE_NOTIFS] ?: defaults.phaseNotificationsEnabled,
            preferExactAlarm = prefs[Keys.PREFER_EXACT_ALARM] ?: defaults.preferExactAlarm,
            snoozeMinutes = prefs[Keys.SNOOZE_MINUTES] ?: defaults.snoozeMinutes,
            themeModeId = prefs[Keys.THEME_MODE_ID] ?: defaults.themeModeId,
            showMoodAndNote = prefs[Keys.SHOW_MOOD_NOTE] ?: defaults.showMoodAndNote,
            onboarded = prefs[Keys.ONBOARDED] ?: defaults.onboarded
        ).sanitized()
    }

    private fun writePreferences(prefs: androidx.datastore.preferences.core.MutablePreferences, s: FasilaSettings) {
        prefs[Keys.PROTOCOL_ID] = s.protocolId
        prefs[Keys.CUSTOM_FAST_HOURS] = s.customFastHours
        prefs[Keys.CUSTOM_EAT_HOURS] = s.customEatHours
        prefs[Keys.AUTO_EATING_WINDOW] = s.autoEatingWindow
        prefs[Keys.STREAK_RULE_ID] = s.streakRuleId
        prefs[Keys.WEEKLY_REST_LIMIT] = s.weeklyRestLimit
        prefs[Keys.USE_GPS_LOCATION] = s.useGpsLocation
        prefs[Keys.CITY_NAME] = s.cityName
        prefs[Keys.LATITUDE] = s.latitude
        prefs[Keys.LONGITUDE] = s.longitude
        prefs[Keys.SUNSET_OFFSET_MIN] = s.sunsetOffsetMin
        prefs[Keys.SUNRISE_OFFSET_MIN] = s.sunriseOffsetMin
        prefs[Keys.FULLSCREEN_FAST_END] = s.fullScreenOnFastEnd
        prefs[Keys.FULLSCREEN_EAT_END] = s.fullScreenOnEatEnd
        prefs[Keys.ALLOW_SOUND_DND] = s.allowSoundInDnd
        prefs[Keys.ONGOING_NOTIF] = s.ongoingNotificationEnabled
        prefs[Keys.PHASE_NOTIFS] = s.phaseNotificationsEnabled
        prefs[Keys.PREFER_EXACT_ALARM] = s.preferExactAlarm
        prefs[Keys.SNOOZE_MINUTES] = s.snoozeMinutes
        prefs[Keys.THEME_MODE_ID] = s.themeModeId
        prefs[Keys.SHOW_MOOD_NOTE] = s.showMoodAndNote
        prefs[Keys.ONBOARDED] = s.onboarded
    }
}

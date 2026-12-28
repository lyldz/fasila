package com.lyldz.fasila.data

import android.content.Context
import android.net.Uri
import com.lyldz.fasila.core.FastingMood
import com.lyldz.fasila.core.FastingProtocol
import com.lyldz.fasila.core.SessionKind
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.time.LocalDate

data class BackupPayload(
    val schemaVersion: Int,
    val exportedAtMs: Long,
    val settings: FasilaSettings,
    val sessions: List<SessionEntity>,
    val restDays: List<RestDayEntity>
)

object Backup {

    const val SCHEMA_VERSION = 1
    const val MAX_BACKUP_BYTES = 20 * 1024 * 1024 // 20 MB OOM koruması
    const val MAX_SESSIONS = 50_000
    const val MAX_REST_DAYS = 20_000
    const val MAX_SKIP_AHEAD_MS = 7L * 86_400_000L

    fun exportJson(
        settings: FasilaSettings,
        sessions: List<SessionEntity>,
        restDays: List<RestDayEntity>,
        exportedAtMs: Long = System.currentTimeMillis()
    ): String {
        val clean = settings.sanitized()
        val root = JSONObject().apply {
            put("app", "fasila")
            put("schemaVersion", SCHEMA_VERSION)
            put("exportedAtMs", exportedAtMs)
            put("settings", settingsToJson(clean))
            put("sessions", JSONArray().apply {
                for (s in sessions) {
                    put(JSONObject().apply {
                        put("startEpochMs", s.startEpochMs)
                        if (s.endEpochMs != null) put("endEpochMs", s.endEpochMs) else put("endEpochMs", JSONObject.NULL)
                        put("targetMinutes", s.targetMinutes)
                        put("protocolId", s.protocolId)
                        put("phaseType", s.phaseType)
                        if (s.mood != null) put("mood", s.mood)
                        if (s.note != null) put("note", s.note)
                        put("completedTarget", s.completedTarget)
                        put("source", s.source)
                    })
                }
            })
            put("restDays", JSONArray().apply {
                for (r in restDays) {
                    put(JSONObject().apply {
                        put("epochDay", r.epochDay)
                        if (r.note != null) put("note", r.note)
                        put("createdAtMs", r.createdAtMs)
                    })
                }
            })
        }
        return root.toString(2)
    }

    fun importJson(raw: String, nowMs: Long = System.currentTimeMillis()): BackupPayload? {
        if (raw.isBlank() || raw.toByteArray(Charsets.UTF_8).size > MAX_BACKUP_BYTES) {
            return null
        }
        return runCatching {
            val root = JSONObject(raw)
            if (root.optStringOrNull("app") != "fasila") return null
            val schema = when (val rawSchema = root.opt("schemaVersion")) {
                is Int -> rawSchema
                is Long -> if (rawSchema in Int.MIN_VALUE.toLong()..Int.MAX_VALUE.toLong()) rawSchema.toInt() else null
                is Short -> rawSchema.toInt()
                is Byte -> rawSchema.toInt()
                else -> null
            }
            if (schema != SCHEMA_VERSION) return null

            val settingsObj = root.getJSONObject("settings")
            // Cihaza özel alanlar (otomatik yedek klasörü/hatası, uyarı işareti, skip) yedekten gelmez.
            val settings = settingsFromJson(settingsObj).sanitized().copy(
                autoBackupEnabled = false,
                autoBackupTreeUri = "",
                lastAutoBackupOkMs = 0L,
                lastAutoBackupAttemptMs = 0L,
                lastAutoBackupError = "",
                lastAlertedSessionId = -1L,
                lastAlertedTargetMs = 0L,
                circadianSkippedUntilMs = 0L
            )

            val sessionsArr = root.getJSONArray("sessions")
            if (sessionsArr.length() > MAX_SESSIONS) return null
            val sessions = mutableListOf<SessionEntity>()
            var activeSeen = false
            for (i in 0 until sessionsArr.length()) {
                val obj = sessionsArr.getJSONObject(i)
                val start = obj.getLong("startEpochMs")
                val end = if (obj.has("endEpochMs") && obj.isNull("endEpochMs")) null
                else obj.getLong("endEpochMs")
                if (start <= 0L || start > Long.MAX_VALUE - 168L * 3_600_000L) return null
                if (start > nowMs) return null
                if (end != null && end <= start) return null
                if (end != null && end > nowMs) return null
                if (end == null) {
                    if (activeSeen) return null
                    activeSeen = true
                }
                val targetMin = obj.optInt("targetMinutes", 16 * 60).coerceIn(60, 168 * 60)
                val proto = FastingProtocol.fromId(obj.optStringOrNull("protocolId")).id
                val phaseType = if (obj.optStringOrNull("phaseType") == SessionKind.EATING.name) {
                    SessionKind.EATING.name
                } else {
                    SessionKind.FASTING.name
                }
                val mood = FastingMood.fromId(obj.optStringOrNull("mood"))?.id
                val note = obj.optStringOrNull("note")?.trim()?.take(300)?.ifEmpty { null }
                // Tamamlanma bayrağı JSON'a güvenilmeden süre/hedeften yeniden hesaplanır.
                val completedTarget = if (end != null) {
                    (end - start) >= targetMin * 60_000L
                } else false
                val source = obj.optInt("source", SessionEntity.SOURCE_BACKUP)
                sessions.add(
                    SessionEntity(
                        id = 0L,
                        startEpochMs = start,
                        endEpochMs = end,
                        targetMinutes = targetMin,
                        protocolId = proto,
                        phaseType = phaseType,
                        mood = mood,
                        note = note,
                        completedTarget = completedTarget,
                        source = source
                    )
                )
            }

            val restArr = root.getJSONArray("restDays")
            if (restArr.length() > MAX_REST_DAYS) return null
            val restDays = mutableListOf<RestDayEntity>()
            val seenDays = mutableSetOf<Long>()
            for (i in 0 until restArr.length()) {
                val obj = restArr.getJSONObject(i)
                val epochDay = obj.getLong("epochDay")
                if (epochDay !in LocalDate.MIN.toEpochDay()..LocalDate.MAX.toEpochDay()) return null
                if (!seenDays.add(epochDay)) return null
                val note = obj.optStringOrNull("note")?.trim()?.take(200)?.ifEmpty { null }
                val createdAt = obj.optLong("createdAtMs", nowMs).coerceAtLeast(1L)
                restDays.add(RestDayEntity(epochDay = epochDay, note = note, createdAtMs = createdAt))
            }

            BackupPayload(
                schemaVersion = schema,
                exportedAtMs = root.optLong("exportedAtMs", nowMs),
                settings = settings,
                sessions = sessions,
                restDays = restDays
            )
        }.getOrNull()
    }

    fun writeToUri(context: Context, uri: Uri, content: String): Boolean = runCatching {
        context.contentResolver.openOutputStream(uri)?.use { out ->
            out.write(content.toByteArray(Charsets.UTF_8))
            out.flush()
            true
        } ?: false
    }.getOrDefault(false)

    fun readFromUri(context: Context, uri: Uri): String? = runCatching {
        context.contentResolver.openInputStream(uri)?.use { input ->
            val baos = ByteArrayOutputStream()
            val buf = ByteArray(8192)
            var total = 0
            while (true) {
                val read = input.read(buf)
                if (read <= 0) break
                total += read
                if (total > MAX_BACKUP_BYTES) return null
                baos.write(buf, 0, read)
            }
            baos.toString(Charsets.UTF_8.name())
        }
    }.getOrNull()

    private fun settingsToJson(s: FasilaSettings): JSONObject = JSONObject().apply {
        put("protocolId", s.protocolId)
        put("customFastHours", s.customFastHours)
        put("customEatHours", s.customEatHours)
        put("autoEatingWindow", s.autoEatingWindow)
        put("streakRuleId", s.streakRuleId)
        put("useGpsLocation", s.useGpsLocation)
        put("cityName", s.cityName)
        put("latitude", s.latitude)
        put("longitude", s.longitude)
        put("sunsetOffsetMin", s.sunsetOffsetMin)
        put("sunriseOffsetMin", s.sunriseOffsetMin)
        put("fullScreenOnFastEnd", s.fullScreenOnFastEnd)
        put("fullScreenOnEatEnd", s.fullScreenOnEatEnd)
        put("alertSoundModeId", s.alertSoundModeId)
        put("ongoingNotificationEnabled", s.ongoingNotificationEnabled)
        put("ongoingCountdownMode", s.ongoingCountdownMode)
        put("phaseNotificationsEnabled", s.phaseNotificationsEnabled)
        put("preferExactAlarm", s.preferExactAlarm)
        put("snoozeMinutes", s.snoozeMinutes)
        put("fullScreenKeepScreenSec", s.fullScreenKeepScreenSec)
        put("fullScreenAutoCloseMin", s.fullScreenAutoCloseMin)
        put("themeModeId", s.themeModeId)
        put("showMoodAndNote", s.showMoodAndNote)
        put("autoUpdateCheck", s.autoUpdateCheck)
        put("eatEndReminderEnabled", s.eatEndReminderEnabled)
        put("eatEndReminderMinutes", s.eatEndReminderMinutes)
        // Cihaza özel alanlar (otomatik yedek klasörü/durumu, son uyarı işareti, skip) dışa aktarılmaz.
        put("onboarded", s.onboarded)
    }

    private fun settingsFromJson(obj: JSONObject): FasilaSettings {
        val d = FasilaSettings()
        return FasilaSettings(
            protocolId = obj.optStringSafe("protocolId", d.protocolId),
            customFastHours = obj.optInt("customFastHours", d.customFastHours),
            customEatHours = obj.optInt("customEatHours", d.customEatHours),
            autoEatingWindow = obj.optBoolean("autoEatingWindow", d.autoEatingWindow),
            streakRuleId = obj.optStringSafe("streakRuleId", d.streakRuleId),
            useGpsLocation = obj.optBoolean("useGpsLocation", d.useGpsLocation),
            cityName = obj.optStringSafe("cityName", d.cityName),
            latitude = obj.optDouble("latitude", d.latitude),
            longitude = obj.optDouble("longitude", d.longitude),
            sunsetOffsetMin = obj.optInt("sunsetOffsetMin", d.sunsetOffsetMin),
            sunriseOffsetMin = obj.optInt("sunriseOffsetMin", d.sunriseOffsetMin),
            fullScreenOnFastEnd = obj.optBoolean("fullScreenOnFastEnd", d.fullScreenOnFastEnd),
            fullScreenOnEatEnd = obj.optBoolean("fullScreenOnEatEnd", d.fullScreenOnEatEnd),
            alertSoundModeId = obj.optStringSafe("alertSoundModeId", d.alertSoundModeId),
            ongoingNotificationEnabled = obj.optBoolean("ongoingNotificationEnabled", d.ongoingNotificationEnabled),
            ongoingCountdownMode = obj.optBoolean("ongoingCountdownMode", d.ongoingCountdownMode),
            phaseNotificationsEnabled = obj.optBoolean("phaseNotificationsEnabled", d.phaseNotificationsEnabled),
            preferExactAlarm = obj.optBoolean("preferExactAlarm", d.preferExactAlarm),
            snoozeMinutes = obj.optInt("snoozeMinutes", d.snoozeMinutes),
            fullScreenKeepScreenSec = obj.optInt("fullScreenKeepScreenSec", d.fullScreenKeepScreenSec),
            fullScreenAutoCloseMin = obj.optInt("fullScreenAutoCloseMin", d.fullScreenAutoCloseMin),
            themeModeId = obj.optStringSafe("themeModeId", d.themeModeId),
            showMoodAndNote = obj.optBoolean("showMoodAndNote", d.showMoodAndNote),
            autoUpdateCheck = obj.optBoolean("autoUpdateCheck", d.autoUpdateCheck),
            eatEndReminderEnabled = obj.optBoolean("eatEndReminderEnabled", d.eatEndReminderEnabled),
            eatEndReminderMinutes = obj.optInt("eatEndReminderMinutes", d.eatEndReminderMinutes),
            onboarded = obj.optBoolean("onboarded", true)
        )
    }
}

/**
 * AOSP org.json'da optString(key, fallback) JSON null için "null" literal'ı döndürebilir.
 * Null/eksik alanları güvenle ayırt etmek için önce isNull kontrol edilir.
 */
internal fun JSONObject.optStringOrNull(key: String): String? =
    if (isNull(key)) null else optString(key, "")

internal fun JSONObject.optStringSafe(key: String, fallback: String): String =
    if (isNull(key)) fallback else optString(key, fallback)

package com.lyldz.fasila.notify

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import android.view.View
import android.widget.RemoteViews
import androidx.annotation.LayoutRes
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.lyldz.fasila.MainActivity
import com.lyldz.fasila.R
import com.lyldz.fasila.core.FastingProtocol
import com.lyldz.fasila.core.LiveProgress
import com.lyldz.fasila.core.MetabolicPhase
import com.lyldz.fasila.core.SessionKind
import com.lyldz.fasila.core.SolarCalculator
import com.lyldz.fasila.data.AlertSoundMode
import com.lyldz.fasila.data.FasilaSettings
import com.lyldz.fasila.data.SessionEntity
import com.lyldz.fasila.data.targetEpochMs
import com.lyldz.fasila.ui.Format
import com.lyldz.fasila.ui.HomeIntents
import java.time.ZoneId
import kotlin.math.roundToInt

object Notifier {

    const val CHANNEL_ONGOING = "fasila_ongoing"
    const val CHANNEL_ALERT_SOUND = "fasila_alert_sound"
    const val CHANNEL_ALERT_VIBRATE = "fasila_alert_vibrate"
    const val CHANNEL_ALERT_SILENT = "fasila_alert_silent"
    const val CHANNEL_PHASE = "fasila_phases"
    const val CHANNEL_EAT_REMINDER = "fasila_eat_reminder"
    private const val LEGACY_CHANNEL_ALERT = "fasila_transition_alert"
    /** Sıcak Kor: kanal ışık rengi. */
    const val CHANNEL_LIGHT_COLOR = 0xFFE8845A.toInt()

    const val ID_ONGOING = 1001
    const val ID_TRANSITION_ALERT = 1002
    const val ID_PHASE = 1003
    const val ID_EAT_REMINDER = 1004

    @Volatile
    private var cachedLogoBitmap: Bitmap? = null

    fun ensureChannels(context: Context) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        runCatching { nm.deleteNotificationChannel(LEGACY_CHANNEL_ALERT) }

        val ongoing = NotificationChannel(
            CHANNEL_ONGOING,
            context.getString(R.string.chan_ongoing_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            setShowBadge(false)
            enableVibration(false)
            setSound(null, null)
            enableLights(true)
            lightColor = CHANNEL_LIGHT_COLOR
        }

        val alertSound = NotificationChannel(
            CHANNEL_ALERT_SOUND,
            context.getString(R.string.chan_alert_sound_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            enableVibration(true)
            setShowBadge(true)
            enableLights(true)
            lightColor = CHANNEL_LIGHT_COLOR
        }

        val alertVibrate = NotificationChannel(
            CHANNEL_ALERT_VIBRATE,
            context.getString(R.string.chan_alert_vibrate_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            setSound(null, null)
            enableVibration(true)
            vibrationPattern = longArrayOf(0L, 220L, 140L, 220L)
            setShowBadge(true)
            enableLights(true)
            lightColor = CHANNEL_LIGHT_COLOR
        }

        val alertSilent = NotificationChannel(
            CHANNEL_ALERT_SILENT,
            context.getString(R.string.chan_alert_silent_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            setSound(null, null)
            enableVibration(false)
            setShowBadge(true)
            enableLights(true)
            lightColor = CHANNEL_LIGHT_COLOR
        }

        val phase = NotificationChannel(
            CHANNEL_PHASE,
            context.getString(R.string.chan_phase_name),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            setShowBadge(false)
            enableLights(true)
            lightColor = CHANNEL_LIGHT_COLOR
        }

        val eatReminder = NotificationChannel(
            CHANNEL_EAT_REMINDER,
            context.getString(R.string.chan_eat_reminder_name),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            setShowBadge(false)
            setSound(null, null)
            enableVibration(false)
            enableLights(true)
            lightColor = CHANNEL_LIGHT_COLOR
        }

        nm.createNotificationChannels(listOf(ongoing, alertSound, alertVibrate, alertSilent, phase, eatReminder))
    }

    fun openAlertSoundChannelSettings(context: Context) {
        ensureChannels(context)
        val intent = Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            putExtra(Settings.EXTRA_CHANNEL_ID, CHANNEL_ALERT_SOUND)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    private fun channelIdForAlert(mode: AlertSoundMode): String = when (mode) {
        AlertSoundMode.SOUND_VIBRATE -> CHANNEL_ALERT_SOUND
        AlertSoundMode.VIBRATE_ONLY -> CHANNEL_ALERT_VIBRATE
        AlertSoundMode.SILENT_VISUAL -> CHANNEL_ALERT_SILENT
    }

    private fun getLogoLargeIcon(context: Context): Bitmap? {
        cachedLogoBitmap?.let { return it }
        return runCatching {
            val size = 128
            val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFF090504.toInt()
                style = Paint.Style.FILL
            }
            val r = size / 2f
            canvas.drawCircle(r, r, r, bgPaint)
            val drawable = ContextCompat.getDrawable(context, R.drawable.ic_wordmark)
            if (drawable != null) {
                val pad = 18
                drawable.setBounds(pad, pad, size - pad, size - pad)
                drawable.draw(canvas)
            }
            cachedLogoBitmap = bmp
            bmp
        }.getOrNull()
    }

    fun updateOngoingNotification(
        context: Context,
        settings: FasilaSettings,
        active: SessionEntity?,
        nowMs: Long = System.currentTimeMillis()
    ) {
        ensureChannels(context)
        val nm = NotificationManagerCompat.from(context)
        if (!settings.ongoingNotificationEnabled || active == null) {
            nm.cancel(ID_ONGOING)
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

        val zone = ZoneId.systemDefault()
        val proto = FastingProtocol.fromId(active.protocolId)
        val isFasting = active.phaseType == SessionKind.FASTING.name
        val targetMs = active.targetEpochMs(settings, zone)
        val elapsedMs = (nowMs - active.startEpochMs).coerceAtLeast(0L)
        val remainingMs = (targetMs - nowMs).coerceAtLeast(0L)
        val overtimeMs = (nowMs - targetMs).coerceAtLeast(0L)
        val isTargetReached = nowMs >= targetMs
        val targetTotalMs = active.targetMinutes.coerceAtLeast(1) * 60_000L
        val progressInt = ((elapsedMs.toDouble() / targetTotalMs.toDouble()) * 1000.0)
            .roundToInt()
            .coerceIn(0, 1000)

        val elapsedRealtime = SystemClock.elapsedRealtime()
        val useCountdown = (!isFasting) || settings.ongoingCountdownMode
        val chronoBase: Long
        val chronoCountDown: Boolean
        val chronoFormat: String?
        if (!useCountdown) {
            chronoBase = elapsedRealtime - elapsedMs
            chronoCountDown = false
            chronoFormat = null
        } else if (!isTargetReached) {
            chronoBase = elapsedRealtime + remainingMs
            chronoCountDown = true
            chronoFormat = null
        } else {
            chronoBase = elapsedRealtime - overtimeMs
            chronoCountDown = false
            chronoFormat = "+%s"
        }

        val title: String
        val subtitle: String
        if (isFasting) {
            val phase = MetabolicPhase.atElapsedMs(elapsedMs)
            title = context.getString(R.string.notif_ongoing_fast_title, proto.title, phase.title)
            subtitle = if (isTargetReached) {
                context.getString(
                    R.string.notif_ongoing_overtime_body,
                    Format.compactHmFromMs(overtimeMs)
                )
            } else {
                context.getString(
                    R.string.notif_ongoing_fast_body,
                    Format.compactHmFromMs(remainingMs),
                    Format.timeOnly(active.startEpochMs, zone)
                )
            }
        } else {
            title = context.getString(R.string.notif_ongoing_eat_title, proto.title)
            subtitle = if (isTargetReached) {
                context.getString(
                    R.string.notif_ongoing_eat_overtime,
                    Format.compactHmFromMs(overtimeMs)
                )
            } else {
                context.getString(
                    R.string.notif_ongoing_eat_body,
                    Format.compactHmFromMs(remainingMs),
                    Format.timeOnly(targetMs, zone)
                )
            }
        }
        val meta = context.getString(
            R.string.notif_ongoing_meta,
            Format.timeOnly(active.startEpochMs, zone),
            Format.timeOnly(targetMs, zone)
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) {
            val live = runCatching {
                val segs = LiveProgress.compute(isFasting, active.targetMinutes, elapsedMs)
                // Sayaç: hedefe kadar geri sayım (oruçta geri sayım ayarı kapalıysa ileri sayım); hedeften sonra +süre.
                val countDown = !isTargetReached && useCountdown
                val whenMs = when {
                    isTargetReached -> targetMs
                    useCountdown -> targetMs
                    else -> active.startEpochMs
                }
                val endPi = if (isFasting) {
                    actionBroadcastPi(
                        context, 11, NotificationActionReceiver.ACTION_END_FAST,
                        active.id, active.startEpochMs, targetMs
                    )
                } else null
                val startPi = if (!isFasting && !proto.isCircadian) {
                    actionBroadcastPi(
                        context, 13, NotificationActionReceiver.ACTION_START_FAST,
                        active.id, active.startEpochMs, targetMs
                    )
                } else null
                LiveProgressNotification.build(
                    context = context,
                    channelId = CHANNEL_ONGOING,
                    title = title,
                    text = subtitle,
                    isFasting = isFasting,
                    segments = segs,
                    whenMs = whenMs,
                    countDown = countDown,
                    contentIntent = openAppPendingIntent(context, 10),
                    actions = LiveProgressNotification.Actions(endPi, startPi, phaseDetailPendingIntent(context))
                )
            }.getOrNull()
            if (live != null) {
                try {
                    nm.notify(ID_ONGOING, live)
                } catch (_: SecurityException) {
                }
                return
            }
            // Üretilemezse aşağıdaki eski yola düşülür.
        }

        val collapsed = buildOngoingRemoteViews(
            context = context,
            layoutId = R.layout.notif_ongoing_collapsed,
            title = title,
            subtitle = subtitle,
            meta = null,
            isFasting = isFasting,
            progressInt = progressInt,
            chronoBase = chronoBase,
            chronoFormat = chronoFormat,
            chronoCountDown = chronoCountDown
        )
        val expanded = buildOngoingRemoteViews(
            context = context,
            layoutId = R.layout.notif_ongoing_expanded,
            title = title,
            subtitle = subtitle,
            meta = meta,
            isFasting = isFasting,
            progressInt = progressInt,
            chronoBase = chronoBase,
            chronoFormat = chronoFormat,
            chronoCountDown = chronoCountDown
        )

        val openAppPi = openAppPendingIntent(context, 10)
        val accentRes = if (isFasting) R.color.notif_copper else R.color.notif_indigo

        val builder = NotificationCompat.Builder(context, CHANNEL_ONGOING)
            .setSmallIcon(R.drawable.ic_stat_fasila)
            .setLargeIcon(getLogoLargeIcon(context))
            .setColor(ContextCompat.getColor(context, accentRes))
            .setContentTitle(title)
            .setContentText(subtitle)
            .setStyle(NotificationCompat.DecoratedCustomViewStyle())
            .setCustomContentView(collapsed)
            .setCustomBigContentView(expanded)
            .setContentIntent(openAppPi)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)

        if (proto.isCircadian) {
            if (isFasting) {
                val endPi = actionBroadcastPi(
                    context, 11, NotificationActionReceiver.ACTION_END_FAST,
                    active.id, active.startEpochMs, targetMs
                )
                builder.addAction(0, context.getString(R.string.action_end_fast_early), endPi)
            }
        } else {
            val extendLabel = context.getString(R.string.action_extend_dynamic, settings.snoozeMinutes)
            if (isFasting) {
                val endPi = actionBroadcastPi(
                    context, 11, NotificationActionReceiver.ACTION_END_FAST,
                    active.id, active.startEpochMs, targetMs
                )
                val extPi = actionBroadcastPi(
                    context, 12, NotificationActionReceiver.ACTION_EXTEND_30M,
                    active.id, active.startEpochMs, targetMs
                )
                builder.addAction(0, context.getString(R.string.action_end_fast), endPi)
                builder.addAction(0, extendLabel, extPi)
            } else {
                val startPi = actionBroadcastPi(
                    context, 13, NotificationActionReceiver.ACTION_START_FAST,
                    active.id, active.startEpochMs, targetMs
                )
                val extPi = actionBroadcastPi(
                    context, 14, NotificationActionReceiver.ACTION_EXTEND_30M,
                    active.id, active.startEpochMs, targetMs
                )
                builder.addAction(0, context.getString(R.string.action_start_fast), startPi)
                builder.addAction(0, extendLabel, extPi)
            }
        }

        try {
            nm.notify(ID_ONGOING, builder.build())
        } catch (_: SecurityException) {
            // İzin runtime'da kaldırıldıysa sessizce yoksay
        }
    }

    private fun buildOngoingRemoteViews(
        context: Context,
        @LayoutRes layoutId: Int,
        title: String,
        subtitle: String,
        meta: String?,
        isFasting: Boolean,
        progressInt: Int,
        chronoBase: Long,
        chronoFormat: String?,
        chronoCountDown: Boolean
    ): RemoteViews = RemoteViews(context.packageName, layoutId).apply {
        setTextViewText(R.id.notif_title, title)
        setTextViewText(R.id.notif_subtitle, subtitle)
        if (meta != null) {
            setTextViewText(R.id.notif_meta, meta)
        }
        setChronometer(R.id.notif_chronometer, chronoBase, chronoFormat, true)
        setChronometerCountDown(R.id.notif_chronometer, chronoCountDown)
        setViewVisibility(R.id.notif_progress_copper, if (isFasting) View.VISIBLE else View.GONE)
        setViewVisibility(R.id.notif_progress_indigo, if (isFasting) View.GONE else View.VISIBLE)
        setProgressBar(
            if (isFasting) R.id.notif_progress_copper else R.id.notif_progress_indigo,
            1000,
            progressInt,
            false
        )
    }

    fun showTransitionAlert(
        context: Context,
        settings: FasilaSettings,
        kind: TransitionKind,
        protocolId: String,
        startMs: Long,
        targetMs: Long,
        cityName: String,
        isTest: Boolean = false,
        sessionId: Long? = null
    ): Boolean {
        ensureChannels(context)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            return false
        }

        val fullScreenEnabled = when (kind) {
            TransitionKind.FAST_DONE -> settings.fullScreenOnFastEnd
            TransitionKind.EAT_DONE, TransitionKind.CIRCADIAN_SUNSET -> settings.fullScreenOnEatEnd
        }

        val alertIntent = Intent(context, TransitionAlertActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(TransitionAlertActivity.EXTRA_KIND, kind.name)
            putExtra(TransitionAlertActivity.EXTRA_PROTOCOL, protocolId)
            putExtra(TransitionAlertActivity.EXTRA_START_MS, startMs)
            putExtra(TransitionAlertActivity.EXTRA_TARGET_MS, targetMs)
            putExtra(TransitionAlertActivity.EXTRA_CITY, cityName)
            putExtra(TransitionAlertActivity.EXTRA_LATITUDE, settings.latitude)
            putExtra(TransitionAlertActivity.EXTRA_LONGITUDE, settings.longitude)
            putExtra(TransitionAlertActivity.EXTRA_SUNRISE_OFFSET_MIN, settings.sunriseOffsetMin)
            putExtra(TransitionAlertActivity.EXTRA_SUNSET_OFFSET_MIN, settings.sunsetOffsetMin)
            putExtra(TransitionAlertActivity.EXTRA_AUTO_EATING, settings.autoEatingWindow)
            putExtra(TransitionAlertActivity.EXTRA_SNOOZE_MIN, settings.snoozeMinutes)
            putExtra(TransitionAlertActivity.EXTRA_KEEP_SCREEN_SEC, settings.fullScreenKeepScreenSec)
            putExtra(TransitionAlertActivity.EXTRA_AUTO_CLOSE_MIN, settings.fullScreenAutoCloseMin)
            putExtra(TransitionAlertActivity.EXTRA_IS_TEST, isTest)
            if (sessionId != null) {
                putExtra(AlertScheduler.EXTRA_SESSION_ID, sessionId)
            }
        }
        val fullScreenPi = PendingIntent.getActivity(
            context,
            20,
            alertIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val proto = FastingProtocol.fromId(protocolId)
        val isCircadianAlert = proto.isCircadian || kind == TransitionKind.CIRCADIAN_SUNSET
        val title = when (kind) {
            TransitionKind.FAST_DONE -> context.getString(R.string.alert_badge_fast_done)
            TransitionKind.EAT_DONE -> context.getString(R.string.alert_badge_eat_done)
            TransitionKind.CIRCADIAN_SUNSET -> context.getString(R.string.alert_badge_circadian)
        }
        val body = when {
            kind == TransitionKind.CIRCADIAN_SUNSET ->
                context.getString(R.string.alert_circadian_sunset_sub)
            isCircadianAlert && kind == TransitionKind.FAST_DONE ->
                context.getString(R.string.alert_circadian_sunrise_sub)
            kind == TransitionKind.FAST_DONE ->
                context.getString(R.string.alert_subtitle_fast_done)
            else -> context.getString(R.string.alert_subtitle_eat_done)
        }

        NotificationManagerCompat.from(context).cancel(ID_EAT_REMINDER)
        val channelId = channelIdForAlert(settings.alertSoundMode)
        val accentRes = if (kind == TransitionKind.FAST_DONE) R.color.notif_copper else R.color.notif_indigo
        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_stat_fasila)
            .setLargeIcon(getLogoLargeIcon(context))
            .setColor(ContextCompat.getColor(context, accentRes))
            .setContentTitle(if (isTest) "${context.getString(R.string.notif_test_title)} · $title" else title)
            .setContentText(body)
            .setContentIntent(fullScreenPi)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setAutoCancel(true)

        if (fullScreenEnabled || isTest) {
            builder.setFullScreenIntent(fullScreenPi, true)
        }

        if (isCircadianAlert) {
            val openAppPi = openAppPendingIntent(context, 25)
            val restPi = actionBroadcastPi(
                context, 26, NotificationActionReceiver.ACTION_MARK_REST_TODAY,
                sessionId ?: -1L, startMs, targetMs
            )
            builder.addAction(0, context.getString(R.string.action_open_app), openAppPi)
            builder.addAction(0, context.getString(R.string.action_mark_rest_today), restPi)
        } else if (kind == TransitionKind.FAST_DONE) {
            val endPi = actionBroadcastPi(
                context, 21, NotificationActionReceiver.ACTION_END_FAST,
                sessionId ?: -1L, startMs, targetMs
            )
            val extPi = actionBroadcastPi(
                context, 22, NotificationActionReceiver.ACTION_EXTEND_30M,
                sessionId ?: -1L, startMs, targetMs
            )
            builder.addAction(0, context.getString(R.string.action_end_fast), endPi)
            builder.addAction(0, context.getString(R.string.action_extend_dynamic, settings.snoozeMinutes), extPi)
        } else {
            val startPi = actionBroadcastPi(
                context, 23, NotificationActionReceiver.ACTION_START_FAST,
                sessionId ?: -1L, startMs, targetMs
            )
            val extPi = actionBroadcastPi(
                context, 24, NotificationActionReceiver.ACTION_EXTEND_30M,
                sessionId ?: -1L, startMs, targetMs
            )
            builder.addAction(0, context.getString(R.string.action_start_fast), startPi)
            builder.addAction(0, context.getString(R.string.action_delay_dynamic, settings.snoozeMinutes), extPi)
        }

        val posted = try {
            NotificationManagerCompat.from(context).notify(ID_TRANSITION_ALERT, builder.build())
            true
        } catch (_: SecurityException) {
            // İzin runtime'da kaldırıldıysa yoksay
            false
        }

        if (isTest) {
            runCatching { context.startActivity(alertIntent) }
        }
        return posted
    }

    fun showPhaseNotification(context: Context, phase: MetabolicPhase) {
        ensureChannels(context)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val pi = openAppPendingIntent(context, 30)
        val notif = NotificationCompat.Builder(context, CHANNEL_PHASE)
            .setSmallIcon(R.drawable.ic_stat_fasila)
            .setLargeIcon(getLogoLargeIcon(context))
            .setColor(ContextCompat.getColor(context, R.color.notif_indigo))
            .setContentTitle(context.getString(R.string.notif_phase_title, phase.title))
            .setContentText(phase.summary)
            .setContentIntent(pi)
            .setAutoCancel(true)
            .setSilent(true)
            .build()

        try {
            NotificationManagerCompat.from(context).notify(ID_PHASE, notif)
        } catch (_: SecurityException) {
            // İzin yoksa yoksay
        }
    }

    fun showEatEndReminder(context: Context, settings: FasilaSettings) {
        ensureChannels(context)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val pi = openAppPendingIntent(context, 31)
        val notif = NotificationCompat.Builder(context, CHANNEL_EAT_REMINDER)
            .setSmallIcon(R.drawable.ic_stat_fasila)
            .setLargeIcon(getLogoLargeIcon(context))
            .setColor(CHANNEL_LIGHT_COLOR)
            .setContentTitle(context.getString(R.string.notif_eat_reminder_title))
            .setContentText(
                context.getString(R.string.notif_eat_reminder_body, settings.eatEndReminderMinutes)
            )
            .setContentIntent(pi)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setSilent(true)
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(ID_EAT_REMINDER, notif)
        } catch (_: SecurityException) {
            // İzin yoksa yoksay
        }
    }

    fun sendTestFullScreenAlert(context: Context, settings: FasilaSettings) {
        val now = System.currentTimeMillis()
        if (settings.protocol.isCircadian) {
            val sched = SolarCalculator.scheduleAt(
                nowEpochMs = now,
                latitude = settings.latitude,
                longitude = settings.longitude,
                zoneId = ZoneId.systemDefault(),
                sunsetOffsetMin = settings.sunsetOffsetMin,
                sunriseOffsetMin = settings.sunriseOffsetMin
            )
            showTransitionAlert(
                context = context,
                settings = settings,
                kind = TransitionKind.CIRCADIAN_SUNSET,
                protocolId = FastingProtocol.CIRCADIAN.id,
                startMs = sched.todaySunriseMs,
                targetMs = sched.todaySunsetMs,
                cityName = settings.cityName,
                isTest = true
            )
        } else {
            val hours = if (settings.protocol == FastingProtocol.CUSTOM) {
                settings.customFastHours
            } else {
                settings.protocol.defaultFastHours
            }
            showTransitionAlert(
                context = context,
                settings = settings,
                kind = TransitionKind.FAST_DONE,
                protocolId = settings.protocolId,
                startMs = now - hours * 3_600_000L,
                targetMs = now,
                cityName = settings.cityName,
                isTest = true
            )
        }
    }

    fun cancelTransitionAlert(context: Context) {
        NotificationManagerCompat.from(context).cancel(ID_TRANSITION_ALERT)
    }

    private fun openAppPendingIntent(context: Context, requestCode: Int): PendingIntent =
        PendingIntent.getActivity(
            context,
            requestCode,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

    /** "Faz Detayı": uygulamayı Fazlar ve Geçmiş çekmecesi açık halde açar (onNewIntent + derin bağlantı). */
    internal fun phaseDetailPendingIntent(context: Context): PendingIntent =
        PendingIntent.getActivity(
            context,
            15,
            Intent(context, MainActivity::class.java).apply {
                action = Intent.ACTION_VIEW
                data = android.net.Uri.parse("${HomeIntents.DEEP_LINK_SCHEME}://${HomeIntents.DEEP_LINK_PHASES_HOST}")
                putExtra(HomeIntents.EXTRA_OPEN_PHASES, true)
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

    private fun actionBroadcastPi(
        context: Context,
        requestCode: Int,
        action: String,
        sessionId: Long = -1L,
        startMs: Long = 0L,
        targetMs: Long = 0L
    ): PendingIntent {
        val intent = Intent(context, NotificationActionReceiver::class.java).apply {
            this.action = action
            putExtra(AlertScheduler.EXTRA_SESSION_ID, sessionId)
            putExtra(TransitionAlertActivity.EXTRA_START_MS, startMs)
            putExtra(TransitionAlertActivity.EXTRA_TARGET_MS, targetMs)
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
    }
}

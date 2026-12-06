package com.lyldz.fasila.notify

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.lyldz.fasila.MainActivity
import com.lyldz.fasila.R
import com.lyldz.fasila.core.FastingProtocol
import com.lyldz.fasila.core.MetabolicPhase
import com.lyldz.fasila.core.SessionKind
import com.lyldz.fasila.core.SolarCalculator
import com.lyldz.fasila.data.FasilaSettings
import com.lyldz.fasila.data.SessionEntity
import com.lyldz.fasila.ui.Format
import java.time.ZoneId

object Notifier {

    const val CHANNEL_ONGOING = "fasila_ongoing"
    const val CHANNEL_ALERT = "fasila_transition_alert"
    const val CHANNEL_PHASE = "fasila_phases"

    const val ID_ONGOING = 1001
    const val ID_TRANSITION_ALERT = 1002
    const val ID_PHASE = 1003

    fun ensureChannels(context: Context) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

        val ongoing = NotificationChannel(
            CHANNEL_ONGOING,
            context.getString(R.string.chan_ongoing_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            setShowBadge(false)
            enableVibration(false)
            setSound(null, null)
        }

        val alert = NotificationChannel(
            CHANNEL_ALERT,
            context.getString(R.string.chan_alert_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            enableVibration(true)
            setShowBadge(true)
        }

        val phase = NotificationChannel(
            CHANNEL_PHASE,
            context.getString(R.string.chan_phase_name),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            setShowBadge(false)
        }

        nm.createNotificationChannels(listOf(ongoing, alert, phase))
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
        val targetMs = active.startEpochMs + active.targetMinutes * 60_000L
        val openAppPi = PendingIntent.getActivity(
            context,
            10,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val builder = NotificationCompat.Builder(context, CHANNEL_ONGOING)
            .setSmallIcon(R.drawable.ic_stat_fasila)
            .setContentIntent(openAppPi)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)

        if (active.phaseType == SessionKind.FASTING.name) {
            val elapsedMs = (nowMs - active.startEpochMs).coerceAtLeast(0L)
            val phase = MetabolicPhase.atElapsedMs(elapsedMs)
            val title = context.getString(R.string.notif_ongoing_fast_title, proto.title, phase.title)
            val body = if (nowMs >= targetMs) {
                context.getString(
                    R.string.notif_ongoing_overtime_body,
                    Format.compactHmFromMs(nowMs - targetMs)
                )
            } else {
                context.getString(
                    R.string.notif_ongoing_fast_body,
                    Format.compactHmFromMs(targetMs - nowMs),
                    Format.timeOnly(active.startEpochMs, zone)
                )
            }
            val endPi = actionBroadcastPi(context, 11, NotificationActionReceiver.ACTION_END_FAST)
            val extPi = actionBroadcastPi(context, 12, NotificationActionReceiver.ACTION_EXTEND_30M)
            builder
                .setContentTitle(title)
                .setContentText(body)
                .setWhen(active.startEpochMs)
                .setUsesChronometer(true)
                .addAction(0, context.getString(R.string.action_end_fast), endPi)
                .addAction(0, context.getString(R.string.action_extend_30), extPi)
        } else {
            val remainingMs = (targetMs - nowMs).coerceAtLeast(0L)
            val title = context.getString(R.string.notif_ongoing_eat_title, proto.title)
            val body = context.getString(
                R.string.notif_ongoing_eat_body,
                Format.compactHmFromMs(remainingMs),
                Format.timeOnly(targetMs, zone)
            )
            val startPi = actionBroadcastPi(context, 13, NotificationActionReceiver.ACTION_START_FAST)
            val extPi = actionBroadcastPi(context, 14, NotificationActionReceiver.ACTION_EXTEND_30M)
            builder
                .setContentTitle(title)
                .setContentText(body)
                .setWhen(targetMs)
                .setUsesChronometer(targetMs > nowMs)
                .setChronometerCountDown(targetMs > nowMs)
                .addAction(0, context.getString(R.string.action_start_fast), startPi)
                .addAction(0, context.getString(R.string.action_extend_30), extPi)
        }

        try {
            nm.notify(ID_ONGOING, builder.build())
        } catch (_: SecurityException) {
            // İzin runtime'da kaldırıldıysa sessizce yoksay
        }
    }

    fun showTransitionAlert(
        context: Context,
        settings: FasilaSettings,
        kind: TransitionKind,
        protocolId: String,
        startMs: Long,
        targetMs: Long,
        cityName: String,
        isTest: Boolean = false
    ) {
        ensureChannels(context)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            return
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
            putExtra(TransitionAlertActivity.EXTRA_IS_TEST, isTest)
        }
        val fullScreenPi = PendingIntent.getActivity(
            context,
            20,
            alertIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val title = when (kind) {
            TransitionKind.FAST_DONE -> context.getString(R.string.alert_badge_fast_done)
            TransitionKind.EAT_DONE -> context.getString(R.string.alert_badge_eat_done)
            TransitionKind.CIRCADIAN_SUNSET -> context.getString(R.string.alert_badge_circadian)
        }
        val body = when (kind) {
            TransitionKind.FAST_DONE -> context.getString(R.string.alert_subtitle_fast_done)
            TransitionKind.EAT_DONE, TransitionKind.CIRCADIAN_SUNSET ->
                context.getString(R.string.alert_subtitle_eat_done)
        }

        val audio = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val isPhoneNormal = audio?.ringerMode == AudioManager.RINGER_MODE_NORMAL
        val nmSys = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        val inDnd = (nmSys?.currentInterruptionFilter ?: NotificationManager.INTERRUPTION_FILTER_ALL) !=
            NotificationManager.INTERRUPTION_FILTER_ALL
        val silent = !settings.allowSoundInDnd && (!isPhoneNormal || inDnd)

        val builder = NotificationCompat.Builder(context, CHANNEL_ALERT)
            .setSmallIcon(R.drawable.ic_stat_fasila)
            .setContentTitle(if (isTest) "${context.getString(R.string.notif_test_title)} · $title" else title)
            .setContentText(body)
            .setContentIntent(fullScreenPi)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setSilent(silent)

        if (fullScreenEnabled || isTest) {
            builder.setFullScreenIntent(fullScreenPi, true)
        }

        if (kind == TransitionKind.FAST_DONE) {
            val endPi = actionBroadcastPi(context, 21, NotificationActionReceiver.ACTION_END_FAST)
            val extPi = actionBroadcastPi(context, 22, NotificationActionReceiver.ACTION_EXTEND_30M)
            builder.addAction(0, context.getString(R.string.action_end_fast), endPi)
            builder.addAction(0, context.getString(R.string.action_extend_30), extPi)
        } else {
            val startPi = actionBroadcastPi(context, 23, NotificationActionReceiver.ACTION_START_FAST)
            val extPi = actionBroadcastPi(context, 24, NotificationActionReceiver.ACTION_EXTEND_30M)
            builder.addAction(0, context.getString(R.string.action_start_fast), startPi)
            builder.addAction(0, context.getString(R.string.action_delay_30), extPi)
        }

        try {
            NotificationManagerCompat.from(context).notify(ID_TRANSITION_ALERT, builder.build())
        } catch (_: SecurityException) {
            // İzin runtime'da kaldırıldıysa yoksay
        }

        if (isTest) {
            runCatching { context.startActivity(alertIntent) }
        }
    }

    fun showPhaseNotification(context: Context, phase: MetabolicPhase) {
        ensureChannels(context)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val pi = PendingIntent.getActivity(
            context,
            30,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val notif = NotificationCompat.Builder(context, CHANNEL_PHASE)
            .setSmallIcon(R.drawable.ic_stat_fasila)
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

    fun sendTestFullScreenAlert(context: Context, settings: FasilaSettings) {
        val now = System.currentTimeMillis()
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
    }

    fun cancelTransitionAlert(context: Context) {
        NotificationManagerCompat.from(context).cancel(ID_TRANSITION_ALERT)
    }

    private fun actionBroadcastPi(context: Context, requestCode: Int, action: String): PendingIntent {
        val intent = Intent(context, NotificationActionReceiver::class.java).apply {
            this.action = action
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
    }
}

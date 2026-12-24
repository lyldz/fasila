package com.lyldz.fasila.notify

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.Icon
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import com.lyldz.fasila.R
import com.lyldz.fasila.core.LiveSegments

/**
 * Android 16 (API 36) canlı bildirimi: Notification.ProgressStyle + "promoted ongoing".
 * Eski cihazlar bu sınıfa hiç girmez; onlar Notifier içindeki Chronometer/RemoteViews yolunu kullanır.
 *
 * Durum çubuğu çipi: setShortCriticalText statik metindir ve bildirim ancak ~15 dk'da bir yenilendiği için bayatlar;
 * bu yüzden çip canlı sayan chronometer (when + usesChronometer) ile beslenir. Bkz. docs/live-notification.md.
 */
@RequiresApi(36)
internal object LiveProgressNotification {

    private const val EXTRA_REQUEST_PROMOTED_ONGOING = "android.requestPromotedOngoing"

    fun canPromote(context: Context): Boolean {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return false
        return nm.canPostPromotedNotifications()
    }

    class Actions(
        val endFast: PendingIntent?,
        val startFast: PendingIntent?,
        val phaseDetail: PendingIntent
    )

    fun build(
        context: Context,
        channelId: String,
        title: String,
        text: String,
        isFasting: Boolean,
        segments: LiveSegments,
        whenMs: Long,
        countDown: Boolean,
        contentIntent: PendingIntent,
        actions: Actions
    ): Notification {
        val accent = ContextCompat.getColor(context, if (isFasting) R.color.notif_copper else R.color.notif_indigo)
        val n = segments.lengths.size
        val styled = segments.lengths.mapIndexed { i, len ->
            // Parçalar açıktan koyuya: ilerledikçe renk yoğunlaşır.
            val alpha = 140 + (115 * (i + 1) / n)
            Notification.ProgressStyle.Segment(len).setColor(
                Color.argb(alpha.coerceAtMost(255), Color.red(accent), Color.green(accent), Color.blue(accent))
            )
        }
        val style = Notification.ProgressStyle()
            .setStyledByProgress(true)
            .setProgressSegments(styled)
            .setProgress(segments.progress)

        val builder = Notification.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_stat_fasila)
            .setContentTitle(title)
            .setContentText(text)
            .setColor(accent)
            .setContentIntent(contentIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .setShowWhen(true)
            .setWhen(whenMs)
            .setUsesChronometer(true)
            .setChronometerCountDown(countDown)
            .setStyle(style)
            // API 36.0 SDK'sında setRequestPromotedOngoing yok; platformun okuduğu extra anahtarı doğrudan yazılır.
            .addExtras(android.os.Bundle().apply { putBoolean(EXTRA_REQUEST_PROMOTED_ONGOING, canPromote(context)) })

        val icon = Icon.createWithResource(context, R.drawable.ic_stat_fasila)
        actions.endFast?.let {
            builder.addAction(Notification.Action.Builder(icon, context.getString(R.string.action_end_fast), it).build())
        }
        actions.startFast?.let {
            builder.addAction(Notification.Action.Builder(icon, context.getString(R.string.action_start_fast), it).build())
        }
        builder.addAction(
            Notification.Action.Builder(icon, context.getString(R.string.action_phase_detail), actions.phaseDetail).build()
        )
        return builder.build()
    }
}

package com.lyldz.fasila.notify

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.lyldz.fasila.core.FastingProtocol
import com.lyldz.fasila.core.MetabolicPhase
import com.lyldz.fasila.core.SessionKind
import com.lyldz.fasila.core.SolarCalculator
import com.lyldz.fasila.data.FasilaSettings
import com.lyldz.fasila.data.SessionEntity
import java.time.ZoneId

object AlertScheduler {

    private const val REQ_TRANSITION = 2001
    private const val REQ_PHASE = 2002
    private const val PAST_GUARD_MS = 5_000L

    const val ACTION_TRANSITION_ALARM = "com.lyldz.fasila.ACTION_TRANSITION_ALARM"
    const val ACTION_PHASE_ALARM = "com.lyldz.fasila.ACTION_PHASE_ALARM"
    const val EXTRA_PHASE_INDEX = "extra_phase_index"

    fun rescheduleAll(
        context: Context,
        settings: FasilaSettings,
        active: SessionEntity?,
        nowMs: Long = System.currentTimeMillis()
    ) {
        cancel(context, REQ_TRANSITION, ACTION_TRANSITION_ALARM)
        cancel(context, REQ_PHASE, ACTION_PHASE_ALARM)

        if (active != null) {
            val targetMs = active.startEpochMs + active.targetMinutes * 60_000L
            val kind = if (active.phaseType == SessionKind.EATING.name) {
                if (FastingProtocol.fromId(active.protocolId).isCircadian) {
                    TransitionKind.CIRCADIAN_SUNSET.name
                } else {
                    TransitionKind.EAT_DONE.name
                }
            } else {
                TransitionKind.FAST_DONE.name
            }

            if (targetMs > nowMs + PAST_GUARD_MS) {
                val intent = Intent(context, AlarmReceiver::class.java).apply {
                    action = ACTION_TRANSITION_ALARM
                    putExtra(TransitionAlertActivity.EXTRA_KIND, kind)
                    putExtra(TransitionAlertActivity.EXTRA_PROTOCOL, active.protocolId)
                    putExtra(TransitionAlertActivity.EXTRA_START_MS, active.startEpochMs)
                    putExtra(TransitionAlertActivity.EXTRA_TARGET_MS, targetMs)
                    putExtra(TransitionAlertActivity.EXTRA_CITY, settings.cityName)
                }
                scheduleAt(context, REQ_TRANSITION, targetMs, intent, settings.preferExactAlarm)
            }

            if (active.phaseType == SessionKind.FASTING.name && settings.phaseNotificationsEnabled) {
                val elapsedMs = (nowMs - active.startEpochMs).coerceAtLeast(0L)
                val currentPhase = MetabolicPhase.atElapsedMs(elapsedMs)
                val nextPhase = MetabolicPhase.nextPhaseAfter(currentPhase)
                if (nextPhase != null) {
                    val phaseMs = active.startEpochMs + nextPhase.startHour * 3_600_000L
                    if (phaseMs > nowMs + PAST_GUARD_MS) {
                        val phaseIntent = Intent(context, AlarmReceiver::class.java).apply {
                            action = ACTION_PHASE_ALARM
                            putExtra(EXTRA_PHASE_INDEX, nextPhase.index)
                        }
                        scheduleAt(context, REQ_PHASE, phaseMs, phaseIntent, settings.preferExactAlarm)
                    }
                }
            }
        } else if (settings.protocol.isCircadian && settings.fullScreenOnEatEnd) {
            // Boştayken Sirkadiyen seçiliyse bir sonraki gün batımı geçişi için alarm kur.
            val zone = ZoneId.systemDefault()
            val sched = SolarCalculator.scheduleAt(
                nowEpochMs = nowMs,
                latitude = settings.latitude,
                longitude = settings.longitude,
                zoneId = zone,
                sunsetOffsetMin = settings.sunsetOffsetMin,
                sunriseOffsetMin = settings.sunriseOffsetMin
            )
            if (!sched.isCurrentlyFastingWindow && sched.windowEndMs > nowMs + PAST_GUARD_MS) {
                val intent = Intent(context, AlarmReceiver::class.java).apply {
                    action = ACTION_TRANSITION_ALARM
                    putExtra(TransitionAlertActivity.EXTRA_KIND, TransitionKind.CIRCADIAN_SUNSET.name)
                    putExtra(TransitionAlertActivity.EXTRA_PROTOCOL, FastingProtocol.CIRCADIAN.id)
                    putExtra(TransitionAlertActivity.EXTRA_START_MS, sched.windowStartMs)
                    putExtra(TransitionAlertActivity.EXTRA_TARGET_MS, sched.windowEndMs)
                    putExtra(TransitionAlertActivity.EXTRA_CITY, settings.cityName)
                }
                scheduleAt(context, REQ_TRANSITION, sched.windowEndMs, intent, settings.preferExactAlarm)
            }
        }
    }

    private fun scheduleAt(
        context: Context,
        requestCode: Int,
        triggerAtMs: Long,
        intent: Intent,
        preferExact: Boolean
    ) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pi = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val canExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            am.canScheduleExactAlarms()
        } else true

        try {
            if (preferExact && canExact) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pi)
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pi)
            }
        } catch (_: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pi)
        }
    }

    private fun cancel(context: Context, requestCode: Int, action: String) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val intent = Intent(context, AlarmReceiver::class.java).apply { this.action = action }
        val pi = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_NO_CREATE
        ) ?: return
        am.cancel(pi)
        pi.cancel()
    }
}

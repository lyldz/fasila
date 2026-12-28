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
import com.lyldz.fasila.data.targetEpochMs
import java.time.ZoneId

object AlertScheduler {

    private const val REQ_TRANSITION = 2001
    private const val REQ_PHASE = 2002
    private const val REQ_LIVE_TICK = 2003
    private const val REQ_EAT_REMINDER = 2004
    private const val LIVE_TICK_MIN_GUARD_MS = 30_000L
    private const val LIVE_TICK_INTERVAL_MS = 15L * 60_000L

    const val ACTION_TRANSITION_ALARM = "com.lyldz.fasila.ACTION_TRANSITION_ALARM"
    const val ACTION_PHASE_ALARM = "com.lyldz.fasila.ACTION_PHASE_ALARM"
    const val ACTION_LIVE_TICK = "com.lyldz.fasila.ACTION_LIVE_TICK"
    const val ACTION_EAT_REMINDER = "com.lyldz.fasila.ACTION_EAT_REMINDER"
    const val EXTRA_PHASE_INDEX = "extra_phase_index"
    const val EXTRA_SESSION_ID = "extra_session_id"
    const val EXTRA_EAT_REMINDER_TARGET_MS = "extra_eat_reminder_target_ms"

    fun rescheduleAll(
        context: Context,
        settings: FasilaSettings,
        active: SessionEntity?,
        nowMs: Long = System.currentTimeMillis()
    ) {
        cancel(context, REQ_TRANSITION, ACTION_TRANSITION_ALARM)
        cancel(context, REQ_PHASE, ACTION_PHASE_ALARM)
        cancel(context, REQ_LIVE_TICK, ACTION_LIVE_TICK)
        cancel(context, REQ_EAT_REMINDER, ACTION_EAT_REMINDER)

        val liveTickCandidates = mutableListOf<Long>()
        var eatTargetMs: Long? = null
        var eatSessionId: Long = -1L
        var eatStartMs: Long = 0L

        if (active != null) {
            val targetMs = active.targetEpochMs(settings, ZoneId.systemDefault())
            val kind = if (active.phaseType == SessionKind.EATING.name) {
                if (FastingProtocol.fromId(active.protocolId).isCircadian) {
                    TransitionKind.CIRCADIAN_SUNSET.name
                } else {
                    TransitionKind.EAT_DONE.name
                }
            } else {
                TransitionKind.FAST_DONE.name
            }

            if (active.phaseType == SessionKind.EATING.name) {
                eatTargetMs = targetMs
                eatSessionId = active.id
                eatStartMs = active.startEpochMs
            }

            if (targetMs > nowMs) {
                val intent = buildTransitionIntent(
                    context = context,
                    settings = settings,
                    kind = kind,
                    protocolId = active.protocolId,
                    startMs = active.startEpochMs,
                    targetMs = targetMs,
                    sessionId = active.id
                )
                scheduleAt(context, REQ_TRANSITION, targetMs, intent, settings.preferExactAlarm)
            }

            liveTickCandidates.add(nowMs + LIVE_TICK_INTERVAL_MS)
            if (targetMs + 2_000L > nowMs + LIVE_TICK_MIN_GUARD_MS) {
                liveTickCandidates.add(targetMs + 2_000L)
            }

            if (active.phaseType == SessionKind.FASTING.name) {
                val elapsedMs = (nowMs - active.startEpochMs).coerceAtLeast(0L)
                val currentPhase = MetabolicPhase.atElapsedMs(elapsedMs)
                val nextPhase = MetabolicPhase.nextPhaseAfter(currentPhase)
                if (nextPhase != null) {
                    val phaseMs = active.startEpochMs + nextPhase.startHour * 3_600_000L
                    if (phaseMs + 2_000L > nowMs + LIVE_TICK_MIN_GUARD_MS) {
                        liveTickCandidates.add(phaseMs + 2_000L)
                    }
                    if (settings.phaseNotificationsEnabled && phaseMs > nowMs) {
                        val phaseIntent = Intent(context, AlarmReceiver::class.java).apply {
                            action = ACTION_PHASE_ALARM
                            putExtra(EXTRA_SESSION_ID, active.id)
                            putExtra(TransitionAlertActivity.EXTRA_START_MS, active.startEpochMs)
                            putExtra(EXTRA_PHASE_INDEX, nextPhase.index)
                        }
                        scheduleAt(context, REQ_PHASE, phaseMs, phaseIntent, settings.preferExactAlarm)
                    }
                }
            }
        } else if (settings.protocol.isCircadian) {
            val zone = ZoneId.systemDefault()
            val sched = SolarCalculator.scheduleAt(
                nowEpochMs = nowMs,
                latitude = settings.latitude,
                longitude = settings.longitude,
                zoneId = zone,
                sunsetOffsetMin = settings.sunsetOffsetMin,
                sunriseOffsetMin = settings.sunriseOffsetMin
            )
            if (!sched.isCurrentlyFastingWindow && sched.windowEndMs > nowMs) {
                eatTargetMs = sched.windowEndMs
                val intent = buildTransitionIntent(
                    context = context,
                    settings = settings,
                    kind = TransitionKind.CIRCADIAN_SUNSET.name,
                    protocolId = FastingProtocol.CIRCADIAN.id,
                    startMs = sched.windowStartMs,
                    targetMs = sched.windowEndMs,
                    sessionId = -1L
                )
                scheduleAt(context, REQ_TRANSITION, sched.windowEndMs, intent, settings.preferExactAlarm)
            }
            if (settings.circadianSkippedUntilMs > nowMs + LIVE_TICK_MIN_GUARD_MS) {
                liveTickCandidates.add(settings.circadianSkippedUntilMs + 2_000L)
            }
            if (sched.windowEndMs + 2_000L > nowMs + LIVE_TICK_MIN_GUARD_MS) {
                liveTickCandidates.add(sched.windowEndMs + 2_000L)
            }
        }

        val reminderTargetMs = eatTargetMs
        if (settings.eatEndReminderEnabled && reminderTargetMs != null) {
            val triggerMs = reminderTargetMs - settings.eatEndReminderMinutes * 60_000L
            if (triggerMs > nowMs) {
                val reminderIntent = Intent(context, AlarmReceiver::class.java).apply {
                    action = ACTION_EAT_REMINDER
                    putExtra(EXTRA_SESSION_ID, eatSessionId)
                    putExtra(TransitionAlertActivity.EXTRA_START_MS, eatStartMs)
                    putExtra(EXTRA_EAT_REMINDER_TARGET_MS, reminderTargetMs)
                }
                scheduleAt(context, REQ_EAT_REMINDER, triggerMs, reminderIntent, settings.preferExactAlarm)
            }
        }

        val nextTickMs = liveTickCandidates.filter { it > nowMs + LIVE_TICK_MIN_GUARD_MS }.minOrNull()
        if (nextTickMs != null) {
            val tickIntent = Intent(context, AlarmReceiver::class.java).apply {
                action = ACTION_LIVE_TICK
            }
            scheduleAt(context, REQ_LIVE_TICK, nextTickMs, tickIntent, preferExact = false)
        }
    }

    private fun buildTransitionIntent(
        context: Context,
        settings: FasilaSettings,
        kind: String,
        protocolId: String,
        startMs: Long,
        targetMs: Long,
        sessionId: Long
    ): Intent = Intent(context, AlarmReceiver::class.java).apply {
        action = ACTION_TRANSITION_ALARM
        putExtra(EXTRA_SESSION_ID, sessionId)
        putExtra(TransitionAlertActivity.EXTRA_KIND, kind)
        putExtra(TransitionAlertActivity.EXTRA_PROTOCOL, protocolId)
        putExtra(TransitionAlertActivity.EXTRA_START_MS, startMs)
        putExtra(TransitionAlertActivity.EXTRA_TARGET_MS, targetMs)
        putExtra(TransitionAlertActivity.EXTRA_CITY, settings.cityName)
        putExtra(TransitionAlertActivity.EXTRA_LATITUDE, settings.latitude)
        putExtra(TransitionAlertActivity.EXTRA_LONGITUDE, settings.longitude)
        putExtra(TransitionAlertActivity.EXTRA_SUNRISE_OFFSET_MIN, settings.sunriseOffsetMin)
        putExtra(TransitionAlertActivity.EXTRA_SUNSET_OFFSET_MIN, settings.sunsetOffsetMin)
        putExtra(TransitionAlertActivity.EXTRA_AUTO_EATING, settings.autoEatingWindow)
        putExtra(TransitionAlertActivity.EXTRA_SNOOZE_MIN, settings.snoozeMinutes)
        putExtra(TransitionAlertActivity.EXTRA_KEEP_SCREEN_SEC, settings.fullScreenKeepScreenSec)
        putExtra(TransitionAlertActivity.EXTRA_AUTO_CLOSE_MIN, settings.fullScreenAutoCloseMin)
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

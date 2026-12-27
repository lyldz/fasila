package com.lyldz.fasila.notify

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.lyldz.fasila.FasilaApp
import com.lyldz.fasila.core.FastingProtocol
import com.lyldz.fasila.core.MetabolicPhase
import com.lyldz.fasila.core.SessionKind
import com.lyldz.fasila.data.FasilaDatabase
import com.lyldz.fasila.data.FasilaRepository
import com.lyldz.fasila.data.SessionEntity
import com.lyldz.fasila.data.SettingsStore
import com.lyldz.fasila.data.targetEpochMs
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        val action = intent.action
        val kindRaw = intent.getStringExtra(TransitionAlertActivity.EXTRA_KIND)
        val protoRaw = intent.getStringExtra(TransitionAlertActivity.EXTRA_PROTOCOL)
        val startMs = intent.getLongExtra(TransitionAlertActivity.EXTRA_START_MS, 0L)
        val targetMs = intent.getLongExtra(TransitionAlertActivity.EXTRA_TARGET_MS, 0L)
        val city = intent.getStringExtra(TransitionAlertActivity.EXTRA_CITY)
        val phaseIndex = intent.getIntExtra(AlertScheduler.EXTRA_PHASE_INDEX, -1)
        val sessionId = intent.getLongExtra(AlertScheduler.EXTRA_SESSION_ID, -1L)

        FasilaApp.appScope.launch {
            try {
                val appCtx = context.applicationContext
                val settingsStore = SettingsStore(appCtx)
                val settings = settingsStore.current()
                val dao = FasilaDatabase.get(appCtx).dao()
                val repo = FasilaRepository(dao, settingsStore)

                when (action) {
                    AlertScheduler.ACTION_TRANSITION_ALARM -> {
                        val kind = TransitionKind.fromName(kindRaw)
                        val nowMs = System.currentTimeMillis()
                        val todayEpoch = Instant.ofEpochMilli(nowMs).atZone(ZoneId.systemDefault())
                            .toLocalDate().toEpochDay()
                        val isRestToday = dao.isRestDay(todayEpoch)

                        if (settings.protocol.isCircadian) {
                            repo.syncCircadianState(nowMs)
                        }
                        val skipSunsetOnRest = settings.protocol.isCircadian &&
                            isRestToday &&
                            kind == TransitionKind.CIRCADIAN_SUNSET

                        if (!skipSunsetOnRest) {
                            Notifier.showTransitionAlert(
                                context = appCtx,
                                settings = settingsStore.current(),
                                kind = kind,
                                protocolId = FastingProtocol.fromId(protoRaw).id,
                                startMs = startMs.takeIf { it > 0L } ?: nowMs,
                                targetMs = targetMs.takeIf { it > 0L } ?: nowMs,
                                cityName = city ?: settings.cityName
                            )
                        }
                        FasilaApp.syncSystemSurfacesNow(appCtx)
                    }
                    AlertScheduler.ACTION_PHASE_ALARM -> {
                        val active = dao.getActiveSession()
                        if (settings.phaseNotificationsEnabled && active != null &&
                            active.id == sessionId && active.startEpochMs == startMs &&
                            active.phaseType == SessionKind.FASTING.name
                        ) {
                            val phase = MetabolicPhase.atElapsedMs(System.currentTimeMillis() - startMs)
                            if (phase.index == phaseIndex) {
                                Notifier.showPhaseNotification(appCtx, phase)
                            }
                        }
                        FasilaApp.syncSystemSurfacesNow(appCtx)
                    }
                    AlertScheduler.ACTION_EAT_REMINDER -> {
                        val nowMs = System.currentTimeMillis()
                        if (settings.protocol.isCircadian) {
                            repo.syncCircadianState(nowMs)
                        }
                        val currentSettings = settingsStore.current()
                        val active = dao.getActiveSession()
                        val targetMs = intent.getLongExtra(AlertScheduler.EXTRA_EAT_REMINDER_TARGET_MS, 0L)
                        val zone = ZoneId.systemDefault()
                        if (currentSettings.eatEndReminderEnabled &&
                            active != null &&
                            active.phaseType == SessionKind.EATING.name &&
                            targetMs > nowMs &&
                            active.targetEpochMs(currentSettings, zone) == targetMs
                        ) {
                            Notifier.showEatEndReminder(appCtx, currentSettings)
                        }
                        FasilaApp.syncSystemSurfacesNow(appCtx)
                    }
                    AlertScheduler.ACTION_LIVE_TICK -> {
                        FasilaApp.syncSystemSurfacesNow(appCtx)
                    }
                }
            } catch (e: Exception) {
                // Yakalanmayan istisna süreci çökertmesin; hatayı görünür kıl.
                android.util.Log.e("FasilaReceiver", "alıcı işi başarısız", e)
            } finally {
                pending.finish()
            }
        }
    }
}

class NotificationActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action !in ALLOWED_ACTIONS) return
        val pending = goAsync()

        FasilaApp.appScope.launch {
            try {
                val appCtx = context.applicationContext
                val settingsStore = SettingsStore(appCtx)
                val settings = settingsStore.current()
                val repo = FasilaRepository(FasilaDatabase.get(appCtx).dao(), settingsStore)
                when (action) {
                    ACTION_END_FAST -> {
                        repo.endActiveFast(System.currentTimeMillis(), null, null, SessionEntity.SOURCE_NOTIFICATION)
                        Notifier.cancelTransitionAlert(appCtx)
                    }
                    ACTION_START_FAST -> {
                        if (!settings.protocol.isCircadian) {
                            repo.startFast(System.currentTimeMillis(), SessionEntity.SOURCE_NOTIFICATION)
                        }
                        Notifier.cancelTransitionAlert(appCtx)
                    }
                    ACTION_EXTEND_30M -> {
                        if (!settings.protocol.isCircadian) {
                            repo.extendActiveTarget(settings.snoozeMinutes)
                        }
                        Notifier.cancelTransitionAlert(appCtx)
                    }
                    ACTION_MARK_REST_TODAY -> {
                        val todayEpoch = Instant.ofEpochMilli(System.currentTimeMillis())
                            .atZone(ZoneId.systemDefault())
                            .toLocalDate()
                            .toEpochDay()
                        repo.toggleRestDay(todayEpoch, isRest = true)
                        Notifier.cancelTransitionAlert(appCtx)
                    }
                }
                FasilaApp.syncSystemSurfacesNow(appCtx)
            } catch (e: Exception) {
                // Yakalanmayan istisna süreci çökertmesin; hatayı görünür kıl.
                android.util.Log.e("FasilaReceiver", "alıcı işi başarısız", e)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_END_FAST = "com.lyldz.fasila.ACTION_END_FAST"
        const val ACTION_START_FAST = "com.lyldz.fasila.ACTION_START_FAST"
        const val ACTION_EXTEND_30M = "com.lyldz.fasila.ACTION_EXTEND_30M"
        const val ACTION_MARK_REST_TODAY = "com.lyldz.fasila.ACTION_MARK_REST_TODAY"

        private val ALLOWED_ACTIONS = setOf(
            ACTION_END_FAST,
            ACTION_START_FAST,
            ACTION_EXTEND_30M,
            ACTION_MARK_REST_TODAY
        )
    }
}

class SystemEventsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action !in ALLOWED_SYSTEM_ACTIONS) return
        val pending = goAsync()

        FasilaApp.appScope.launch {
            try {
                FasilaApp.syncSystemSurfacesNow(context.applicationContext)
            } catch (e: Exception) {
                // Yakalanmayan istisna süreci çökertmesin; hatayı görünür kıl.
                android.util.Log.e("FasilaReceiver", "alıcı işi başarısız", e)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        private val ALLOWED_SYSTEM_ACTIONS = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_DATE_CHANGED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            // The system sends this broadcast when exact alarm access is granted.
            ACTION_EXACT_ALARM_PERMISSION_STATE_CHANGED
        )

        /** AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED (API 31+) */
        const val ACTION_EXACT_ALARM_PERMISSION_STATE_CHANGED =
            "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED"
    }
}

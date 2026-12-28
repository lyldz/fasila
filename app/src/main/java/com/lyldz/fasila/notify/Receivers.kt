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
import kotlin.math.abs

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        FasilaApp.appScope.launch {
            try {
                handle(context, intent)
            } catch (e: Exception) {
                // Yakalanmayan istisna süreci çökertmesin; hatayı görünür kıl.
                android.util.Log.e("FasilaReceiver", "alıcı işi başarısız", e)
            } finally {
                pending.finish()
            }
        }
    }

    internal suspend fun handle(context: Context, intent: Intent) {
        val action = intent.action
        val kindRaw = intent.getStringExtra(TransitionAlertActivity.EXTRA_KIND)
        val protoRaw = intent.getStringExtra(TransitionAlertActivity.EXTRA_PROTOCOL)
        val startMs = intent.getLongExtra(TransitionAlertActivity.EXTRA_START_MS, 0L)
        val targetMs = intent.getLongExtra(TransitionAlertActivity.EXTRA_TARGET_MS, 0L)
        val city = intent.getStringExtra(TransitionAlertActivity.EXTRA_CITY)
        val phaseIndex = intent.getIntExtra(AlertScheduler.EXTRA_PHASE_INDEX, -1)
        val sessionId = intent.getLongExtra(AlertScheduler.EXTRA_SESSION_ID, -1L)

        val appCtx = context.applicationContext
        val settingsStore = SettingsStore(appCtx)
        val settings = settingsStore.current()
        val dao = FasilaDatabase.get(appCtx).dao()
        val repo = FasilaRepository(dao, settingsStore)

        when (action) {
            AlertScheduler.ACTION_TRANSITION_ALARM -> {
                // syncSystemSurfacesNow/maybeShowMissedAlert ile aynı kilit altında aktif oturumu
                // okuyup uyarıyı göster ve işareti yaz; eşzamanlı sync çift geçiş uyarısı üretemez.
                FasilaApp.withSurfaceSyncLock {
                    val kind = TransitionKind.fromName(kindRaw)
                    val nowMs = System.currentTimeMillis()
                    val zone = ZoneId.systemDefault()
                    // Kilit beklerken değişmiş olabilecek ayarları kilidin içinde taze oku.
                    var lockedSettings = settingsStore.current()
                    val activeBefore = dao.getActiveSession()
                    // Y-05: Uyarıyı göstermeden önce alarmın hâlâ aynı aktif oturuma ve hedefe ait
                    // olduğunu doğrula. Bayat/hayalet alarmda uyarı gösterilmez, yalnızca yüzeyler tazelenir.
                    val sessionMatches = sessionId <= 0L || activeBefore?.id == sessionId
                    val expectedTargetMs = activeBefore?.targetEpochMs(lockedSettings, zone)
                    val targetMatches = activeBefore != null &&
                        targetMs > 0L &&
                        expectedTargetMs != null &&
                        abs(expectedTargetMs - targetMs) <= 2_000L
                    if (!sessionMatches || !targetMatches) {
                        if (lockedSettings.protocol.isCircadian) {
                            repo.syncCircadianState(nowMs, zone)
                        }
                        return@withSurfaceSyncLock
                    }
                    val verifiedActive = activeBefore ?: return@withSurfaceSyncLock

                    // Doğrulama sync'ten önce yapıldı; şimdi sirkadiyen geçişi işle, sonra göster.
                    if (lockedSettings.protocol.isCircadian) {
                        repo.syncCircadianState(nowMs, zone)
                    }
                    lockedSettings = settingsStore.current()
                    val todayEpoch = Instant.ofEpochMilli(nowMs).atZone(zone)
                        .toLocalDate().toEpochDay()
                    val isRestToday = dao.isRestDay(todayEpoch)
                    val skipSunsetOnRest = lockedSettings.protocol.isCircadian &&
                        isRestToday &&
                        kind == TransitionKind.CIRCADIAN_SUNSET
                    val skipFastingAlert = lockedSettings.protocol.isCircadian &&
                        kind == TransitionKind.FAST_DONE &&
                        nowMs < lockedSettings.circadianSkippedUntilMs
                    // syncSystemSurfacesNow/maybeShowMissedAlert aynı oturum+hedef için uyarıyı
                    // zaten gösterdiyse (ters sıralama) ikinci kez gösterme.
                    val alreadyAlerted = kind != TransitionKind.CIRCADIAN_SUNSET &&
                        lockedSettings.lastAlertedSessionId == verifiedActive.id &&
                        lockedSettings.lastAlertedTargetMs == targetMs

                    var shown = false
                    if (!skipSunsetOnRest && !skipFastingAlert && !alreadyAlerted) {
                        shown = Notifier.showTransitionAlert(
                            context = appCtx,
                            settings = lockedSettings,
                            kind = kind,
                            protocolId = FastingProtocol.fromId(protoRaw).id,
                            startMs = startMs.takeIf { it > 0L } ?: nowMs,
                            targetMs = targetMs.takeIf { it > 0L } ?: nowMs,
                            cityName = city ?: lockedSettings.cityName,
                            sessionId = verifiedActive.id
                        )
                    }
                    // Y-06: Normal alarm da uyarıyı gösterdiyse işaretle; tekrarlı kaçırılan uyarı çıkmaz.
                    // CIRCADIAN_SUNSET (yeme oturumu) işaretlemeyi ezmez; aksi hâlde aynı receiver'ın
                    // sonundaki maybeShowMissedAlert sabah orucu (FAST_DONE) için tekrar uyarı gösterir.
                    if (shown && kind != TransitionKind.CIRCADIAN_SUNSET) {
                        settingsStore.update {
                            it.copy(
                                lastAlertedSessionId = verifiedActive.id,
                                lastAlertedTargetMs = targetMs
                            )
                        }
                    }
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
                val reminderTargetMs = intent.getLongExtra(AlertScheduler.EXTRA_EAT_REMINDER_TARGET_MS, 0L)
                val zone = ZoneId.systemDefault()
                if (currentSettings.eatEndReminderEnabled &&
                    active != null &&
                    active.phaseType == SessionKind.EATING.name &&
                    reminderTargetMs > nowMs &&
                    active.targetEpochMs(currentSettings, zone) == reminderTargetMs
                ) {
                    Notifier.showEatEndReminder(appCtx, currentSettings)
                }
                FasilaApp.syncSystemSurfacesNow(appCtx)
            }
            AlertScheduler.ACTION_LIVE_TICK -> {
                FasilaApp.syncSystemSurfacesNow(appCtx)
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
                handle(context, intent)
            } catch (e: Exception) {
                // Yakalanmayan istisna süreci çökertmesin; hatayı görünür kıl.
                android.util.Log.e("FasilaReceiver", "alıcı işi başarısız", e)
            } finally {
                pending.finish()
            }
        }
    }

    internal suspend fun handle(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action !in ALLOWED_ACTIONS) return
        val sessionId = intent.getLongExtra(AlertScheduler.EXTRA_SESSION_ID, 0L)
        val targetMs = intent.getLongExtra(TransitionAlertActivity.EXTRA_TARGET_MS, 0L)

        val appCtx = context.applicationContext
        val settingsStore = SettingsStore(appCtx)
        val settings = settingsStore.current()
        val dao = FasilaDatabase.get(appCtx).dao()
        val repo = FasilaRepository(dao, settingsStore)
        val active = dao.getActiveSession()
        val zone = ZoneId.systemDefault()
        when (action) {
            ACTION_END_FAST -> {
                // Y-05: Bayat aksiyon yeni/başka oturumu bitirmemeli; yalnızca eşleşen aktif oruç.
                if (active != null &&
                    active.phaseType == SessionKind.FASTING.name &&
                    sessionMatches(active, sessionId, targetMs, settings, zone)
                ) {
                    repo.endActiveFast(
                        System.currentTimeMillis(), null, null, SessionEntity.SOURCE_NOTIFICATION
                    )
                }
            }
            ACTION_START_FAST -> {
                // Y-02: Aktif oturum sirkadiyen-dışı ise (ayarlar sirkadiyen olsa bile) başlatmaya izin ver.
                val allowed = when {
                    sessionId > 0L ->
                        active != null &&
                            active.id == sessionId &&
                            !FastingProtocol.fromId(active.protocolId).isCircadian
                    targetMs > 0L -> if (active != null) {
                        sessionMatches(active, sessionId, targetMs, settings, zone) &&
                            !FastingProtocol.fromId(active.protocolId).isCircadian
                    } else {
                        !settings.protocol.isCircadian
                    }
                    else -> if (active != null) {
                        !FastingProtocol.fromId(active.protocolId).isCircadian
                    } else {
                        !settings.protocol.isCircadian
                    }
                }
                if (allowed) {
                    repo.startFast(System.currentTimeMillis(), SessionEntity.SOURCE_NOTIFICATION)
                }
            }
            ACTION_EXTEND_30M -> {
                // Y-02: Yalnızca eşleşen ve sirkadiyen-dışı aktif oturumun hedefi uzatılır.
                if (active != null &&
                    sessionMatches(active, sessionId, targetMs, settings, zone) &&
                    !FastingProtocol.fromId(active.protocolId).isCircadian
                ) {
                    repo.extendActiveTarget(settings.snoozeMinutes)
                }
            }
            ACTION_MARK_REST_TODAY -> {
                // Sirkadiyen gün batımından sonra sync yeni FASTING oturumu açmış olabilir; bu yüzden
                // oturum kimliği değişse bile başlangıç = alarm hedefi eşleşmesi kabul edilir.
                val mismatch = sessionId > 0L &&
                    active?.id != sessionId &&
                    active?.startEpochMs != targetMs
                if (!mismatch) {
                    val todayEpoch = Instant.ofEpochMilli(System.currentTimeMillis())
                        .atZone(ZoneId.systemDefault())
                        .toLocalDate()
                        .toEpochDay()
                    repo.toggleRestDay(todayEpoch, isRest = true)
                }
            }
        }
        Notifier.cancelTransitionAlert(appCtx)
        FasilaApp.syncSystemSurfacesNow(appCtx)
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

        /**
         * Aksiyon intent'inin hâlâ aynı oturuma/hedefe ait olduğunu doğrular. Yeni intent'ler
         * `sessionId > 0` taşır; eski intent'lerde `sessionId = 0` olup `targetMs > 0` ise hedef
         * eşleşmesine bakılır; ikisi de yoksa eski davranış korunur.
         */
        private fun sessionMatches(
            active: SessionEntity,
            sessionId: Long,
            targetMs: Long,
            settings: com.lyldz.fasila.data.FasilaSettings,
            zone: ZoneId
        ): Boolean = when {
            sessionId > 0L -> active.id == sessionId
            targetMs > 0L -> abs(active.targetEpochMs(settings, zone) - targetMs) <= 2_000L
            else -> true
        }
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

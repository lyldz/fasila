package com.lyldz.fasila

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lyldz.fasila.core.FastingProtocol
import com.lyldz.fasila.core.SessionKind
import com.lyldz.fasila.core.SolarCalculator
import com.lyldz.fasila.data.FasilaDatabase
import com.lyldz.fasila.data.FasilaRepository
import com.lyldz.fasila.data.RestDayEntity
import com.lyldz.fasila.data.SessionEntity
import com.lyldz.fasila.data.SettingsStore
import com.lyldz.fasila.data.targetEpochMs
import com.lyldz.fasila.notify.AlarmReceiver
import com.lyldz.fasila.notify.AlertScheduler
import com.lyldz.fasila.notify.NotificationActionReceiver
import com.lyldz.fasila.notify.Notifier
import com.lyldz.fasila.notify.TransitionAlertActivity
import com.lyldz.fasila.notify.TransitionKind
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.ZoneId

/** Y-05/Y-06/Y-02: uyarı oturum güvenliği, bayat aksiyonlar, kaçırılan uyarı ve marker davranışı. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = Application::class)
class AlertSessionSecurityTest {

    private lateinit var context: Context
    private lateinit var db: FasilaDatabase
    private lateinit var store: SettingsStore
    private lateinit var repo: FasilaRepository
    private lateinit var nm: NotificationManager
    private val zone: ZoneId = ZoneId.of("Europe/Istanbul")
    private val lat = 39.9334
    private val lon = 32.8597
    private val hourMs = 3_600_000L

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = FasilaDatabase.get(context)
        nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        runBlocking {
            db.dao().clearSessions()
            db.dao().clearRestDays()
            SettingsStore(context).resetToDefaults(keepOnboarded = false)
        }
        store = SettingsStore(context)
        repo = FasilaRepository(db.dao(), store)
        nm.cancelAll()
        shadowOf(context as Application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        runBlocking {
            store.update {
                it.copy(
                    onboarded = true,
                    protocolId = FastingProtocol.P16_8.id,
                    cityName = "Ankara",
                    latitude = lat,
                    longitude = lon,
                    sunsetOffsetMin = 0,
                    sunriseOffsetMin = 0,
                    circadianSkippedUntilMs = 0L,
                    lastAlertedSessionId = -1L,
                    lastAlertedTargetMs = 0L
                )
            }
        }
    }

    @After
    fun teardown() {
        nm.cancelAll()
        runBlocking {
            db.dao().clearSessions()
            db.dao().clearRestDays()
            store.resetToDefaults(keepOnboarded = false)
        }
    }

    private fun transitionAlert(): Notification? =
        shadowOf(nm).activeNotifications
            .firstOrNull { it.id == Notifier.ID_TRANSITION_ALERT }
            ?.notification

    private fun transitionAlertTitle(): String? =
        transitionAlert()?.extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString()

    private fun transitionVisible(): Boolean = transitionAlert() != null

    private fun transitionAlarmIntent(
        kind: TransitionKind,
        sessionId: Long,
        startMs: Long,
        targetMs: Long,
        protocolId: String
    ): Intent =
        Intent(context, AlarmReceiver::class.java).apply {
            action = AlertScheduler.ACTION_TRANSITION_ALARM
            putExtra(AlertScheduler.EXTRA_SESSION_ID, sessionId)
            putExtra(TransitionAlertActivity.EXTRA_KIND, kind.name)
            putExtra(TransitionAlertActivity.EXTRA_PROTOCOL, protocolId)
            putExtra(TransitionAlertActivity.EXTRA_START_MS, startMs)
            putExtra(TransitionAlertActivity.EXTRA_TARGET_MS, targetMs)
            putExtra(TransitionAlertActivity.EXTRA_CITY, "Ankara")
        }

    private fun actionIntent(action: String, sessionId: Long, targetMs: Long): Intent =
        Intent(context, NotificationActionReceiver::class.java).apply {
            this.action = action
            putExtra(AlertScheduler.EXTRA_SESSION_ID, sessionId)
            putExtra(TransitionAlertActivity.EXTRA_TARGET_MS, targetMs)
        }

    // --- Y-05: bayat/hayalet alarm ---

    @Test
    fun staleTransitionAlarmIsIgnoredAndNotMarked() = runBlocking {
        val now = System.currentTimeMillis()
        val fast = repo.startFast(now - 2 * hourMs, zoneId = zone)
        val target = fast.targetEpochMs(store.current(), zone)

        // Yanlış oturum kimliği
        AlarmReceiver().handle(
            context,
            transitionAlarmIntent(
                TransitionKind.FAST_DONE, fast.id + 999, fast.startEpochMs, target, fast.protocolId
            )
        )
        assertFalse(transitionVisible())
        assertEquals(fast, repo.getActiveSession())
        assertEquals(-1L, store.current().lastAlertedSessionId)

        // Eşleşen oturum ama bayat hedef (tolerans ~2 sn dışında)
        AlarmReceiver().handle(
            context,
            transitionAlarmIntent(
                TransitionKind.FAST_DONE, fast.id, fast.startEpochMs, target - 60_000L, fast.protocolId
            )
        )
        assertFalse(transitionVisible())
        assertEquals(fast, repo.getActiveSession())
        assertEquals(-1L, store.current().lastAlertedSessionId)
    }

    @Test
    fun validTransitionAlarmShowsOnceAndSyncDoesNotDuplicate() = runBlocking {
        val now = System.currentTimeMillis()
        // Hedefi 1 saat önce geçmiş 16:8 orucu (boot/gecikme senaryosu).
        val fast = repo.startFast(now - 17 * hourMs, zoneId = zone)
        val target = fast.targetEpochMs(store.current(), zone)
        assertTrue(target in (now - 12 * hourMs)..now)

        AlarmReceiver().handle(
            context,
            transitionAlarmIntent(
                TransitionKind.FAST_DONE, fast.id, fast.startEpochMs, target, fast.protocolId
            )
        )
        assertTrue(transitionVisible())
        assertTrue(transitionAlertTitle()!!.contains(context.getString(R.string.alert_badge_fast_done)))
        assertEquals(fast.id, store.current().lastAlertedSessionId)
        assertEquals(target, store.current().lastAlertedTargetMs)

        // Alarm sonrası yüzey senkronu aynı uyarıyı tekrar göstermez.
        Notifier.cancelTransitionAlert(context)
        FasilaApp.syncSystemSurfacesNow(context)
        assertFalse(transitionVisible())
        assertEquals(fast.id, store.current().lastAlertedSessionId)
    }

    // --- Y-06: kaçırılan uyarı ---

    @Test
    fun bootMissedAlertShowsOnceForPastNonCircadianTarget() = runBlocking {
        val now = System.currentTimeMillis()
        val fast = repo.startFast(now - 17 * hourMs, zoneId = zone)
        val target = fast.targetEpochMs(store.current(), zone)
        assertTrue(target in (now - 12 * hourMs)..now)

        FasilaApp.syncSystemSurfacesNow(context)
        assertTrue(transitionVisible())
        assertTrue(transitionAlertTitle()!!.contains(context.getString(R.string.alert_badge_fast_done)))
        assertEquals(fast.id, store.current().lastAlertedSessionId)
        assertEquals(target, store.current().lastAlertedTargetMs)

        Notifier.cancelTransitionAlert(context)
        FasilaApp.syncSystemSurfacesNow(context)
        assertFalse(transitionVisible())
        assertEquals(fast.id, store.current().lastAlertedSessionId)
    }

    @Test
    fun missedAlertIsSuppressedOnCircadianRestDay() = runBlocking {
        store.update { it.copy(protocolId = FastingProtocol.CIRCADIAN.id) }
        val now = System.currentTimeMillis()
        val todayEpoch = Instant.ofEpochMilli(now).atZone(zone).toLocalDate().toEpochDay()
        db.dao().upsertRestDay(RestDayEntity(epochDay = todayEpoch, note = null, createdAtMs = now))
        val eating = SessionEntity(
            startEpochMs = now - 10 * hourMs,
            targetMinutes = 60,
            protocolId = FastingProtocol.CIRCADIAN.id,
            phaseType = SessionKind.EATING.name
        )
        val activeId = db.dao().upsertSession(eating)
        val active = db.dao().getSessionById(activeId)

        FasilaApp.maybeShowMissedAlert(
            context, store, db.dao(), store.current(), active, nowMs = now
        )
        assertFalse(transitionVisible())
        assertEquals(-1L, store.current().lastAlertedSessionId)
    }

    @Test
    fun circadianSunsetAlertDoesNotOverwriteMorningFastMarker() = runBlocking {
        store.update { it.copy(protocolId = FastingProtocol.CIRCADIAN.id) }
        val now = System.currentTimeMillis()
        val sched = SolarCalculator.scheduleAt(now, lat, lon, zone)
        val activeKind = if (sched.isCurrentlyFastingWindow) SessionKind.FASTING else SessionKind.EATING
        val activeId = db.dao().upsertSession(
            SessionEntity(
                startEpochMs = sched.windowStartMs,
                targetMinutes = ((sched.windowEndMs - sched.windowStartMs) / 60_000L).toInt().coerceIn(60, 24 * 60),
                protocolId = FastingProtocol.CIRCADIAN.id,
                phaseType = activeKind.name
            )
        )
        val active = checkNotNull(db.dao().getSessionById(activeId))
        val target = active.targetEpochMs(store.current(), zone)

        // Sabah orucu tamamlandı ve uyarısı gösterildi (marker sabah orucuna ait).
        val morningEnd = now - hourMs
        val morningId = db.dao().upsertSession(
            SessionEntity(
                startEpochMs = morningEnd - 8 * hourMs,
                endEpochMs = morningEnd,
                targetMinutes = 8 * 60,
                protocolId = FastingProtocol.CIRCADIAN.id,
                phaseType = SessionKind.FASTING.name,
                completedTarget = true
            )
        )
        store.update { it.copy(lastAlertedSessionId = morningId, lastAlertedTargetMs = morningEnd) }

        // Gün batımı (CIRCADIAN_SUNSET) uyarısı: marker sabah orucununki olarak kalmalı.
        AlarmReceiver().handle(
            context,
            transitionAlarmIntent(
                TransitionKind.CIRCADIAN_SUNSET, activeId, active.startEpochMs, target, active.protocolId
            )
        )
        assertTrue(transitionVisible())
        assertTrue(transitionAlertTitle()!!.contains(context.getString(R.string.alert_badge_circadian)))
        assertEquals(morningId, store.current().lastAlertedSessionId)
        assertEquals(morningEnd, store.current().lastAlertedTargetMs)

        // Alıcının sonundaki sync (maybeShowMissedAlert) sabah orucu için FAST_DONE'u tekrar göstermez.
        assertTrue(
            "Gün batımı uyarısı FAST_DONE ile ezilmemeli",
            transitionAlertTitle()!!.contains(context.getString(R.string.alert_badge_circadian))
        )
        assertEquals(morningId, store.current().lastAlertedSessionId)
    }

    // --- Y-05: bayat bildirim aksiyonları ---

    @Test
    fun staleEndFastAndExtendActionsDoNotAffectNewSession() = runBlocking {
        val now = System.currentTimeMillis()
        val oldFast = repo.startFast(now - 5 * hourMs, zoneId = zone)
        val oldTarget = oldFast.targetEpochMs(store.current(), zone)
        repo.endActiveFast(now - 4 * hourMs, zoneId = zone) // otomatik yeme açılır
        val newFast = repo.startFast(now - 3 * hourMs, zoneId = zone)
        val newTarget = newFast.targetEpochMs(store.current(), zone)

        // Bayat (eski oturuma ait) Bitir ve Uzat yeni orucu değiştirmemeli.
        NotificationActionReceiver().handle(
            context, actionIntent(NotificationActionReceiver.ACTION_END_FAST, oldFast.id, oldTarget)
        )
        assertEquals(newFast, repo.getActiveSession())

        NotificationActionReceiver().handle(
            context, actionIntent(NotificationActionReceiver.ACTION_EXTEND_30M, oldFast.id, oldTarget)
        )
        val afterStale = checkNotNull(repo.getActiveSession())
        assertEquals(newFast.id, afterStale.id)
        assertEquals(newFast.targetMinutes, afterStale.targetMinutes)

        // Hedefi geçersiz kılan eski intent (sessionId=0, targetMs uyuşmuyor) da no-op.
        NotificationActionReceiver().handle(
            context,
            actionIntent(NotificationActionReceiver.ACTION_EXTEND_30M, 0L, oldTarget)
        )
        assertEquals(newFast.targetMinutes, repo.getActiveSession()!!.targetMinutes)

        // Eşleşen aksiyon yeni orucu uzatır.
        NotificationActionReceiver().handle(
            context, actionIntent(NotificationActionReceiver.ACTION_EXTEND_30M, newFast.id, newTarget)
        )
        assertEquals(
            newFast.targetMinutes + 30,
            repo.getActiveSession()!!.targetMinutes
        )

        // Eşleşen Bitir yalnızca yeni orucu bitirir.
        NotificationActionReceiver().handle(
            context, actionIntent(NotificationActionReceiver.ACTION_END_FAST, newFast.id, newTarget)
        )
        val finishedNew = checkNotNull(db.dao().getSessionById(newFast.id))
        assertNotNull(finishedNew.endEpochMs)
        assertEquals(SessionKind.EATING.name, repo.getActiveSession()!!.phaseType)
    }

    @Test
    fun startFastActionWorksOnActiveNonCircadianEatingWhenSettingsCircadian() = runBlocking {
        val now = System.currentTimeMillis()
        repo.startFast(now - 5 * hourMs, zoneId = zone)
        repo.endActiveFast(now - 4 * hourMs, zoneId = zone) // P16_8 otomatik yeme
        val eating = checkNotNull(repo.getActiveSession())
        assertEquals(SessionKind.EATING.name, eating.phaseType)
        assertNull(eating.endEpochMs)
        // Y-02: ayarlar sirkadiyen, aktif oturum hâlâ sirkadiyen-dışı (sonraki oruca uygula).
        store.update { it.copy(protocolId = FastingProtocol.CIRCADIAN.id) }
        val target = eating.targetEpochMs(store.current(), zone)

        // Yanlış oturum kimliğiyle gelen Başlat no-op; eski yeme oturumu korunur.
        NotificationActionReceiver().handle(
            context, actionIntent(NotificationActionReceiver.ACTION_START_FAST, eating.id + 500, target)
        )
        val stillEating = checkNotNull(db.dao().getSessionById(eating.id))
        assertNull(stillEating.endEpochMs)

        // Eşleşen Başlat, aktif sirkadiyen-dışı yeme oturumunda çalışmalı (Y-02 kilidi açılır).
        NotificationActionReceiver().handle(
            context, actionIntent(NotificationActionReceiver.ACTION_START_FAST, eating.id, target)
        )
        val endedEating = checkNotNull(db.dao().getSessionById(eating.id))
        assertNotNull(endedEating.endEpochMs)
        assertTrue(
            db.dao().getAllSessions().any { it.source == SessionEntity.SOURCE_NOTIFICATION }
        )
    }

    @Test
    fun markRestTodayAcceptsSessionShiftedToTargetStart() = runBlocking {
        val now = System.currentTimeMillis()
        repo.startFast(now - 10 * hourMs, zoneId = zone)
        val active = checkNotNull(repo.getActiveSession())
        val todayEpoch = Instant.ofEpochMilli(now).atZone(zone).toLocalDate().toEpochDay()

        // Bayat: ne kimlik ne başlangıç eşleşiyor -> mola eklenmez.
        NotificationActionReceiver().handle(
            context,
            actionIntent(
                NotificationActionReceiver.ACTION_MARK_REST_TODAY,
                active.id + 999,
                active.startEpochMs + 12345L
            )
        )
        assertFalse(db.dao().isRestDay(todayEpoch))

        // Sync yeni oturum açtıysa kimlik değişir ama başlangıç = alarm hedefi eşleşmesi kabul edilir.
        NotificationActionReceiver().handle(
            context,
            actionIntent(
                NotificationActionReceiver.ACTION_MARK_REST_TODAY,
                active.id + 999,
                active.startEpochMs
            )
        )
        assertTrue(db.dao().isRestDay(todayEpoch))
    }
}

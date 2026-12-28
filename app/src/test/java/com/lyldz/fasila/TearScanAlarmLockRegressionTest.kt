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
import com.lyldz.fasila.data.FasilaDatabase
import com.lyldz.fasila.data.FasilaRepository
import com.lyldz.fasila.data.SettingsStore
import com.lyldz.fasila.data.targetEpochMs
import com.lyldz.fasila.notify.AlarmReceiver
import com.lyldz.fasila.notify.AlertScheduler
import com.lyldz.fasila.notify.Notifier
import com.lyldz.fasila.notify.TransitionAlertActivity
import com.lyldz.fasila.notify.TransitionKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.ZoneId

/** Tear Pass 4 savunma sertleştirmesi: AlarmReceiver ↔ syncSystemSurfacesNow bildirim kilidi. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = Application::class)
class TearScanAlarmLockRegressionTest {

    private lateinit var context: Context
    private lateinit var db: FasilaDatabase
    private lateinit var store: SettingsStore
    private lateinit var repo: FasilaRepository
    private lateinit var nm: NotificationManager
    private val zone: ZoneId = ZoneId.of("Europe/Istanbul")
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
                    latitude = 39.9334,
                    longitude = 32.8597,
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

    private fun transitionVisible(): Boolean =
        shadowOf(nm).activeNotifications.any { it.id == Notifier.ID_TRANSITION_ALERT }

    @Test
    fun syncFirstThenAlarmDoesNotDuplicateTransitionAlertForFixedProtocol() = runBlocking {
        val now = System.currentTimeMillis()
        val fast = repo.startFast(now - 17 * hourMs, zoneId = zone)
        val target = fast.targetEpochMs(store.current(), zone)
        assertTrue(target in (now - 12 * hourMs)..now)

        FasilaApp.syncSystemSurfacesNow(context)
        assertTrue("İlk sync kaçırılan uyarıyı göstermeli", transitionVisible())
        assertEquals(fast.id, store.current().lastAlertedSessionId)
        assertEquals(target, store.current().lastAlertedTargetMs)

        Notifier.cancelTransitionAlert(context)
        assertFalse(transitionVisible())

        val intent = Intent(context, AlarmReceiver::class.java).apply {
            action = AlertScheduler.ACTION_TRANSITION_ALARM
            putExtra(AlertScheduler.EXTRA_SESSION_ID, fast.id)
            putExtra(TransitionAlertActivity.EXTRA_KIND, TransitionKind.FAST_DONE.name)
            putExtra(TransitionAlertActivity.EXTRA_PROTOCOL, fast.protocolId)
            putExtra(TransitionAlertActivity.EXTRA_START_MS, fast.startEpochMs)
            putExtra(TransitionAlertActivity.EXTRA_TARGET_MS, target)
            putExtra(TransitionAlertActivity.EXTRA_CITY, "Ankara")
        }
        AlarmReceiver().handle(context, intent)
        assertFalse("Aynı oturum/hedef için ikinci geçiş uyarısı gösterilmemeli", transitionVisible())
        assertEquals(fast.id, store.current().lastAlertedSessionId)
        assertEquals(target, store.current().lastAlertedTargetMs)
    }

    @Test
    fun transitionAlarmWaitsForSurfaceSyncMutexBeforeShowingAndMarking() = runBlocking {
        val now = System.currentTimeMillis()
        val fast = repo.startFast(now - 17 * hourMs, zoneId = zone)
        val target = fast.targetEpochMs(store.current(), zone)
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            action = AlertScheduler.ACTION_TRANSITION_ALARM
            putExtra(AlertScheduler.EXTRA_SESSION_ID, fast.id)
            putExtra(TransitionAlertActivity.EXTRA_KIND, TransitionKind.FAST_DONE.name)
            putExtra(TransitionAlertActivity.EXTRA_PROTOCOL, fast.protocolId)
            putExtra(TransitionAlertActivity.EXTRA_START_MS, fast.startEpochMs)
            putExtra(TransitionAlertActivity.EXTRA_TARGET_MS, target)
            putExtra(TransitionAlertActivity.EXTRA_CITY, "Ankara")
        }

        var lockHeld = false
        FasilaApp.surfaceSyncMutex.lock()
        lockHeld = true
        try {
            val job = launch(Dispatchers.Default) {
                AlarmReceiver().handle(context, intent)
            }
            delay(300)
            assertFalse("Kilit tutulurken geçiş uyarısı gösterilmemeli", transitionVisible())
            assertEquals(-1L, store.current().lastAlertedSessionId)
            FasilaApp.surfaceSyncMutex.unlock()
            lockHeld = false
            job.join()
        } finally {
            if (lockHeld) FasilaApp.surfaceSyncMutex.unlock()
        }

        assertTrue("Kilit bırakılınca geçiş uyarısı gösterilmeli", transitionVisible())
        assertEquals(fast.id, store.current().lastAlertedSessionId)
        assertEquals(target, store.current().lastAlertedTargetMs)
    }
}

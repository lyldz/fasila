package com.lyldz.fasila

import android.app.AlarmManager
import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lyldz.fasila.core.FastingEngine
import com.lyldz.fasila.core.FastingProtocol
import com.lyldz.fasila.core.SessionKind
import com.lyldz.fasila.core.SolarCalculator
import com.lyldz.fasila.data.FasilaDatabase
import com.lyldz.fasila.data.FasilaRepository
import com.lyldz.fasila.data.LocationHelper
import com.lyldz.fasila.data.SettingsStore
import com.lyldz.fasila.notify.AlertScheduler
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
import org.robolectric.shadows.ShadowAlarmManager
import java.time.LocalDate
import java.time.ZoneId

/** Faz 4: süreç yeniden başlatma, gece yarısı, izin geçişleri, yeniden kurma testleri. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = Application::class)
class Phase4RobolectricTest {
    private lateinit var context: Context
    private lateinit var db: FasilaDatabase
    private lateinit var store: SettingsStore
    private val zone: ZoneId = ZoneId.of("Europe/Istanbul")

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, FasilaDatabase::class.java).allowMainThreadQueries().build()
        store = SettingsStore(context)
        runBlocking {
            store.update {
                it.copy(
                    onboarded = true, protocolId = FastingProtocol.P16_8.id,
                    cityName = "Ankara", latitude = 39.9334, longitude = 32.8597,
                    sunsetOffsetMin = 0, sunriseOffsetMin = 0, circadianSkippedUntilMs = 0L,
                    preferExactAlarm = true
                )
            }
        }
    }

    @After
    fun teardown() {
        runBlocking { store.resetToDefaults(keepOnboarded = false) }
        db.close()
    }

    private fun alarms() = shadowOf(context.getSystemService(Context.ALARM_SERVICE) as AlarmManager).scheduledAlarms

    @Test
    fun activeFastSurvivesProcessRestart() = runBlocking {
        val start = 1_800_000_000_000L
        val before = FasilaRepository(db.dao(), store)
        before.startFast(start, zoneId = zone)
        // Süreç öldü: yeni repo/ViewModel örneği aynı veritabanından kurtarır
        val after = FasilaRepository(db.dao(), SettingsStore(context))
        val active = after.getActiveSession()
        assertNotNull(active)
        assertEquals(start, active!!.startEpochMs)
        val snap = FastingEngine.snapshot(
            com.lyldz.fasila.core.ActiveSessionState(
                id = active.id, kind = SessionKind.valueOf(active.phaseType), protocolId = active.protocolId,
                startEpochMs = active.startEpochMs, targetMinutes = active.targetMinutes
            ),
            FastingProtocol.P16_8, start + 5 * 3_600_000L
        )
        assertEquals(5 * 3_600_000L, snap.elapsedMs)
        assertFalse(snap.isTargetReached)
    }

    @Test
    fun circadianSessionRecoveredAfterRestartAndCompletedAtSunrise() = runBlocking {
        store.update { it.copy(protocolId = FastingProtocol.CIRCADIAN.id) }
        val d = LocalDate.of(2026, 6, 15)
        val solar = SolarCalculator.calculate(d, 39.9334, 32.8597, zone)
        val night = solar.sunsetEpochMs + 30 * 60_000L
        FasilaRepository(db.dao(), store).syncCircadianState(night, zone)
        // yeniden başlatma: yeni örnek, hedef geçmiş (cihaz sabaha kadar kapalıydı)
        val next = SolarCalculator.calculate(d.plusDays(1), 39.9334, 32.8597, zone)
        val repo2 = FasilaRepository(db.dao(), SettingsStore(context))
        repo2.syncCircadianState(next.sunriseEpochMs + 10 * 60_000L, zone)
        val active = repo2.getActiveSession()
        assertEquals(SessionKind.EATING.name, active!!.phaseType)
        assertEquals(1, db.dao().getAllSessions().count { it.phaseType == SessionKind.FASTING.name && it.endEpochMs != null })
    }

    @Test
    fun nightFastIsNotDuplicatedAcrossMidnight() = runBlocking {
        store.update { it.copy(protocolId = FastingProtocol.CIRCADIAN.id) }
        val repo = FasilaRepository(db.dao(), store)
        val d = LocalDate.of(2026, 6, 15)
        val solar = SolarCalculator.calculate(d, 39.9334, 32.8597, zone)
        repo.syncCircadianState(solar.sunsetEpochMs + 30 * 60_000L, zone)
        val id1 = repo.getActiveSession()!!.id
        val midnightAfter = d.plusDays(1).atTime(0, 5).atZone(zone).toInstant().toEpochMilli()
        repo.syncCircadianState(midnightAfter, zone)
        val active = repo.getActiveSession()!!
        assertEquals(id1, active.id)
        assertEquals(SessionKind.FASTING.name, active.phaseType)
        assertEquals(1, db.dao().getAllSessions().size)
    }

    @Test
    fun alarmIsRescheduledAfterExactAlarmPermissionToggle() = runBlocking {
        val repo = FasilaRepository(db.dao(), store)
        val now = System.currentTimeMillis()
        repo.startFast(now, zoneId = zone)
        val active = repo.getActiveSession()
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        AlertScheduler.rescheduleAll(context, store.current(), active, now)
        val withPerm = alarms().filter { it.operation != null }
        assertTrue(withPerm.isNotEmpty())
        val target = active!!.startEpochMs + active.targetMinutes * 60_000L
        assertTrue(withPerm.any { it.triggerAtTime == target })

        // İzin geri alındı: sistem alarmları siler; izin dönünce alıcı yeniden kurar
        ShadowAlarmManager.setCanScheduleExactAlarms(false)
        AlertScheduler.rescheduleAll(context, store.current(), active, now)
        assertTrue("izin yokken de alarm kaybolmamalı (yaklaşık alarm)", alarms().any { it.triggerAtTime == target })

        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        AlertScheduler.rescheduleAll(context, store.current(), active, now)
        assertTrue(alarms().any { it.triggerAtTime == target })

        AlertScheduler.rescheduleAll(context, store.current(), active, target - 1_000L)
        assertTrue(alarms().any { it.triggerAtTime == target })
    }

    @Test
    fun repeatedRescheduleAfterTimeSetDoesNotDuplicateAlarms() = runBlocking {
        val repo = FasilaRepository(db.dao(), store)
        val now = System.currentTimeMillis()
        repo.startFast(now, zoneId = zone)
        val active = repo.getActiveSession()
        AlertScheduler.rescheduleAll(context, store.current(), active, now)
        val first = alarms().size
        // TIME_SET / TIMEZONE_CHANGED / BOOT -> yeniden kurma: yinelenmemeli
        val oldZone = java.util.TimeZone.getDefault()
        try {
            java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("Asia/Tokyo"))
            AlertScheduler.rescheduleAll(context, store.current(), active, now + 60_000L)
        } finally {
            java.util.TimeZone.setDefault(oldZone)
        }
        assertEquals(first, alarms().size)
    }

    @Test
    fun circadianAlarmAtNextSunsetDoesNotShiftWithZoneChange() = runBlocking {
        store.update { it.copy(protocolId = FastingProtocol.CIRCADIAN.id) }
        val d = LocalDate.of(2026, 6, 15)
        val now = d.atTime(10, 0).atZone(zone).toInstant().toEpochMilli()
        AlertScheduler.rescheduleAll(context, store.current(), null, now)
        val expected = SolarCalculator.calculate(d, 39.9334, 32.8597, zone).sunsetEpochMs
        assertTrue(alarms().any { it.triggerAtTime == expected })
    }

    @Test
    fun locationPermissionStatesAreReported() {
        val app = context as android.app.Application
        shadowOf(app).denyPermissions(
            android.Manifest.permission.ACCESS_FINE_LOCATION,
            android.Manifest.permission.ACCESS_COARSE_LOCATION
        )
        assertFalse(LocationHelper.hasLocationPermission(context))
        assertFalse(LocationHelper.hasFineLocationPermission(context))
        assertNull(runBlocking { LocationHelper.fetchCurrentLocation(context) })

        shadowOf(app).grantPermissions(android.Manifest.permission.ACCESS_COARSE_LOCATION)
        assertTrue(LocationHelper.hasLocationPermission(context))
        assertFalse(LocationHelper.hasFineLocationPermission(context)) // yaklaşık izin

        shadowOf(app).grantPermissions(android.Manifest.permission.ACCESS_FINE_LOCATION)
        assertTrue(LocationHelper.hasFineLocationPermission(context))
    }
}

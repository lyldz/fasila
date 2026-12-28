package com.lyldz.fasila

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lyldz.fasila.core.FastingProtocol
import com.lyldz.fasila.core.SessionKind
import com.lyldz.fasila.core.SolarCalculator
import com.lyldz.fasila.data.FasilaDatabase
import com.lyldz.fasila.data.FasilaRepository
import com.lyldz.fasila.data.SessionEntity
import com.lyldz.fasila.data.SettingsStore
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
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.ZoneId

/** Tear Pass 4 bulguları: BUG-5, BUG-6, BUG-8. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = Application::class)
class TearScanRepositoryRegressionTest {

    private lateinit var context: Context
    private lateinit var db: FasilaDatabase
    private lateinit var store: SettingsStore
    private lateinit var repo: FasilaRepository
    private val zone: ZoneId = ZoneId.of("Europe/Istanbul")
    private val hourMs = 3_600_000L

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, FasilaDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        store = SettingsStore(context)
        repo = FasilaRepository(db.dao(), store)
        runBlocking {
            store.resetToDefaults(keepOnboarded = false)
            store.update {
                it.copy(
                    onboarded = true,
                    protocolId = FastingProtocol.CIRCADIAN.id,
                    autoEatingWindow = false,
                    cityName = "Ankara",
                    latitude = 39.9334,
                    longitude = 32.8597,
                    sunsetOffsetMin = 0,
                    sunriseOffsetMin = 0,
                    circadianSkippedUntilMs = 0L
                )
            }
        }
    }

    @After
    fun teardown() {
        runBlocking {
            store.resetToDefaults(keepOnboarded = false)
        }
        db.close()
    }

    @Test
    fun syncCircadianDoesNotOpenOverlappingSecondFastOverFutureEndingSession() = runBlocking {
        val date = LocalDate.of(2026, 6, 15)
        val solar = SolarCalculator.calculate(date, 39.9334, 32.8597, zone)
        val windowStart = solar.sunsetEpochMs
        val syncNow = windowStart + hourMs
        val futureEnd = syncNow + 60_000L
        db.dao().upsertSession(
            SessionEntity(
                startEpochMs = windowStart,
                endEpochMs = futureEnd,
                targetMinutes = 600,
                protocolId = FastingProtocol.CIRCADIAN.id,
                phaseType = SessionKind.FASTING.name,
                completedTarget = true,
                source = SessionEntity.SOURCE_APP
            )
        )

        val changed = repo.syncCircadianState(nowEpochMs = syncNow, zoneId = zone)
        assertFalse(changed)
        assertNull(repo.getActiveSession())
        val fasts = db.dao().getAllSessions().filter { it.phaseType == SessionKind.FASTING.name }
        assertEquals(1, fasts.size)
        assertEquals(futureEnd, fasts.single().endEpochMs)
    }

    @Test
    fun switchToCircadianApplyNowSetsCompletedTargetOnClosedFast() = runBlocking {
        store.update { it.copy(protocolId = FastingProtocol.P16_8.id) }
        val start = LocalDate.of(2026, 6, 15).atTime(18, 0).atZone(zone).toInstant().toEpochMilli()
        repo.startFast(start, zoneId = zone)
        val closeAt = start + 17 * hourMs

        repo.switchProtocol(
            protocol = FastingProtocol.CIRCADIAN,
            applyToCurrent = true,
            zoneId = zone,
            nowMs = closeAt
        )

        val closed = db.dao().getAllSessions().first { it.startEpochMs == start }
        assertEquals(closeAt, closed.endEpochMs)
        assertTrue("17 saatlik 16:8 orucu hedefi doldurmuş olmalı", closed.completedTarget)
    }

    @Test
    fun adjustActiveStartRejectsOverlapWithPreviousCompletedFast() = runBlocking {
        store.update { it.copy(protocolId = FastingProtocol.P16_8.id) }
        val now = (System.currentTimeMillis() / 60_000L) * 60_000L - 60_000L
        val firstStart = now - 8 * hourMs
        val firstEnd = now - 2 * hourMs
        repo.startFast(firstStart, zoneId = zone)
        repo.endActiveFast(firstEnd, zoneId = zone)

        val secondStart = now - hourMs
        repo.startFast(secondStart, zoneId = zone)
        val rejected = repo.adjustActiveStart(now - 3 * hourMs, zoneId = zone)
        assertFalse(rejected)
        assertEquals(secondStart, repo.getActiveSession()!!.startEpochMs)

        val acceptedStart = now - 105 * 60_000L
        val accepted = repo.adjustActiveStart(acceptedStart, zoneId = zone)
        assertTrue(accepted)
        assertNotNull(repo.getActiveSession())
        assertEquals(acceptedStart, repo.getActiveSession()!!.startEpochMs)
    }
}

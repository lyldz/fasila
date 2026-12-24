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

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = Application::class)
class CircadianSyncTest {

    private lateinit var context: Context
    private lateinit var db: FasilaDatabase
    private lateinit var store: SettingsStore
    private lateinit var repo: FasilaRepository
    private val zone: ZoneId = ZoneId.of("Europe/Istanbul")

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, FasilaDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        store = SettingsStore(context)
        repo = FasilaRepository(db.dao(), store)
        runBlocking {
            store.update {
                it.copy(
                    onboarded = true,
                    protocolId = FastingProtocol.CIRCADIAN.id,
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
    fun autoStartsFastingDuringNightWindow() = runBlocking {
        val date = LocalDate.of(2026, 6, 15)
        val solar = SolarCalculator.calculate(date, 39.9334, 32.8597, zone)
        val nightMs = solar.sunsetEpochMs + 30 * 60_000L

        val changed = repo.syncCircadianState(nightMs, zone)
        assertTrue(changed)

        val active = repo.getActiveSession()
        assertNotNull(active)
        assertEquals(FastingProtocol.CIRCADIAN.id, active!!.protocolId)
        assertEquals(SessionKind.FASTING.name, active.phaseType)
        assertEquals(solar.sunsetEpochMs, active.startEpochMs)
    }

    @Test
    fun autoStartsEatingDuringDayWindow() = runBlocking {
        val date = LocalDate.of(2026, 6, 15)
        val solar = SolarCalculator.calculate(date, 39.9334, 32.8597, zone)
        val noonMs = (solar.sunriseEpochMs + solar.sunsetEpochMs) / 2L

        val changed = repo.syncCircadianState(noonMs, zone)
        assertTrue(changed)

        val active = repo.getActiveSession()
        assertNotNull(active)
        assertEquals(FastingProtocol.CIRCADIAN.id, active!!.protocolId)
        assertEquals(SessionKind.EATING.name, active.phaseType)
        assertEquals(solar.sunriseEpochMs, active.startEpochMs)
    }

    @Test
    fun autoCompletesFastingAtSunriseAndTransitionsToEating() = runBlocking {
        val date = LocalDate.of(2026, 6, 15)
        val solar = SolarCalculator.calculate(date, 39.9334, 32.8597, zone)
        val nightMs = solar.sunsetEpochMs + 30 * 60_000L
        repo.syncCircadianState(nightMs, zone)

        val nextDaySolar = SolarCalculator.calculate(date.plusDays(1), 39.9334, 32.8597, zone)
        val fast = checkNotNull(repo.getActiveSession())
        val minuteRoundedTarget = fast.startEpochMs + fast.targetMinutes * 60_000L
        assertTrue(minuteRoundedTarget < nextDaySolar.sunriseEpochMs)
        assertFalse(repo.syncCircadianState(minuteRoundedTarget, zone))
        assertEquals(fast, repo.getActiveSession())
        val afterSunriseMs = nextDaySolar.sunriseEpochMs + 10 * 60_000L
        val transitioned = repo.syncCircadianState(afterSunriseMs, zone)
        assertTrue(transitioned)

        val all = db.dao().getAllSessions()
        val completedFast = all.firstOrNull {
            it.phaseType == SessionKind.FASTING.name && it.endEpochMs != null
        }
        assertNotNull(completedFast)
        assertTrue(completedFast!!.completedTarget)
        assertEquals(nextDaySolar.sunriseEpochMs, completedFast.endEpochMs)

        val active = repo.getActiveSession()
        assertNotNull(active)
        assertEquals(SessionKind.EATING.name, active!!.phaseType)
    }

    @Test
    fun skipsAutoFastingOnRestDay() = runBlocking {
        val date = LocalDate.of(2026, 6, 15)
        val solar = SolarCalculator.calculate(date, 39.9334, 32.8597, zone)
        val nightMs = solar.sunsetEpochMs + 30 * 60_000L
        repo.toggleRestDay(date.toEpochDay(), isRest = true)

        repo.syncCircadianState(nightMs, zone)
        val active = repo.getActiveSession()
        assertNull(active)
    }

    @Test
    fun earlyEndCircadianFastSkipsUntilSunriseThenResumesAtNextSunset() = runBlocking {
        val date = LocalDate.of(2026, 6, 15)
        val solar = SolarCalculator.calculate(date, 39.9334, 32.8597, zone)
        val nextDaySolar = SolarCalculator.calculate(date.plusDays(1), 39.9334, 32.8597, zone)
        val nightMs = solar.sunsetEpochMs + 30 * 60_000L

        repo.syncCircadianState(nightMs, zone)
        val started = repo.getActiveSession()
        assertNotNull(started)

        val earlyEndMs = nightMs + 60 * 60_000L
        val outcome = repo.endActiveFastWithOutcome(earlyEndMs, null, null, zoneId = zone)
        assertNotNull(outcome)
        assertNull(outcome!!.autoEatingSessionId)
        assertNull(repo.getActiveSession())
        assertTrue(store.current().circadianSkippedUntilMs > earlyEndMs)

        // Aynı gece syncCircadianState çağrılırsa orucu yeniden başlatmaz ve yeme açmaz
        val laterSameNightMs = nightMs + 120 * 60_000L
        val resyncNight = repo.syncCircadianState(laterSameNightMs, zone)
        assertFalse(resyncNight)
        assertNull(repo.getActiveSession())

        // Gün doğumu sonrası skip kalkar ve gündüz yeme penceresi başlar
        val afterSunriseMs = nextDaySolar.sunriseEpochMs + 15 * 60_000L
        val resyncDay = repo.syncCircadianState(afterSunriseMs, zone)
        assertTrue(resyncDay)
        assertEquals(0L, store.current().circadianSkippedUntilMs)
        val dayEating = repo.getActiveSession()
        assertNotNull(dayEating)
        assertEquals(SessionKind.EATING.name, dayEating!!.phaseType)

        // Ertesi gün batımı sonrası otomatik gece orucu tekrar başlar
        val nextNightMs = nextDaySolar.sunsetEpochMs + 15 * 60_000L
        val resyncNextNight = repo.syncCircadianState(nextNightMs, zone)
        assertTrue(resyncNextNight)
        val nextFast = repo.getActiveSession()
        assertNotNull(nextFast)
        assertEquals(SessionKind.FASTING.name, nextFast!!.phaseType)
    }

    @Test
    fun undoLastFastEndRestoresActiveFastAndDeletesAutoEating() = runBlocking {
        store.update { it.copy(protocolId = FastingProtocol.P16_8.id, autoEatingWindow = true) }
        val startMs = 1_700_000_000_000L
        repo.startFast(startMs, zoneId = zone)

        val outcome = repo.endActiveFastWithOutcome(startMs + 2 * 3_600_000L, null, null, zoneId = zone)
        assertNotNull(outcome)
        assertNotNull(outcome!!.autoEatingSessionId)
        assertEquals(SessionKind.EATING.name, repo.getActiveSession()?.phaseType)

        val undone = repo.undoLastFastEnd(outcome)
        assertTrue(undone)

        val restored = repo.getActiveSession()
        assertNotNull(restored)
        assertEquals(SessionKind.FASTING.name, restored!!.phaseType)
        assertEquals(startMs, restored.startEpochMs)
        assertNull(restored.endEpochMs)
        assertEquals(1, db.dao().getAllSessions().size)
    }

    @Test
    fun repeatedStartAndEndDoNotReplaceTheCurrentSession() = runBlocking {
        store.update { it.copy(protocolId = FastingProtocol.P16_8.id, autoEatingWindow = true) }
        val start = 1_700_000_000_000L
        val fast = repo.startFast(start, zoneId = zone)

        assertEquals(fast, repo.startFast(start + 60_000L, zoneId = zone))
        repo.endActiveFast(start + 3_600_000L, zoneId = zone)
        val eating = repo.getActiveSession()
        assertNotNull(eating)
        assertNull(repo.endActiveFast(start + 3_660_000L, zoneId = zone))
        assertEquals(eating, repo.getActiveSession())
    }

    @Test
    fun staleUndoPreservesLaterFastAndEatingHistory() = runBlocking {
        store.update { it.copy(protocolId = FastingProtocol.P16_8.id, autoEatingWindow = true) }
        val start = 1_700_000_000_000L
        repo.startFast(start, zoneId = zone)
        val outcome = checkNotNull(repo.endActiveFastWithOutcome(start + 3_600_000L, zoneId = zone))
        val nextFast = repo.startFast(start + 7_200_000L, zoneId = zone)

        assertFalse(repo.undoLastFastEnd(outcome))
        assertEquals(nextFast, repo.getActiveSession())
        assertEquals(3, db.dao().getAllSessions().size)
    }

    @Test
    fun restoreRollsBackHistoryIfSavingSettingsFails() = runBlocking {
        val existing = repo.startFast(1_700_000_000_000L, zoneId = zone)
        val failure = java.io.IOException("Settings write failed")

        val result = runCatching {
            db.dao().replaceAll(emptyList(), emptyList()) { throw failure }
        }

        assertTrue(result.exceptionOrNull() is java.io.IOException)
        assertEquals(failure.message, result.exceptionOrNull()?.message)
        assertEquals(existing, repo.getActiveSession())
    }
}

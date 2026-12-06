package com.lyldz.fasila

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
@Config(sdk = [34])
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
                    sunriseOffsetMin = 0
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
        val afterSunriseMs = nextDaySolar.sunriseEpochMs + 10 * 60_000L
        val transitioned = repo.syncCircadianState(afterSunriseMs, zone)
        assertTrue(transitioned)

        val all = db.dao().getAllSessions()
        val completedFast = all.firstOrNull {
            it.phaseType == SessionKind.FASTING.name && it.endEpochMs != null
        }
        assertNotNull(completedFast)
        assertTrue(completedFast!!.completedTarget)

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
}

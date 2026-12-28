package com.lyldz.fasila

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lyldz.fasila.core.FastingMood
import com.lyldz.fasila.core.FastingProtocol
import com.lyldz.fasila.core.SessionKind
import com.lyldz.fasila.core.SolarCalculator
import com.lyldz.fasila.data.FasilaDatabase
import com.lyldz.fasila.data.FasilaRepository
import com.lyldz.fasila.data.SessionEntity
import com.lyldz.fasila.data.SettingsStore
import com.lyldz.fasila.data.targetEpochMs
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

    private fun dayMs(date: LocalDate, hour: Int, minute: Int = 0): Long =
        date.atTime(hour, minute).atZone(zone).toInstant().toEpochMilli()

    private fun solar(date: LocalDate) = SolarCalculator.calculate(date, 39.9334, 32.8597, zone)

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

    // --- Y-01: gecikmiş/atlanmış sirkadiyen geçişler ---

    @Test
    fun delayedEatingTransitionBackfillsMissedNightFast() = runBlocking {
        val d = LocalDate.of(2026, 6, 15)
        val s0 = solar(d)
        val noon = (s0.sunriseEpochMs + s0.sunsetEpochMs) / 2L
        assertTrue(repo.syncCircadianState(noon, zone))
        val eating = checkNotNull(repo.getActiveSession())
        assertEquals(SessionKind.EATING.name, eating.phaseType)
        assertEquals(s0.sunriseEpochMs, eating.startEpochMs)

        // Telefon gece kapandı; ertesi gün 09:00'da açıldı.
        val d1 = d.plusDays(1)
        val s1 = solar(d1)
        val boot = dayMs(d1, 9, 0)
        assertTrue(repo.syncCircadianState(boot, zone))

        val all = db.dao().getAllSessions()
        val completedFasts = all.filter {
            it.phaseType == SessionKind.FASTING.name && it.endEpochMs != null
        }
        assertEquals(1, completedFasts.size)
        val completed = completedFasts.single()
        assertEquals(s0.sunsetEpochMs, completed.startEpochMs)
        assertEquals(s1.sunriseEpochMs, completed.endEpochMs)
        assertTrue(completed.completedTarget)
        assertEquals(FastingProtocol.CIRCADIAN.id, completed.protocolId)

        val finishedEating = all.first {
            it.phaseType == SessionKind.EATING.name && it.endEpochMs != null
        }
        assertEquals(eating.id, finishedEating.id)
        assertEquals(s0.sunsetEpochMs, finishedEating.endEpochMs)

        val active = checkNotNull(repo.getActiveSession())
        assertEquals(SessionKind.EATING.name, active.phaseType)
        assertEquals(s1.sunriseEpochMs, active.startEpochMs)
        assertEquals(s1.sunsetEpochMs, active.targetEpochMs(store.current(), zone))
    }

    @Test
    fun multiDayGapBackfillsAllMissedNightsAndRepeatedSyncIsIdempotent() = runBlocking {
        val d = LocalDate.of(2026, 6, 15)
        val s0 = solar(d)
        repo.syncCircadianState(s0.sunsetEpochMs + 30 * 60_000L, zone)
        val fast = checkNotNull(repo.getActiveSession())
        assertEquals(SessionKind.FASTING.name, fast.phaseType)

        val d3 = d.plusDays(3)
        val s3 = solar(d3)
        val boot = dayMs(d3, 9, 0)
        assertTrue(repo.syncCircadianState(boot, zone))

        val fasts = db.dao().getAllSessions()
            .filter { it.phaseType == SessionKind.FASTING.name && it.endEpochMs != null }
            .sortedBy { it.endEpochMs }
        assertEquals(3, fasts.size)
        for (i in 0..2) {
            val night = d.plusDays(i.toLong())
            assertEquals(solar(night).sunsetEpochMs, fasts[i].startEpochMs)
            assertEquals(solar(night.plusDays(1)).sunriseEpochMs, fasts[i].endEpochMs)
            assertEquals(FastingProtocol.CIRCADIAN.id, fasts[i].protocolId)
            assertTrue(fasts[i].completedTarget)
        }
        assertTrue(fasts[0].completedTarget)
        val active = checkNotNull(repo.getActiveSession())
        assertEquals(SessionKind.EATING.name, active.phaseType)
        assertEquals(s3.sunriseEpochMs, active.startEpochMs)

        val sessionCount = db.dao().getAllSessions().size
        assertFalse(repo.syncCircadianState(boot + 5 * 60_000L, zone))
        assertEquals(sessionCount, db.dao().getAllSessions().size)
        assertEquals(active, repo.getActiveSession())
    }

    @Test
    fun backfillSkipsRestDaysAndRespectsSkipWindow() = runBlocking {
        val d = LocalDate.of(2026, 6, 15)
        val s0 = solar(d)
        repo.syncCircadianState(s0.sunsetEpochMs + 30 * 60_000L, zone)
        // D+1 rest günü: o gece (başlangıç veya bitiş günü rest) atlanmalı, D+2 eklenmeli.
        repo.toggleRestDay(d.plusDays(1).toEpochDay(), isRest = true)
        val d3 = d.plusDays(3)
        assertTrue(repo.syncCircadianState(dayMs(d3, 9, 0), zone))
        val fasts = db.dao().getAllSessions()
            .filter { it.phaseType == SessionKind.FASTING.name && it.endEpochMs != null }
            .sortedBy { it.endEpochMs }
        assertEquals(2, fasts.size)
        assertEquals(solar(d.plusDays(1)).sunriseEpochMs, fasts[0].endEpochMs)
        assertEquals(solar(d.plusDays(2)).sunsetEpochMs, fasts[1].startEpochMs)
        assertEquals(solar(d3).sunriseEpochMs, fasts[1].endEpochMs)
        assertEquals(SessionKind.EATING.name, repo.getActiveSession()!!.phaseType)
    }

    @Test
    fun backfillSkipsWindowsCoveredByCircadianSkippedUntil() = runBlocking {
        val d = LocalDate.of(2026, 6, 15)
        val s0 = solar(d)
        val noon = (s0.sunriseEpochMs + s0.sunsetEpochMs) / 2L
        repo.syncCircadianState(noon, zone)
        // Skip gelecekte: tamamlanmış gece penceresi skip sınırının altında kalır ve eklenmez.
        val skipUntil = dayMs(d.plusDays(3), 0, 0)
        store.update { it.copy(circadianSkippedUntilMs = skipUntil) }
        assertTrue(repo.syncCircadianState(dayMs(d.plusDays(2), 2, 0), zone))
        assertEquals(
            0,
            db.dao().getAllSessions().count {
                it.phaseType == SessionKind.FASTING.name && it.endEpochMs != null
            }
        )
        assertNull(repo.getActiveSession()) // gece penceresi skip nedeniyle açılmaz
        assertEquals(skipUntil, store.current().circadianSkippedUntilMs)
    }

    // --- Y-07: sirkadiyene "şimdi uygula" geçişi (gece/gündüz, çakışma yok) ---

    @Test
    fun switchToCircadianApplyNowAtNightStartsNewFastAtNowWithoutOverlap() = runBlocking {
        store.update { it.copy(protocolId = FastingProtocol.P16_8.id) }
        val d = LocalDate.of(2026, 6, 15)
        val s0 = solar(d)
        val startMs = dayMs(d, 18, 0)
        repo.startFast(startMs, zoneId = zone)
        val switchAt = dayMs(d, 21, 0) // gün batımından (~20:39) sonra, gece penceresi
        assertTrue(switchAt > s0.sunsetEpochMs)

        repo.switchProtocol(
            FastingProtocol.CIRCADIAN,
            applyToCurrent = true,
            zoneId = zone,
            nowMs = switchAt
        )
        val active = checkNotNull(repo.getActiveSession())
        assertEquals(FastingProtocol.CIRCADIAN.id, active.protocolId)
        assertEquals(SessionKind.FASTING.name, active.phaseType)
        assertEquals(switchAt, active.startEpochMs)
        assertEquals(solar(d.plusDays(1)).sunriseEpochMs, active.targetEpochMs(store.current(), zone))

        val sessions = db.dao().getAllSessions().sortedBy { it.startEpochMs }
        val closedOld = sessions.first { it.startEpochMs == startMs }
        assertEquals(switchAt, closedOld.endEpochMs)
        for (i in 0 until sessions.size - 1) {
            val end = sessions[i].endEpochMs
            if (end != null) {
                assertTrue(
                    "Çakışan oturumlar: ${sessions[i]} / ${sessions[i + 1]}",
                    end <= sessions[i + 1].startEpochMs
                )
            }
        }
    }

    @Test
    fun switchToCircadianApplyNowDuringDayStartsEatingAtNowWithoutOverlap() = runBlocking {
        store.update { it.copy(protocolId = FastingProtocol.P16_8.id) }
        val d = LocalDate.of(2026, 6, 16)
        val s = solar(d)
        val startMs = dayMs(d, 6, 0)
        repo.startFast(startMs, zoneId = zone)
        val switchAt = dayMs(d, 14, 0) // gündüz yeme penceresi
        assertTrue(switchAt in s.sunriseEpochMs until s.sunsetEpochMs)

        repo.switchProtocol(
            FastingProtocol.CIRCADIAN,
            applyToCurrent = true,
            zoneId = zone,
            nowMs = switchAt
        )
        val active = checkNotNull(repo.getActiveSession())
        assertEquals(FastingProtocol.CIRCADIAN.id, active.protocolId)
        assertEquals(SessionKind.EATING.name, active.phaseType)
        assertEquals(switchAt, active.startEpochMs)
        assertEquals(s.sunsetEpochMs, active.targetEpochMs(store.current(), zone))

        val closedOld = db.dao().getAllSessions().first { it.startEpochMs == startMs }
        assertEquals(switchAt, closedOld.endEpochMs)
        assertEquals(
            0,
            db.dao().getAllSessions().count { it.startEpochMs < switchAt && (it.endEpochMs ?: Long.MAX_VALUE) > switchAt }
        )
    }

    @Test
    fun switchToCircadianWithoutApplyLeavesActiveNonCircadianSession() = runBlocking {
        store.update { it.copy(protocolId = FastingProtocol.P16_8.id) }
        val d = LocalDate.of(2026, 6, 17)
        val startMs = dayMs(d, 18, 0)
        repo.startFast(startMs, zoneId = zone)
        repo.switchProtocol(
            FastingProtocol.CIRCADIAN,
            applyToCurrent = false,
            zoneId = zone,
            nowMs = dayMs(d, 21, 0)
        )
        assertEquals(FastingProtocol.CIRCADIAN.id, store.current().protocolId)
        val active = checkNotNull(repo.getActiveSession())
        assertEquals(FastingProtocol.P16_8.id, active.protocolId)
        assertEquals(startMs, active.startEpochMs)
        // Y-02: aktif sirkadiyen-dışı oturum varken sync kilitli kalır (aksiyon/UI tarafı kapatınca açılır).
        assertFalse(repo.syncCircadianState(dayMs(d, 22, 0), zone))
        assertEquals(startMs, repo.getActiveSession()!!.startEpochMs)
    }

    // --- Y-08: sirkadiyen ayarlar aktifken sirkadiyen-dışı orucu bitirme ---

    @Test
    fun endingNonCircadianFastAtNightWithCircadianSettingsDoesNotOpen23hEating() = runBlocking {
        store.update { it.copy(protocolId = FastingProtocol.P16_8.id, autoEatingWindow = true) }
        val d = LocalDate.of(2026, 6, 18)
        val startMs = dayMs(d, 18, 0)
        repo.startFast(startMs, zoneId = zone) // 16:8 hedefi ertesi gün 10:00
        repo.switchProtocol(
            FastingProtocol.CIRCADIAN,
            applyToCurrent = false,
            zoneId = zone,
            nowMs = dayMs(d, 20, 0)
        )
        val endAt = dayMs(d, 22, 0)
        val outcome = checkNotNull(repo.endActiveFastWithOutcome(endAt, zoneId = zone))
        assertFalse(outcome.finished.completedTarget)
        assertNull(outcome.autoEatingSessionId)
        assertNull(repo.getActiveSession())
        val d1 = d.plusDays(1)
        val s1 = solar(d1)
        assertEquals(s1.sunriseEpochMs, store.current().circadianSkippedUntilMs)
        assertEquals(0, db.dao().getAllSessions().count { it.phaseType == SessionKind.EATING.name })

        // Aynı gece sync yeme de oruç da açmamalı.
        assertFalse(repo.syncCircadianState(dayMs(d, 22, 5), zone))
        assertNull(repo.getActiveSession())

        // Gün doğumundan sonra normal yeme penceresi açılır; ~23 saatlik yeme yok.
        assertTrue(repo.syncCircadianState(dayMs(d1, 9, 0), zone))
        val active = checkNotNull(repo.getActiveSession())
        assertEquals(SessionKind.EATING.name, active.phaseType)
        assertEquals(s1.sunriseEpochMs, active.startEpochMs)
        assertEquals(s1.sunsetEpochMs, active.targetEpochMs(store.current(), zone))
        assertTrue(active.targetMinutes < 24 * 60)
    }

    @Test
    fun endingNonCircadianFastDuringDayWithCircadianSettingsOpensEatingUntilSunset() = runBlocking {
        store.update { it.copy(protocolId = FastingProtocol.P16_8.id, autoEatingWindow = true) }
        val d = LocalDate.of(2026, 6, 19)
        val startMs = dayMs(d.minusDays(1), 18, 0) // hedef: d 10:00
        repo.startFast(startMs, zoneId = zone)
        repo.switchProtocol(
            FastingProtocol.CIRCADIAN,
            applyToCurrent = false,
            zoneId = zone,
            nowMs = dayMs(d, 8, 0)
        )
        val outcome = checkNotNull(repo.endActiveFastWithOutcome(dayMs(d, 10, 5), zoneId = zone))
        assertTrue(outcome.finished.completedTarget)
        assertNull(outcome.autoEatingSessionId)
        assertTrue(repo.syncCircadianState(dayMs(d, 10, 6), zone))
        val active = checkNotNull(repo.getActiveSession())
        assertEquals(SessionKind.EATING.name, active.phaseType)
        val s = solar(d)
        assertEquals(s.sunsetEpochMs, active.targetEpochMs(store.current(), zone))
        assertTrue(active.targetMinutes < 12 * 60)
    }

    // --- O-02: erken bitirme skip'i gerçek gün doğuşuna bağlanır (hizasız oturum) ---

    @Test
    fun earlyEndUsesActualSunriseForUnalignedSession() = runBlocking {
        val d = LocalDate.of(2026, 6, 15)
        val s0 = solar(d)
        val s1 = solar(d.plusDays(1))
        val unalignedStart = dayMs(d, 21, 0) + 30_000L
        repo.startFast(unalignedStart, zoneId = zone)
        val fast = checkNotNull(repo.getActiveSession())
        assertEquals(FastingProtocol.CIRCADIAN.id, fast.protocolId)
        val storedTarget = fast.startEpochMs + fast.targetMinutes * 60_000L
        assertTrue("Dakikaya yuvarlanmış hedef gün doğuşundan önce olmalı", storedTarget < s1.sunriseEpochMs)

        val outcome = checkNotNull(repo.endActiveFastWithOutcome(dayMs(d, 23, 0), zoneId = zone))
        assertFalse(outcome.finished.completedTarget)
        assertNull(outcome.autoEatingSessionId)
        assertEquals(s1.sunriseEpochMs, store.current().circadianSkippedUntilMs)

        // Gün doğuşundan önce sync orucu yeniden başlatmaz (skip gerçek gün doğuşuna kadar sürer).
        assertFalse(repo.syncCircadianState(s1.sunriseEpochMs - 30_000L, zone))
        assertNull(repo.getActiveSession())

        // Gün doğuşu sonrası yeme açılır; gece için tamamlanmış oruç kaydı oluşmaz.
        assertTrue(repo.syncCircadianState(s1.sunriseEpochMs + 60_000L, zone))
        assertEquals(SessionKind.EATING.name, repo.getActiveSession()!!.phaseType)
        assertEquals(
            0,
            db.dao().getAllSessions().count {
                it.phaseType == SessionKind.FASTING.name && it.endEpochMs == s1.sunriseEpochMs
            }
        )
    }

    // --- O-03: sirkadiyen Geri Al ---

    @Test
    fun undoAfterNormalCircadianEndRestoresFastAndDeletesAutoEating() = runBlocking {
        val d = LocalDate.of(2026, 6, 15)
        val s0 = solar(d)
        val s1 = solar(d.plusDays(1))
        repo.syncCircadianState(s0.sunsetEpochMs + 30 * 60_000L, zone)
        val fast = checkNotNull(repo.getActiveSession())
        val endMs = s1.sunriseEpochMs + 10 * 60_000L
        val outcome = checkNotNull(repo.endActiveFastWithOutcome(endMs, zoneId = zone))
        assertTrue(outcome.finished.completedTarget)
        assertNull(outcome.autoEatingSessionId)
        assertTrue(repo.syncCircadianState(endMs + 60_000L, zone))
        val eating = checkNotNull(repo.getActiveSession())
        assertEquals(SessionKind.EATING.name, eating.phaseType)
        assertEquals(outcome.finished.endEpochMs, eating.startEpochMs)

        assertTrue(repo.undoLastFastEnd(outcome))
        val restored = checkNotNull(repo.getActiveSession())
        assertEquals(SessionKind.FASTING.name, restored.phaseType)
        assertEquals(fast.startEpochMs, restored.startEpochMs)
        assertNull(restored.endEpochMs)
        assertEquals(0L, store.current().circadianSkippedUntilMs)
        assertEquals(1, db.dao().getAllSessions().size)
    }

    @Test
    fun undoAfterEarlyCircadianEndClearsSkipAndRestoresFast() = runBlocking {
        val d = LocalDate.of(2026, 6, 15)
        val s0 = solar(d)
        val s1 = solar(d.plusDays(1))
        repo.syncCircadianState(s0.sunsetEpochMs + 30 * 60_000L, zone)
        val fast = checkNotNull(repo.getActiveSession())
        val earlyEnd = s0.sunsetEpochMs + 90 * 60_000L
        val outcome = checkNotNull(repo.endActiveFastWithOutcome(earlyEnd, zoneId = zone))
        assertFalse(outcome.finished.completedTarget)
        assertEquals(s1.sunriseEpochMs, store.current().circadianSkippedUntilMs)
        assertFalse(repo.syncCircadianState(earlyEnd + 60_000L, zone))
        assertNull(repo.getActiveSession())

        assertTrue(repo.undoLastFastEnd(outcome))
        val restored = checkNotNull(repo.getActiveSession())
        assertEquals(SessionKind.FASTING.name, restored.phaseType)
        assertEquals(fast.startEpochMs, restored.startEpochMs)
        assertEquals(0L, store.current().circadianSkippedUntilMs)
        assertEquals(1, db.dao().getAllSessions().size)
    }

    @Test
    fun undoCircadianRejectsWhenAnotherSessionIsActive() = runBlocking {
        val d = LocalDate.of(2026, 6, 15)
        val s0 = solar(d)
        val s1 = solar(d.plusDays(1))
        repo.syncCircadianState(s0.sunsetEpochMs + 30 * 60_000L, zone)
        val outcome = checkNotNull(
            repo.endActiveFastWithOutcome(s1.sunriseEpochMs + 10 * 60_000L, zoneId = zone)
        )
        val other = SessionEntity(
            startEpochMs = outcome.finished.endEpochMs!! + 5 * 60_000L,
            targetMinutes = 60,
            protocolId = FastingProtocol.CIRCADIAN.id,
            phaseType = SessionKind.EATING.name
        )
        val otherId = db.dao().upsertSession(other)
        assertFalse(repo.undoLastFastEnd(outcome))
        assertEquals(otherId, repo.getActiveSession()!!.id)
    }

    // --- Faz uyuşmazlığı onarımı ---

    @Test
    fun syncRepairsBrokenEatingSessionAtNight() = runBlocking {
        val d = LocalDate.of(2026, 6, 15)
        val s0 = solar(d)
        val s1 = solar(d.plusDays(1))
        // Eski Y-08 hatası: gece başlamış ~23 saatlik EATING kaydı.
        val badStart = s0.sunsetEpochMs + 20 * 60_000L
        db.dao().upsertSession(
            SessionEntity(
                startEpochMs = badStart,
                targetMinutes = 1419,
                protocolId = FastingProtocol.CIRCADIAN.id,
                phaseType = SessionKind.EATING.name
            )
        )
        assertTrue(repo.syncCircadianState(badStart + 30 * 60_000L, zone))
        val active = checkNotNull(repo.getActiveSession())
        assertEquals(SessionKind.FASTING.name, active.phaseType)
        assertEquals(badStart + 1_000L, active.startEpochMs)
        assertEquals(s1.sunriseEpochMs, active.targetEpochMs(store.current(), zone))
        assertEquals(
            0,
            db.dao().getAllSessions().count {
                it.phaseType == SessionKind.EATING.name && it.endEpochMs == null
            }
        )
    }

    // --- Manuel geçmiş/updatePastFast ve ilk dakika ---

    @Test
    fun manualPastFastUsesPassedProtocolTargetAndValidatesRange() = runBlocking {
        store.update { it.copy(protocolId = FastingProtocol.P16_8.id) }
        val now = System.currentTimeMillis()
        val start = now - 20 * 3_600_000L
        val end = now - 16 * 3_600_000L
        repo.addManualPastFast(start, end, FastingProtocol.P16_8.id, 16 * 60)

        val added = db.dao().getAllSessions().single()
        assertEquals(16 * 60, added.targetMinutes)
        assertFalse(added.completedTarget) // 4 saatlik kayıt 16:8 hedefini tamamlamaz
        assertEquals(FastingProtocol.P16_8.id, added.protocolId)
        assertEquals(SessionEntity.SOURCE_MANUAL, added.source)

        // Çakışan ekleme reddedilir.
        repo.addManualPastFast(start + 60_000L, end + 60_000L, FastingProtocol.P16_8.id, 16 * 60)
        assertEquals(1, db.dao().getAllSessions().size)
        // Gelecek bitiş reddedilir.
        repo.addManualPastFast(now - 60_000L, now + 60_000L, FastingProtocol.P16_8.id, 16 * 60)
        assertEquals(1, db.dao().getAllSessions().size)
        // end <= start reddedilir.
        repo.addManualPastFast(end, start, FastingProtocol.P16_8.id, 16 * 60)
        assertEquals(1, db.dao().getAllSessions().size)

        // Düzenleme: yeni imza; hedef 16:8 = 960 dk, süre 16 saat -> tamamlandı.
        val newStart = now - 20 * 3_600_000L
        val newEnd = now - 4 * 3_600_000L
        repo.updatePastFast(
            added.id, newStart, newEnd, FastingProtocol.P16_8.id, 16 * 60,
            FastingMood.CALM, "düzenlendi"
        )
        val updated = checkNotNull(db.dao().getSessionById(added.id))
        assertEquals(newStart, updated.startEpochMs)
        assertEquals(newEnd, updated.endEpochMs)
        assertEquals(16 * 60, updated.targetMinutes)
        assertEquals(FastingProtocol.P16_8.id, updated.protocolId)
        assertTrue(updated.completedTarget)
        assertEquals(FastingMood.CALM.id, updated.mood)
        assertEquals("düzenlendi", updated.note)

        // Gelecek bitiş reddedilir; mevcut değer korunur.
        repo.updatePastFast(
            added.id, newStart, now + 3_600_000L, FastingProtocol.P16_8.id, 16 * 60, null, null
        )
        assertEquals(newEnd, db.dao().getSessionById(added.id)!!.endEpochMs)
        // end <= start reddedilir.
        repo.updatePastFast(
            added.id, newEnd, newStart, FastingProtocol.P16_8.id, 16 * 60, null, null
        )
        assertEquals(newEnd, db.dao().getSessionById(added.id)!!.endEpochMs)

        // Hedef 60..168*60 aralığına sıkıştırılır; completedTarget süre/hedeften yeniden hesaplanır.
        repo.updatePastFast(
            added.id, newStart, newEnd, FastingProtocol.P36.id, 999_999, null, null
        )
        val clamped = checkNotNull(db.dao().getSessionById(added.id))
        assertEquals(168 * 60, clamped.targetMinutes)
        assertEquals(FastingProtocol.P36.id, clamped.protocolId)
        assertFalse(clamped.completedTarget)
    }

    @Test
    fun endingSubMinuteFastNeverProducesFutureEnd() = runBlocking {
        store.update { it.copy(protocolId = FastingProtocol.P16_8.id, autoEatingWindow = true) }
        val now = System.currentTimeMillis()
        repo.startFast(now - 5_000L, zoneId = zone)
        val outcome = checkNotNull(repo.endActiveFastWithOutcome(System.currentTimeMillis(), zoneId = zone))
        val end = checkNotNull(outcome.finished.endEpochMs)
        assertTrue("Bitiş gelecekte olmamalı: $end", end <= System.currentTimeMillis())
        assertTrue(end > outcome.finished.startEpochMs)
    }

    // --- Yedek içe aktarma: cihaza özel alanlar sıfırlanır ---

    @Test
    fun importBackupResetsDeviceSpecificSettings() = runBlocking {
        store.update {
            it.copy(
                onboarded = true,
                autoBackupEnabled = true,
                autoBackupTreeUri = "content://old-device/tree",
                lastAutoBackupOkMs = 111L,
                lastAutoBackupAttemptMs = 222L,
                lastAutoBackupError = "write",
                lastAlertedSessionId = 333L,
                lastAlertedTargetMs = 444L,
                circadianSkippedUntilMs = 555L
            )
        }
        val raw = """
            {
              "app": "fasila",
              "schemaVersion": 1,
              "settings": {
                "protocolId": "16:8",
                "autoBackupEnabled": true,
                "autoBackupTreeUri": "content://other-device/tree",
                "lastAutoBackupOkMs": 5,
                "lastAutoBackupAttemptMs": 6,
                "lastAutoBackupError": "permission",
                "lastAlertedSessionId": 7,
                "lastAlertedTargetMs": 8,
                "circadianSkippedUntilMs": 123456789
              },
              "sessions": [],
              "restDays": []
            }
        """.trimIndent()
        assertTrue(repo.importBackupJson(raw))
        val s = store.current()
        assertEquals(FastingProtocol.P16_8.id, s.protocolId)
        assertFalse(s.autoBackupEnabled)
        assertEquals("", s.autoBackupTreeUri)
        assertEquals(0L, s.lastAutoBackupOkMs)
        assertEquals(0L, s.lastAutoBackupAttemptMs)
        assertEquals("", s.lastAutoBackupError)
        assertEquals(-1L, s.lastAlertedSessionId)
        assertEquals(0L, s.lastAlertedTargetMs)
        assertEquals(0L, s.circadianSkippedUntilMs)
    }
    @Test
    fun undoAfterCompletedCircadianFastStaysActiveAcrossSync() = runBlocking {
        val date = LocalDate.of(2026, 6, 15)
        val solar = SolarCalculator.calculate(date, 39.9334, 32.8597, zone)
        val nextDaySolar = SolarCalculator.calculate(date.plusDays(1), 39.9334, 32.8597, zone)
        val nightMs = solar.sunsetEpochMs + 30 * 60_000L
        repo.syncCircadianState(nightMs, zone)
        val fast = checkNotNull(repo.getActiveSession())
        val afterSunriseMs = nextDaySolar.sunriseEpochMs + 10 * 60_000L

        // Normal (hedefi dolmuş) bitiş: sirkadiyen semantiği gereği yeme oturumu sync ile açılır.
        val outcome = checkNotNull(repo.endActiveFastWithOutcome(afterSunriseMs, zoneId = zone))
        assertTrue(repo.syncCircadianState(afterSunriseMs + 1_000L, zone))
        assertEquals(SessionKind.EATING.name, repo.getActiveSession()?.phaseType)

        // "Geri Al": otomatik yeme silinir, oruç aktif olarak geri gelir ve reopened işaretlenir.
        assertTrue(repo.undoLastFastEnd(outcome))
        val restored = checkNotNull(repo.getActiveSession())
        assertEquals(fast.id, restored.id)
        assertEquals(SessionKind.FASTING.name, restored.phaseType)
        assertNull(restored.endEpochMs)

        // Bir sonraki sync, geri alınan tamamlanmış sirkadiyen orucu tekrar kapatmamalı.
        assertFalse(repo.syncCircadianState(afterSunriseMs + 2_000L, zone))
        val stillActive = checkNotNull(repo.getActiveSession())
        assertEquals(fast.id, stillActive.id)
        assertNull(stillActive.endEpochMs)

        // Kullanıcı elle bitirince reopened işareti kalkar ve yeme oturumu normal şekilde açılır.
        val secondEnd = repo.endActiveFastWithOutcome(afterSunriseMs + 3_000L, zoneId = zone)
        assertNotNull(secondEnd)
        assertTrue(repo.syncCircadianState(afterSunriseMs + 4_000L, zone))
        assertEquals(SessionKind.EATING.name, repo.getActiveSession()?.phaseType)
    }
}

package com.lyldz.fasila

import android.app.Application
import android.content.ComponentName
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lyldz.fasila.core.ActiveSessionState
import com.lyldz.fasila.core.FastingEngine
import com.lyldz.fasila.core.FastingProtocol
import com.lyldz.fasila.core.SessionKind
import com.lyldz.fasila.core.SolarCalculator
import com.lyldz.fasila.data.FasilaSettings
import com.lyldz.fasila.data.SessionEntity
import com.lyldz.fasila.ui.FasilaUiState
import com.lyldz.fasila.ui.HomeScreen
import com.lyldz.fasila.ui.theme.FasilaTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * Ana ekran P0 davranışları: B-06 atlandı durumu (P0-2), Y-02 aktif protokol eylemleri,
 * P0-10 mola onayı. Ağ/DB gerektirmeyen saf Compose durumlarıyla doğrular.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-normal-xxhdpi")
class HomeSkippedAndActionsTest {

    private val compose = createAndroidComposeRule<ComponentActivity>()

    private val registerActivity = object : ExternalResource() {
        override fun before() {
            val app = ApplicationProvider.getApplicationContext<Application>()
            shadowOf(app.packageManager)
                .addActivityIfNotPresent(ComponentName(app, ComponentActivity::class.java))
        }
    }

    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(registerActivity).around(compose)

    private val zone: ZoneId = ZoneId.systemDefault()

    private fun tap(text: String) {
        val node = compose.onNodeWithText(text)
        runCatching { node.performScrollTo() }
        node.performClick()
    }

    private fun ms(y: Int, mo: Int, d: Int, h: Int, mi: Int): Long =
        ZonedDateTime.of(y, mo, d, h, mi, 0, 0, zone).toInstant().toEpochMilli()

    private fun uiState(
        settings: FasilaSettings,
        active: SessionEntity?,
        now: Long,
        restToday: Boolean = false
    ): FasilaUiState {
        val activeState = active?.let {
            ActiveSessionState(
                id = it.id,
                kind = if (it.phaseType == SessionKind.EATING.name) SessionKind.EATING else SessionKind.FASTING,
                protocolId = it.protocolId,
                startEpochMs = it.startEpochMs,
                targetMinutes = it.targetMinutes
            )
        }
        val todayEpoch = Instant.ofEpochMilli(now).atZone(zone).toLocalDate().toEpochDay()
        return FasilaUiState(
            settings = settings,
            activeSession = active,
            timerSnapshot = FastingEngine.snapshot(activeState, settings.protocol, now),
            circadianSchedule = SolarCalculator.scheduleAt(
                nowEpochMs = now,
                latitude = settings.latitude,
                longitude = settings.longitude,
                zoneId = zone,
                sunsetOffsetMin = settings.sunsetOffsetMin,
                sunriseOffsetMin = settings.sunriseOffsetMin
            ),
            restEpochDays = if (restToday) setOf(todayEpoch) else emptySet(),
            isTodayRestDay = restToday,
            nowEpochMs = now,
            isLoaded = true
        )
    }

    private fun setHome(state: FasilaUiState, onToggleRest: () -> Unit = {}) {
        compose.setContent {
            FasilaTheme(darkTheme = true) {
                HomeScreen(
                    state = state,
                    hasUpdateAvailable = false,
                    onOpenSettings = {},
                    onOpenFullHistory = {},
                    onStartFast = {},
                    onEndFast = { _, _, _ -> },
                    onStopEating = {},
                    onAdjustStart = {},
                    onSelectProtocol = { _, _, _, _ -> },
                    onToggleTodayRest = onToggleRest,
                    onUpdateSettings = {},
                    onSetManualLocation = { _, _ -> },
                    onRequestGpsLocation = {}
                )
            }
        }
    }

    @Test
    fun skippedCircadianDayShowsSkippedStatusAndNoMisleadingRestCta() {
        val now = ms(2026, 12, 28, 9, 0)
        val skipUntil = ms(2026, 12, 29, 6, 40)
        val settings = FasilaSettings(
            protocolId = FastingProtocol.CIRCADIAN.id,
            circadianSkippedUntilMs = skipUntil
        )
        setHome(uiState(settings, active = null, now = now))

        // B-06: durum etiketi "BUGÜN ATLANDI", büyük saat gün doğumu (saniyesiz), alt satır göreli.
        compose.onNodeWithText("BUGÜN ATLANDI", useUnmergedTree = true).assertExists()
        assertTrue(compose.onAllNodesWithText("06:40", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())
        assertTrue(compose.onAllNodesWithText("Devam: Yarın 06:40", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())
        // Atlanan günde yanıltıcı "Bugünü Mola Günü Yap" CTA'sı gösterilmez.
        compose.onNodeWithText("Bugünü Mola Günü Yap").assertDoesNotExist()
        compose.onNodeWithText("Orucu Başlat").assertDoesNotExist()
    }

    @Test
    fun circadianFastRestCtaAsksForConfirmationBeforeToggling() {
        val now = ms(2026, 12, 28, 21, 0)
        val start = ms(2026, 12, 28, 18, 30)
        val settings = FasilaSettings(protocolId = FastingProtocol.CIRCADIAN.id)
        val active = SessionEntity(
            id = 7L,
            startEpochMs = start,
            targetMinutes = 12 * 60,
            protocolId = FastingProtocol.CIRCADIAN.id,
            phaseType = SessionKind.FASTING.name
        )
        var toggleCount = 0
        setHome(uiState(settings, active, now), onToggleRest = { toggleCount++ })

        tap("Bugünü Mola Günü Yap")
        // P0-10: önce onay diyaloğu; onaylanmadan mola işaretlenmez.
        compose.onNodeWithText("Mola günü işaretlensin mi?").assertExists()
        compose.onNodeWithText("Bugünkü sirkadiyen orucunuz silinecek ve kısmi kayıt tutulmayacak. Devam edilsin mi?")
            .assertExists()
        assertTrue(toggleCount == 0)

        tap("Mola günü yap")
        compose.waitForIdle()
        assertTrue(toggleCount == 1)
        compose.onNodeWithText("Mola günü işaretlensin mi?").assertDoesNotExist()

        // "İptal" yolu da işaretlemez.
        tap("Bugünü Mola Günü Yap")
        compose.onNodeWithText("Mola günü işaretlensin mi?").assertExists()
        tap("İptal")
        compose.waitForIdle()
        assertTrue(toggleCount == 1)
        compose.onNodeWithText("Mola günü işaretlensin mi?").assertDoesNotExist()
    }

    @Test
    fun activeNonCircadianEatingUsesActiveProtocolActionsEvenWhenSettingIsCircadian() {
        val now = ms(2026, 12, 28, 14, 0)
        // Ayar sirkadiyen olsa bile süren oturum 16:8 yeme penceresi (ör. "Sonraki oruçta uygula").
        val settings = FasilaSettings(protocolId = FastingProtocol.CIRCADIAN.id)
        val active = SessionEntity(
            id = 9L,
            startEpochMs = ms(2026, 12, 28, 12, 0),
            targetMinutes = 8 * 60,
            protocolId = FastingProtocol.P16_8.id,
            phaseType = SessionKind.EATING.name
        )
        setHome(uiState(settings, active, now))

        // Y-02: aktif protokolün eylemleri: erken başlat + pencereyi kapat; mola CTA'sı yok.
        compose.onNodeWithText("Oruca Erken Başla").assertExists()
        compose.onNodeWithText("Pencereyi Kapat").assertExists()
        compose.onNodeWithText("Bugünü Mola Günü Yap").assertDoesNotExist()
    }

    @Test
    fun activeNonCircadianFastUsesEndFastAndEditStart() {
        val now = ms(2026, 12, 28, 14, 0)
        val settings = FasilaSettings(protocolId = FastingProtocol.CIRCADIAN.id)
        val active = SessionEntity(
            id = 11L,
            startEpochMs = ms(2026, 12, 28, 6, 0),
            targetMinutes = 16 * 60,
            protocolId = FastingProtocol.P16_8.id,
            phaseType = SessionKind.FASTING.name
        )
        setHome(uiState(settings, active, now))

        // Y-02: sirkadiyen-dışı oruçta "Orucu Bitir" (erken bitir değil) ve başlangıç düzenleme.
        compose.onNodeWithText("Orucu Bitir").assertExists()
        compose.onNodeWithText("Orucu Erken Bitir").assertDoesNotExist()
        compose.onNodeWithContentDescription("Başlangıç saatini düzenle").assertExists()
    }
}

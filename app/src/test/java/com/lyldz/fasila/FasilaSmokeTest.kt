package com.lyldz.fasila

import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.printToString
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Gerçek MainActivity'yi açıp onboarding -> sayaç -> geçmiş -> ayarlar akışını
 * Robolectric üzerinde doğrular. Yalnızca CI=true veya FASILA_SMOKE=1 ile çalışır.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-normal-xxhdpi")
class FasilaSmokeTest {

    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private fun waitFor(text: String) {
        try {
            compose.waitUntil(20_000L) {
                compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
            }
        } catch (e: ComposeTimeoutException) {
            throw AssertionError("'$text' bulunamadı. Ekran:\n" + compose.onRoot().printToString(), e)
        }
    }

    private fun tap(text: String) {
        waitFor(text)
        val node = compose.onNodeWithText(text)
        runCatching { node.performScrollTo() }
        node.performClick()
    }

    @Test
    fun onboardingThenCoreTabsAndTimerFlowWithoutCrashing() {
        // 3 adımlı kurulum
        tap("Devam")
        tap("Devam")
        tap("Fasıla'ya Başla")

        // Ana sayaç ekranı açılır, oruç başlatılır
        waitFor("Orucu Başlat")
        tap("Orucu Başlat")
        waitFor("Orucu Bitir")

        // Geçmiş ve Ayarlar sekmeleri çökmeden açılır
        tap("Geçmiş")
        waitFor("Geçmiş ve İstatistikler")
        tap("Ayarlar")
        waitFor("Tam Ekran ve Bildirimler")
    }
}

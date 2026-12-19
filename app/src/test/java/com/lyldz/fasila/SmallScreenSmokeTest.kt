package com.lyldz.fasila

import android.content.Context
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.printToString
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lyldz.fasila.data.FasilaDatabase
import com.lyldz.fasila.data.SettingsStore
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Küçük ekranlı telefonlarda (360×640 dp) taşma veya çökme olmadığını doğrular.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "w360dp-h640dp-normal-xhdpi")
class SmallScreenSmokeTest {

    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    @After
    fun teardown() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        runBlocking {
            SettingsStore(ctx).resetToDefaults(keepOnboarded = false)
            val dao = FasilaDatabase.get(ctx).dao()
            dao.clearSessions()
            dao.clearRestDays()
        }
    }

    private fun waitFor(text: String) {
        try {
            compose.waitUntil(20_000L) {
                compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
            }
        } catch (e: ComposeTimeoutException) {
            throw AssertionError("'$text' bulunamadı. Ekran:\n" + compose.onRoot().printToString(), e)
        }
    }

    private fun tapDesc(desc: String) {
        try {
            compose.waitUntil(20_000L) {
                compose.onAllNodesWithContentDescription(desc, substring = true).fetchSemanticsNodes().isNotEmpty()
            }
        } catch (e: ComposeTimeoutException) {
            throw AssertionError("'$desc' (açıklama) bulunamadı. Ekran:\n" + compose.onRoot().printToString(), e)
        }
        compose.onAllNodesWithContentDescription(desc, substring = true)[0].performClick()
    }

    private fun tap(text: String) {
        waitFor(text)
        val node = compose.onNodeWithText(text)
        runCatching { node.performScrollTo() }
        node.performClick()
    }

    @Test
    fun fitsCleanlyOn360x640SmallScreen() {
        tap("Devam")
        tap("Devam")
        tap("Fasıla'ya Başla")

        tap("Orucu Başlat")
        waitFor("Orucu Bitir")

        tapDesc("Fazlar ve Geçmiş")
        waitFor("FAZ AKIŞI")
        tap("Tüm geçmiş")
        waitFor("Geçmiş ve İstatistikler")
        tap("‹ Geri")
        waitFor("Orucu Bitir")

        tapDesc("Ayarlar")
        waitFor("Protokol ve Döngü")
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Tam Ekran ve Bildirimler"))
        waitFor("Tam Ekran ve Bildirimler")
    }
}

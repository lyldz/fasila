package com.lyldz.fasila

import android.app.Application
import android.content.ComponentName
import androidx.activity.ComponentActivity
import androidx.compose.material3.Text
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lyldz.fasila.ui.FasilaUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import java.time.ZoneId

@RunWith(AndroidJUnit4::class)
class LoadingGateTest {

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

    @Test
    fun initialStateIsNotLoaded() {
        assertFalse(FasilaUiState().isLoaded)
    }

    @Test
    fun contentIsHiddenUntilLoaded() {
        val loaded = mutableStateOf(false)
        compose.setContent { LoadingGate(loaded.value) { Text("kurulum") } }
        compose.onNodeWithText("kurulum").assertDoesNotExist()

        loaded.value = true
        compose.onNodeWithText("kurulum").assertExists()
    }

    @Test
    fun showsStaticBrandWhileLoadingInsteadOfBlankScreen() {
        // P0-9: DataStore okunurken pencerenin kendi zeminiyle uyumlu statik marka duruşu görünür.
        compose.setContent { LoadingGate(false) { Text("kurulum") } }
        compose.onNodeWithText("fasıla").assertExists()
        compose.onNodeWithText("kurulum").assertDoesNotExist()
    }

    @Test
    fun slowScreenStateIgnoresSecondTicksButNotDayChange() {
        val zone = ZoneId.of("Europe/Istanbul")
        val noon = 1_798_362_000_000L
        fun pinned(now: Long) = FasilaUiState(nowEpochMs = now).pinnedForSlowScreens(zone)

        assertEquals(pinned(noon), pinned(noon + 1_000L))
        assertNotEquals(pinned(noon), pinned(noon + 86_400_000L))
    }
}

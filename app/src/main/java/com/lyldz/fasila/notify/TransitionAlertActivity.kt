package com.lyldz.fasila.notify

import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import com.lyldz.fasila.FasilaApp
import com.lyldz.fasila.MainActivity
import com.lyldz.fasila.R
import com.lyldz.fasila.core.FastingProtocol
import com.lyldz.fasila.core.MetabolicPhase
import com.lyldz.fasila.core.SolarCalculator
import com.lyldz.fasila.data.FasilaDatabase
import com.lyldz.fasila.data.FasilaRepository
import com.lyldz.fasila.data.SessionEntity
import com.lyldz.fasila.data.SettingsStore
import com.lyldz.fasila.ui.Format
import com.lyldz.fasila.ui.theme.FasilaTheme
import com.lyldz.fasila.ui.theme.LocalFasilaColors
import kotlinx.coroutines.launch
import java.time.ZoneId

enum class TransitionKind {
    FAST_DONE,
    EAT_DONE,
    CIRCADIAN_SUNSET;

    companion object {
        fun fromName(raw: String?): TransitionKind =
            entries.firstOrNull { it.name == raw } ?: FAST_DONE
    }
}

private data class AlertPayload(
    val kind: TransitionKind,
    val protocolId: String,
    val startMs: Long,
    val targetMs: Long,
    val cityName: String,
    val isTest: Boolean
)

/**
 * Tam Vakti (PrayerAlertActivity) yaklaşımı + Palet 3 sağdaki düzen (Senaryo 2):
 * Kilit ekranı üstünde açılır, OLED/pil koruması için 60 sn ekran ışığı ve 5 dk otomatik kapanma uygular.
 */
class TransitionAlertActivity : ComponentActivity() {

    private val handler = Handler(Looper.getMainLooper())
    private var payloadState by mutableStateOf(
        AlertPayload(TransitionKind.FAST_DONE, FastingProtocol.P16_8.id, 0L, 0L, "İstanbul", false)
    )

    private val screenOffReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == Intent.ACTION_SCREEN_OFF) {
                finishAndRemoveTask()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        showOverLockscreen()
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }

        payloadState = parseIntent(intent)

        ContextCompat.registerReceiver(
            this,
            screenOffReceiver,
            IntentFilter(Intent.ACTION_SCREEN_OFF),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        scheduleTimeouts()

        setContent {
            FasilaTheme(darkTheme = true) {
                TransitionAlertScreen(
                    payload = payloadState,
                    onPrimaryAction = { handlePrimaryAction() },
                    onExtendAction = { handleExtendAction() },
                    onDismiss = {
                        Notifier.cancelTransitionAlert(this)
                        finishAndRemoveTask()
                    }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        payloadState = parseIntent(intent)
        scheduleTimeouts()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        runCatching { unregisterReceiver(screenOffReceiver) }
        super.onDestroy()
    }

    private fun parseIntent(src: Intent?): AlertPayload {
        val now = System.currentTimeMillis()
        val kind = TransitionKind.fromName(src?.getStringExtra(EXTRA_KIND))
        val protocolId = FastingProtocol.fromId(src?.getStringExtra(EXTRA_PROTOCOL)).id
        val targetMs = src?.getLongExtra(EXTRA_TARGET_MS, now)?.takeIf { it > 0L } ?: now
        val startMs = src?.getLongExtra(EXTRA_START_MS, targetMs - 16 * 3_600_000L)
            ?.takeIf { it > 0L } ?: (targetMs - 16 * 3_600_000L)
        val city = src?.getStringExtra(EXTRA_CITY)?.take(40)?.ifBlank { "İstanbul" } ?: "İstanbul"
        val isTest = src?.getBooleanExtra(EXTRA_IS_TEST, false) ?: false
        return AlertPayload(kind, protocolId, startMs, targetMs, city, isTest)
    }

    private fun showOverLockscreen() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }
    }

    private fun scheduleTimeouts() {
        handler.removeCallbacksAndMessages(null)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        handler.postDelayed({ window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }, KEEP_SCREEN_MS)
        handler.postDelayed({ finishAndRemoveTask() }, AUTO_CLOSE_MS)
    }

    private fun handlePrimaryAction() {
        val current = payloadState
        Notifier.cancelTransitionAlert(this)
        if (!current.isTest) {
            FasilaApp.appScope.launch {
                val repo = FasilaRepository(
                    dao = FasilaDatabase.get(applicationContext).dao(),
                    settingsStore = SettingsStore(applicationContext)
                )
                if (current.kind == TransitionKind.FAST_DONE) {
                    repo.endActiveFast(System.currentTimeMillis(), null, null, SessionEntity.SOURCE_ALERT)
                } else {
                    repo.startFast(System.currentTimeMillis(), SessionEntity.SOURCE_ALERT)
                }
                FasilaApp.syncSystemSurfaces(applicationContext)
            }
        }
        val km = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        if (km?.isKeyguardLocked == true) {
            km.requestDismissKeyguard(this, null)
        }
        startActivity(
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
        )
        finishAndRemoveTask()
    }

    private fun handleExtendAction() {
        val current = payloadState
        Notifier.cancelTransitionAlert(this)
        if (!current.isTest) {
            FasilaApp.appScope.launch {
                val settingsStore = SettingsStore(applicationContext)
                val settings = settingsStore.current()
                val repo = FasilaRepository(
                    dao = FasilaDatabase.get(applicationContext).dao(),
                    settingsStore = settingsStore
                )
                repo.extendActiveTarget(settings.snoozeMinutes)
                FasilaApp.syncSystemSurfaces(applicationContext)
            }
        }
        finishAndRemoveTask()
    }

    companion object {
        const val EXTRA_KIND = "extra_kind"
        const val EXTRA_PROTOCOL = "extra_protocol"
        const val EXTRA_START_MS = "extra_start_ms"
        const val EXTRA_TARGET_MS = "extra_target_ms"
        const val EXTRA_CITY = "extra_city"
        const val EXTRA_IS_TEST = "extra_is_test"

        private const val KEEP_SCREEN_MS = 60_000L
        private const val AUTO_CLOSE_MS = 300_000L
    }
}

@Composable
private fun TransitionAlertScreen(
    payload: AlertPayload,
    onPrimaryAction: () -> Unit,
    onExtendAction: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalFasilaColors.current
    val zone = ZoneId.systemDefault()
    val protocol = FastingProtocol.fromId(payload.protocolId)

    val badgeText = when (payload.kind) {
        TransitionKind.FAST_DONE -> stringResource(R.string.alert_badge_fast_done)
        TransitionKind.EAT_DONE -> stringResource(R.string.alert_badge_eat_done)
        TransitionKind.CIRCADIAN_SUNSET -> stringResource(R.string.alert_badge_circadian)
    }

    val contextLabel = when (payload.kind) {
        TransitionKind.CIRCADIAN_SUNSET -> "${payload.cityName} · Gün Batımı"
        else -> protocol.title
    }

    val mainClock = when (payload.kind) {
        TransitionKind.FAST_DONE -> Format.clockHms((payload.targetMs - payload.startMs).coerceAtLeast(0L))
        else -> Format.timeOnly(payload.targetMs, zone)
    }

    val subLabel = when (payload.kind) {
        TransitionKind.FAST_DONE ->
            "${Format.relativeDateTime(payload.startMs, zoneId = zone)} → ${Format.timeOnly(payload.targetMs, zone)}"
        else -> stringResource(R.string.alert_badge_eat_done)
    }

    val boxTitle = when (payload.kind) {
        TransitionKind.FAST_DONE -> {
            val phase = MetabolicPhase.atElapsedMs((payload.targetMs - payload.startMs).coerceAtLeast(0L))
            "Evre ${phase.index} · ${phase.title}"
        }
        TransitionKind.CIRCADIAN_SUNSET -> {
            val nextSunrise = SolarCalculator.nextFastingTargetMs(
                startEpochMs = payload.targetMs,
                latitude = 41.0082,
                longitude = 28.9784,
                zoneId = zone,
                sunriseOffsetMin = 0
            )
            stringResource(
                R.string.alert_circadian_window,
                Format.timeOnly(payload.targetMs, zone),
                Format.timeOnly(nextSunrise, zone),
                Format.compactHmFromMs(nextSunrise - payload.targetMs)
            )
        }
        TransitionKind.EAT_DONE -> stringResource(R.string.action_start_fast)
    }

    val boxSubtitle = when (payload.kind) {
        TransitionKind.FAST_DONE -> stringResource(R.string.alert_subtitle_fast_done)
        else -> stringResource(R.string.alert_subtitle_eat_done)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(
                        Color(0x33E07A5F),
                        Color(0x20818CF8),
                        colors.background
                    )
                )
            )
            .safeDrawingPadding()
            .padding(horizontal = 24.dp, vertical = 20.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(top = 20.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = colors.card,
                    border = BorderStroke(1.5.dp, colors.cardBorder),
                    modifier = Modifier.size(84.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Image(
                            painter = painterResource(R.drawable.ic_wordmark),
                            contentDescription = stringResource(R.string.app_name),
                            modifier = Modifier.size(56.dp)
                        )
                    }
                }

                Spacer(Modifier.height(22.dp))

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = colors.indigoSoft,
                    border = BorderStroke(1.dp, colors.indigo)
                ) {
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelMedium,
                        letterSpacing = 1.2.sp,
                        color = colors.indigo,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                    )
                }

                Spacer(Modifier.height(14.dp))
                Text(
                    text = contextLabel,
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.text
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = mainClock,
                    fontSize = 52.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.text
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = subLabel,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.mutedText,
                    textAlign = TextAlign.Center
                )
            }

            Surface(
                shape = RoundedCornerShape(18.dp),
                color = colors.card,
                border = BorderStroke(1.dp, colors.cardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = boxTitle,
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.copper,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = boxSubtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.mutedText,
                        textAlign = TextAlign.Center
                    )
                }
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onPrimaryAction,
                    shape = RoundedCornerShape(28.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.copper,
                        contentColor = colors.onAccent
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                ) {
                    Text(
                        text = stringResource(
                            if (payload.kind == TransitionKind.FAST_DONE) R.string.alert_action_finish_and_eat
                            else R.string.alert_action_start_fast
                        ),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }

                OutlinedButton(
                    onClick = onExtendAction,
                    shape = RoundedCornerShape(26.dp),
                    border = BorderStroke(1.5.dp, colors.cardBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                ) {
                    Text(
                        text = stringResource(
                            if (payload.kind == TransitionKind.FAST_DONE) R.string.action_extend_30
                            else R.string.action_delay_30
                        ),
                        color = colors.text,
                        style = MaterialTheme.typography.titleMedium
                    )
                }

                TextButton(onClick = onDismiss) {
                    Text(
                        text = stringResource(
                            if (payload.kind == TransitionKind.FAST_DONE) R.string.alert_action_close_continue
                            else R.string.action_close
                        ),
                        color = colors.mutedText,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    }
}

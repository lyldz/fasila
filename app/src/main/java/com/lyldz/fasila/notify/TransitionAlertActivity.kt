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
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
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
import com.lyldz.fasila.core.TurkeyCities
import com.lyldz.fasila.data.FasilaDatabase
import com.lyldz.fasila.data.FasilaRepository
import com.lyldz.fasila.data.SessionEntity
import com.lyldz.fasila.data.SettingsStore
import com.lyldz.fasila.ui.Format
import com.lyldz.fasila.ui.pressScale
import com.lyldz.fasila.ui.theme.FasilaTheme
import com.lyldz.fasila.ui.theme.LocalFasilaColors
import java.time.Instant
import java.time.ZoneId
import kotlin.math.min
import kotlinx.coroutines.launch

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
    val latitude: Double,
    val longitude: Double,
    val sunriseOffsetMin: Int,
    val sunsetOffsetMin: Int,
    val autoEatingWindow: Boolean,
    val snoozeMinutes: Int,
    val keepScreenSec: Int,
    val autoCloseMin: Int,
    val isTest: Boolean,
    /** Uyarıyı doğuran oturum; eski/geçersiz uyarıda eylem yapılmaması için (P0-6). */
    val sessionId: Long? = null
)

/**
 * Kilit ekranı üstünde açılır; ayarlanabilir ekran ışığı ve otomatik kapanma süreleriyle OLED/pil koruması uygular.
 */
class TransitionAlertActivity : ComponentActivity() {

    private val handler = Handler(Looper.getMainLooper())
    private var payloadState by mutableStateOf(
        AlertPayload(
            kind = TransitionKind.FAST_DONE,
            protocolId = FastingProtocol.P16_8.id,
            startMs = 0L,
            targetMs = 0L,
            cityName = TurkeyCities.defaultCity.name,
            latitude = TurkeyCities.defaultCity.latitude,
            longitude = TurkeyCities.defaultCity.longitude,
            sunriseOffsetMin = 0,
            sunsetOffsetMin = 0,
            autoEatingWindow = true,
            snoozeMinutes = 30,
            keepScreenSec = 60,
            autoCloseMin = 5,
            isTest = false
        )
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
        scheduleTimeouts(payloadState)

        setContent {
            FasilaTheme(darkTheme = true) {
                TransitionAlertScreen(
                    payload = payloadState,
                    onPrimaryAction = { handlePrimaryAction() },
                    onExtendAction = { handleExtendAction() },
                    onOpenApp = { openMainApp() },
                    onMarkRestToday = { handleMarkRestToday() },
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
        val parsed = parseIntent(intent)
        payloadState = parsed
        scheduleTimeouts(parsed)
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
        val city = src?.getStringExtra(EXTRA_CITY)?.take(64)?.ifBlank { TurkeyCities.defaultCity.name }
            ?: TurkeyCities.defaultCity.name
        val lat = src?.getDoubleExtra(EXTRA_LATITUDE, TurkeyCities.defaultCity.latitude)
            ?.takeIf { it.isFinite() }?.coerceIn(-89.9, 89.9) ?: TurkeyCities.defaultCity.latitude
        val lon = src?.getDoubleExtra(EXTRA_LONGITUDE, TurkeyCities.defaultCity.longitude)
            ?.takeIf { it.isFinite() }?.coerceIn(-180.0, 180.0) ?: TurkeyCities.defaultCity.longitude
        val sunriseOff = (src?.getIntExtra(EXTRA_SUNRISE_OFFSET_MIN, 0) ?: 0).coerceIn(-120, 120)
        val sunsetOff = (src?.getIntExtra(EXTRA_SUNSET_OFFSET_MIN, 0) ?: 0).coerceIn(-120, 120)
        val autoEat = src?.getBooleanExtra(EXTRA_AUTO_EATING, true) ?: true
        val snooze = (src?.getIntExtra(EXTRA_SNOOZE_MIN, 30) ?: 30).coerceIn(5, 120)
        val keepSec = (src?.getIntExtra(EXTRA_KEEP_SCREEN_SEC, 60) ?: 60).coerceIn(15, 300)
        val closeMin = (src?.getIntExtra(EXTRA_AUTO_CLOSE_MIN, 5) ?: 5).coerceIn(1, 30)
        val isTest = src?.getBooleanExtra(EXTRA_IS_TEST, false) ?: false
        val sessionId = src?.getLongExtra(AlertScheduler.EXTRA_SESSION_ID, -1L)?.takeIf { it > 0L }
        return AlertPayload(
            kind = kind,
            protocolId = protocolId,
            startMs = startMs,
            targetMs = targetMs,
            cityName = city,
            latitude = lat,
            longitude = lon,
            sunriseOffsetMin = sunriseOff,
            sunsetOffsetMin = sunsetOff,
            autoEatingWindow = autoEat,
            snoozeMinutes = snooze,
            keepScreenSec = keepSec,
            autoCloseMin = closeMin,
            isTest = isTest,
            sessionId = sessionId
        )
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

    private fun scheduleTimeouts(payload: AlertPayload) {
        handler.removeCallbacksAndMessages(null)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        handler.postDelayed(
            { window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) },
            payload.keepScreenSec * 1000L
        )
        handler.postDelayed(
            { finishAndRemoveTask() },
            payload.autoCloseMin * 60_000L
        )
    }

    /**
     * P0-6: Uyarıyı doğuran oturum hâlâ güncel mi? Ekran açıkken oturum bitmiş, başka bir
     * oturum başlamış ya da kullanıcı menüden farklı bir işlem yapmışsa eski uyarının
     * düğmeleri veriyi bozmamalıdır. Sirkadiyen geçişte yeni oturum [AlertPayload.targetMs]
     * anında başladığı için `startEpochMs == targetMs` de kabul edilir (mola butonu çalışsın).
     * Test uyarılarında ve oturum kimliği taşınmayan eski intent'lerde doğrulama yapılmaz.
     */
    private suspend fun payloadStillRelevant(payload: AlertPayload): Boolean {
        if (payload.isTest) return true
        val sessionId = payload.sessionId ?: return true
        val active = FasilaDatabase.get(applicationContext).dao().getActiveSession()
        return active != null && (active.id == sessionId || active.startEpochMs == payload.targetMs)
    }

    private fun handlePrimaryAction() {
        val current = payloadState
        Notifier.cancelTransitionAlert(this)
        if (!current.isTest) {
            FasilaApp.appScope.launch {
                // Yalnızca uyarı hâlâ güncelse orucu bitir / başlat; değilse yalnız uygulamayı aç.
                if (!payloadStillRelevant(current)) return@launch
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
        openMainApp()
    }

    private fun handleExtendAction() {
        val current = payloadState
        Notifier.cancelTransitionAlert(this)
        if (!current.isTest) {
            FasilaApp.appScope.launch {
                if (!payloadStillRelevant(current)) return@launch
                val settingsStore = SettingsStore(applicationContext)
                val repo = FasilaRepository(
                    dao = FasilaDatabase.get(applicationContext).dao(),
                    settingsStore = settingsStore
                )
                repo.extendActiveTarget(current.snoozeMinutes)
                FasilaApp.syncSystemSurfaces(applicationContext)
            }
        }
        finishAndRemoveTask()
    }

    private fun handleMarkRestToday() {
        val current = payloadState
        Notifier.cancelTransitionAlert(this)
        if (!current.isTest) {
            FasilaApp.appScope.launch {
                if (!payloadStillRelevant(current)) return@launch
                val repo = FasilaRepository(
                    dao = FasilaDatabase.get(applicationContext).dao(),
                    settingsStore = SettingsStore(applicationContext)
                )
                val todayEpoch = Instant.ofEpochMilli(System.currentTimeMillis())
                    .atZone(ZoneId.systemDefault())
                    .toLocalDate()
                    .toEpochDay()
                repo.toggleRestDay(todayEpoch, isRest = true)
                FasilaApp.syncSystemSurfaces(applicationContext)
            }
        }
        finishAndRemoveTask()
    }

    private fun openMainApp() {
        Notifier.cancelTransitionAlert(this)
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

    companion object {
        const val EXTRA_KIND = "extra_kind"
        const val EXTRA_PROTOCOL = "extra_protocol"
        const val EXTRA_START_MS = "extra_start_ms"
        const val EXTRA_TARGET_MS = "extra_target_ms"
        const val EXTRA_CITY = "extra_city"
        const val EXTRA_LATITUDE = "extra_latitude"
        const val EXTRA_LONGITUDE = "extra_longitude"
        const val EXTRA_SUNRISE_OFFSET_MIN = "extra_sunrise_offset_min"
        const val EXTRA_SUNSET_OFFSET_MIN = "extra_sunset_offset_min"
        const val EXTRA_AUTO_EATING = "extra_auto_eating"
        const val EXTRA_SNOOZE_MIN = "extra_snooze_min"
        const val EXTRA_KEEP_SCREEN_SEC = "extra_keep_screen_sec"
        const val EXTRA_AUTO_CLOSE_MIN = "extra_auto_close_min"
        const val EXTRA_IS_TEST = "extra_is_test"
    }
}

@Composable
private fun TransitionAlertScreen(
    payload: AlertPayload,
    onPrimaryAction: () -> Unit,
    onExtendAction: () -> Unit,
    onOpenApp: () -> Unit,
    onMarkRestToday: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalFasilaColors.current
    val pressSource = remember { MutableInteractionSource() }
    val zone = ZoneId.systemDefault()
    val protocol = FastingProtocol.fromId(payload.protocolId)
    val isCircadian = protocol.isCircadian || payload.kind == TransitionKind.CIRCADIAN_SUNSET

    val badgeText = when {
        isCircadian && payload.kind == TransitionKind.FAST_DONE ->
            stringResource(R.string.alert_badge_fast_done)
        payload.kind == TransitionKind.CIRCADIAN_SUNSET ->
            stringResource(R.string.alert_badge_circadian)
        payload.kind == TransitionKind.FAST_DONE ->
            stringResource(R.string.alert_badge_fast_done)
        else ->
            stringResource(R.string.alert_badge_eat_done)
    }

    val contextLabel = when {
        payload.kind == TransitionKind.CIRCADIAN_SUNSET -> "${payload.cityName} · Gün Batımı"
        isCircadian -> "${payload.cityName} · Gün Doğumu"
        else -> protocol.title
    }

    val mainClock = when (payload.kind) {
        TransitionKind.FAST_DONE -> Format.clockHms((payload.targetMs - payload.startMs).coerceAtLeast(0L))
        else -> Format.timeOnly(payload.targetMs, zone)
    }

    val subLabel = when (payload.kind) {
        TransitionKind.FAST_DONE ->
            "${Format.relativeDateTime(payload.startMs, zoneId = zone)} → ${Format.timeOnly(payload.targetMs, zone)}"
        // Rozet zaten "SİRKADİYEN GEÇİŞ" / "YEME PENCERESİ BİTTİ" diyor; burada tekrar yerine
        // anlamlı bağlam: şehir · saat ve bitiş saati.
        TransitionKind.CIRCADIAN_SUNSET -> "${payload.cityName} · ${Format.timeOnly(payload.targetMs, zone)}"
        TransitionKind.EAT_DONE -> stringResource(
            R.string.alert_sub_eat_done_end,
            Format.timeOnly(payload.targetMs, zone)
        )
    }

    val boxTitle = when {
        payload.kind == TransitionKind.FAST_DONE -> {
            val phase = MetabolicPhase.atElapsedMs((payload.targetMs - payload.startMs).coerceAtLeast(0L))
            "Evre ${phase.index} · ${phase.title}"
        }
        payload.kind == TransitionKind.CIRCADIAN_SUNSET -> {
            val nextSunrise = SolarCalculator.nextFastingTargetMs(
                startEpochMs = payload.targetMs,
                latitude = payload.latitude,
                longitude = payload.longitude,
                zoneId = zone,
                sunriseOffsetMin = payload.sunriseOffsetMin,
                sunsetOffsetMin = payload.sunsetOffsetMin
            )
            stringResource(
                R.string.alert_circadian_window,
                Format.timeOnly(payload.targetMs, zone),
                Format.timeOnly(nextSunrise, zone),
                Format.compactHmFromMs(nextSunrise - payload.targetMs)
            )
        }
        // EAT_DONE'da birincil düğme "Orucu Başlat" diyor; kutu başlığı sıradaki hedefi anlatır.
        else -> stringResource(R.string.alert_next_fast_title)
    }

    val boxSubtitle = when {
        payload.kind == TransitionKind.CIRCADIAN_SUNSET ->
            stringResource(R.string.alert_circadian_sunset_sub)
        isCircadian && payload.kind == TransitionKind.FAST_DONE ->
            stringResource(R.string.alert_circadian_sunrise_sub)
        payload.kind == TransitionKind.FAST_DONE ->
            stringResource(R.string.alert_subtitle_fast_done)
        else ->
            stringResource(R.string.alert_subtitle_eat_done)
    }

    val density = LocalDensity.current
    CompositionLocalProvider(
        // 52 sp saat ve uzun düğme metinleri küçük ekranlarda taşmasın diye yazı ölçeği 1.3x'e kadar.
        LocalDensity provides Density(density.density, min(density.fontScale, 1.3f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.background)
                .safeDrawingPadding()
                .padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Üst içerik sığdığında dikeyde ortalanır; küçük ekran/yüksek yazıda kaydırılır.
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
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

                // Yeme penceresi bitişi sakin yeşil, oruç geçişleri Kor.
                val badgeColor = if (payload.kind == TransitionKind.EAT_DONE) colors.indigo else colors.copper
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (payload.kind == TransitionKind.EAT_DONE) colors.indigoSoft else colors.copperSoft,
                    border = BorderStroke(1.dp, badgeColor)
                ) {
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelMedium,
                        letterSpacing = 1.2.sp,
                        color = badgeColor,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                    )
                }

                Spacer(Modifier.height(14.dp))
                Text(
                    text = contextLabel,
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.text,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = mainClock,
                    style = MaterialTheme.typography.displayLarge.copy(
                        fontSize = 52.sp,
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum"
                    ),
                    color = colors.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = subLabel,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.mutedText,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(14.dp))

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
            }
            Spacer(Modifier.height(12.dp))

            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (isCircadian) {
                    Button(
                        interactionSource = pressSource,
                        onClick = onDismiss,
                        shape = RoundedCornerShape(28.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.copper,
                            contentColor = colors.onAccent
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .pressScale(pressSource)
                    ) {
                        Text(
                            text = stringResource(R.string.action_ok_close),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    OutlinedButton(
                        onClick = onOpenApp,
                        shape = RoundedCornerShape(26.dp),
                        border = BorderStroke(1.5.dp, colors.cardBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 50.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.action_open_app),
                            color = colors.text,
                            style = MaterialTheme.typography.titleMedium
                        )
                    }

                    TextButton(onClick = onMarkRestToday) {
                        Text(
                            text = stringResource(R.string.action_mark_rest_today),
                            color = colors.mutedText,
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                } else {
                    val primaryText = when {
                        payload.kind == TransitionKind.FAST_DONE && payload.autoEatingWindow ->
                            stringResource(R.string.alert_action_finish_and_eat)
                        payload.kind == TransitionKind.FAST_DONE ->
                            stringResource(R.string.alert_action_finish_only)
                        else -> stringResource(R.string.alert_action_start_fast)
                    }
                    Button(
                        interactionSource = pressSource,
                        onClick = onPrimaryAction,
                        shape = RoundedCornerShape(28.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.copper,
                            contentColor = colors.onAccent
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .pressScale(pressSource)
                    ) {
                        Text(
                            text = primaryText,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                    }

                    OutlinedButton(
                        onClick = onExtendAction,
                        shape = RoundedCornerShape(26.dp),
                        border = BorderStroke(1.5.dp, colors.cardBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 50.dp)
                    ) {
                        Text(
                            text = stringResource(
                                if (payload.kind == TransitionKind.FAST_DONE) R.string.action_extend_dynamic
                                else R.string.action_delay_dynamic,
                                payload.snoozeMinutes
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
}

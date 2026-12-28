package com.lyldz.fasila.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lyldz.fasila.R
import com.lyldz.fasila.core.BurnIn
import com.lyldz.fasila.core.FastingMood
import com.lyldz.fasila.core.FastingProtocol
import com.lyldz.fasila.core.MetabolicPhase
import com.lyldz.fasila.core.SessionKind
import com.lyldz.fasila.core.SolarCalculator
import com.lyldz.fasila.data.FasilaSettings
import com.lyldz.fasila.data.ThemeMode
import com.lyldz.fasila.ui.theme.CircadianTokens
import com.lyldz.fasila.ui.theme.LocalCircadian
import java.time.Instant
import java.time.ZoneId
import java.util.Locale
import kotlin.math.min

private val trLocale = Locale("tr", "TR")

/**
 * Yeni OLED sirkadiyen ana ekran (4 katman):
 * 1) düz zemin, 2) dış güneş yayı + iç geri sayım halkası (CircadianDial),
 * 3) ortadaki metin ve bilgi satırları, 4) üst şerit, eylemler ve çekmece tutamacı.
 */
@Composable
fun HomeScreen(
    state: FasilaUiState,
    hasUpdateAvailable: Boolean,
    onOpenSettings: () -> Unit,
    onOpenFullHistory: () -> Unit,
    onStartFast: () -> Unit,
    onEndFast: (FastingMood?, String?, Boolean) -> Unit,
    onStopEating: () -> Unit,
    onAdjustStart: (Long) -> Unit,
    onSelectProtocol: (FastingProtocol, Int?, Int?, Boolean) -> Unit,
    onToggleTodayRest: () -> Unit,
    onUpdateSettings: ((FasilaSettings) -> FasilaSettings) -> Unit,
    onSetManualLocation: (Double, Double) -> Unit,
    onRequestGpsLocation: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tk = LocalCircadian.current
    val snap = state.timerSnapshot
    val active = state.activeSession
    val settings = state.settings
    val zone = ZoneId.systemDefault()
    val reducedMotion = rememberReducedMotion()
    val overlays = rememberHomeOverlayState()
    var showDrawer by remember { mutableStateOf(false) }
    var showLocation by remember { mutableStateOf(false) }
    // Bildirimdeki "Faz Detayı" eylemi / derin bağlantı: çekmeceyi aç.
    val openPhasesRequest by HomeIntents.openPhases.collectAsStateWithLifecycle()
    LaunchedEffect(openPhasesRequest) {
        if (openPhasesRequest) {
            showDrawer = true
            HomeIntents.openPhases.value = false
        }
    }

    val minuteKey = state.nowEpochMs / 60_000L
    val shift = remember(minuteKey) { BurnIn.offsetDp(state.nowEpochMs) }

    Box(modifier = modifier.screenEnter(reducedMotion).fillMaxSize().background(tk.bg)) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val dialSize = min((maxWidth - 40.dp).value, (maxHeight - 300.dp).value)
                .coerceIn(200f, 340f).dp

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .offset(x = shift.first.dp, y = shift.second.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(start = 20.dp, end = 20.dp, bottom = 52.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                TopBar(
                    tk = tk,
                    settings = settings,
                    hasUpdateAvailable = hasUpdateAvailable,
                    onLocation = { showLocation = true },
                    onToggleTheme = {
                        val toLight = tk.isDark
                        onUpdateSettings {
                            it.copy(themeModeId = if (toLight) ThemeMode.LIGHT.id else ThemeMode.DARK.id)
                        }
                    },
                    onSettings = onOpenSettings
                )
                Spacer(Modifier.height(8.dp))

                // Protokol çipi devam eden oturumun protokolünü gösterir; ayar protokolü
                // yalnız aktif oturum yokken geçerlidir (Y-02).
                val chipProtocol = active?.let { FastingProtocol.fromId(it.protocolId) } ?: settings.protocol
                InfoChips(
                    tk = tk,
                    protocolTitle = if (chipProtocol == FastingProtocol.CUSTOM) {
                        "${settings.customFastHours}:${settings.customEatHours}"
                    } else {
                        chipProtocol.title
                    },
                    showPhaseDetail = snap.kind == SessionKind.FASTING,
                    onProtocol = { overlays.showProtocolSheet = true },
                    onPhaseDetail = { overlays.showPhaseSheet = true }
                )
                Spacer(Modifier.height(10.dp))

                // Katman 2 + 3: dial ve merkez metin
                val sched = state.circadianSchedule
                val sunSpan = (sched.windowEndMs - sched.windowStartMs).coerceAtLeast(1L)
                val sunFrac = (((state.nowEpochMs - sched.windowStartMs).toFloat()) / sunSpan).coerceIn(0f, 1f)
                val progress = if (snap.kind == null) 0f else snap.progressFraction
                val model = DialModel(
                    sunIsDay = !sched.isCurrentlyFastingWindow,
                    sunFraction = quantize(sunFrac),
                    progress = quantize(progress),
                    kind = snap.kind
                )
                val pct = (progress * 100f).toInt().coerceIn(0, 100)
                val endLabel = Format.timeOnly(snap.targetEndEpochMs, zone)
                val remainingHm = Format.compactHmFromMs(snap.remainingMs)
                val skippedNow = state.isCircadianSkipped()
                val dialDesc = when {
                    skippedNow -> stringResource(R.string.home_skipped_status) + ". " + stringResource(
                        R.string.home_skipped_until,
                        Format.relativeDateTime(settings.circadianSkippedUntilMs, state.nowEpochMs, zone)
                    )
                    snap.kind == SessionKind.FASTING ->
                        stringResource(R.string.dial_cd_fasting, remainingHm, pct, endLabel)
                    snap.kind == SessionKind.EATING -> stringResource(R.string.dial_cd_eating, remainingHm, endLabel)
                    else -> stringResource(R.string.dial_cd_idle)
                }
                val sunDesc = if (model.sunIsDay) {
                    stringResource(R.string.dial_cd_sun_day, (model.sunFraction * 100).toInt())
                } else {
                    stringResource(R.string.dial_cd_sun_night, (model.sunFraction * 100).toInt())
                }
                // Ekran okuyucu için açıklama dakikada bir güncellensin (saniyede değil)
                val a11y = remember(minuteKey, snap.kind, dialDesc, sunDesc) { "$dialDesc. $sunDesc" }

                CircadianDial(
                    model = model,
                    modifier = Modifier
                        .size(dialSize)
                        .semantics {
                            contentDescription = a11y
                            if (snap.kind != null) {
                                progressBarRangeInfo = ProgressBarRangeInfo(progress, 0f..1f)
                            }
                        }
                ) {
                    // Yazı boyutu en çok 1.3x ölçeklenir; halkanın dışına taşmasın
                    val density = LocalDensity.current
                    CompositionLocalProvider(
                        LocalDensity provides Density(density.density, min(density.fontScale, 1.3f))
                    ) {
                        DialCenter(
                            tk = tk,
                            state = state,
                            pct = pct,
                            endLabel = endLabel,
                            dialSize = dialSize,
                            modifier = Modifier.clearAndSetSemantics { }
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))

                SunRow(tk = tk, state = state)
                Spacer(Modifier.height(14.dp))

                // Eylemler
                Actions(
                    tk = tk,
                    state = state,
                    onStartFast = onStartFast,
                    onFinish = {
                        if (settings.showMoodAndNote) overlays.showFinishDialog = true
                        else onEndFast(null, null, true)
                    },
                    onEditStart = { overlays.showEditStartDialog = true },
                    onStopEating = onStopEating,
                    onToggleTodayRest = onToggleTodayRest
                )
                Spacer(Modifier.height(4.dp))
            }
        }

        // Çekmece tutamacı (alt, kaydırmanın dışında)
        DrawerHandle(
            tk = tk,
            onOpen = { showDrawer = true },
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }

    HomeOverlays(
        state = state,
        overlays = overlays,
        onEndFast = onEndFast,
        onAdjustStart = onAdjustStart,
        onSelectProtocol = onSelectProtocol
    )

    if (showDrawer) {
        PhasesHistorySheet(
            state = state,
            onDismiss = { showDrawer = false },
            onOpenFullHistory = {
                showDrawer = false
                onOpenFullHistory()
            }
        )
    }
    if (showLocation) {
        LocationSheet(
            state = state,
            onDismiss = { showLocation = false },
            onRequestGps = onRequestGpsLocation,
            onSetManual = onSetManualLocation,
            onOpenSettings = onOpenSettings
        )
    }
}

/** 1/720 (yarım derece) adımlara yuvarla: görünmeyen değişimlerde yeniden çizimi azaltır. */
private fun quantize(v: Float): Float = Math.round(v.coerceIn(0f, 1f) * 720f) / 720f

@Composable
private fun TopBar(
    tk: CircadianTokens,
    settings: FasilaSettings,
    hasUpdateAvailable: Boolean,
    onLocation: () -> Unit,
    onToggleTheme: () -> Unit,
    onSettings: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val label = settings.cityName
        // Kapsül kalan genişliğin tamamını kullanabilsin (eskiden Spacer ile yarı yarıya paylaşılıp "Konum · …" diye kesiliyordu).
        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(24.dp))
                .border(1.dp, tk.outline, RoundedCornerShape(24.dp))
                .background(tk.surface)
                .clickable(role = Role.Button, onClick = onLocation)
                .minimumInteractiveComponentSize()
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Filled.LocationOn, contentDescription = null, tint = tk.textMuted, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = tk.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        }
        Spacer(Modifier.width(8.dp))
        val themeCd = stringResource(R.string.home_toggle_theme)
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .clickable(role = Role.Button, onClickLabel = themeCd, onClick = onToggleTheme)
                .semantics { contentDescription = themeCd },
            contentAlignment = Alignment.Center
        ) {
            Crescent(color = tk.textMuted, modifier = Modifier.size(22.dp))
        }
        val settingsCd = if (hasUpdateAvailable) {
            stringResource(R.string.home_open_settings) + ", " + stringResource(R.string.home_update_badge)
        } else {
            stringResource(R.string.home_open_settings)
        }
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .clickable(role = Role.Button, onClick = onSettings)
                .semantics { contentDescription = settingsCd },
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Filled.Settings, contentDescription = null, tint = tk.textMuted, modifier = Modifier.size(24.dp))
            if (hasUpdateAvailable) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 10.dp, end = 10.dp)
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(tk.ember)
                )
            }
        }
    }
}

@Composable
private fun Crescent(color: Color, modifier: Modifier) {
    // İki daireden (dış r, iç 0.85r, merkezleri 0.55r arayla) oluşan simetrik hilal; Path.combine kullanılmaz.
    Canvas(modifier = modifier) {
        val r = size.minDimension / 2f
        val d = 0.55f
        val rho = 0.85f
        val tipX = (d * d + 1f - rho * rho) / (2f * d)
        val tipY = kotlin.math.sqrt(1f - tipX * tipX)
        val outerStart = Math.toDegrees(kotlin.math.atan2(-tipY, tipX).toDouble()).toFloat()
        val innerStart = Math.toDegrees(kotlin.math.atan2(tipY, tipX - d).toDouble()).toFloat()
        val innerEnd = Math.toDegrees(kotlin.math.atan2(-tipY, tipX - d).toDouble()).toFloat() + 360f
        // Şeklin yatay sınır kutusunu (x: -1 … tipX) ortala.
        val cx = size.width / 2f + r * (1f - tipX) / 2f
        val cy = size.height / 2f
        val path = Path().apply {
            arcTo(Rect(Offset(cx, cy), r), outerStart, -(360f - 2f * kotlin.math.abs(outerStart)), true)
            arcTo(Rect(Offset(cx + d * r, cy), rho * r), innerStart, innerEnd - innerStart, false)
            close()
        }
        drawPath(path, color)
    }
}

@Composable
private fun InfoChips(
    tk: CircadianTokens,
    protocolTitle: String,
    showPhaseDetail: Boolean,
    onProtocol: () -> Unit,
    onPhaseDetail: () -> Unit
) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Chip(tk, protocolTitle, onProtocol)
        if (showPhaseDetail) {
            Chip(tk, stringResource(R.string.home_phase_detail_chip_ui), onPhaseDetail)
        }
    }
}

@Composable
private fun Chip(tk: CircadianTokens, text: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .border(1.dp, tk.outline, RoundedCornerShape(20.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .minimumInteractiveComponentSize()
            .padding(start = 14.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = text, style = MaterialTheme.typography.labelLarge, color = tk.amber)
        Icon(
            Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = tk.amber,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
private fun DialCenter(
    tk: CircadianTokens,
    state: FasilaUiState,
    pct: Int,
    endLabel: String,
    dialSize: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier
) {
    val snap = state.timerSnapshot
    val settings = state.settings
    val zone = ZoneId.systemDefault()
    val clockSp = (dialSize.value * 0.15f).coerceIn(30f, 48f).sp
    val skipped = state.isCircadianSkipped()

    val statusLabel = when {
        skipped -> stringResource(R.string.home_skipped_status)
        snap.kind == SessionKind.FASTING && snap.isTargetReached -> stringResource(R.string.status_target_reached)
        snap.kind == SessionKind.FASTING -> stringResource(
            R.string.home_status_fasting_group,
            // 6 evreli model tek doğruluk kaynağı: bildirim/widget/tile ile aynı ad (ör. 13. saatte
            // "Yağ Yakımı"). 3'lü PhaseGroup yalnız "Faz Akışı" çubuğunda grup etiketi olarak kalır.
            MetabolicPhase.atElapsedMs(snap.elapsedMs).title.uppercase(trLocale)
        )
        snap.kind == SessionKind.EATING && snap.isTargetReached -> stringResource(R.string.status_eat_done)
        snap.kind == SessionKind.EATING -> stringResource(R.string.status_eating)
        state.isTodayRestDay -> stringResource(R.string.status_rest_day)
        else -> stringResource(R.string.status_idle)
    }
    val clock = when {
        // B-06: erken bitirilen sirkadiyen oruçta büyük saat, devamın başlayacağı (gün doğumu) saatidir.
        skipped -> Format.timeOnly(settings.circadianSkippedUntilMs, zone)
        snap.kind == SessionKind.FASTING || snap.kind == SessionKind.EATING ->
            if (snap.isTargetReached) "+" + Format.clockHms(snap.overtimeMs) else Format.clockHms(snap.remainingMs)
        settings.protocol.isCircadian ->
            Format.timeOnly(state.circadianSchedule.todaySunsetMs, zone) + ":00"
        else -> {
            val fh = if (settings.protocol == FastingProtocol.CUSTOM) settings.customFastHours else settings.protocol.defaultFastHours
            "%02d:00:00".format(trLocale, fh)
        }
    }
    val annotated = buildAnnotatedString {
        // Saniyeli sayaçlarda (SS:dd:ss) yalnız saniye kısmı soluk; atlandı durumundaki
        // "SS:dd" saatinde tamamı normal renkte kalır.
        val secIdx = if (clock.length == 8 && clock.count { it == ':' } == 2) clock.lastIndexOf(':') else -1
        if (secIdx > 0) {
            append(clock.substring(0, secIdx))
            withStyle(SpanStyle(color = tk.textMuted)) { append(clock.substring(secIdx)) }
        } else {
            append(clock)
        }
    }
    val sub = when {
        skipped -> stringResource(
            R.string.home_skipped_until,
            Format.relativeDateTime(settings.circadianSkippedUntilMs, state.nowEpochMs, zone)
        )
        snap.kind == null -> if (settings.protocol.isCircadian) settings.cityName else settings.protocol.title
        snap.isTargetReached ->
            stringResource(R.string.label_overtime, Format.compactHmFromMs(snap.overtimeMs))
        else -> stringResource(R.string.home_end_at_progress, endLabel, pct)
    }

    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = modifier.padding(horizontal = 24.dp)) {
        Text(
            text = statusLabel,
            style = MaterialTheme.typography.labelMedium,
            letterSpacing = 1.4.sp,
            color = if (snap.kind == SessionKind.EATING) tk.eat else tk.amber,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = annotated,
            fontSize = clockSp,
            fontWeight = FontWeight.Bold,
            style = TextStyle(fontFeatureSettings = "tnum"),
            color = tk.text,
            maxLines = 1
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = sub,
            style = MaterialTheme.typography.bodyMedium,
            color = tk.textMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun SunRow(tk: CircadianTokens, state: FasilaUiState) {
    val zone = ZoneId.systemDefault()
    val s = state.settings
    val day = remember(state.nowEpochMs / 3_600_000L, s.latitude, s.longitude) {
        Instant.ofEpochMilli(state.nowEpochMs).atZone(zone).toLocalDate()
    }
    val times = remember(day, s.latitude, s.longitude, s.sunriseOffsetMin, s.sunsetOffsetMin) {
        val sun = SolarCalculator.calculate(day, s.latitude, s.longitude, zone)
        // Gösterilen doğuş/batış, sirkadiyen hesapla aynı ofsetleri taşır (öğle ofsetsiz kalır).
        val sunriseMs = sun.sunriseEpochMs + s.sunriseOffsetMin * 60_000L
        val sunsetMs = sun.sunsetEpochMs + s.sunsetOffsetMin * 60_000L
        Triple(sunriseMs, SolarCalculator.solarNoonMs(day, s.longitude, zone), sunsetMs)
    }
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceEvenly
    ) {
        SunCell(tk, stringResource(R.string.home_sunrise), Format.timeOnly(times.first, zone), false)
        SunCell(tk, stringResource(R.string.home_solar_noon), Format.timeOnly(times.second, zone), true)
        SunCell(tk, stringResource(R.string.home_sunset), Format.timeOnly(times.third, zone), false)
    }
}

@Composable
private fun SunCell(tk: CircadianTokens, label: String, time: String, emphasized: Boolean) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (emphasized) tk.text else tk.textMuted
        )
        Text(
            text = time,
            style = MaterialTheme.typography.titleMedium,
            color = if (emphasized) tk.text else tk.textMuted,
            fontWeight = if (emphasized) FontWeight.Bold else FontWeight.Medium
        )
    }
}

@Composable
private fun Actions(
    tk: CircadianTokens,
    state: FasilaUiState,
    onStartFast: () -> Unit,
    onFinish: () -> Unit,
    onEditStart: () -> Unit,
    onStopEating: () -> Unit,
    onToggleTodayRest: () -> Unit
) {
    val snap = state.timerSnapshot
    val active = state.activeSession
    // Y-02: eylem düzeni devam eden oturumun protokolüne göre seçilir. Ayar protokolü
    // yalnız aktif oturum yokken (boş / atlandı / mola) belirleyicidir; "Sonraki oruçta
    // uygula" seçilmiş olsa bile süren oturumun butonları değişmez.
    val activeProtocol = active?.let { FastingProtocol.fromId(it.protocolId) } ?: state.settings.protocol
    val isCircadian = activeProtocol.isCircadian
    val skipped = state.isCircadianSkipped()
    val zone = ZoneId.systemDefault()
    val restLabel = stringResource(
        if (state.isTodayRestDay) R.string.action_unmark_rest_today else R.string.action_mark_rest_today
    )
    val primaryIsRest = isCircadian && snap.kind != SessionKind.FASTING
    // Sirkadiyen aktif oruç varken mola işaretlemek o oturumu sildiği için önce onay istenir.
    val restNeedsConfirm = isCircadian && snap.kind == SessionKind.FASTING && !state.isTodayRestDay
    var showRestConfirm by remember { mutableStateOf(false) }
    val requestRestToggle: () -> Unit = {
        if (restNeedsConfirm) showRestConfirm = true else onToggleTodayRest()
    }

    val pressSource = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val primaryColors = ButtonDefaults.buttonColors(containerColor = tk.ember, contentColor = tk.onAccent)
        val primaryMod = Modifier.weight(1f).heightIn(min = 54.dp).pressScale(pressSource)
        when {
            snap.kind == SessionKind.FASTING -> Button(
                onClick = onFinish, shape = RoundedCornerShape(27.dp), colors = primaryColors, modifier = primaryMod,
                interactionSource = pressSource
            ) {
                Text(
                    stringResource(if (isCircadian) R.string.action_end_fast_early else R.string.action_end_fast),
                    style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold
                )
            }
            !isCircadian -> Button(
                onClick = onStartFast, shape = RoundedCornerShape(27.dp), colors = primaryColors, modifier = primaryMod,
                interactionSource = pressSource
            ) {
                Text(
                    stringResource(if (snap.kind == SessionKind.EATING) R.string.action_start_fast_early else R.string.action_start_fast),
                    style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold
                )
            }
            // B-06: erken bitirilen sirkadiyen oruç gün doğumuna kadar atlanmıştır. Bu durumda
            // yanıltıcı "Bugünü Mola Günü Yap" CTA'sı yerine nötr bilgi satırı gösterilir.
            skipped && !state.isTodayRestDay -> Text(
                text = stringResource(
                    R.string.home_skipped_until,
                    Format.relativeDateTime(state.settings.circadianSkippedUntilMs, state.nowEpochMs, zone)
                ),
                style = MaterialTheme.typography.labelLarge,
                color = tk.textMuted,
                modifier = Modifier.weight(1f).padding(vertical = 12.dp)
            )
            else -> OutlinedButton(
                onClick = requestRestToggle, shape = RoundedCornerShape(27.dp), modifier = primaryMod,
                interactionSource = pressSource
            ) {
                Text(restLabel, color = tk.amber, style = MaterialTheme.typography.titleMedium)
            }
        }
        if (active != null && !isCircadian) {
            val cd = stringResource(R.string.home_edit_start_cd)
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .clip(CircleShape)
                    .border(1.dp, tk.outline, CircleShape)
                    .background(tk.surface)
                    .clickable(role = Role.Button, onClick = onEditStart)
                    .semantics { contentDescription = cd },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Filled.Edit, contentDescription = null, tint = tk.amber, modifier = Modifier.size(22.dp))
            }
        }
    }
    // İkincil eylemler
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (!primaryIsRest && (isCircadian || snap.kind == null) && !skipped) {
            TextButton(onClick = requestRestToggle) {
                Text(restLabel, color = tk.textMuted, style = MaterialTheme.typography.labelLarge)
            }
        }
        if (snap.kind == SessionKind.EATING && !isCircadian) {
            TextButton(onClick = onStopEating) {
                Text(stringResource(R.string.action_stop_eating), color = tk.textMuted, style = MaterialTheme.typography.labelLarge)
            }
        }
    }

    if (showRestConfirm) {
        AlertDialog(
            onDismissRequest = { showRestConfirm = false },
            title = { Text(stringResource(R.string.home_rest_confirm_title)) },
            text = { Text(stringResource(R.string.home_rest_confirm_body)) },
            confirmButton = {
                Button(onClick = {
                    showRestConfirm = false
                    onToggleTodayRest()
                }) {
                    Text(stringResource(R.string.home_rest_confirm_ok))
                }
            },
            dismissButton = {
                TextButton(onClick = { showRestConfirm = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}

/**
 * B-06: sirkadiyen oruç erken bitirildiyse gün doğumuna kadar aktif oturum olmadan "atlandı"
 * durumu geçerlidir; ana ekran saat/gün bilgisini buna göre gösterir.
 */
private fun FasilaUiState.isCircadianSkipped(): Boolean =
    activeSession == null &&
        settings.protocol.isCircadian &&
        settings.circadianSkippedUntilMs > nowEpochMs

@Composable
private fun DrawerHandle(tk: CircadianTokens, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val cd = stringResource(R.string.home_drawer_handle)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .semantics(mergeDescendants = true) { contentDescription = cd }
            .clickable(role = Role.Button, onClick = onOpen)
            .draggable(
                state = rememberDraggableState { },
                orientation = Orientation.Vertical,
                onDragStopped = { velocity -> if (velocity < -300f) onOpen() }
            ),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .width(44.dp)
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(tk.textMuted.copy(alpha = 0.6f))
        )
    }
}

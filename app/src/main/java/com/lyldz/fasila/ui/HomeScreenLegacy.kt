package com.lyldz.fasila.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lyldz.fasila.R
import com.lyldz.fasila.core.FastingMood
import com.lyldz.fasila.core.FastingProtocol
import com.lyldz.fasila.core.MetabolicPhase
import com.lyldz.fasila.core.SessionKind
import com.lyldz.fasila.ui.theme.LocalFasilaColors
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(
    state: FasilaUiState,
    appVersionName: String,
    hasUpdateAvailable: Boolean,
    onOpenSettingsForUpdate: () -> Unit,
    onStartFast: () -> Unit,
    onEndFast: (FastingMood?, String?, Boolean) -> Unit,
    onStopEating: () -> Unit,
    onAdjustStart: (Long) -> Unit,
    onSelectProtocol: (FastingProtocol, Int?, Int?, Boolean) -> Unit,
    onToggleTodayRest: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalFasilaColors.current
    val snap = state.timerSnapshot
    val active = state.activeSession
    val zone = ZoneId.systemDefault()

    var showProtocolSheet by remember { mutableStateOf(false) }
    var showPhaseSheet by remember { mutableStateOf(false) }
    var showEditStartDialog by remember { mutableStateOf(false) }
    var showFinishDialog by remember { mutableStateOf(false) }
    var pendingProtocolChoice by remember { mutableStateOf<Triple<FastingProtocol, Int?, Int?>?>(null) }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val screenW = maxWidth
        val screenH = maxHeight
        val ringSize = minOf(screenW * 0.82f, screenH * 0.44f).coerceIn(208.dp, 336.dp)
        val clockSp = (ringSize.value * 0.158f).coerceIn(34f, 52f).sp
        val strokeDp = (ringSize.value * 0.052f).coerceIn(12f, 17f).dp

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Üst Başlık: Logo B + fasıla + Varak tarzı belirgin sürüm + Protokol Rozeti
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(enabled = hasUpdateAvailable) { onOpenSettingsForUpdate() }
                        .padding(vertical = 2.dp, horizontal = 2.dp)
                ) {
                    Image(
                        painter = painterResource(
                            if (colors.isDark) R.drawable.ic_wordmark else R.drawable.ic_wordmark_light
                        ),
                        contentDescription = stringResource(R.string.app_name),
                        modifier = Modifier.size(32.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            text = stringResource(R.string.brand_wordmark),
                            style = MaterialTheme.typography.headlineMedium,
                            color = colors.text
                        )
                        Spacer(Modifier.width(6.dp))
                        val cleanVer = appVersionName.trim().removePrefix("v").removePrefix("V")
                        Text(
                            text = "v$cleanVer",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.mutedText,
                            modifier = Modifier.padding(bottom = 2.dp)
                        )
                        if (hasUpdateAvailable) {
                            Spacer(Modifier.width(5.dp))
                            Box(
                                modifier = Modifier
                                    .padding(bottom = 7.dp)
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(colors.copper)
                            )
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = colors.card,
                    border = BorderStroke(1.dp, colors.cardBorder),
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .clickable { showProtocolSheet = true }
                ) {
                    val badgeText = when {
                        state.settings.protocol == FastingProtocol.CUSTOM ->
                            "${state.settings.customFastHours}:${state.settings.customEatHours}"
                        else -> state.settings.protocol.title
                    }
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.copper,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                    )
                }
            }

            Spacer(Modifier.weight(0.45f))

            // Merkez Canlı Halka (Yükseklik-duyarlı + Ab ilhamlı ilerledikçe parlayan gradyan)
            val sweepDeg = when (snap.kind) {
                null -> 0f
                else -> (snap.progressFraction * 360f).coerceIn(0f, 360f)
            }
            val p = when (snap.kind) {
                null -> 0f
                else -> if (snap.isTargetReached) 1f else snap.progressFraction.coerceIn(0f, 1f)
            }

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(ringSize)
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val strokePx = strokeDp.toPx()
                    val pad = strokePx / 2f + 8.dp.toPx()
                    val arcSize = Size(size.width - pad * 2, size.height - pad * 2)
                    val topLeft = Offset(pad, pad)

                    drawArc(
                        color = colors.track,
                        startAngle = -90f,
                        sweepAngle = 360f,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokePx, cap = StrokeCap.Round)
                    )

                    if (sweepDeg > 0.5f && snap.kind != null) {
                        val isEating = snap.kind == SessionKind.EATING
                        val tailColor: Color
                        val tipColor: Color
                        if (!isEating) {
                            if (colors.isDark) {
                                tailColor = lerp(Color(0xFF7B483D), colors.copper, p)
                                    .copy(alpha = 0.48f + 0.52f * p)
                                tipColor = lerp(Color(0xFF9C5B4B), Color(0xFFFFAA6C), p)
                                    .copy(alpha = 0.54f + 0.46f * p)
                            } else {
                                tailColor = lerp(Color(0xFFD69F91), colors.copper, p)
                                    .copy(alpha = 0.50f + 0.50f * p)
                                tipColor = lerp(Color(0xFFD98773), Color(0xFFE5642F), p)
                                    .copy(alpha = 0.58f + 0.42f * p)
                            }
                        } else {
                            if (colors.isDark) {
                                tailColor = lerp(Color(0xFF47508B), colors.indigo, p)
                                    .copy(alpha = 0.48f + 0.52f * p)
                                tipColor = lerp(Color(0xFF5D67A8), Color(0xFFA5B4FC), p)
                                    .copy(alpha = 0.54f + 0.46f * p)
                            } else {
                                tailColor = lerp(Color(0xFFA5B0EA), colors.indigo, p)
                                    .copy(alpha = 0.50f + 0.50f * p)
                                tipColor = lerp(Color(0xFF8D99E4), Color(0xFF6366F1), p)
                                    .copy(alpha = 0.58f + 0.42f * p)
                            }
                        }
                        val midColor = lerp(tailColor, tipColor, 0.55f)
                        val glowAlpha = if (colors.isDark) {
                            0.02f + 0.22f * p * p
                        } else {
                            0.02f + 0.14f * p * p
                        }

                        if (p > 0.08f) {
                            drawArc(
                                color = tipColor.copy(alpha = glowAlpha * 0.45f),
                                startAngle = -90f,
                                sweepAngle = sweepDeg,
                                useCenter = false,
                                topLeft = topLeft,
                                size = arcSize,
                                style = Stroke(width = strokePx * 1.85f, cap = StrokeCap.Round)
                            )
                            drawArc(
                                color = tipColor.copy(alpha = glowAlpha),
                                startAngle = -90f,
                                sweepAngle = sweepDeg,
                                useCenter = false,
                                topLeft = topLeft,
                                size = arcSize,
                                style = Stroke(width = strokePx * 1.38f, cap = StrokeCap.Round)
                            )
                        }

                        val arcFrac = (sweepDeg / 360f).coerceIn(0.03f, 1f)
                        val stops = if (arcFrac < 0.995f) {
                            arrayOf(
                                0.0f to tailColor,
                                (arcFrac * 0.60f).coerceAtLeast(0.015f) to midColor,
                                arcFrac to tipColor,
                                1.0f to tipColor
                            )
                        } else {
                            arrayOf(
                                0.0f to tailColor,
                                0.55f to midColor,
                                1.0f to tipColor
                            )
                        }
                        val sweepBrush = Brush.sweepGradient(*stops, center = center)

                        withTransform({
                            rotate(degrees = -90f, pivot = center)
                        }) {
                            drawArc(
                                brush = sweepBrush,
                                startAngle = 0f,
                                sweepAngle = sweepDeg,
                                useCenter = false,
                                topLeft = topLeft,
                                size = arcSize,
                                style = Stroke(width = strokePx, cap = StrokeCap.Round)
                            )
                        }

                        val tipRad = Math.toRadians((-90f + sweepDeg).toDouble())
                        val radius = arcSize.width / 2f
                        val cx = size.width / 2f + (cos(tipRad) * radius).toFloat()
                        val cy = size.height / 2f + (sin(tipRad) * radius).toFloat()
                        if (p > 0.1f) {
                            drawCircle(
                                color = tipColor.copy(alpha = (glowAlpha * 1.35f).coerceAtMost(0.45f)),
                                radius = strokePx * (0.65f + 0.35f * p),
                                center = Offset(cx, cy)
                            )
                        }
                        drawCircle(
                            color = colors.text.copy(alpha = 0.65f + 0.35f * p),
                            radius = strokePx * 0.34f,
                            center = Offset(cx, cy)
                        )
                    }
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(horizontal = 24.dp)
                ) {
                    val statusLabel = when {
                        snap.kind == SessionKind.FASTING && snap.isTargetReached ->
                            stringResource(R.string.status_target_reached)
                        snap.kind == SessionKind.FASTING ->
                            stringResource(R.string.status_fasting)
                        snap.kind == SessionKind.EATING && snap.isTargetReached ->
                            stringResource(R.string.status_eat_done)
                        snap.kind == SessionKind.EATING ->
                            stringResource(R.string.status_eating)
                        state.isTodayRestDay ->
                            stringResource(R.string.status_rest_day)
                        else ->
                            stringResource(R.string.status_idle)
                    }
                    Text(
                        text = statusLabel,
                        style = MaterialTheme.typography.labelMedium,
                        letterSpacing = 1.2.sp,
                        color = if (snap.kind == SessionKind.FASTING && snap.isTargetReached) {
                            colors.copper
                        } else {
                            colors.mutedText
                        }
                    )

                    Spacer(Modifier.height(6.dp))

                    val mainClock = when (snap.kind) {
                        SessionKind.FASTING -> Format.clockHms(snap.elapsedMs)
                        SessionKind.EATING -> if (snap.isTargetReached) {
                            "+${Format.clockHms(snap.overtimeMs)}"
                        } else {
                            Format.clockHms(snap.remainingMs)
                        }
                        null -> "${state.settings.customFastHours.takeIf { state.settings.protocol == FastingProtocol.CUSTOM } ?: state.settings.protocol.defaultFastHours}:00:00"
                            .takeIf { !state.settings.protocol.isCircadian }
                            ?: Format.timeOnly(state.circadianSchedule.todaySunsetMs, zone)
                    }
                    Text(
                        text = mainClock,
                        fontSize = clockSp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-1).sp,
                        style = TextStyle(fontFeatureSettings = "tnum"),
                        color = colors.text,
                        maxLines = 1
                    )

                    Spacer(Modifier.height(8.dp))

                    when {
                        snap.kind == SessionKind.FASTING && snap.currentPhase != null -> {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = colors.indigoSoft,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable { showPhaseSheet = true }
                            ) {
                                Text(
                                    text = "${snap.currentPhase.title} ›",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.indigo,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                                )
                            }
                            if (snap.isTargetReached) {
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = stringResource(R.string.label_overtime, Format.compactHmFromMs(snap.overtimeMs)),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.copper
                                )
                            } else {
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = stringResource(R.string.label_remaining, Format.compactHmFromMs(snap.remainingMs)),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.mutedText
                                )
                            }
                        }
                        snap.kind == SessionKind.EATING -> {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = colors.indigoSoft
                            ) {
                                Text(
                                    text = Format.compactHmFromMinutes(snap.targetMinutes),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.indigo,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                                )
                            }
                        }
                        else -> {
                            Text(
                                text = if (state.settings.protocol.isCircadian) {
                                    state.settings.cityName
                                } else {
                                    state.settings.protocol.title
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.mutedText,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.weight(0.45f))

            // Bilgi Kartı
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = colors.card,
                border = BorderStroke(1.dp, colors.cardBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .clickable(enabled = active != null && !state.settings.protocol.isCircadian) {
                        showEditStartDialog = true
                    }
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (active != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = stringResource(
                                    R.string.label_start,
                                    Format.relativeDateTime(snap.startEpochMs, state.nowEpochMs, zone)
                                ),
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.text,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = stringResource(
                                    R.string.label_target,
                                    Format.relativeDateTime(snap.targetEndEpochMs, state.nowEpochMs, zone)
                                ),
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.mutedText
                            )
                        }
                        if (snap.nextPhase != null && snap.msUntilNextPhase != null) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = stringResource(
                                    R.string.phase_next_in,
                                    snap.nextPhase.title,
                                    Format.compactHmFromMs(snap.msUntilNextPhase)
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.indigo,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    } else if (state.isTodayRestDay) {
                        Text(
                            text = stringResource(R.string.label_rest_day_hint),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.indigo,
                            textAlign = TextAlign.Center
                        )
                    } else if (state.settings.protocol.isCircadian &&
                        state.nowEpochMs < state.settings.circadianSkippedUntilMs
                    ) {
                        Text(
                            text = stringResource(R.string.circadian_skipped_hint),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.mutedText,
                            textAlign = TextAlign.Center
                        )
                    } else if (state.settings.protocol.isCircadian) {
                        Text(
                            text = stringResource(
                                R.string.label_idle_hint_circadian,
                                state.settings.cityName,
                                Format.timeOnly(state.circadianSchedule.todaySunsetMs, zone),
                                Format.timeOnly(state.circadianSchedule.todaySunriseMs, zone)
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.mutedText,
                            textAlign = TextAlign.Center
                        )
                    } else {
                        val fastHours = if (state.settings.protocol == FastingProtocol.CUSTOM) {
                            state.settings.customFastHours
                        } else {
                            state.settings.protocol.defaultFastHours
                        }
                        Text(
                            text = stringResource(
                                R.string.label_idle_hint_std,
                                state.settings.protocol.title,
                                fastHours
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.mutedText,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            // Ana Aksiyon Alanı
            if (state.settings.protocol.isCircadian) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = colors.card,
                    border = BorderStroke(1.dp, colors.cardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = stringResource(
                            R.string.circadian_footer_single,
                            state.settings.cityName,
                            Format.timeOnly(state.circadianSchedule.todaySunriseMs, zone),
                            Format.timeOnly(state.circadianSchedule.todaySunsetMs, zone)
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.mutedText,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onToggleTodayRest) {
                        Text(
                            text = stringResource(
                                if (state.isTodayRestDay) R.string.action_unmark_rest_today
                                else R.string.action_mark_rest_today
                            ),
                            color = colors.indigo,
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                    if (snap.kind == SessionKind.FASTING) {
                        TextButton(
                            onClick = {
                                if (state.settings.showMoodAndNote) {
                                    showFinishDialog = true
                                } else {
                                    onEndFast(null, null, true)
                                }
                            }
                        ) {
                            Text(
                                text = stringResource(R.string.action_end_fast_early),
                                color = colors.mutedText,
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }
            } else {
                when (snap.kind) {
                    SessionKind.FASTING -> {
                        Button(
                            onClick = {
                                if (state.settings.showMoodAndNote) {
                                    showFinishDialog = true
                                } else {
                                    onEndFast(null, null, true)
                                }
                            },
                            shape = RoundedCornerShape(26.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.copper,
                                contentColor = colors.onAccent
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.action_end_fast),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        TextButton(onClick = { showEditStartDialog = true }) {
                            Text(
                                text = stringResource(R.string.action_edit_start),
                                color = colors.indigo,
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                    SessionKind.EATING -> {
                        Button(
                            onClick = onStartFast,
                            shape = RoundedCornerShape(26.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.copper,
                                contentColor = colors.onAccent
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.action_start_fast_early),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TextButton(onClick = { showEditStartDialog = true }) {
                                Text(
                                    text = stringResource(R.string.action_edit_start),
                                    color = colors.indigo,
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                            TextButton(onClick = onStopEating) {
                                Text(
                                    text = stringResource(R.string.action_stop_eating),
                                    color = colors.mutedText,
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        }
                    }
                    null -> {
                        Button(
                            onClick = onStartFast,
                            shape = RoundedCornerShape(26.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.copper,
                                contentColor = colors.onAccent
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.action_start_fast),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        TextButton(onClick = onToggleTodayRest) {
                            Text(
                                text = stringResource(
                                    if (state.isTodayRestDay) R.string.action_unmark_rest_today
                                    else R.string.action_mark_rest_today
                                ),
                                color = colors.indigo,
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }
            }
        }
    }

    // Protokol Seçici Sayfası
    if (showProtocolSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        var customFast by remember(state.settings.customFastHours) {
            mutableIntStateOf(state.settings.customFastHours)
        }
        var customEat by remember(state.settings.customEatHours) {
            mutableIntStateOf(state.settings.customEatHours)
        }

        ModalBottomSheet(
            onDismissRequest = { showProtocolSheet = false },
            sheetState = sheetState,
            containerColor = colors.card
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp)
            ) {
                Text(
                    text = stringResource(R.string.protocol_sheet_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.text
                )
                Spacer(Modifier.height(12.dp))
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.height(380.dp)
                ) {
                    items(FastingProtocol.entries, key = { it.id }) { proto ->
                        val isSelected = state.settings.protocol == proto
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (isSelected) colors.copperSoft else colors.background,
                            border = BorderStroke(
                                1.dp,
                                if (isSelected) colors.copper else colors.cardBorder
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable {
                                    val cFast = if (proto == FastingProtocol.CUSTOM) customFast else null
                                    val cEat = if (proto == FastingProtocol.CUSTOM) customEat else null
                                    if (active != null && proto != FastingProtocol.CUSTOM) {
                                        showProtocolSheet = false
                                        pendingProtocolChoice = Triple(proto, cFast, cEat)
                                    } else if (proto != FastingProtocol.CUSTOM) {
                                        onSelectProtocol(proto, null, null, false)
                                        showProtocolSheet = false
                                    } else {
                                        onSelectProtocol(proto, cFast, cEat, active != null)
                                    }
                                }
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = proto.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = if (isSelected) colors.copper else colors.text
                                    )
                                    if (proto.isCircadian) {
                                        Text(
                                            text = state.settings.cityName,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colors.indigo
                                        )
                                    }
                                }
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = proto.subtitle,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.mutedText
                                )
                                if (proto == FastingProtocol.CUSTOM && isSelected) {
                                    Spacer(Modifier.height(10.dp))
                                    Text(
                                        text = stringResource(R.string.protocol_custom_fast_label, customFast),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = colors.text
                                    )
                                    Slider(
                                        value = customFast.toFloat(),
                                        onValueChange = { customFast = it.roundToInt() },
                                        valueRange = 1f..72f
                                    )
                                    Text(
                                        text = stringResource(R.string.protocol_custom_eat_label, customEat),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = colors.text
                                    )
                                    Slider(
                                        value = customEat.toFloat(),
                                        onValueChange = { customEat = it.roundToInt() },
                                        valueRange = 1f..24f
                                    )
                                    Button(
                                        onClick = {
                                            if (active != null) {
                                                showProtocolSheet = false
                                                pendingProtocolChoice = Triple(FastingProtocol.CUSTOM, customFast, customEat)
                                            } else {
                                                onSelectProtocol(FastingProtocol.CUSTOM, customFast, customEat, false)
                                                showProtocolSheet = false
                                            }
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(stringResource(R.string.action_save))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Aktif Oruç Varken Protokol Değişimi Onayı
    pendingProtocolChoice?.let { (proto, cFast, cEat) ->
        AlertDialog(
            onDismissRequest = { pendingProtocolChoice = null },
            title = { Text(stringResource(R.string.protocol_apply_title)) },
            text = { Text(stringResource(R.string.protocol_apply_desc)) },
            confirmButton = {
                Button(onClick = {
                    onSelectProtocol(proto, cFast, cEat, true)
                    pendingProtocolChoice = null
                }) {
                    Text(stringResource(R.string.protocol_apply_now))
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    onSelectProtocol(proto, cFast, cEat, false)
                    pendingProtocolChoice = null
                }) {
                    Text(stringResource(R.string.protocol_apply_next))
                }
            }
        )
    }

    // 6 Metabolik Evre Sayfası
    if (showPhaseSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showPhaseSheet = false },
            sheetState = sheetState,
            containerColor = colors.card
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp)
            ) {
                Text(
                    text = stringResource(R.string.phase_sheet_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.text
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.phase_sheet_disclaimer),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.mutedText
                )
                Spacer(Modifier.height(12.dp))
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.height(360.dp)
                ) {
                    items(MetabolicPhase.entries, key = { it.index }) { phase ->
                        val isCurrent = snap.currentPhase == phase
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (isCurrent) colors.indigoSoft else colors.background,
                            border = BorderStroke(
                                1.dp,
                                if (isCurrent) colors.indigo else colors.cardBorder
                            )
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "${phase.index}. ${phase.title}",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = if (isCurrent) colors.indigo else colors.text
                                    )
                                    Text(
                                        text = phase.shortLabel,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = colors.copper
                                    )
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = phase.summary,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.mutedText
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Başlangıç Saati Düzeltme Diyaloğu
    if (showEditStartDialog && active != null) {
        val currentStart = Instant.ofEpochMilli(active.startEpochMs).atZone(zone)
        val today = LocalDate.now(zone)
        val initialDaysBack = when (currentStart.toLocalDate()) {
            today -> 0
            today.minusDays(1) -> 1
            else -> 2
        }
        var daysBack by remember { mutableIntStateOf(initialDaysBack) }
        var hour by remember { mutableIntStateOf(currentStart.hour) }
        var minute by remember { mutableIntStateOf(currentStart.minute) }

        AlertDialog(
            onDismissRequest = { showEditStartDialog = false },
            title = { Text(stringResource(R.string.edit_start_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            0 to R.string.edit_start_day_today,
                            1 to R.string.edit_start_day_yesterday,
                            2 to R.string.edit_start_day_two_days
                        ).forEach { (offset, labelRes) ->
                            FilterChip(
                                selected = daysBack == offset,
                                onClick = { daysBack = offset },
                                label = { Text(stringResource(labelRes), maxLines = 1) }
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            TextButton(onClick = { hour = (hour + 1) % 24 }) { Text("+1s") }
                            Text(
                                text = String.format("%02d", hour),
                                style = MaterialTheme.typography.headlineMedium
                            )
                            TextButton(onClick = { hour = (hour + 23) % 24 }) { Text("-1s") }
                        }
                        Text(":", style = MaterialTheme.typography.headlineMedium)
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            TextButton(onClick = { minute = (minute + 5) % 60 }) { Text("+5dk") }
                            Text(
                                text = String.format("%02d", minute),
                                style = MaterialTheme.typography.headlineMedium
                            )
                            TextButton(onClick = { minute = (minute + 55) % 60 }) { Text("-5dk") }
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val targetDate = today.minusDays(daysBack.toLong())
                    val newMs = targetDate.atTime(hour, minute).atZone(zone).toInstant().toEpochMilli()
                    onAdjustStart(newMs)
                    showEditStartDialog = false
                }) {
                    Text(stringResource(R.string.action_save))
                }
            },
            dismissButton = {
                TextButton(onClick = { showEditStartDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    // Oruç Bitişi: Opsiyonel Ruh Hali & Kısa Not
    if (showFinishDialog) {
        var selectedMood by remember { mutableStateOf<FastingMood?>(null) }
        var noteText by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showFinishDialog = false },
            title = { Text(stringResource(R.string.finish_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = stringResource(
                            R.string.finish_duration_summary,
                            Format.compactHmFromMs(snap.elapsedMs)
                        ),
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.copper
                    )
                    Text(
                        text = stringResource(R.string.finish_mood_label),
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.mutedText
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FastingMood.entries.forEach { mood ->
                            FilterChip(
                                selected = selectedMood == mood,
                                onClick = {
                                    selectedMood = if (selectedMood == mood) null else mood
                                },
                                label = { Text(mood.label) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = noteText,
                        onValueChange = { if (it.length <= 200) noteText = it },
                        label = { Text(stringResource(R.string.finish_note_hint)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    onEndFast(selectedMood, noteText, false)
                    showFinishDialog = false
                }) {
                    Text(stringResource(R.string.action_save))
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    onEndFast(null, null, false)
                    showFinishDialog = false
                }) {
                    Text(stringResource(R.string.action_skip))
                }
            }
        )
    }
}

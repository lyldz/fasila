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
import androidx.compose.runtime.Stable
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

/** Ana ekran sayfa/diyalog durumları; hem yeni hem eski ana ekran tarafından paylaşılır. */
@Stable
class HomeOverlayState {
    var showProtocolSheet by mutableStateOf(false)
    var showPhaseSheet by mutableStateOf(false)
    var showEditStartDialog by mutableStateOf(false)
    var showFinishDialog by mutableStateOf(false)
    var pendingProtocolChoice by mutableStateOf<Triple<FastingProtocol, Int?, Int?>?>(null)
}

@Composable
fun rememberHomeOverlayState(): HomeOverlayState = remember { HomeOverlayState() }

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun HomeOverlays(
    state: FasilaUiState,
    overlays: HomeOverlayState,
    onEndFast: (FastingMood?, String?, Boolean) -> Unit,
    onAdjustStart: (Long) -> Unit,
    onSelectProtocol: (FastingProtocol, Int?, Int?, Boolean) -> Unit
): Unit = with(overlays) {
    val colors = LocalFasilaColors.current
    val snap = state.timerSnapshot
    val active = state.activeSession
    val zone = ZoneId.systemDefault()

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
                                    // Aktif oturum varken CUSTOM dahil her protokol seçimi önce
                                    // "Şimdi uygula / Sonraki oruçta uygula" diyaloğuna gider.
                                    if (active != null) {
                                        showProtocolSheet = false
                                        pendingProtocolChoice = Triple(proto, cFast, cEat)
                                    } else if (proto != FastingProtocol.CUSTOM) {
                                        onSelectProtocol(proto, null, null, false)
                                        showProtocolSheet = false
                                    } else {
                                        onSelectProtocol(proto, cFast, cEat, false)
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
                                            color = colors.mutedText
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
                            color = if (isCurrent) colors.copperSoft else colors.background,
                            border = BorderStroke(
                                1.dp,
                                if (isCurrent) colors.copper else colors.cardBorder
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
                                        color = if (isCurrent) colors.copper else colors.text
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
        // Gün içi toplam dakika: +1s/-1s ve +5dk/-5dk taşma/ödünçlemeyi doğru yapar
        // (12:00 - 5dk = 11:55; 12:55 + 5dk = 13:00).
        var totalMin by remember { mutableIntStateOf(currentStart.hour * 60 + currentStart.minute) }
        val hour = totalMin / 60
        val minute = totalMin % 60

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
                            TextButton(onClick = { totalMin = (totalMin + 60) % 1440 }) { Text("+1s") }
                            Text(
                                text = String.format("%02d", hour),
                                style = MaterialTheme.typography.headlineMedium
                            )
                            TextButton(onClick = { totalMin = (totalMin + 1380) % 1440 }) { Text("-1s") }
                        }
                        Text(":", style = MaterialTheme.typography.headlineMedium)
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            TextButton(onClick = { totalMin = (totalMin + 5) % 1440 }) { Text("+5dk") }
                            Text(
                                text = String.format("%02d", minute),
                                style = MaterialTheme.typography.headlineMedium
                            )
                            TextButton(onClick = { totalMin = (totalMin + 1435) % 1440 }) { Text("-5dk") }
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
            // "Oruç Tamamlandı" yalnız hedef dolunca; erken bitirmede "Orucu Bitir".
            title = {
                Text(
                    stringResource(
                        if (snap.isTargetReached) R.string.finish_title else R.string.finish_title_early
                    )
                )
            },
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
                    // Her bitirmede 8 sn Geri Al snackbar'ı çalışsın.
                    onEndFast(selectedMood, noteText, true)
                    showFinishDialog = false
                }) {
                    Text(stringResource(R.string.action_save))
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    onEndFast(null, null, true)
                    showFinishDialog = false
                }) {
                    Text(stringResource(R.string.action_skip))
                }
            }
        )
    }
}

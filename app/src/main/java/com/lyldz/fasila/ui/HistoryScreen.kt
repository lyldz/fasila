package com.lyldz.fasila.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.lyldz.fasila.R
import com.lyldz.fasila.core.DayHeatStatus
import com.lyldz.fasila.core.FastingMood
import com.lyldz.fasila.core.FastingProtocol
import com.lyldz.fasila.data.SessionEntity
import com.lyldz.fasila.ui.theme.LocalFasilaColors
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HistoryScreen(
    state: FasilaUiState,
    onShiftMonth: (Long) -> Unit,
    onToggleRestDay: (Long, Boolean) -> Unit,
    onAddManualFast: (Long, Long, String, Int, FastingMood?, String?) -> Unit,
    onUpdateFast: (Long, Long, Long, FastingMood?, String?) -> Unit,
    onDeleteFast: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalFasilaColors.current
    val zone = ZoneId.systemDefault()
    val today = remember(state.nowEpochMs) {
        Instant.ofEpochMilli(state.nowEpochMs).atZone(zone).toLocalDate()
    }

    var showAddDialog by remember { mutableStateOf(false) }
    var editingSession by remember { mutableStateOf<SessionEntity?>(null) }
    var selectedDateForRest by remember { mutableStateOf<LocalDate?>(null) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "header") {
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.history_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.text
                )
                OutlinedButton(
                    onClick = { showAddDialog = true },
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, colors.copper)
                ) {
                    Text(
                        text = stringResource(R.string.action_add_past),
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.copper
                    )
                }
            }
        }

        // 2x2 İstatistik Kartları
        item(key = "stats_grid") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    StatCard(
                        title = stringResource(R.string.stat_active_streak),
                        value = stringResource(R.string.stat_days_unit, state.stats.activeStreak),
                        accent = colors.copper,
                        modifier = Modifier.weight(1f)
                    )
                    StatCard(
                        title = stringResource(R.string.stat_longest_streak),
                        value = stringResource(R.string.stat_days_unit, state.stats.longestStreak),
                        accent = colors.indigo,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    StatCard(
                        title = stringResource(R.string.stat_week_avg),
                        value = Format.compactHmFromMinutes(state.stats.weeklyAverageMinutes),
                        accent = colors.text,
                        modifier = Modifier.weight(1f)
                    )
                    StatCard(
                        title = stringResource(R.string.stat_total_completed),
                        value = "${state.stats.totalCompletedCount}",
                        accent = colors.text,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Aylık Takvim Isı Haritası
        item(key = "calendar") {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = colors.card,
                border = BorderStroke(1.dp, colors.cardBorder)
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(onClick = { onShiftMonth(-1) }) {
                            Text("‹", style = MaterialTheme.typography.titleLarge, color = colors.text)
                        }
                        Text(
                            text = Format.monthTitle(state.selectedMonth),
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.text
                        )
                        TextButton(onClick = { onShiftMonth(1) }) {
                            Text("›", style = MaterialTheme.typography.titleLarge, color = colors.text)
                        }
                    }

                    val weekdays = listOf("Pt", "Sa", "Ça", "Pe", "Cu", "Ct", "Pz")
                    Row(modifier = Modifier.fillMaxWidth()) {
                        weekdays.forEach { day ->
                            Text(
                                text = day,
                                modifier = Modifier.weight(1f),
                                textAlign = TextAlign.Center,
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.mutedText
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))

                    val firstDay = state.selectedMonth.atDay(1)
                    val leadingEmpty = firstDay.dayOfWeek.value - 1
                    val daysInMonth = state.selectedMonth.lengthOfMonth()
                    val totalCells = leadingEmpty + daysInMonth
                    val rows = (totalCells + 6) / 7

                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        for (r in 0 until rows) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                for (c in 0 until 7) {
                                    val cellIdx = r * 7 + c
                                    val dayNum = cellIdx - leadingEmpty + 1
                                    if (dayNum < 1 || dayNum > daysInMonth) {
                                        Spacer(modifier = Modifier.weight(1f).aspectRatio(1f))
                                    } else {
                                        val date = state.selectedMonth.atDay(dayNum)
                                        val isToday = date == today
                                        val isFuture = date.isAfter(today)
                                        val status = state.monthlyHeatmap[date] ?: DayHeatStatus.NONE
                                        val bgColor = when (status) {
                                            DayHeatStatus.COMPLETED -> colors.copper
                                            DayHeatStatus.PARTIAL -> colors.copperSoft
                                            DayHeatStatus.REST_DAY -> colors.indigoSoft
                                            DayHeatStatus.NONE -> colors.background
                                        }
                                        val baseTextColor = when (status) {
                                            DayHeatStatus.COMPLETED -> colors.onAccent
                                            DayHeatStatus.REST_DAY -> colors.indigo
                                            else -> colors.text
                                        }
                                        val textColor = if (isFuture) {
                                            baseTextColor.copy(alpha = 0.35f)
                                        } else {
                                            baseTextColor
                                        }
                                        val shape = RoundedCornerShape(8.dp)
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .weight(1f)
                                                .aspectRatio(1f)
                                                .clip(shape)
                                                .background(bgColor)
                                                .then(
                                                    if (isToday) {
                                                        Modifier.border(
                                                            width = 1.5.dp,
                                                            color = if (status == DayHeatStatus.COMPLETED) {
                                                                colors.text
                                                            } else {
                                                                colors.copper
                                                            },
                                                            shape = shape
                                                        )
                                                    } else Modifier
                                                )
                                                .clickable(enabled = !isFuture) {
                                                    selectedDateForRest = date
                                                }
                                        ) {
                                            Text(
                                                text = "$dayNum",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = if (isToday) FontWeight.Bold else FontWeight.SemiBold,
                                                color = textColor
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        LegendItem(colors.copper, stringResource(R.string.legend_completed))
                        LegendItem(colors.copperSoft, stringResource(R.string.legend_partial))
                        LegendItem(colors.indigoSoft, stringResource(R.string.legend_rest))
                    }
                }
            }
        }

        if (state.completedFasts.isEmpty()) {
            item(key = "empty") {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = colors.card,
                    border = BorderStroke(1.dp, colors.cardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = stringResource(R.string.history_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.mutedText,
                        modifier = Modifier.padding(20.dp),
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else {
            items(state.completedFasts, key = { it.id }) { session ->
                val endMs = session.endEpochMs ?: session.startEpochMs
                val durationMin = ((endMs - session.startEpochMs) / 60_000L).toInt()
                val mood = FastingMood.fromId(session.mood)
                val protoTitle = FastingProtocol.fromId(session.protocolId).title

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = colors.card,
                    border = BorderStroke(1.dp, colors.cardBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { editingSession = session }
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = Format.compactHmFromMinutes(durationMin),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = if (session.completedTarget) colors.copper else colors.text
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = protoTitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.indigo
                                )
                                if (mood != null) {
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = "· ${mood.label}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.mutedText
                                    )
                                }
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "${Format.relativeDateTime(session.startEpochMs, state.nowEpochMs, zone)} → ${Format.timeOnly(endMs, zone)}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.mutedText
                            )
                            if (!session.note.isNullOrBlank()) {
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = session.note,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.text
                                )
                            }
                        }
                    }
                }
            }
        }

        item(key = "bottom_spacer") {
            Spacer(Modifier.height(16.dp))
        }
    }

    // Mola Günü Aç/Kapat Diyaloğu
    selectedDateForRest?.let { date ->
        val epochDay = date.toEpochDay()
        val isRest = state.restEpochDays.contains(epochDay)
        AlertDialog(
            onDismissRequest = { selectedDateForRest = null },
            title = { Text(Format.fullDate(date)) },
            text = {
                Text(
                    stringResource(
                        if (isRest) R.string.history_day_remove_rest else R.string.history_day_toggle_rest
                    )
                )
            },
            confirmButton = {
                Button(onClick = {
                    onToggleRestDay(epochDay, !isRest)
                    selectedDateForRest = null
                }) {
                    Text(stringResource(R.string.action_save))
                }
            },
            dismissButton = {
                TextButton(onClick = { selectedDateForRest = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    // Geçmişe Manuel Oruç Ekleme Diyaloğu
    if (showAddDialog) {
        val nowTime = remember { LocalTime.now(zone) }
        var daysAgo by remember { mutableIntStateOf(1) }
        var endHour by remember { mutableIntStateOf(12) }
        var endMinute by remember { mutableIntStateOf(0) }
        var durationHours by remember { mutableIntStateOf(16) }
        var chosenProtocol by remember { mutableStateOf(state.settings.protocol) }
        var chosenMood by remember { mutableStateOf<FastingMood?>(null) }
        var note by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text(stringResource(R.string.history_add_title)) },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .heightIn(max = 420.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    val targetDate = today.minusDays(daysAgo.toLong())
                    Text(
                        text = stringResource(R.string.history_date_offset_label, Format.fullDate(targetDate)),
                        style = MaterialTheme.typography.labelMedium
                    )
                    Slider(
                        value = daysAgo.toFloat(),
                        onValueChange = { newDays ->
                            val rounded = newDays.roundToInt()
                            if (rounded == 0 && daysAgo != 0) {
                                endHour = nowTime.hour
                                endMinute = (nowTime.minute / 15) * 15
                            }
                            daysAgo = rounded
                        },
                        valueRange = 0f..30f
                    )

                    Text(
                        text = stringResource(
                            R.string.history_end_time_label,
                            String.format("%02d:%02d", endHour, endMinute)
                        ),
                        style = MaterialTheme.typography.labelMedium
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(onClick = { endHour = (endHour + 23) % 24 }) { Text("-1s") }
                        TextButton(onClick = { endHour = (endHour + 1) % 24 }) { Text("+1s") }
                        TextButton(onClick = { endMinute = (endMinute + 45) % 60 }) { Text("-15dk") }
                        TextButton(onClick = { endMinute = (endMinute + 15) % 60 }) { Text("+15dk") }
                    }
                    if (daysAgo == 0) {
                        Text(
                            text = stringResource(R.string.history_future_clamped),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.mutedText
                        )
                    }

                    Text(
                        text = stringResource(R.string.history_duration_hours, durationHours),
                        style = MaterialTheme.typography.labelMedium
                    )
                    Slider(
                        value = durationHours.toFloat(),
                        onValueChange = { durationHours = it.roundToInt() },
                        valueRange = 4f..36f
                    )

                    Text(
                        text = stringResource(R.string.history_protocol_label),
                        style = MaterialTheme.typography.labelMedium
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        FastingProtocol.entries.forEach { proto ->
                            FilterChip(
                                selected = chosenProtocol == proto,
                                onClick = { chosenProtocol = proto },
                                label = { Text(proto.title) }
                            )
                        }
                    }

                    Text(
                        text = stringResource(R.string.finish_mood_label),
                        style = MaterialTheme.typography.labelMedium
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        FastingMood.entries.forEach { mood ->
                            FilterChip(
                                selected = chosenMood == mood,
                                onClick = { chosenMood = if (chosenMood == mood) null else mood },
                                label = { Text(mood.label) }
                            )
                        }
                    }

                    OutlinedTextField(
                        value = note,
                        onValueChange = { if (it.length <= 200) note = it },
                        label = { Text(stringResource(R.string.finish_note_hint)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val nowMs = System.currentTimeMillis()
                    val endDate = today.minusDays(daysAgo.toLong())
                    val rawEndMs = endDate.atTime(endHour, endMinute).atZone(zone).toInstant().toEpochMilli()
                    val safeEndMs = rawEndMs.coerceAtMost(nowMs)
                    val startMs = safeEndMs - durationHours * 3_600_000L
                    onAddManualFast(
                        startMs,
                        safeEndMs,
                        chosenProtocol.id,
                        durationHours * 60,
                        chosenMood,
                        note
                    )
                    showAddDialog = false
                }) {
                    Text(stringResource(R.string.action_save))
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    // Geçmiş Kaydı Düzenle / Sil Diyaloğu
    editingSession?.let { session ->
        val endMs = session.endEpochMs ?: session.startEpochMs
        val initialHours = (((endMs - session.startEpochMs) / 3_600_000L).toInt()).coerceIn(1, 72)
        var hours by remember(session.id) { mutableIntStateOf(initialHours) }
        var chosenMood by remember(session.id) { mutableStateOf(FastingMood.fromId(session.mood)) }
        var note by remember(session.id) { mutableStateOf(session.note.orEmpty()) }

        AlertDialog(
            onDismissRequest = { editingSession = null },
            title = { Text(stringResource(R.string.history_edit_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = stringResource(R.string.history_duration_hours, hours),
                        style = MaterialTheme.typography.labelMedium
                    )
                    Slider(
                        value = hours.toFloat(),
                        onValueChange = { hours = it.roundToInt() },
                        valueRange = 1f..48f
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        FastingMood.entries.forEach { mood ->
                            FilterChip(
                                selected = chosenMood == mood,
                                onClick = { chosenMood = if (chosenMood == mood) null else mood },
                                label = { Text(mood.label) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = note,
                        onValueChange = { if (it.length <= 200) note = it },
                        label = { Text(stringResource(R.string.finish_note_hint)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val updatedEnd = session.startEpochMs + hours * 3_600_000L
                    onUpdateFast(session.id, session.startEpochMs, updatedEnd, chosenMood, note)
                    editingSession = null
                }) {
                    Text(stringResource(R.string.action_save))
                }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        onDeleteFast(session.id)
                        editingSession = null
                    }) {
                        Text(stringResource(R.string.action_delete), color = colors.copper)
                    }
                    TextButton(onClick = { editingSession = null }) {
                        Text(stringResource(R.string.action_cancel))
                    }
                }
            }
        )
    }
}

@Composable
private fun StatCard(
    title: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val colors = LocalFasilaColors.current
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = colors.card,
        border = BorderStroke(1.dp, colors.cardBorder),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(text = title, style = MaterialTheme.typography.labelSmall, color = colors.mutedText)
            Spacer(Modifier.height(4.dp))
            Text(text = value, style = MaterialTheme.typography.titleLarge, color = accent)
        }
    }
}

@Composable
private fun LegendItem(dotColor: Color, label: String) {
    val colors = LocalFasilaColors.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(dotColor)
        )
        Spacer(Modifier.width(6.dp))
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = colors.mutedText)
    }
}

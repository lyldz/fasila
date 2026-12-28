package com.lyldz.fasila.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import com.lyldz.fasila.core.FastingEngine
import com.lyldz.fasila.core.FastingMood
import com.lyldz.fasila.core.FastingProtocol
import com.lyldz.fasila.core.SessionKind
import com.lyldz.fasila.data.FasilaSettings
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
    onUpdateFast: (Long, Long, Long, String, Int, FastingMood?, String?) -> Unit,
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
    var confirmDeleteId by remember { mutableStateOf<Long?>(null) }
    val addSource = remember { MutableInteractionSource() }

    LazyColumn(
        modifier = modifier
            .screenEnter()
            .fillMaxSize()
            .padding(horizontal = 16.dp),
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
                // Boş durumda tek aksiyon aşağıdaki karttadır.
                if (state.completedFasts.isNotEmpty()) {
                    OutlinedButton(
                        onClick = { showAddDialog = true },
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(1.dp, colors.copper)
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, tint = colors.copper, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.history_add_past_ui),
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.copper
                        )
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
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.history_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.mutedText,
                            textAlign = TextAlign.Center
                        )
                        Button(
                            onClick = { showAddDialog = true },
                            interactionSource = addSource,
                            modifier = Modifier.heightIn(min = 48.dp).pressScale(addSource)
                        ) {
                            Text(stringResource(R.string.history_add_past_ui))
                        }
                    }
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
                        accent = colors.text,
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
                Column(modifier = Modifier.padding(horizontal = 2.dp, vertical = 10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = { onShiftMonth(-1) }) {
                            Icon(
                                Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                contentDescription = stringResource(R.string.history_prev_month_cd),
                                tint = colors.text
                            )
                        }
                        Text(
                            text = Format.monthTitle(state.selectedMonth),
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.text
                        )
                        IconButton(onClick = { onShiftMonth(1) }) {
                            Icon(
                                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = stringResource(R.string.history_next_month_cd),
                                tint = colors.text
                            )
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

                    // Hücre aralığı dolgu olarak içeride: dokunma alanı 48 dp yüksek, tam sütun geniş.
                    Column {
                        for (r in 0 until rows) {
                            Row(modifier = Modifier.fillMaxWidth()) {
                                for (c in 0 until 7) {
                                    val cellIdx = r * 7 + c
                                    val dayNum = cellIdx - leadingEmpty + 1
                                    if (dayNum < 1 || dayNum > daysInMonth) {
                                        Spacer(modifier = Modifier.weight(1f).height(48.dp))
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
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(48.dp)
                                                .clickable(enabled = !isFuture) {
                                                    selectedDateForRest = date
                                                }
                                                .padding(2.dp)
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
                                                ),
                                            contentAlignment = Alignment.Center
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
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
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

        if (state.completedFasts.isNotEmpty()) {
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
                                    color = colors.mutedText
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
        val active = state.activeSession
        // Bugünü mola işaretlemek, süren sirkadiyen orucu sileceği için uyarı eklenir.
        val deletesCircadianFast = !isRest &&
            epochDay == today.toEpochDay() &&
            active != null &&
            FastingProtocol.fromId(active.protocolId).isCircadian &&
            active.phaseType == SessionKind.FASTING.name
        AlertDialog(
            onDismissRequest = { selectedDateForRest = null },
            title = { Text(Format.fullDate(date)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        stringResource(
                            if (isRest) R.string.history_day_remove_rest else R.string.history_day_toggle_rest
                        )
                    )
                    if (deletesCircadianFast) {
                        Text(stringResource(R.string.home_rest_confirm_body))
                    }
                }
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
        // Gün içi toplam dakika: -1s/+1s/-15dk/+15dk taşma ve ödünçlemeyi doğru yapar
        // (12:00 - 15dk = 11:45; 23:45 + 15dk = 00:00).
        var endTotalMin by remember { mutableIntStateOf(12 * 60) }
        val endHour = endTotalMin / 60
        val endMinute = endTotalMin % 60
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
                                endTotalMin = nowTime.hour * 60 + (nowTime.minute / 15) * 15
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
                        TextButton(onClick = { endTotalMin = shiftClockMinutes(endTotalMin, -60) }) { Text("-1s") }
                        TextButton(onClick = { endTotalMin = shiftClockMinutes(endTotalMin, 60) }) { Text("+1s") }
                        TextButton(onClick = { endTotalMin = shiftClockMinutes(endTotalMin, -15) }) { Text("-15dk") }
                        TextButton(onClick = { endTotalMin = shiftClockMinutes(endTotalMin, 15) }) { Text("+15dk") }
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
                    // Hedef, süre değil seçilen protokolden hesaplanır (sirkadiyen için gün doğumu).
                    val targetMinutes = targetMinutesFor(chosenProtocol, state.settings, startMs, zone)
                    onAddManualFast(
                        startMs,
                        safeEndMs,
                        chosenProtocol.id,
                        targetMinutes,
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
        // Süre dakika cinsinden tutulur; 16 sa 40 dk gibi kayıtlar saat yuvarlamasıyla dakika kaybetmez.
        val initialMinutes = (((endMs - session.startEpochMs) / 60_000L).toInt()).coerceIn(60, 10080)
        val initialStart = Instant.ofEpochMilli(session.startEpochMs).atZone(zone)
        // Başlangıç günü oturumun kendi günüdür; saat/dakika adımlayıcılarıyla düzeltilir.
        val startDate = initialStart.toLocalDate()
        var startTotalMin by remember(session.id) {
            mutableIntStateOf(initialStart.hour * 60 + initialStart.minute)
        }
        var durationMin by remember(session.id) { mutableIntStateOf(initialMinutes) }
        var chosenProtocol by remember(session.id) {
            mutableStateOf(FastingProtocol.fromId(session.protocolId))
        }
        var chosenMood by remember(session.id) { mutableStateOf(FastingMood.fromId(session.mood)) }
        var note by remember(session.id) { mutableStateOf(session.note.orEmpty()) }
        val startHour = startTotalMin / 60
        val startMinute = startTotalMin % 60
        val startMs = startDate.atTime(startHour, startMinute).atZone(zone).toInstant().toEpochMilli()
        // Gelecekte başlangıç engellenir; bitiş her durumda şu ana kırpılır (gelecek tarihli kayıt olmaz).
        val startInFuture = startMs >= System.currentTimeMillis()
        val startEpochLabel = String.format("%02d:%02d", startHour, startMinute)

        AlertDialog(
            onDismissRequest = { editingSession = null },
            title = { Text(stringResource(R.string.history_edit_title)) },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .heightIn(max = 440.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    Text(
                        text = stringResource(R.string.history_start_time_label, startEpochLabel),
                        style = MaterialTheme.typography.labelMedium
                    )
                    Text(
                        text = Format.fullDate(startDate),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.mutedText
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(onClick = { startTotalMin = shiftClockMinutes(startTotalMin, -60) }) { Text("-1s") }
                        TextButton(onClick = { startTotalMin = shiftClockMinutes(startTotalMin, 60) }) { Text("+1s") }
                        TextButton(onClick = { startTotalMin = shiftClockMinutes(startTotalMin, 1425) }) { Text("-15dk") }
                        TextButton(onClick = { startTotalMin = shiftClockMinutes(startTotalMin, 15) }) { Text("+15dk") }
                    }
                    if (startInFuture) {
                        Text(
                            text = stringResource(R.string.history_start_future),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }

                    Text(
                        text = stringResource(
                            R.string.history_duration_hm,
                            durationMin / 60,
                            durationMin % 60
                        ),
                        style = MaterialTheme.typography.labelMedium
                    )
                    Slider(
                        value = durationMin.toFloat(),
                        onValueChange = { raw ->
                            // 15 dk adımlı; 60..10080 dk (1..168 saat).
                            durationMin = snapDurationMinutes(raw)
                        },
                        valueRange = 60f..10080f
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
                Button(
                    onClick = {
                        val nowMs = System.currentTimeMillis()
                        // Bitiş şu ana kırpılır; başlangıç gelecekteyse hiçbir şey kaydedilmez.
                        val updatedEnd = minOf(startMs + durationMin * 60_000L, nowMs)
                        if (updatedEnd > startMs) {
                            val targetMinutes = targetMinutesFor(chosenProtocol, state.settings, startMs, zone)
                            onUpdateFast(
                                session.id,
                                startMs,
                                updatedEnd,
                                chosenProtocol.id,
                                targetMinutes,
                                chosenMood,
                                note
                            )
                            editingSession = null
                        }
                    },
                    enabled = !startInFuture
                ) {
                    Text(stringResource(R.string.action_save))
                }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = { confirmDeleteId = session.id }) {
                        Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error)
                    }
                    TextButton(onClick = { editingSession = null }) {
                        Text(stringResource(R.string.action_cancel), color = colors.mutedText)
                    }
                }
            }
        )
    }

    // Silme onayı: kayıt geri alınamadığı için ikinci adım.
    confirmDeleteId?.let { id ->
        AlertDialog(
            onDismissRequest = { confirmDeleteId = null },
            title = { Text(stringResource(R.string.history_delete_confirm_title)) },
            text = { Text(stringResource(R.string.history_delete_confirm_body)) },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteFast(id)
                        confirmDeleteId = null
                        editingSession = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Text(stringResource(R.string.action_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeleteId = null }) {
                    Text(stringResource(R.string.action_cancel), color = colors.mutedText)
                }
            }
        )
    }
}

/**
 * Geçmişe elle eklenen/düzenlenen kaydın hedefi, girilen süre değil seçilen protokolün
 * hedefidir; sirkadiyen için başlangıç anına göre gün doğumu (+ ofset) hesaplanır.
 */
internal fun targetMinutesFor(
    protocol: FastingProtocol,
    settings: FasilaSettings,
    startEpochMs: Long,
    zone: ZoneId
): Int = when (protocol) {
    FastingProtocol.CUSTOM -> settings.customFastHours * 60
    FastingProtocol.CIRCADIAN -> FastingEngine.targetMinutesForFast(
        protocol = protocol,
        customFastHours = settings.customFastHours,
        startEpochMs = startEpochMs,
        latitude = settings.latitude,
        longitude = settings.longitude,
        zoneId = zone,
        sunriseOffsetMin = settings.sunriseOffsetMin,
        sunsetOffsetMin = settings.sunsetOffsetMin
    )
    else -> protocol.defaultFastHours * 60
}

/** Gün içi toplam dakikayı dakika kaydırmasıyla 00:00..23:59 aralığında tutar (taşma/ödünçleme). */
internal fun shiftClockMinutes(totalMinutes: Int, deltaMinutes: Int): Int =
    Math.floorMod(totalMinutes + deltaMinutes, 1440)

/** Düzenleme süresi kaydırıcısını 15 dk adımına yuvarlar ve 1–168 saat aralığına sıkıştırır. */
internal fun snapDurationMinutes(raw: Float): Int {
    val snapped = ((raw.roundToInt() + 7) / 15) * 15
    return snapped.coerceIn(60, 10080)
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

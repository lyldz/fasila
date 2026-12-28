package com.lyldz.fasila.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lyldz.fasila.R
import com.lyldz.fasila.core.CompletedFastRecord
import com.lyldz.fasila.core.PhaseGroup
import com.lyldz.fasila.core.SessionKind
import com.lyldz.fasila.core.WeeklyConsistency
import com.lyldz.fasila.core.WeeklyConsistencyCalculator
import com.lyldz.fasila.data.SessionEntity
import com.lyldz.fasila.ui.feature.CircadianWeek
import com.lyldz.fasila.ui.theme.CircadianTokens
import com.lyldz.fasila.ui.theme.LocalCircadian
import com.lyldz.fasila.ui.theme.Oklab
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val trLocale = Locale("tr", "TR")
private val dayMonthFmt = DateTimeFormatter.ofPattern("d MMM", trLocale)
private val weekdayShort = listOf("Pzt", "Sal", "Çar", "Per", "Cum", "Cmt", "Paz")

internal fun formatHoursMinutesTr(minutes: Int): String {
    val h = minutes / 60
    val m = minutes % 60
    return when {
        h > 0 && m > 0 -> "$h sa $m dk"
        h > 0 -> "$h sa"
        else -> "$m dk"
    }
}

/** "Fazlar ve Geçmiş" alt çekmecesi: Faz Akışı + Haftalık Tutarlılık + Son Kayıtlar. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PhasesHistorySheet(
    state: FasilaUiState,
    onDismiss: () -> Unit,
    onOpenFullHistory: () -> Unit
) {
    val tk = LocalCircadian.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = false)
    val zone = ZoneId.systemDefault()
    val today = remember(state.nowEpochMs) { Instant.ofEpochMilli(state.nowEpochMs).atZone(zone).toLocalDate() }
    val records = remember(state.completedFasts) {
        state.completedFasts.mapNotNull { e ->
            val end = e.endEpochMs ?: return@mapNotNull null
            CompletedFastRecord(e.id, e.startEpochMs, end, e.targetMinutes, e.protocolId)
        }
    }
    val weekly = remember(records, today) { WeeklyConsistencyCalculator.compute(records, today, zone) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = tk.surface,
        contentColor = tk.text
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
        ) {
            Text(
                text = stringResource(R.string.drawer_title),
                style = MaterialTheme.typography.titleLarge,
                color = tk.text
            )
            Spacer(Modifier.height(18.dp))
            PhaseFlowSection(state, tk)
            CircadianWeek(
                settings = state.settings,
                nowEpochMs = state.nowEpochMs,
                modifier = Modifier.padding(top = 22.dp)
            )
            Spacer(Modifier.height(22.dp))
            WeeklySection(state, weekly, tk)
            Spacer(Modifier.height(22.dp))
            RecentSection(state.completedFasts, today, zone, tk)
            Spacer(Modifier.height(8.dp))
            TextButton(
                onClick = onOpenFullHistory,
                modifier = Modifier.align(Alignment.CenterHorizontally)
            ) {
                Text(
                    text = stringResource(R.string.drawer_all_history),
                    color = tk.amber,
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String, tk: CircadianTokens, trailing: String? = null) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            letterSpacing = 1.2.sp,
            color = tk.ember
        )
        if (trailing != null) {
            Text(text = trailing, style = MaterialTheme.typography.labelMedium, color = tk.textMuted)
        }
    }
}

@Composable
private fun PhaseFlowSection(state: FasilaUiState, tk: CircadianTokens) {
    val snap = state.timerSnapshot
    val fasting = snap.kind == SessionKind.FASTING
    val targetMin = if (snap.targetMinutes > 0) {
        snap.targetMinutes
    } else {
        state.settings.let { s ->
            (if (s.protocol == com.lyldz.fasila.core.FastingProtocol.CUSTOM) s.customFastHours else s.protocol.defaultFastHours) * 60
        }
    }
    val elapsedMs = if (fasting) snap.elapsedMs else 0L
    val span = PhaseGroup.spanHours(targetMin)
    val current = if (fasting) PhaseGroup.atElapsedMs(elapsedMs) else null
    val elapsedMin = (elapsedMs / 60_000L).toInt()
    val header = "${state.settings.protocol.title} · " +
        "%02d:%02d / %02d:%02d".format(trLocale, elapsedMin / 60, elapsedMin % 60, targetMin / 60, targetMin % 60)

    SectionLabel(stringResource(R.string.drawer_phase_flow), tk, header)
    Spacer(Modifier.height(10.dp))
    PhaseBar(elapsedMs = elapsedMs, spanHours = span, tk = tk, kind = snap.kind)
    Spacer(Modifier.height(8.dp))
    PhaseGroup.entries.forEach { g ->
        val isCurrent = g == current
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(if (isCurrent) tk.ember else tk.track)
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = g.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = if (isCurrent) tk.text else tk.textMuted,
                        // Grup adları (ör. "Kan Şekeri Dengesi") uzun olabilir; "Aktif" rozetini
                        // taşırmamak için tek satırda kalan genişliğe sığar, gerekirse kısalır.
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (isCurrent) {
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.drawer_phase_active),
                            style = MaterialTheme.typography.labelSmall,
                            color = tk.ember,
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(tk.ember.copy(alpha = 0.16f))
                                .padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
                Text(text = g.hint, style = MaterialTheme.typography.bodyMedium, color = tk.textMuted)
            }
            Text(
                text = stringResource(R.string.drawer_hours_range, g.startHour, PhaseGroup.endHour(g, targetMin)),
                style = MaterialTheme.typography.labelLarge,
                color = if (isCurrent) tk.ember else tk.textMuted
            )
        }
    }
}

@Composable
private fun PhaseBar(elapsedMs: Long, spanHours: Int, tk: CircadianTokens, kind: SessionKind?) {
    val h = elapsedMs / 3_600_000f
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(18.dp)
    ) {
        val gap = 4.dp.toPx()
        val barH = 8.dp.toPx()
        val total = size.width
        val y = (size.height - barH) / 2f
        var x = 0f
        val groups = PhaseGroup.entries
        groups.forEachIndexed { i, g ->
            val end = if (g == PhaseGroup.DEEP) spanHours else g.baseEndHour
            val segW = (total - gap * (groups.size - 1)) * (end - g.startHour) / spanHours.toFloat()
            val fill = ((h - g.startHour) / (end - g.startHour).toFloat()).coerceIn(0f, 1f)
            drawRoundSeg(tk.track, x, y, segW, barH)
            if (kind != null && fill > 0f) {
                if (segW * fill > 0f) drawRoundSeg(tk.ember, x, y, segW * fill, barH)
            }
            x += segW + gap
        }
        if (kind != null) {
            // Mevcut konum noktası
            var px = 0f
            var acc = 0f
            groups.forEach { g ->
                val end = if (g == PhaseGroup.DEEP) spanHours else g.baseEndHour
                val segW = (total - gap * (groups.size - 1)) * (end - g.startHour) / spanHours.toFloat()
                if (h >= g.startHour && (h < end || g == PhaseGroup.DEEP)) {
                    px = acc + segW * ((h - g.startHour) / (end - g.startHour).toFloat()).coerceIn(0f, 1f)
                }
                acc += segW + gap
            }
            drawCircle(tk.surface, 7.dp.toPx(), Offset(px, size.height / 2f))
            drawCircle(tk.amber, 5.dp.toPx(), Offset(px, size.height / 2f))
        }
    }
}

private fun DrawScope.drawRoundSeg(color: Color, x: Float, y: Float, w: Float, h: Float) {
    drawRoundRect(color, Offset(x, y), Size(w, h), CornerRadius(h / 2f))
}

@Composable
private fun WeeklySection(state: FasilaUiState, weekly: WeeklyConsistency, tk: CircadianTokens) {
    val targetHours = state.settings.let { s ->
        if (s.protocol == com.lyldz.fasila.core.FastingProtocol.CUSTOM) s.customFastHours else s.protocol.defaultFastHours
    }
    val targetMin = targetHours * 60
    SectionLabel(
        stringResource(R.string.drawer_weekly), tk,
        stringResource(R.string.drawer_weekly_avg, formatHoursMinutesTr(weekly.averageMinutes))
    )
    Spacer(Modifier.height(10.dp))
    val maxMin = maxOf(targetMin * 5 / 4, weekly.days.maxOf { it.minutes }, 60)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .semantics {
                contentDescription = weekly.days.joinToString(", ") {
                    "${weekdayShort[it.date.dayOfWeek.value - 1]} ${formatHoursMinutesTr(it.minutes)}"
                }
            }
    ) {
        Box(modifier = Modifier.weight(1f).height(110.dp)) {
            Canvas(modifier = Modifier.fillMaxWidth().height(110.dp)) {
                val barArea = size.height - 4.dp.toPx()
                val slot = size.width / 7f
                val barW = slot * 0.46f
                val ty = barArea - barArea * targetMin / maxMin.toFloat()
                drawLine(
                    color = tk.textMuted.copy(alpha = 0.5f),
                    start = Offset(0f, ty), end = Offset(size.width, ty),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(8.dp.toPx(), 6.dp.toPx()))
                )
                weekly.days.forEachIndexed { i, d ->
                    val bh = (barArea * d.minutes / maxMin.toFloat()).coerceAtLeast(if (d.minutes > 0) 4.dp.toPx() else 0f)
                    val bx = slot * i + (slot - barW) / 2f
                    if (bh > 0f) {
                        val reached = d.minutes >= targetMin
                        drawRoundRect(
                            color = if (reached) tk.ember else Oklab.lerp(tk.ember, tk.bg, 0.45f),
                            topLeft = Offset(bx, barArea - bh),
                            size = Size(barW, bh),
                            cornerRadius = CornerRadius(5.dp.toPx())
                        )
                    }
                    if (d.isToday) {
                        drawCircle(tk.ember, 4.dp.toPx(), Offset(bx + barW / 2f, (barArea - bh - 10.dp.toPx()).coerceAtLeast(4.dp.toPx())))
                    }
                }
            }
        }
        Text(
            text = stringResource(R.string.drawer_target_line, targetHours),
            style = MaterialTheme.typography.labelSmall,
            color = tk.textMuted,
            modifier = Modifier.padding(start = 6.dp)
        )
    }
    Row(modifier = Modifier.fillMaxWidth().padding(end = 28.dp)) {
        weekly.days.forEach { d ->
            Text(
                text = weekdayShort[d.date.dayOfWeek.value - 1],
                style = MaterialTheme.typography.labelSmall,
                color = if (d.isToday) tk.text else tk.textMuted,
                fontWeight = if (d.isToday) FontWeight.Bold else FontWeight.Normal,
                modifier = Modifier.weight(1f),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
        }
    }
}

@Composable
private fun RecentSection(fasts: List<SessionEntity>, today: LocalDate, zone: ZoneId, tk: CircadianTokens) {
    SectionLabel(stringResource(R.string.drawer_recent), tk)
    Spacer(Modifier.height(6.dp))
    val recent = fasts.filter { it.endEpochMs != null }.take(5)
    if (recent.isEmpty()) {
        Text(
            text = stringResource(R.string.drawer_recent_empty),
            style = MaterialTheme.typography.bodyMedium,
            color = tk.textMuted,
            modifier = Modifier.padding(vertical = 8.dp)
        )
        return
    }
    val timeFmt = remember { DateTimeFormatter.ofPattern("HH:mm", trLocale) }
    recent.forEach { s ->
        val end = s.endEpochMs ?: return@forEach
        val startZ = Instant.ofEpochMilli(s.startEpochMs).atZone(zone)
        val endZ = Instant.ofEpochMilli(end).atZone(zone)
        val endDate = endZ.toLocalDate()
        val label = when (endDate) {
            today -> stringResource(R.string.drawer_today)
            today.minusDays(1) -> stringResource(R.string.drawer_yesterday)
            else -> endDate.format(dayMonthFmt)
        }
        val minutes = ((end - s.startEpochMs) / 60_000L).toInt()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = label, style = MaterialTheme.typography.titleMedium, color = tk.text)
                Text(
                    text = "${startZ.format(timeFmt)} – ${endZ.format(timeFmt)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = tk.textMuted
                )
            }
            Text(
                text = formatHoursMinutesTr(minutes),
                style = MaterialTheme.typography.titleMedium,
                color = tk.text
            )
            Spacer(Modifier.width(10.dp))
            val doneCd = stringResource(
                if (s.completedTarget) R.string.drawer_done_cd else R.string.drawer_partial_cd
            )
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .semantics { contentDescription = doneCd },
                contentAlignment = Alignment.Center
            ) {
                if (s.completedTarget) {
                    Icon(Icons.Filled.Check, contentDescription = null, tint = tk.amber)
                } else {
                    Box(
                        Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(tk.ember.copy(alpha = 0.7f))
                    )
                }
            }
        }
    }
}

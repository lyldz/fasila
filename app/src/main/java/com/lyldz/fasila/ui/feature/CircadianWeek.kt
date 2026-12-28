package com.lyldz.fasila.ui.feature

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lyldz.fasila.R
import com.lyldz.fasila.core.CircadianWeekCalculator
import com.lyldz.fasila.core.CircadianWeekDay
import com.lyldz.fasila.data.FasilaSettings
import com.lyldz.fasila.ui.theme.LocalCircadian
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val trLocale = Locale("tr", "TR")
private val timeFmt = DateTimeFormatter.ofPattern("HH:mm", trLocale)
private val dateFmt = DateTimeFormatter.ofPattern("d MMM EEE", trLocale)

/**
 * Sirkadiyen modda önümüzdeki 7 gece (gün batımı → ertesi gün doğuşu) penceresi. Faz
 * çekmecesine yerleştirilir; sirkadiyen olmayan protokolde hiçbir şey çizmez, başlığını
 * kendisi çizer. "Doğuş" sütunu, o gece orucunun bittiği gün doğumudur (batış + oruç).
 */
@Composable
fun CircadianWeek(
    settings: FasilaSettings,
    nowEpochMs: Long,
    modifier: Modifier = Modifier
) {
    if (!settings.protocol.isCircadian) return
    val zone = ZoneId.systemDefault()
    val today = Instant.ofEpochMilli(nowEpochMs).atZone(zone).toLocalDate()
    val days = remember(
        settings.latitude,
        settings.longitude,
        settings.sunsetOffsetMin,
        settings.sunriseOffsetMin,
        zone.id,
        today
    ) {
        CircadianWeekCalculator.upcomingWeek(
            nowEpochMs = nowEpochMs,
            latitude = settings.latitude,
            longitude = settings.longitude,
            zoneId = zone,
            sunsetOffsetMin = settings.sunsetOffsetMin,
            sunriseOffsetMin = settings.sunriseOffsetMin
        )
    }

    val numericStyle = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum")
    val headerStyle = MaterialTheme.typography.labelMedium
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.circadian_week_title),
            style = MaterialTheme.typography.labelMedium,
            letterSpacing = 1.2.sp,
            color = LocalCircadian.current.ember
        )
        Spacer(Modifier.height(10.dp))
        Row(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = stringResource(R.string.circadian_week_col_day),
                style = headerStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1.3f)
            )
            Text(
                text = stringResource(R.string.circadian_week_col_sunset),
                style = headerStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.End,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = stringResource(R.string.circadian_week_col_sunrise),
                style = headerStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.End,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = stringResource(R.string.circadian_week_col_fast),
                style = headerStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.End,
                modifier = Modifier.weight(1.3f)
            )
        }
        Spacer(Modifier.height(4.dp))
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            days.forEach { day ->
                CircadianWeekRow(
                    day = day,
                    today = today,
                    zone = zone,
                    numericStyle = numericStyle
                )
            }
        }
    }
}

@Composable
private fun CircadianWeekRow(
    day: CircadianWeekDay,
    today: LocalDate,
    zone: ZoneId,
    numericStyle: androidx.compose.ui.text.TextStyle
) {
    val dayLabel = when (day.date) {
        today -> stringResource(R.string.circadian_week_today)
        today.plusDays(1) -> stringResource(R.string.circadian_week_tomorrow)
        else -> day.date.format(dateFmt)
    }
    val fastLabel = if (day.fastMinutes % 60 == 0) {
        stringResource(R.string.circadian_week_duration_h, day.fastMinutes / 60)
    } else {
        stringResource(
            R.string.circadian_week_duration_hm,
            day.fastMinutes / 60,
            day.fastMinutes % 60
        )
    }
    // Satır: o günün gün batımı → ertesi gün doğuşu arasındaki gece orucu. "Doğuş" sütunu
    // batış + oruç = gösterilen doğuş olacak şekilde orucun bittiği gün doğumudur.
    val sunsetLabel = Instant.ofEpochMilli(day.sunsetEpochMs).atZone(zone).format(timeFmt)
    val sunriseLabel = Instant.ofEpochMilli(day.fastEndSunriseEpochMs).atZone(zone).format(timeFmt)
    val rowCd = stringResource(
        R.string.circadian_week_row_cd,
        dayLabel,
        sunsetLabel,
        sunriseLabel,
        fastLabel
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) { contentDescription = rowCd }
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = dayLabel,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1.3f)
        )
        Text(
            text = sunsetLabel,
            style = numericStyle,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = sunriseLabel,
            style = numericStyle,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = fastLabel,
            style = numericStyle,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1.3f)
        )
    }
}

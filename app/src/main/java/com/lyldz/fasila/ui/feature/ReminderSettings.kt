package com.lyldz.fasila.ui.feature

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.lyldz.fasila.R
import com.lyldz.fasila.data.FasilaSettings

/**
 * Yeme penceresi kapanış hatırlatması ayarı. Ayarlar'da "Tam Ekran ve Bildirimler" kartının
 * içine yerleştirilir; kart ve başlık çizmez.
 */
@Composable
fun ReminderSettings(
    settings: FasilaSettings,
    onUpdateSettings: ((FasilaSettings) -> FasilaSettings) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.pref_eat_reminder),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = stringResource(R.string.pref_eat_reminder_sub),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(
                checked = settings.eatEndReminderEnabled,
                onCheckedChange = { enabled ->
                    onUpdateSettings { it.copy(eatEndReminderEnabled = enabled) }
                },
            )
        }
        if (settings.eatEndReminderEnabled) {
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(15, 30, 60).forEach { minutes ->
                    FilterChip(
                        selected = settings.eatEndReminderMinutes == minutes,
                        onClick = {
                            onUpdateSettings { it.copy(eatEndReminderMinutes = minutes) }
                        },
                        label = {
                            Text(
                                text = stringResource(R.string.pref_eat_reminder_option, minutes),
                                style = MaterialTheme.typography.labelLarge,
                            )
                        },
                    )
                }
            }
        }
    }
}

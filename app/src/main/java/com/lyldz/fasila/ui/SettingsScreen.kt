package com.lyldz.fasila.ui

import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.lyldz.fasila.R
import com.lyldz.fasila.core.StreakRule
import com.lyldz.fasila.core.TurkeyCities
import com.lyldz.fasila.data.AlertSoundMode
import com.lyldz.fasila.data.FasilaSettings
import com.lyldz.fasila.data.ReleaseInfo
import com.lyldz.fasila.data.ThemeMode
import com.lyldz.fasila.notify.Notifier
import com.lyldz.fasila.ui.feature.AutoBackupSettings
import com.lyldz.fasila.ui.feature.ReminderSettings
import com.lyldz.fasila.ui.theme.LocalFasilaColors
import java.util.Locale
import kotlin.math.roundToInt

private data class MissingPermItem(
    val titleRes: Int,
    val descRes: Int,
    val action: () -> Unit
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    state: FasilaUiState,
    appVersionName: String,
    onUpdateSettings: ((FasilaSettings) -> FasilaSettings) -> Unit,
    onSelectCity: (String) -> Unit,
    onRequestGpsLocation: () -> Unit,
    onRequestPostNotifPermission: () -> Unit,
    onSendTestFullScreenAlert: () -> Unit,
    onExportJson: () -> Unit,
    onImportJson: () -> Unit,
    onResetDefaults: () -> Unit,
    onCheckUpdates: () -> Unit,
    onDownloadAndInstall: (ReleaseInfo) -> Unit,
    onOpenInstallPermission: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val colors = LocalFasilaColors.current
    val s = state.settings
    val permHealth = rememberPermissionHealth()

    var showCityPicker by remember { mutableStateOf(false) }
    var showResetConfirm by remember { mutableStateOf(false) }
    var showAdvancedAlert by remember { mutableStateOf(false) }

    val missingPerms = buildList {
        if (!permHealth.notifications) {
            add(MissingPermItem(R.string.perm_notif_title, R.string.perm_notif_desc, onRequestPostNotifPermission))
        }
        if (!permHealth.fullScreenIntent && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            add(
                MissingPermItem(R.string.perm_fullscreen_title, R.string.perm_fullscreen_desc) {
                    openFullScreenIntentSettings(context)
                }
            )
        }
        if (!permHealth.exactAlarm && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            add(
                MissingPermItem(R.string.perm_exact_title, R.string.perm_exact_desc) {
                    openExactAlarmSettings(context)
                }
            )
        }
        if (!permHealth.batteryUnrestricted) {
            add(
                MissingPermItem(R.string.perm_battery_title, R.string.perm_battery_desc) {
                    openBatteryOptimizationSettings(context)
                }
            )
        }
        if (s.protocol.isCircadian && !permHealth.location) {
            add(MissingPermItem(R.string.perm_location_title, R.string.perm_location_desc, onRequestGpsLocation))
        }
    }

    LazyColumn(
        modifier = modifier
            .screenEnter()
            .fillMaxSize()
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "title") {
            Spacer(Modifier.height(10.dp))
            Text(
                text = stringResource(R.string.settings_title),
                style = MaterialTheme.typography.titleLarge,
                color = colors.text
            )
        }

        // 1. Protokol ve Döngü
        item(key = "sec_protocol") {
            SettingsCard(title = stringResource(R.string.sec_protocol)) {
                ToggleRow(
                    title = stringResource(R.string.pref_auto_eating),
                    subtitle = stringResource(R.string.pref_auto_eating_sub),
                    checked = s.autoEatingWindow,
                    onCheckedChange = { v -> onUpdateSettings { it.copy(autoEatingWindow = v) } }
                )
            }
        }

        // 2. Sirkadiyen Konum ve Ofset
        item(key = "sec_circadian") {
            var draftSunset by remember(s.sunsetOffsetMin) { mutableIntStateOf(s.sunsetOffsetMin) }
            var draftSunrise by remember(s.sunriseOffsetMin) { mutableIntStateOf(s.sunriseOffsetMin) }

            SettingsCard(title = stringResource(R.string.sec_circadian)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { showCityPicker = true }
                        .padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.pref_city),
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.text
                        )
                        Text(
                            text = if (s.useGpsLocation) "${s.cityName} (GPS)" else s.cityName,
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.copper
                        )
                    }
                    Icon(
                        Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = colors.mutedText
                    )
                }

                HorizontalDivider(color = colors.track)
                Spacer(Modifier.height(8.dp))

                OutlinedButton(
                    onClick = onRequestGpsLocation,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text(stringResource(R.string.pref_use_gps), color = colors.copper)
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.pref_use_gps_sub),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.mutedText
                )

                Spacer(Modifier.height(10.dp))
                val sunsetTxt = if (draftSunset > 0) "+$draftSunset" else "$draftSunset"
                Text(
                    text = stringResource(R.string.pref_sunset_offset, sunsetTxt),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.text
                )
                Slider(
                    value = draftSunset.toFloat(),
                    onValueChange = { v -> draftSunset = (v / 5f).roundToInt() * 5 },
                    onValueChangeFinished = {
                        onUpdateSettings { it.copy(sunsetOffsetMin = draftSunset) }
                    },
                    valueRange = -120f..120f
                )

                val sunriseTxt = if (draftSunrise > 0) "+$draftSunrise" else "$draftSunrise"
                Text(
                    text = stringResource(R.string.pref_sunrise_offset, sunriseTxt),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.text
                )
                Slider(
                    value = draftSunrise.toFloat(),
                    onValueChange = { v -> draftSunrise = (v / 5f).roundToInt() * 5 },
                    onValueChangeFinished = {
                        onUpdateSettings { it.copy(sunriseOffsetMin = draftSunrise) }
                    },
                    valueRange = -120f..120f
                )
            }
        }

        // 3. Tam Ekran ve Bildirimler
        item(key = "sec_notifications") {
            var draftKeepSec by remember(s.fullScreenKeepScreenSec) {
                mutableIntStateOf(s.fullScreenKeepScreenSec)
            }
            var draftCloseMin by remember(s.fullScreenAutoCloseMin) {
                mutableIntStateOf(s.fullScreenAutoCloseMin)
            }

            SettingsCard(title = stringResource(R.string.sec_notifications)) {
                ToggleRow(
                    title = stringResource(R.string.pref_fs_fast_end),
                    subtitle = stringResource(R.string.pref_fs_fast_end_sub),
                    checked = s.fullScreenOnFastEnd,
                    onCheckedChange = { v -> onUpdateSettings { it.copy(fullScreenOnFastEnd = v) } }
                )
                HorizontalDivider(color = colors.track)
                ToggleRow(
                    title = stringResource(R.string.pref_fs_eat_end),
                    subtitle = stringResource(R.string.pref_fs_eat_end_sub),
                    checked = s.fullScreenOnEatEnd,
                    onCheckedChange = { v -> onUpdateSettings { it.copy(fullScreenOnEatEnd = v) } }
                )
                HorizontalDivider(color = colors.track)

                Spacer(Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.pref_alert_sound_mode),
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.text
                )
                Spacer(Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AlertSoundMode.entries.forEach { mode ->
                        FilterChip(
                            selected = s.alertSoundMode == mode,
                            onClick = { onUpdateSettings { it.copy(alertSoundModeId = mode.id) } },
                            label = { Text(mode.label) }
                        )
                    }
                }
                if (s.alertSoundMode == AlertSoundMode.SOUND_VIBRATE) {
                    TextButton(
                        onClick = { Notifier.openAlertSoundChannelSettings(context) }
                    ) {
                        Text(
                            text = stringResource(R.string.pref_system_sound),
                            color = colors.copper,
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }

                HorizontalDivider(color = colors.track)
                ToggleRow(
                    title = stringResource(R.string.pref_ongoing_notif),
                    subtitle = stringResource(R.string.pref_ongoing_notif_sub),
                    checked = s.ongoingNotificationEnabled,
                    onCheckedChange = { v -> onUpdateSettings { it.copy(ongoingNotificationEnabled = v) } }
                )
                if (s.ongoingNotificationEnabled) {
                    HorizontalDivider(color = colors.track)
                    ToggleRow(
                        title = stringResource(R.string.pref_ongoing_countdown),
                        subtitle = stringResource(R.string.pref_ongoing_countdown_sub),
                        checked = s.ongoingCountdownMode,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(ongoingCountdownMode = v) } }
                    )
                }
                HorizontalDivider(color = colors.track)
                ToggleRow(
                    title = stringResource(R.string.pref_phase_notifs),
                    subtitle = stringResource(R.string.pref_phase_notifs_sub),
                    checked = s.phaseNotificationsEnabled,
                    onCheckedChange = { v -> onUpdateSettings { it.copy(phaseNotificationsEnabled = v) } }
                )
                HorizontalDivider(color = colors.track)
                ToggleRow(
                    title = stringResource(R.string.pref_exact_alarm),
                    subtitle = stringResource(R.string.pref_exact_alarm_sub),
                    checked = s.preferExactAlarm,
                    onCheckedChange = { v -> onUpdateSettings { it.copy(preferExactAlarm = v) } }
                )
                // P0-6: Hassas alarm izni yoksa uyarıların gecikebileceğini satırın altında belirt.
                if (!permHealth.exactAlarm && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    Text(
                        text = stringResource(R.string.exact_alarm_missing_note),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(bottom = 6.dp)
                    )
                }
                HorizontalDivider(color = colors.track)
                ReminderSettings(
                    settings = state.settings,
                    onUpdateSettings = onUpdateSettings,
                    modifier = Modifier.padding(vertical = 8.dp)
                )

                HorizontalDivider(color = colors.track)
                Spacer(Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.pref_snooze_duration),
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.text
                )
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(15, 30, 45, 60).forEach { mins ->
                        FilterChip(
                            selected = s.snoozeMinutes == mins,
                            onClick = { onUpdateSettings { it.copy(snoozeMinutes = mins) } },
                            label = { Text("$mins dk") }
                        )
                    }
                }

                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { showAdvancedAlert = !showAdvancedAlert }
                        .padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.pref_advanced_alert),
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.copper
                    )
                    Icon(
                        if (showAdvancedAlert) Icons.Filled.KeyboardArrowDown else Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = colors.mutedText
                    )
                }
                if (showAdvancedAlert) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.pref_keep_screen_sec, draftKeepSec),
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.text
                    )
                    Slider(
                        value = draftKeepSec.toFloat(),
                        onValueChange = { v -> draftKeepSec = ((v / 15f).roundToInt() * 15).coerceIn(15, 300) },
                        onValueChangeFinished = {
                            onUpdateSettings { it.copy(fullScreenKeepScreenSec = draftKeepSec) }
                        },
                        valueRange = 15f..300f
                    )
                    Text(
                        text = stringResource(R.string.pref_auto_close_min, draftCloseMin),
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.text
                    )
                    Slider(
                        value = draftCloseMin.toFloat(),
                        onValueChange = { v -> draftCloseMin = v.roundToInt().coerceIn(1, 30) },
                        onValueChangeFinished = {
                            onUpdateSettings { it.copy(fullScreenAutoCloseMin = draftCloseMin) }
                        },
                        valueRange = 1f..30f
                    )
                }

                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = onSendTestFullScreenAlert,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text(stringResource(R.string.pref_test_fullscreen))
                }
            }
        }

        // 4. İzin ve Pil Sağlığı
        item(key = "sec_permissions") {
            SettingsCard(title = stringResource(R.string.sec_permissions)) {
                if (missingPerms.isEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Filled.Check,
                            contentDescription = null,
                            tint = colors.indigo,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.perm_all_ready),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.indigo
                        )
                    }
                } else {
                    Text(
                        text = stringResource(R.string.perm_missing_count, missingPerms.size),
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.copper
                    )
                    Spacer(Modifier.height(8.dp))
                    missingPerms.forEachIndexed { idx, item ->
                        if (idx > 0) HorizontalDivider(color = colors.track)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                                Text(
                                    text = stringResource(item.titleRes),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = colors.text
                                )
                                Text(
                                    text = stringResource(item.descRes),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.mutedText
                                )
                            }
                            OutlinedButton(
                                onClick = item.action,
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.perm_grant_short),
                                    color = colors.copper,
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        }
                    }
                }
            }
        }

        // 5. Seri, Görünüm ve Kayıt
        item(key = "sec_appearance") {
            SettingsCard(title = stringResource(R.string.sec_appearance)) {
                Text(
                    text = stringResource(R.string.pref_theme),
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.text
                )
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemeMode.entries.forEach { mode ->
                        FilterChip(
                            selected = s.themeMode == mode,
                            onClick = { onUpdateSettings { it.copy(themeModeId = mode.id) } },
                            label = { Text(mode.label) }
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))
                Text(
                    text = stringResource(R.string.pref_streak_rule),
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.text
                )
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StreakRule.entries.forEach { rule ->
                        FilterChip(
                            selected = s.streakRule == rule,
                            onClick = { onUpdateSettings { it.copy(streakRuleId = rule.id) } },
                            label = { Text(rule.label) }
                        )
                    }
                }

                HorizontalDivider(color = colors.track, modifier = Modifier.padding(vertical = 8.dp))
                ToggleRow(
                    title = stringResource(R.string.pref_mood_note),
                    subtitle = stringResource(R.string.pref_mood_note_sub),
                    checked = s.showMoodAndNote,
                    onCheckedChange = { v -> onUpdateSettings { it.copy(showMoodAndNote = v) } }
                )
            }
        }

        // 6. Veri Yedekleme ve Sıfırlama
        item(key = "sec_backup") {
            SettingsCard(title = stringResource(R.string.sec_backup)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onExportJson,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text(stringResource(R.string.pref_export_json))
                    }
                    OutlinedButton(
                        onClick = onImportJson,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text(stringResource(R.string.pref_import_json))
                    }
                }
                Spacer(Modifier.height(8.dp))
                HorizontalDivider(color = colors.track)
                AutoBackupSettings(
                    settings = state.settings,
                    onUpdateSettings = onUpdateSettings,
                    modifier = Modifier.padding(top = 12.dp)
                )
                Spacer(Modifier.height(8.dp))
                TextButton(
                    onClick = { showResetConfirm = true },
                    modifier = Modifier.align(Alignment.End)
                ) {
                    Text(stringResource(R.string.pref_reset_defaults), color = colors.copper)
                }
            }
        }

        // 7. Uygulama ve Güncelleme
        item(key = "sec_about") {
            SettingsCard(title = stringResource(R.string.sec_about)) {
                Text(
                    text = stringResource(R.string.pref_version, appVersionName),
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.text
                )
                Text(
                    text = stringResource(R.string.about_district_credit),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.mutedText
                )
                Spacer(Modifier.height(4.dp))
                ToggleRow(
                    title = stringResource(R.string.pref_auto_update),
                    subtitle = stringResource(R.string.pref_auto_update_sub),
                    checked = s.autoUpdateCheck,
                    onCheckedChange = { v -> onUpdateSettings { it.copy(autoUpdateCheck = v) } }
                )
                HorizontalDivider(color = colors.track)
                Spacer(Modifier.height(8.dp))

                when (val u = state.updateState) {
                    UpdateUiState.Idle, UpdateUiState.UpToDate, is UpdateUiState.Error -> {
                        if (u == UpdateUiState.UpToDate) {
                            Text(
                                text = stringResource(R.string.update_up_to_date),
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.indigo
                            )
                            Spacer(Modifier.height(6.dp))
                        } else if (u is UpdateUiState.Error) {
                            Text(
                                text = stringResource(u.messageRes),
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.copper
                            )
                            Spacer(Modifier.height(6.dp))
                        }
                        OutlinedButton(
                            onClick = onCheckUpdates,
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text(
                                stringResource(
                                    if (u is UpdateUiState.Error) R.string.action_retry else R.string.pref_check_update
                                )
                            )
                        }
                    }
                    UpdateUiState.Checking -> {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = stringResource(R.string.update_checking),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.mutedText
                        )
                    }
                    is UpdateUiState.Downloading -> {
                        val dlMb = formatMb(u.downloadedBytes)
                        if (u.totalBytes > 0L) {
                            val frac = (u.downloadedBytes.toFloat() / u.totalBytes.toFloat()).coerceIn(0f, 1f)
                            val pct = (frac * 100f).roundToInt().coerceIn(0, 100)
                            LinearProgressIndicator(
                                progress = { frac },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = stringResource(
                                    R.string.update_downloading_progress,
                                    "%$pct",
                                    dlMb,
                                    formatMb(u.totalBytes)
                                ),
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.copper
                            )
                        } else {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = stringResource(R.string.update_downloading_indeterminate, dlMb),
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.copper
                            )
                        }
                    }
                    is UpdateUiState.Available -> {
                        Text(
                            text = stringResource(R.string.update_available, u.release.tag),
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.copper
                        )
                        if (u.release.notes.isNotBlank()) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = stringResource(R.string.update_notes_title),
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.text
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = u.release.notes,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.mutedText
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Button(
                            onClick = { onDownloadAndInstall(u.release) },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text(stringResource(R.string.update_install))
                        }
                        if (!permHealth.canInstallPackages) {
                            Spacer(Modifier.height(4.dp))
                            TextButton(onClick = onOpenInstallPermission) {
                                Text(
                                    text = "${stringResource(R.string.perm_install_title)} (${stringResource(R.string.perm_grant_short)})",
                                    color = colors.copper,
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    text = stringResource(R.string.medical_disclaimer),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.mutedText
                )
            }
        }

        item(key = "bottom_pad") {
            Spacer(Modifier.height(16.dp))
        }
    }

    if (showCityPicker) {
        var query by remember { mutableStateOf("") }
        val filtered = remember(query) { TurkeyCities.search(query) }
        AlertDialog(
            onDismissRequest = { showCityPicker = false },
            title = { Text(stringResource(R.string.pref_city)) },
            text = {
                Column {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = { Text(stringResource(R.string.search_city_hint)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    LazyColumn(modifier = Modifier.height(280.dp)) {
                        items(filtered, key = { it.name }) { city ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onSelectCity(city.name)
                                        showCityPicker = false
                                    }
                                    .padding(vertical = 10.dp, horizontal = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = city.name,
                                    color = if (city.name == s.cityName) colors.copper else colors.text,
                                    style = MaterialTheme.typography.bodyLarge
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showCityPicker = false }) {
                    Text(stringResource(R.string.action_close))
                }
            }
        )
    }

    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            title = { Text(stringResource(R.string.reset_confirm_title)) },
            text = { Text(stringResource(R.string.reset_confirm_body)) },
            confirmButton = {
                Button(onClick = {
                    onResetDefaults()
                    showResetConfirm = false
                }) {
                    Text(stringResource(R.string.pref_reset_defaults))
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}

private fun formatMb(bytes: Long): String {
    val mb = bytes.coerceAtLeast(0L) / (1024.0 * 1024.0)
    return String.format(Locale("tr", "TR"), "%.1f MB", mb)
}

@Composable
private fun SettingsCard(
    title: String,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = LocalFasilaColors.current
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = colors.card,
        border = BorderStroke(1.dp, colors.cardBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = colors.copper
            )
            Spacer(Modifier.height(10.dp))
            content()
        }
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val colors = LocalFasilaColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(text = title, style = MaterialTheme.typography.titleMedium, color = colors.text)
            Spacer(Modifier.height(2.dp))
            Text(text = subtitle, style = MaterialTheme.typography.bodyMedium, color = colors.mutedText)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

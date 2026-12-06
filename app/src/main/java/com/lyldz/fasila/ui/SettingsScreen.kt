package com.lyldz.fasila.ui

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.lyldz.fasila.R
import com.lyldz.fasila.core.StreakRule
import com.lyldz.fasila.core.TurkeyCities
import com.lyldz.fasila.data.FasilaSettings
import com.lyldz.fasila.data.ReleaseInfo
import com.lyldz.fasila.data.ThemeMode
import com.lyldz.fasila.ui.theme.LocalFasilaColors
import kotlin.math.roundToInt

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
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val colors = LocalFasilaColors.current
    val s = state.settings

    var showCityPicker by remember { mutableStateOf(false) }
    var showResetConfirm by remember { mutableStateOf(false) }

    val hasPostNotif = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
    } else true

    val hasFullScreenPerm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        nm?.canUseFullScreenIntent() ?: true
    } else true

    val hasExactAlarmPerm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
        am?.canScheduleExactAlarms() ?: true
    } else true

    LazyColumn(
        modifier = modifier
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
                    Text("›", style = MaterialTheme.typography.titleLarge, color = colors.mutedText)
                }

                HorizontalDivider(color = colors.track)
                Spacer(Modifier.height(8.dp))

                OutlinedButton(
                    onClick = onRequestGpsLocation,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text(stringResource(R.string.pref_use_gps), color = colors.indigo)
                }

                Spacer(Modifier.height(8.dp))
                val sunsetTxt = if (s.sunsetOffsetMin > 0) "+${s.sunsetOffsetMin}" else "${s.sunsetOffsetMin}"
                Text(
                    text = stringResource(R.string.pref_sunset_offset, sunsetTxt),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.text
                )
                Slider(
                    value = s.sunsetOffsetMin.toFloat(),
                    onValueChange = { v ->
                        onUpdateSettings { it.copy(sunsetOffsetMin = (v / 5f).roundToInt() * 5) }
                    },
                    valueRange = -120f..120f
                )

                val sunriseTxt = if (s.sunriseOffsetMin > 0) "+${s.sunriseOffsetMin}" else "${s.sunriseOffsetMin}"
                Text(
                    text = stringResource(R.string.pref_sunrise_offset, sunriseTxt),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.text
                )
                Slider(
                    value = s.sunriseOffsetMin.toFloat(),
                    onValueChange = { v ->
                        onUpdateSettings { it.copy(sunriseOffsetMin = (v / 5f).roundToInt() * 5) }
                    },
                    valueRange = -120f..120f
                )
            }
        }

        // 3. Tam Ekran ve Bildirimler
        item(key = "sec_notifications") {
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
                ToggleRow(
                    title = stringResource(R.string.pref_allow_sound_dnd),
                    subtitle = stringResource(R.string.pref_allow_sound_dnd_sub),
                    checked = s.allowSoundInDnd,
                    onCheckedChange = { v -> onUpdateSettings { it.copy(allowSoundInDnd = v) } }
                )
                HorizontalDivider(color = colors.track)
                ToggleRow(
                    title = stringResource(R.string.pref_ongoing_notif),
                    subtitle = stringResource(R.string.pref_ongoing_notif_sub),
                    checked = s.ongoingNotificationEnabled,
                    onCheckedChange = { v -> onUpdateSettings { it.copy(ongoingNotificationEnabled = v) } }
                )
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

                if (!hasPostNotif) {
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = onRequestPostNotifPermission,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(stringResource(R.string.perm_notif_grant), color = colors.copper)
                    }
                }
                if (!hasFullScreenPerm && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = {
                            context.startActivity(
                                Intent(
                                    Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,
                                    Uri.parse("package:${context.packageName}")
                                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(stringResource(R.string.perm_fullscreen_grant), color = colors.copper)
                    }
                }
                if (!hasExactAlarmPerm && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = {
                            context.startActivity(
                                Intent(
                                    Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                                    Uri.parse("package:${context.packageName}")
                                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(stringResource(R.string.perm_exact_grant), color = colors.copper)
                    }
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

        // 4. Seri, Görünüm ve Kayıt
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

        // 5. Veri Yedekleme ve Sıfırlama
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
                TextButton(
                    onClick = { showResetConfirm = true },
                    modifier = Modifier.align(Alignment.End)
                ) {
                    Text(stringResource(R.string.pref_reset_defaults), color = colors.copper)
                }
            }
        }

        // 6. Uygulama ve Güncelleme
        item(key = "sec_about") {
            SettingsCard(title = stringResource(R.string.sec_about)) {
                Text(
                    text = stringResource(R.string.pref_version, appVersionName),
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.text
                )
                Spacer(Modifier.height(6.dp))
                when (val u = state.updateState) {
                    UpdateUiState.Idle, UpdateUiState.UpToDate, UpdateUiState.Error -> {
                        if (u == UpdateUiState.UpToDate) {
                            Text(
                                text = stringResource(R.string.update_up_to_date),
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.indigo
                            )
                        } else if (u == UpdateUiState.Error) {
                            Text(
                                text = stringResource(R.string.update_error),
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.copper
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        OutlinedButton(
                            onClick = onCheckUpdates,
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text(stringResource(R.string.pref_check_update))
                        }
                    }
                    UpdateUiState.Checking, UpdateUiState.Downloading -> {
                        Text(
                            text = stringResource(R.string.update_checking),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.mutedText
                        )
                    }
                    is UpdateUiState.Available -> {
                        Text(
                            text = stringResource(R.string.update_available, u.release.tag),
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.copper
                        )
                        Spacer(Modifier.height(6.dp))
                        Button(onClick = { onDownloadAndInstall(u.release) }) {
                            Text(stringResource(R.string.update_install))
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
        val filtered = remember(query) {
            if (query.isBlank()) TurkeyCities.all
            else TurkeyCities.all.filter { it.name.contains(query.trim(), ignoreCase = true) }
        }
        AlertDialog(
            onDismissRequest = { showCityPicker = false },
            title = { Text(stringResource(R.string.pref_city)) },
            text = {
                Column {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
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

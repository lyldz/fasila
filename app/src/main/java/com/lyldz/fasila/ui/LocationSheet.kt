package com.lyldz.fasila.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.lyldz.fasila.R
import java.util.Locale

/** Enlem/boylam doğrulaması: -90..90 ve -180..180, sonlu sayı. Virgül ondalık ayırıcı kabul edilir. */
fun parseCoordinate(raw: String, min: Double, max: Double): Double? {
    val v = raw.trim().replace(',', '.').toDoubleOrNull() ?: return null
    return if (v.isFinite() && v in min..max) v else null
}

/** Konum kapsülüne dokununca açılır: otomatik konum veya elle enlem/boylam. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LocationSheet(
    state: FasilaUiState,
    onDismiss: () -> Unit,
    onRequestGps: () -> Unit,
    onSetManual: (Double, Double) -> Unit,
    onOpenSettings: () -> Unit
) {
    val tk = com.lyldz.fasila.ui.theme.LocalCircadian.current
    val s = state.settings
    var latText by remember { mutableStateOf(String.format(Locale.US, "%.4f", s.latitude)) }
    var lonText by remember { mutableStateOf(String.format(Locale.US, "%.4f", s.longitude)) }
    var invalid by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = tk.surface,
        contentColor = tk.text
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(stringResource(R.string.loc_sheet_title), style = MaterialTheme.typography.titleLarge, color = tk.text)
            Text(
                text = stringResource(
                    R.string.loc_current,
                    s.cityName,
                    String.format(Locale.US, "%.4f", s.latitude),
                    String.format(Locale.US, "%.4f", s.longitude)
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = tk.textMuted
            )
            OutlinedButton(onClick = { onRequestGps(); onDismiss() }, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.loc_auto_button), color = tk.amber)
            }
            Text(
                stringResource(R.string.loc_permission_hint),
                style = MaterialTheme.typography.labelSmall,
                color = tk.textMuted
            )
            Spacer(Modifier.height(4.dp))
            Text(stringResource(R.string.loc_manual_title), style = MaterialTheme.typography.titleMedium, color = tk.text)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = latText,
                    onValueChange = { latText = it; invalid = false },
                    label = { Text(stringResource(R.string.loc_lat_label)) },
                    singleLine = true,
                    isError = invalid,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = lonText,
                    onValueChange = { lonText = it; invalid = false },
                    label = { Text(stringResource(R.string.loc_lon_label)) },
                    singleLine = true,
                    isError = invalid,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f)
                )
            }
            if (invalid) {
                Text(
                    stringResource(R.string.loc_invalid),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.error
                )
            }
            Button(
                onClick = {
                    val lat = parseCoordinate(latText, -90.0, 90.0)
                    val lon = parseCoordinate(lonText, -180.0, 180.0)
                    if (lat == null || lon == null) {
                        invalid = true
                    } else {
                        onSetManual(lat, lon)
                        onDismiss()
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = tk.ember, contentColor = tk.onAccent),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.loc_save_manual))
            }
            TextButton(onClick = { onOpenSettings(); onDismiss() }, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.loc_pick_city), color = tk.textMuted)
            }
        }
    }
}

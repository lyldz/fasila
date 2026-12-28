package com.lyldz.fasila.ui.feature

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.lyldz.fasila.R
import com.lyldz.fasila.data.AutoBackup
import com.lyldz.fasila.data.FasilaSettings
import com.lyldz.fasila.ui.Format

/**
 * Otomatik yerel yedek (son 3 dosya) ayarı. Ayarlar'da yedek dışa/içe aktarma düğmelerinin
 * bulunduğu kartın içine yerleştirilir; kart ve başlık çizmez. Klasör seçici bu composable'ın
 * içinde açılır.
 */
@Composable
fun AutoBackupSettings(
    settings: FasilaSettings,
    onUpdateSettings: ((FasilaSettings) -> FasilaSettings) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val folderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            AutoBackup.persistTreePermission(context, uri)
            val uriText = uri.toString()
            // Yeni klasör seçildi: önceki hata durumu temizlenir, sonraki yedek denemesi sıfırdan sayılır.
            onUpdateSettings {
                it.copy(
                    autoBackupEnabled = true,
                    autoBackupTreeUri = uriText,
                    lastAutoBackupError = "",
                    lastAutoBackupAttemptMs = 0L
                )
            }
        }
    }
    val currentUri = settings.autoBackupTreeUri.takeIf { it.isNotBlank() }?.let { Uri.parse(it) }
    val folderLabel = currentUri?.let { uri ->
        Uri.decode(uri.lastPathSegment ?: uri.toString())
    }
    // P0-7: Son otomatik yedek denemesinin sonucu (hata > başarı > henüz yok).
    val backupStatusText: String
    val backupStatusIsError: Boolean
    val backupError = settings.lastAutoBackupError
    when {
        backupError.isNotBlank() -> {
            val reason = when (backupError) {
                "permission" -> stringResource(R.string.auto_backup_error_permission)
                "write" -> stringResource(R.string.auto_backup_error_write)
                else -> backupError
            }
            backupStatusText = stringResource(R.string.auto_backup_last_failed, reason)
            backupStatusIsError = true
        }
        settings.lastAutoBackupOkMs > 0L -> {
            backupStatusText = stringResource(
                R.string.auto_backup_last_ok,
                Format.relativeDateTime(settings.lastAutoBackupOkMs)
            )
            backupStatusIsError = false
        }
        else -> {
            backupStatusText = stringResource(R.string.auto_backup_last_none)
            backupStatusIsError = false
        }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.pref_auto_backup),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = stringResource(R.string.pref_auto_backup_sub),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(
                checked = settings.autoBackupEnabled,
                onCheckedChange = { enabled ->
                    if (enabled && currentUri == null) {
                        folderLauncher.launch(null)
                    } else {
                        onUpdateSettings { it.copy(autoBackupEnabled = enabled) }
                    }
                }
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = if (folderLabel != null) {
                stringResource(R.string.auto_backup_folder_selected, folderLabel)
            } else {
                stringResource(R.string.auto_backup_no_folder)
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = backupStatusText,
            style = MaterialTheme.typography.bodyMedium,
            color = if (backupStatusIsError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
        )
        TextButton(onClick = { folderLauncher.launch(currentUri) }) {
            Text(
                text = stringResource(
                    if (folderLabel == null) R.string.auto_backup_choose_folder
                    else R.string.auto_backup_change_folder
                ),
                style = MaterialTheme.typography.labelLarge
            )
        }
        Text(
            text = stringResource(R.string.auto_backup_hint),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

package com.lyldz.fasila.ui.feature

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.lyldz.fasila.data.FasilaSettings

/**
 * Yeme penceresi kapanış hatırlatması ayarı. Ayarlar'da "Tam Ekran ve Bildirimler" kartının
 * içine yerleştirilir; kart ve başlık çizmez. Henüz boş.
 */
@Composable
fun ReminderSettings(
    settings: FasilaSettings,
    onUpdateSettings: ((FasilaSettings) -> FasilaSettings) -> Unit,
    modifier: Modifier = Modifier
) {
}

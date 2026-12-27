package com.lyldz.fasila.ui.feature

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.lyldz.fasila.data.FasilaSettings

/**
 * Otomatik yerel yedek (son 3 dosya) ayarı. Ayarlar'da yedek dışa/içe aktarma düğmelerinin
 * bulunduğu kartın içine yerleştirilir; kart ve başlık çizmez. Klasör seçici bu composable'ın
 * içinde açılır. Henüz boş.
 */
@Composable
fun AutoBackupSettings(
    settings: FasilaSettings,
    onUpdateSettings: ((FasilaSettings) -> FasilaSettings) -> Unit,
    modifier: Modifier = Modifier
) {
}

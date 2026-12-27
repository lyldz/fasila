package com.lyldz.fasila.ui.feature

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.lyldz.fasila.data.FasilaSettings

/**
 * Sirkadiyen modda önümüzdeki 7 günün penceresi. Faz çekmecesine yerleştirilir; sirkadiyen
 * olmayan protokolde hiçbir şey çizmez, başlığını kendisi çizer. Henüz boş.
 */
@Composable
fun CircadianWeek(
    settings: FasilaSettings,
    nowEpochMs: Long,
    modifier: Modifier = Modifier
) {
}

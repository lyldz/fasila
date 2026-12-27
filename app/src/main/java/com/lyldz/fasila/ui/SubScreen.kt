package com.lyldz.fasila.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.lyldz.fasila.R
import com.lyldz.fasila.ui.theme.LocalFasilaColors

/** Alt gezinme çubuğu olmadığında Ayarlar / Tüm Geçmiş gibi tam sayfa ekranlar için "Geri" satırı. */
@Composable
fun SubScreen(onBack: () -> Unit, content: @Composable () -> Unit) {
    val colors = LocalFasilaColors.current
    Column(modifier = Modifier.fillMaxSize().background(colors.background)) {
        TextButton(onClick = onBack, modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
            Icon(
                Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = null,
                tint = colors.copper,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.home_back),
                style = MaterialTheme.typography.labelLarge,
                color = colors.copper
            )
        }
        content()
    }
}

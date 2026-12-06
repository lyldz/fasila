package com.lyldz.fasila.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.lyldz.fasila.R
import com.lyldz.fasila.core.FastingProtocol
import com.lyldz.fasila.core.TurkeyCities
import com.lyldz.fasila.ui.theme.LocalFasilaColors

@Composable
fun OnboardingScreen(
    onRequestPermissions: () -> Unit,
    onComplete: (FastingProtocol, String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalFasilaColors.current
    var step by remember { mutableIntStateOf(0) }
    var chosenProtocol by remember { mutableStateOf(FastingProtocol.P16_8) }
    var chosenCity by remember { mutableStateOf(TurkeyCities.defaultCity.name) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Spacer(Modifier.height(12.dp))

        when (step) {
            0 -> {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.Center
                ) {
                    Image(
                        painter = painterResource(
                            if (colors.isDark) R.drawable.ic_wordmark else R.drawable.ic_wordmark_light
                        ),
                        contentDescription = stringResource(R.string.app_name),
                        modifier = Modifier.size(84.dp)
                    )
                    Spacer(Modifier.height(20.dp))
                    Text(
                        text = stringResource(R.string.brand_wordmark),
                        style = MaterialTheme.typography.displayLarge,
                        color = colors.text
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = stringResource(R.string.onb_welcome_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.copper,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = stringResource(R.string.onb_welcome_body),
                        style = MaterialTheme.typography.bodyLarge,
                        color = colors.mutedText,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(24.dp))
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = colors.card,
                        border = BorderStroke(1.dp, colors.cardBorder)
                    ) {
                        Text(
                            text = stringResource(R.string.medical_disclaimer),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.mutedText,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            }
            1 -> {
                val quickProtocols = listOf(
                    FastingProtocol.P14_10,
                    FastingProtocol.P16_8,
                    FastingProtocol.P18_6,
                    FastingProtocol.P20_4,
                    FastingProtocol.CIRCADIAN
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.onb_protocol_title),
                        style = MaterialTheme.typography.headlineMedium,
                        color = colors.text
                    )
                    Spacer(Modifier.height(12.dp))
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(quickProtocols, key = { it.id }) { proto ->
                            val selected = chosenProtocol == proto
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (selected) colors.copperSoft else colors.card,
                                border = BorderStroke(1.dp, if (selected) colors.copper else colors.cardBorder),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { chosenProtocol = proto }
                            ) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Text(
                                        text = proto.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = if (selected) colors.copper else colors.text
                                    )
                                    Text(
                                        text = proto.subtitle,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = colors.mutedText
                                    )
                                }
                            }
                        }
                    }
                }
            }
            else -> {
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = stringResource(R.string.onb_perm_title),
                        style = MaterialTheme.typography.headlineMedium,
                        color = colors.text,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = stringResource(R.string.onb_perm_body),
                        style = MaterialTheme.typography.bodyLarge,
                        color = colors.mutedText,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(24.dp))
                    OutlinedButton(
                        onClick = onRequestPermissions,
                        shape = RoundedCornerShape(18.dp)
                    ) {
                        Text(stringResource(R.string.perm_notif_grant), color = colors.indigo)
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (step > 0) {
                OutlinedButton(
                    onClick = { step-- },
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier.height(52.dp)
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
            Button(
                onClick = {
                    if (step < 2) {
                        step++
                    } else {
                        onComplete(chosenProtocol, chosenCity)
                    }
                },
                shape = RoundedCornerShape(24.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.copper,
                    contentColor = colors.onAccent
                ),
                modifier = Modifier
                    .weight(1f)
                    .height(52.dp)
            ) {
                Text(
                    text = stringResource(if (step < 2) R.string.onb_next else R.string.onb_start),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

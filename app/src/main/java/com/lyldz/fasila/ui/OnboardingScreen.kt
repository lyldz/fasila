package com.lyldz.fasila.ui

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.lyldz.fasila.R
import com.lyldz.fasila.core.FastingProtocol
import com.lyldz.fasila.core.TurkeyCities
import com.lyldz.fasila.data.ResolvedLocation
import com.lyldz.fasila.ui.theme.LocalFasilaColors
import kotlin.math.roundToInt

@Composable
fun OnboardingScreen(
    onRequestPermissions: () -> Unit,
    onRequestGpsLocation: ((ResolvedLocation) -> Unit) -> Unit,
    onManualLocationChosen: () -> Unit,
    onComplete: (FastingProtocol, Int, Int, String, Double, Double, Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val colors = LocalFasilaColors.current
    val permHealth = rememberPermissionHealth()

    var step by remember { mutableIntStateOf(0) }
    var chosenProtocol by remember { mutableStateOf(FastingProtocol.P16_8) }
    var customFastHours by remember { mutableIntStateOf(16) }
    var customEatHours by remember { mutableIntStateOf(8) }
    var chosenCity by remember { mutableStateOf(TurkeyCities.defaultCity.name) }
    var chosenLat by remember { mutableDoubleStateOf(TurkeyCities.defaultCity.latitude) }
    var chosenLon by remember { mutableDoubleStateOf(TurkeyCities.defaultCity.longitude) }
    var useGps by remember { mutableStateOf(false) }
    var showCityPicker by remember { mutableStateOf(false) }
    val nextSource = remember { MutableInteractionSource() }

    BackHandler(enabled = step > 0) {
        step--
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        // 3 adımlı ilerleme çubuğu
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp, bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            repeat(3) { idx ->
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(4.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(if (idx <= step) colors.copper else colors.track)
                )
            }
        }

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
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.onb_protocol_title),
                        style = MaterialTheme.typography.headlineMedium,
                        color = colors.text
                    )
                    Spacer(Modifier.height(12.dp))
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        items(FastingProtocol.entries, key = { it.id }) { proto ->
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
                                    if (proto == FastingProtocol.CUSTOM && selected) {
                                        Spacer(Modifier.height(10.dp))
                                        Text(
                                            text = stringResource(R.string.protocol_custom_fast_label, customFastHours),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = colors.text
                                        )
                                        Slider(
                                            value = customFastHours.toFloat(),
                                            onValueChange = { customFastHours = it.roundToInt() },
                                            valueRange = 1f..72f
                                        )
                                        Text(
                                            text = stringResource(R.string.protocol_custom_eat_label, customEatHours),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = colors.text
                                        )
                                        Slider(
                                            value = customEatHours.toFloat(),
                                            onValueChange = { customEatHours = it.roundToInt() },
                                            valueRange = 1f..24f
                                        )
                                    }
                                    if (proto.isCircadian && selected) {
                                        Spacer(Modifier.height(10.dp))
                                        Column {
                                                Text(
                                                    text = stringResource(R.string.onb_city_card_title),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = colors.mutedText
                                                )
                                                Spacer(Modifier.height(2.dp))
                                                Text(
                                                    text = if (useGps) "$chosenCity (GPS)" else chosenCity,
                                                    style = MaterialTheme.typography.titleMedium,
                                                    color = colors.text
                                                )
                                                Spacer(Modifier.height(8.dp))
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    OutlinedButton(
                                                        onClick = {
                                                            onRequestGpsLocation { res ->
                                                                chosenCity = res.displayName
                                                                chosenLat = res.latitude
                                                                chosenLon = res.longitude
                                                                useGps = true
                                                            }
                                                        },
                                                        modifier = Modifier.weight(1f),
                                                        shape = RoundedCornerShape(12.dp)
                                                    ) {
                                                        Text(
                                                            text = stringResource(R.string.action_find_gps),
                                                            style = MaterialTheme.typography.labelMedium,
                                                            color = colors.copper
                                                        )
                                                    }
                                                    OutlinedButton(
                                                        onClick = { showCityPicker = true },
                                                        modifier = Modifier.weight(1f),
                                                        shape = RoundedCornerShape(12.dp)
                                                    ) {
                                                        Text(
                                                            text = stringResource(R.string.action_select_city),
                                                            style = MaterialTheme.typography.labelMedium,
                                                            color = colors.text
                                                        )
                                                    }
                                                }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            else -> {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.onb_perm_title),
                        style = MaterialTheme.typography.headlineMedium,
                        color = colors.text
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.onb_perm_body),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.mutedText
                    )
                    Spacer(Modifier.height(14.dp))

                    val checklist = buildList {
                        add(
                            Triple(
                                R.string.perm_notif_title,
                                R.string.perm_notif_desc,
                                permHealth.notifications to onRequestPermissions
                            )
                        )
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                            add(
                                Triple(
                                    R.string.perm_fullscreen_title,
                                    R.string.perm_fullscreen_desc,
                                    permHealth.fullScreenIntent to { openFullScreenIntentSettings(context) }
                                )
                            )
                        }
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            add(
                                Triple(
                                    R.string.perm_exact_title,
                                    R.string.perm_exact_desc,
                                    permHealth.exactAlarm to { openExactAlarmSettings(context) }
                                )
                            )
                        }
                        add(
                            Triple(
                                R.string.perm_battery_title,
                                R.string.perm_battery_desc,
                                permHealth.batteryUnrestricted to { openBatteryOptimizationSettings(context) }
                            )
                        )
                        if (chosenProtocol.isCircadian) {
                            add(
                                Triple(
                                    R.string.perm_location_title,
                                    R.string.perm_location_desc,
                                    permHealth.location to {
                                        onRequestGpsLocation { res ->
                                            chosenCity = res.displayName
                                            chosenLat = res.latitude
                                            chosenLon = res.longitude
                                            useGps = true
                                        }
                                    }
                                )
                            )
                        }
                    }

                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        items(checklist, key = { it.first }) { (titleRes, descRes, statusAction) ->
                            val (granted, onGrant) = statusAction
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = colors.card,
                                border = BorderStroke(1.dp, colors.cardBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                                        Text(
                                            text = stringResource(titleRes),
                                            style = MaterialTheme.typography.titleMedium,
                                            color = colors.text
                                        )
                                        Spacer(Modifier.height(2.dp))
                                        Text(
                                            text = stringResource(descRes),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.mutedText
                                        )
                                    }
                                    if (granted) {
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = colors.indigoSoft
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(
                                                    Icons.Filled.Check,
                                                    contentDescription = null,
                                                    tint = colors.indigo,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Spacer(Modifier.width(4.dp))
                                                Text(
                                                    text = stringResource(R.string.perm_ready_badge),
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = colors.indigo
                                                )
                                            }
                                        }
                                    } else {
                                        OutlinedButton(
                                            onClick = onGrant,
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

                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.onb_perm_skip_note),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.mutedText,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        Spacer(Modifier.height(12.dp))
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
                    Text(stringResource(R.string.action_back))
                }
            }
            Button(
                interactionSource = nextSource,
                onClick = {
                    if (step < 2) {
                        step++
                    } else {
                        onComplete(
                            chosenProtocol,
                            customFastHours,
                            customEatHours,
                            chosenCity,
                            chosenLat,
                            chosenLon,
                            useGps
                        )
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
                    .pressScale(nextSource)
            ) {
                Text(
                    text = stringResource(if (step < 2) R.string.onb_next else R.string.onb_start),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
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
                                        // Bekleyen GPS isteği/izin dönüşü bu seçimi ezmesin.
                                        onManualLocationChosen()
                                        chosenCity = city.name
                                        chosenLat = city.latitude
                                        chosenLon = city.longitude
                                        useGps = false
                                        showCityPicker = false
                                    }
                                    .padding(vertical = 10.dp, horizontal = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = city.name,
                                    color = if (city.name == chosenCity) colors.copper else colors.text,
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
}

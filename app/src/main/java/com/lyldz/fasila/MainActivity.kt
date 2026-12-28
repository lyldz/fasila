package com.lyldz.fasila

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lyldz.fasila.data.LocationHelper
import com.lyldz.fasila.data.LocationRequests
import com.lyldz.fasila.data.ResolvedLocation
import com.lyldz.fasila.data.ThemeMode
import com.lyldz.fasila.data.Updater
import com.lyldz.fasila.notify.Notifier
import com.lyldz.fasila.ui.FasilaUiEffect
import com.lyldz.fasila.ui.FasilaUiState
import com.lyldz.fasila.ui.HomeIntents
import com.lyldz.fasila.ui.HistoryScreen
import com.lyldz.fasila.ui.SubScreen
import com.lyldz.fasila.ui.HomeScreen
import com.lyldz.fasila.ui.MainTab
import com.lyldz.fasila.ui.MainViewModel
import com.lyldz.fasila.ui.OnboardingScreen
import com.lyldz.fasila.ui.SettingsScreen
import com.lyldz.fasila.ui.UpdateUiState
import com.lyldz.fasila.ui.theme.FasilaTheme
import com.lyldz.fasila.ui.theme.LocalCircadian
import com.lyldz.fasila.ui.theme.LocalFasilaColors
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handlePhasesIntent(intent)
    }

    private fun handlePhasesIntent(intent: Intent?) {
        if (HomeIntents.handle(intent)) viewModel.selectTab(MainTab.TIMER)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        viewModel.onSystemSyncRequired = { FasilaApp.syncSystemSurfaces(applicationContext) }
        if (savedInstanceState == null) handlePhasesIntent(intent)
        val appVersion = BuildConfig.VERSION_NAME

        setContent {
            val state by viewModel.state.collectAsStateWithLifecycle()
            val systemDark = isSystemInDarkTheme()
            val isDark = when (state.settings.themeMode) {
                ThemeMode.SYSTEM -> systemDark
                ThemeMode.DARK -> true
                ThemeMode.LIGHT -> false
            }

            val view = LocalView.current
            SideEffect {
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = !isDark
                    isAppearanceLightNavigationBars = !isDark
                }
            }

            FasilaTheme(darkTheme = isDark) {
                val context = LocalContext.current
                val colors = LocalFasilaColors.current
                val snackbarHostState = remember { SnackbarHostState() }
                var pendingExportJson by remember { mutableStateOf<String?>(null) }
                var pendingImportUri by rememberSaveable { mutableStateOf<Uri?>(null) }
                var pendingLocationCallback by remember { mutableStateOf<((ResolvedLocation) -> Unit)?>(null) }
                // İzin penceresi açılırken alınan numara; beklerken manuel seçim yapılırsa eskir ve dönüş yok sayılır.
                var pendingLocationToken by remember { mutableStateOf<Long?>(null) }

                val exportLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.CreateDocument("application/json")
                ) { uri ->
                    val payload = pendingExportJson
                    pendingExportJson = null
                    if (uri != null && payload != null) {
                        viewModel.writeBackup(uri, payload)
                    }
                }

                val importLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenDocument()
                ) { uri -> pendingImportUri = uri }

                pendingImportUri?.let { uri ->
                    AlertDialog(
                        onDismissRequest = { pendingImportUri = null },
                        title = { Text(stringResource(R.string.pref_import_json)) },
                        // P0-7: yedek aktif orucu/ayarları da değiştirebilir ve otomatik yedek
                        // klasörü bu cihazda yeniden seçilmelidir; kullanıcı bunu görerek onaylar.
                        text = { Text(stringResource(R.string.backup_import_confirm_active)) },
                        confirmButton = {
                            TextButton(onClick = {
                                pendingImportUri = null
                                viewModel.importBackup(uri)
                            }) { Text(stringResource(R.string.pref_import_json)) }
                        },
                        dismissButton = {
                            TextButton(onClick = { pendingImportUri = null }) {
                                Text(stringResource(R.string.action_cancel))
                            }
                        }
                    )
                }

                val notifPermLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission()
                ) { _ -> }

                val locationPermLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestMultiplePermissions()
                ) { grants ->
                    val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                        grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
                    val cb = pendingLocationCallback
                    val permToken = pendingLocationToken
                    pendingLocationCallback = null
                    pendingLocationToken = null
                    val tokenCurrent = permToken != null && LocationRequests.isCurrent(permToken)
                    if (permToken != null) LocationRequests.finishExplicit(permToken)
                    if (granted && tokenCurrent) {
                        viewModel.refreshLocationFromGps(cb)
                    }
                }

                LaunchedEffect(state.settings.onboarded) {
                    if (state.settings.onboarded) {
                        viewModel.maybeAutoCheckUpdates(appVersion)
                    }
                }

                LaunchedEffect(Unit) {
                    var activeUndoJob: Job? = null
                    viewModel.effects.collect { effect ->
                        when (effect) {
                            is FasilaUiEffect.ShowMessage -> {
                                val text = if (effect.arg != null) {
                                    context.getString(effect.messageRes, effect.arg)
                                } else {
                                    context.getString(effect.messageRes)
                                }
                                activeUndoJob?.cancel()
                                snackbarHostState.currentSnackbarData?.dismiss()
                                launch { snackbarHostState.showSnackbar(text) }
                            }
                            is FasilaUiEffect.ExportJsonReady -> {
                                pendingExportJson = effect.json
                                exportLauncher.launch("fasila-yedek-${LocalDate.now()}.json")
                            }
                            is FasilaUiEffect.LaunchInstall -> {
                                runCatching { context.startActivity(effect.intent) }
                            }
                            is FasilaUiEffect.RequestInstallPermission -> {
                                runCatching { context.startActivity(effect.intent) }
                            }
                            is FasilaUiEffect.FastEndedUndoable -> {
                                activeUndoJob?.cancel()
                                snackbarHostState.currentSnackbarData?.dismiss()
                                activeUndoJob = launch {
                                    val result = withTimeoutOrNull(8_000L) {
                                        snackbarHostState.showSnackbar(
                                            message = context.getString(R.string.msg_fast_saved_undo),
                                            actionLabel = context.getString(R.string.action_undo),
                                            duration = SnackbarDuration.Indefinite
                                        )
                                    }
                                    if (result == SnackbarResult.ActionPerformed) {
                                        viewModel.undoLastFastEnd(effect.outcome)
                                    }
                                }
                            }
                        }
                    }
                }

                val requestNotifPermission: () -> Unit = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        val granted = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.POST_NOTIFICATIONS
                        ) == PackageManager.PERMISSION_GRANTED
                        if (!granted) {
                            notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    }
                }

                val requestGpsOrRefresh: ((ResolvedLocation) -> Unit) -> Unit = { onResolved ->
                    if (LocationHelper.hasLocationPermission(context)) {
                        viewModel.refreshLocationFromGps(onResolved)
                    } else {
                        pendingLocationCallback = onResolved
                        pendingLocationToken = LocationRequests.begin()
                        locationPermLauncher.launch(
                            arrayOf(
                                Manifest.permission.ACCESS_FINE_LOCATION,
                                Manifest.permission.ACCESS_COARSE_LOCATION
                            )
                        )
                    }
                }

                val hasUpdate = state.updateState is UpdateUiState.Available

                BackHandler(enabled = state.settings.onboarded && state.selectedTab != MainTab.TIMER) {
                    viewModel.selectTab(MainTab.TIMER)
                }

                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    containerColor = if (!state.isLoaded ||
                        (state.settings.onboarded && state.selectedTab == MainTab.TIMER)
                    ) {
                        LocalCircadian.current.bg
                    } else {
                        colors.background
                    },
                    contentWindowInsets = WindowInsets(0, 0, 0, 0),
                    snackbarHost = { SnackbarHost(snackbarHostState) }
                ) { innerPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                            .statusBarsPadding()
                            .navigationBarsPadding()
                    ) {
                        LoadingGate(state.isLoaded) {
                            if (!state.settings.onboarded) {
                                OnboardingScreen(
                                    onRequestPermissions = requestNotifPermission,
                                    onRequestGpsLocation = requestGpsOrRefresh,
                                    onManualLocationChosen = {
                                        pendingLocationCallback = null
                                        pendingLocationToken = null
                                        viewModel.invalidatePendingGps()
                                    },
                                    onComplete = { proto, cFast, cEat, cityName, lat, lon, useGps ->
                                        viewModel.completeOnboarding(
                                            protocol = proto,
                                            customFastHours = cFast,
                                            customEatHours = cEat,
                                            cityName = cityName,
                                            latitude = lat,
                                            longitude = lon,
                                            useGpsLocation = useGps
                                        )
                                    }
                                )
                            } else {
                                val openSettingsTab = { viewModel.selectTab(MainTab.SETTINGS) }
                                // Aynı içerikte aynı örnek kalsın ki Geçmiş/Ayarlar saniyede bir yeniden çizilmesin.
                                val pinned = state.pinnedForSlowScreens()
                                val slowState = remember(pinned) { pinned }
                                when (state.selectedTab) {
                                    MainTab.TIMER -> HomeScreen(
                                        state = state,
                                        hasUpdateAvailable = hasUpdate,
                                        onOpenSettings = openSettingsTab,
                                        onOpenFullHistory = { viewModel.selectTab(MainTab.HISTORY) },
                                        onStartFast = viewModel::startFast,
                                        onEndFast = viewModel::endFast,
                                        onStopEating = viewModel::stopEatingWindow,
                                        onAdjustStart = viewModel::adjustActiveStart,
                                        onSelectProtocol = viewModel::selectProtocol,
                                        onToggleTodayRest = viewModel::toggleTodayRestDay,
                                        onUpdateSettings = viewModel::updateSettings,
                                        onSetManualLocation = viewModel::setManualLocation,
                                        onRequestGpsLocation = { requestGpsOrRefresh {} }
                                    )
                                    MainTab.HISTORY -> SubScreen(onBack = { viewModel.selectTab(MainTab.TIMER) }) {
                                        HistoryScreen(
                                            state = slowState,
                                            onShiftMonth = viewModel::shiftMonth,
                                            onToggleRestDay = viewModel::toggleRestDay,
                                            onAddManualFast = viewModel::addManualPastFast,
                                            onUpdateFast = viewModel::updatePastFast,
                                            onDeleteFast = viewModel::deletePastFast
                                        )
                                    }
                                    MainTab.SETTINGS -> SubScreen(onBack = { viewModel.selectTab(MainTab.TIMER) }) {
                                        SettingsScreen(
                                            state = slowState,
                                            appVersionName = appVersion,
                                            onUpdateSettings = viewModel::updateSettings,
                                            onSelectCity = viewModel::selectCity,
                                            onRequestGpsLocation = { requestGpsOrRefresh {} },
                                            onRequestPostNotifPermission = requestNotifPermission,
                                            onSendTestFullScreenAlert = {
                                                Notifier.sendTestFullScreenAlert(context, state.settings)
                                                Toast.makeText(
                                                    context,
                                                    context.getString(R.string.msg_test_alert_sent),
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            },
                                            onExportJson = viewModel::exportBackup,
                                            onImportJson = { importLauncher.launch(arrayOf("application/json", "*/*")) },
                                            onResetDefaults = viewModel::resetSettings,
                                            onCheckUpdates = { viewModel.checkForUpdates(appVersion) },
                                            onDownloadAndInstall = viewModel::downloadAndInstall,
                                            onOpenInstallPermission = {
                                                runCatching {
                                                    context.startActivity(Updater.buildInstallPermissionIntent(context))
                                                }
                                            }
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

    override fun onResume() {
        super.onResume()
        FasilaApp.syncSystemSurfaces(applicationContext)
    }
}

/**
 * DataStore okunana kadar hiçbir şey çizme: kurulum ekranı soğuk açılışta yanıp sönmesin.
 * Bunun yerine (P0-9) pencerenin kendi zeminiyle aynı renkte statik marka duruşu gösterilir;
 * açık temada krem, koyu temada OLED siyahı. Animasyon/spinner yoktur.
 */
@Composable
internal fun LoadingGate(isLoaded: Boolean, content: @Composable () -> Unit) {
    if (isLoaded) {
        content()
    } else {
        val tk = LocalCircadian.current
        Box(
            modifier = Modifier.fillMaxSize().background(tk.bg),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = stringResource(R.string.brand_wordmark),
                style = MaterialTheme.typography.displayLarge,
                color = tk.text
            )
        }
    }
}

/**
 * Geçmiş ve Ayarlar için saniyelik alanları sabitler. Bu ekranlar "şimdi"yi yalnız gün
 * çözünürlüğünde kullanır.
 */
internal fun FasilaUiState.pinnedForSlowScreens(zone: ZoneId = ZoneId.systemDefault()): FasilaUiState {
    val blank = FasilaUiState()
    return copy(
        nowEpochMs = Instant.ofEpochMilli(nowEpochMs).atZone(zone).toLocalDate()
            .atStartOfDay(zone).toInstant().toEpochMilli(),
        timerSnapshot = blank.timerSnapshot,
        circadianSchedule = blank.circadianSchedule
    )
}

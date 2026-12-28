package com.lyldz.fasila.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.lyldz.fasila.FasilaApp
import com.lyldz.fasila.R
import com.lyldz.fasila.core.ActiveSessionState
import com.lyldz.fasila.core.ActiveTimerSnapshot
import com.lyldz.fasila.core.CircadianSchedule
import com.lyldz.fasila.core.CompletedFastRecord
import com.lyldz.fasila.core.DayHeatStatus
import com.lyldz.fasila.core.FastingEngine
import com.lyldz.fasila.core.FastingMood
import com.lyldz.fasila.core.FastingProtocol
import com.lyldz.fasila.core.FastingStats
import com.lyldz.fasila.core.SessionKind
import com.lyldz.fasila.core.SolarCalculator
import com.lyldz.fasila.core.StatsCalculator
import com.lyldz.fasila.core.TimeEngine
import com.lyldz.fasila.core.TurkeyCities
import com.lyldz.fasila.data.AdjustStartResult
import com.lyldz.fasila.data.Backup
import com.lyldz.fasila.data.EndFastOutcome
import com.lyldz.fasila.data.FasilaDatabase
import com.lyldz.fasila.data.FasilaRepository
import com.lyldz.fasila.data.FasilaSettings
import com.lyldz.fasila.data.IntegrityCheckException
import com.lyldz.fasila.data.LocationHelper
import com.lyldz.fasila.data.ReleaseInfo
import com.lyldz.fasila.data.LocationRequests
import com.lyldz.fasila.data.ResolvedLocation
import com.lyldz.fasila.data.SessionEntity
import com.lyldz.fasila.data.SettingsStore
import com.lyldz.fasila.data.Updater
import com.lyldz.fasila.notify.Notifier
import kotlinx.coroutines.Job
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

@Immutable
sealed interface UpdateUiState {
    data object Idle : UpdateUiState
    data object Checking : UpdateUiState
    data object UpToDate : UpdateUiState
    data class Available(val release: ReleaseInfo) : UpdateUiState
    data class Downloading(
        val release: ReleaseInfo,
        val downloadedBytes: Long,
        val totalBytes: Long
    ) : UpdateUiState
    data class Error(@StringRes val messageRes: Int = R.string.update_error) : UpdateUiState
}

@Immutable
data class FasilaUiState(
    val selectedTab: MainTab = MainTab.TIMER,
    val settings: FasilaSettings = FasilaSettings(),
    val activeSession: SessionEntity? = null,
    val timerSnapshot: ActiveTimerSnapshot = FastingEngine.snapshot(null, FastingProtocol.P16_8, 0L),
    val circadianSchedule: CircadianSchedule = CircadianSchedule(false, 0L, 0L, 0L, 0L),
    val stats: FastingStats = FastingStats(0, 0, 0, 0, 0, 0),
    val completedFasts: List<SessionEntity> = emptyList(),
    val restEpochDays: Set<Long> = emptySet(),
    val isTodayRestDay: Boolean = false,
    val selectedMonth: YearMonth = YearMonth.now(),
    val monthlyHeatmap: Map<LocalDate, DayHeatStatus> = emptyMap(),
    val nowEpochMs: Long = System.currentTimeMillis(),
    val updateState: UpdateUiState = UpdateUiState.Idle,
    /** DataStore ve Room ilk kez okunana kadar false. */
    val isLoaded: Boolean = false
)

sealed interface FasilaUiEffect {
    data class ShowMessage(@StringRes val messageRes: Int, val arg: String? = null) : FasilaUiEffect
    data class ExportJsonReady(val json: String) : FasilaUiEffect
    data class LaunchInstall(val intent: Intent) : FasilaUiEffect
    data class RequestInstallPermission(val intent: Intent) : FasilaUiEffect
    data class FastEndedUndoable(val outcome: EndFastOutcome) : FasilaUiEffect
}

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val repo = FasilaRepository(
        dao = FasilaDatabase.get(application).dao(),
        settingsStore = SettingsStore(application)
    )

    private val selectedTab = MutableStateFlow(MainTab.TIMER)
    private val selectedMonth = MutableStateFlow(YearMonth.now())
    private val updateState = MutableStateFlow<UpdateUiState>(UpdateUiState.Idle)

    private val _effects = Channel<FasilaUiEffect>(Channel.BUFFERED)
    val effects: Flow<FasilaUiEffect> = _effects.receiveAsFlow()

    /** Saniye sınırına hizalı ticker; yalnızca arayüz abone iken çalışır (WhileSubscribed). */
    private val tickerFlow: Flow<Long> = flow {
        while (true) {
            val now = System.currentTimeMillis()
            emit(now)
            delay(TimeEngine.delayToNextSecond(now))
        }
    }

    /** Dakikada bir tıklar; gün değişimini yakalamak için (istatistik tick'ten bağımsız). */
    private val dayFlow: Flow<LocalDate> = flow {
        while (true) {
            val now = System.currentTimeMillis()
            emit(Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()).toLocalDate())
            delay(TimeEngine.delayToNextMinute(now))
        }
    }.distinctUntilChanged()

    private var lastWallMs: Long = 0L
    private var lastElapsedRealtimeMs: Long = 0L

    var onSystemSyncRequired: (() -> Unit)? = null

    @Volatile
    private var lastTickerSyncMs: Long = 0L

    @Volatile
    private var autoCheckAttempted: Boolean = false

    init {
        viewModelScope.launch {
            repo.syncCircadianState()
            FasilaApp.refreshCircadianLocationIfPermitted(getApplication())
            notifySync()
        }
    }

    private data class DataInput(
        val settings: FasilaSettings,
        val active: SessionEntity?,
        val fasts: List<SessionEntity>,
        val restDays: Set<Long>
    )

    /** Saniyede değişmeyen, pahalı hesaplar: istatistik, ısı haritası. Yalnızca veri/gün değişince yenilenir. */
    private data class StaticPart(
        val data: DataInput,
        val tab: MainTab,
        val month: YearMonth,
        val update: UpdateUiState,
        val today: LocalDate,
        val stats: FastingStats,
        val heatmap: Map<LocalDate, DayHeatStatus>
    )

    private val dataFlow = combine(
        repo.settingsFlow,
        repo.activeSessionFlow,
        repo.completedFastsFlow,
        repo.restDaysFlow
    ) { settings, active, fasts, restDays ->
        DataInput(settings, active, fasts, restDays.map { it.epochDay }.toSet())
    }

    private val staticFlow: Flow<StaticPart> = combine(
        dataFlow,
        selectedTab,
        selectedMonth,
        updateState,
        dayFlow
    ) { data, tab, month, upd, today ->
        val zone = ZoneId.systemDefault()
        val records = data.fasts.mapNotNull { entity ->
            val end = entity.endEpochMs ?: return@mapNotNull null
            CompletedFastRecord(
                id = entity.id,
                startEpochMs = entity.startEpochMs,
                endEpochMs = end,
                targetMinutes = entity.targetMinutes,
                protocolId = entity.protocolId
            )
        }
        StaticPart(
            data = data,
            tab = tab,
            month = month,
            update = upd,
            today = today,
            stats = StatsCalculator.calculate(
                records = records,
                restEpochDays = data.restDays,
                rule = data.settings.streakRule,
                today = today,
                zoneId = zone
            ),
            heatmap = StatsCalculator.monthlyHeatmap(
                month = month,
                records = records,
                restEpochDays = data.restDays,
                rule = data.settings.streakRule,
                zoneId = zone
            )
        )
    }

    private var cachedScheduleKey: List<Any?>? = null
    private var cachedSchedule: CircadianSchedule? = null

    private fun scheduleFor(nowMs: Long, settings: FasilaSettings, zone: ZoneId): CircadianSchedule {
        val key = listOf(
            nowMs / 60_000L, settings.latitude, settings.longitude,
            settings.sunsetOffsetMin, settings.sunriseOffsetMin, zone.id
        )
        val hit = cachedSchedule
        if (hit != null && key == cachedScheduleKey) return hit
        return SolarCalculator.scheduleAt(
            nowEpochMs = nowMs,
            latitude = settings.latitude,
            longitude = settings.longitude,
            zoneId = zone,
            sunsetOffsetMin = settings.sunsetOffsetMin,
            sunriseOffsetMin = settings.sunriseOffsetMin
        ).also {
            cachedSchedule = it
            cachedScheduleKey = key
        }
    }

    val state: StateFlow<FasilaUiState> = combine(staticFlow, tickerFlow) { st, nowMs ->
        val zone = ZoneId.systemDefault()
        val data = st.data
        val activeState = data.active?.let { entity ->
            ActiveSessionState(
                id = entity.id,
                kind = if (entity.phaseType == SessionKind.EATING.name) SessionKind.EATING else SessionKind.FASTING,
                protocolId = entity.protocolId,
                startEpochMs = entity.startEpochMs,
                targetMinutes = entity.targetMinutes
            )
        }
        val today = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()
        FasilaUiState(
            selectedTab = st.tab,
            settings = data.settings,
            activeSession = data.active,
            timerSnapshot = FastingEngine.snapshot(activeState, data.settings.protocol, nowMs),
            circadianSchedule = scheduleFor(nowMs, data.settings, zone),
            stats = st.stats,
            completedFasts = data.fasts,
            restEpochDays = data.restDays,
            isTodayRestDay = data.restDays.contains(today.toEpochDay()),
            selectedMonth = st.month,
            monthlyHeatmap = st.heatmap,
            nowEpochMs = nowMs,
            updateState = st.update,
            isLoaded = true
        )
    }.onEach { ui ->
        guardClockAndRollover(ui)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = FasilaUiState()
    )

    /** Duvar saati sıçramasını yakalar ve sirkadiyen pencere geçişlerini (gerekirse) tetikler. */
    private fun guardClockAndRollover(ui: FasilaUiState) {
        val nowMs = ui.nowEpochMs
        val mono = SystemClock.elapsedRealtime()
        if (lastWallMs != 0L) {
            val jump = TimeEngine.wallClockJumpMs(lastWallMs, lastElapsedRealtimeMs, nowMs, mono)
            if (jump != 0L) notifySync()
        }
        lastWallMs = nowMs
        lastElapsedRealtimeMs = mono

        val settings = ui.settings
        if (!settings.onboarded || !settings.protocol.isCircadian) return
        val active = ui.activeSession
        val needsRollover = active != null &&
            active.protocolId == FastingProtocol.CIRCADIAN.id &&
            nowMs >= active.startEpochMs + active.targetMinutes * 60_000L
        val needsInitialStart = active == null &&
            !ui.isTodayRestDay &&
            nowMs >= settings.circadianSkippedUntilMs
        if ((needsRollover || needsInitialStart) && nowMs - lastTickerSyncMs > 5_000L) {
            lastTickerSyncMs = nowMs
            viewModelScope.launch {
                if (repo.syncCircadianState(nowMs, ZoneId.systemDefault())) {
                    notifySync()
                }
            }
        }
    }

    fun selectTab(tab: MainTab) {
        selectedTab.update { tab }
    }

    fun shiftMonth(delta: Long) {
        selectedMonth.update { it.plusMonths(delta) }
    }

    fun completeOnboarding(
        protocol: FastingProtocol,
        customFastHours: Int,
        customEatHours: Int,
        cityName: String,
        latitude: Double,
        longitude: Double,
        useGpsLocation: Boolean
    ) {
        gpsRequest?.cancel()
        LocationRequests.invalidate()
        viewModelScope.launch {
            repo.settingsStore.update { cur ->
                cur.copy(
                    protocolId = protocol.id,
                    customFastHours = customFastHours,
                    customEatHours = customEatHours,
                    cityName = cityName,
                    latitude = latitude,
                    longitude = longitude,
                    useGpsLocation = useGpsLocation,
                    onboarded = true
                )
            }
            if (protocol.isCircadian) {
                repo.syncCircadianState()
            }
            notifySync()
        }
    }

    fun startFast() {
        viewModelScope.launch {
            Notifier.cancelTransitionAlert(getApplication<Application>())
            repo.startFast(System.currentTimeMillis(), SessionEntity.SOURCE_APP)
            notifySync()
        }
    }

    fun endFast(mood: FastingMood?, note: String?, offerUndo: Boolean = false) {
        viewModelScope.launch {
            Notifier.cancelTransitionAlert(getApplication<Application>())
            val outcome = repo.endActiveFastWithOutcome(
                endEpochMs = System.currentTimeMillis(),
                mood = mood,
                note = note,
                source = SessionEntity.SOURCE_APP
            )
            notifySync()
            if (offerUndo && outcome != null) {
                _effects.send(FasilaUiEffect.FastEndedUndoable(outcome))
            }
        }
    }

    fun undoLastFastEnd(outcome: EndFastOutcome) {
        viewModelScope.launch {
            Notifier.cancelTransitionAlert(getApplication<Application>())
            if (repo.undoLastFastEnd(outcome)) {
                notifySync()
            } else {
                _effects.send(FasilaUiEffect.ShowMessage(R.string.msg_undo_failed))
            }
        }
    }

    fun stopEatingWindow() {
        viewModelScope.launch {
            Notifier.cancelTransitionAlert(getApplication<Application>())
            repo.stopEatingWindow(System.currentTimeMillis())
            notifySync()
        }
    }

    fun adjustActiveStart(newStartEpochMs: Long) {
        viewModelScope.launch {
            val result = repo.adjustActiveStartResult(newStartEpochMs)
            val errorRes = adjustStartErrorRes(result)
            if (errorRes == null) {
                Notifier.cancelTransitionAlert(getApplication<Application>())
                notifySync()
            } else {
                _effects.send(FasilaUiEffect.ShowMessage(errorRes))
            }
        }
    }

    fun selectProtocol(
        protocol: FastingProtocol,
        customFastHours: Int? = null,
        customEatHours: Int? = null,
        applyToCurrent: Boolean = false
    ) {
        viewModelScope.launch {
            Notifier.cancelTransitionAlert(getApplication<Application>())
            repo.switchProtocol(protocol, customFastHours, customEatHours, applyToCurrent)
            if (protocol.isCircadian) {
                FasilaApp.refreshCircadianLocationIfPermitted(getApplication(), force = true)
            }
            notifySync()
        }
    }

    fun toggleTodayRestDay() {
        val todayEpoch = Instant.ofEpochMilli(state.value.nowEpochMs)
            .atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay()
        val currentlyRest = state.value.restEpochDays.contains(todayEpoch)
        toggleRestDay(todayEpoch, !currentlyRest)
    }

    fun toggleRestDay(epochDay: Long, isRest: Boolean) {
        viewModelScope.launch {
            Notifier.cancelTransitionAlert(getApplication<Application>())
            repo.toggleRestDay(epochDay, isRest)
            notifySync()
        }
    }

    fun addManualPastFast(
        startEpochMs: Long,
        endEpochMs: Long,
        protocolId: String,
        targetMinutes: Int,
        mood: FastingMood?,
        note: String?
    ) {
        viewModelScope.launch {
            repo.addManualPastFast(startEpochMs, endEpochMs, protocolId, targetMinutes, mood, note)
            notifySync()
        }
    }

    fun updatePastFast(
        id: Long,
        startEpochMs: Long,
        endEpochMs: Long,
        protocolId: String,
        targetMinutes: Int,
        mood: FastingMood?,
        note: String?
    ) {
        viewModelScope.launch {
            repo.updatePastFast(id, startEpochMs, endEpochMs, protocolId, targetMinutes, mood, note)
            notifySync()
        }
    }

    fun deletePastFast(id: Long) {
        viewModelScope.launch {
            repo.deletePastFast(id)
            notifySync()
        }
    }

    fun updateSettings(transform: (FasilaSettings) -> FasilaSettings) {
        viewModelScope.launch {
            repo.settingsStore.update(transform)
            notifySync()
        }
    }

    private var gpsRequest: Job? = null

    fun selectCity(cityName: String) {
        val city = TurkeyCities.findByName(cityName) ?: return
        gpsRequest?.cancel()
        LocationRequests.invalidate()
        updateSettings {
            it.copy(
                useGpsLocation = false,
                cityName = city.name,
                latitude = city.latitude,
                longitude = city.longitude
            )
        }
    }

    /** Elle enlem/boylam: GPS otomatik güncellemeyi kapatır, yanlış konumda ezilmez. */
    fun setManualLocation(latitude: Double, longitude: Double) {
        if (!latitude.isFinite() || !longitude.isFinite()) return
        gpsRequest?.cancel()
        LocationRequests.invalidate()
        updateSettings {
            it.copy(
                useGpsLocation = false,
                cityName = getApplication<Application>().getString(R.string.loc_custom_name),
                latitude = latitude,
                longitude = longitude
            )
        }
    }

    /** İlk kurulumda şehir listesinden elle seçim: bekleyen GPS isteğini ve izin dönüşünü geçersiz kıl. */
    fun invalidatePendingGps() {
        gpsRequest?.cancel()
        LocationRequests.invalidate()
    }

    fun refreshLocationFromGps(onResolved: ((ResolvedLocation) -> Unit)? = null) {
        gpsRequest?.cancel()
        val token = LocationRequests.beginExplicit()
        val job = viewModelScope.launch {
            val resolved = LocationHelper.fetchCurrentLocation(getApplication())
            // Bu istekten sonra manuel seçim ya da başka (otomatik/açık) istek başladıysa sonuç eskidir: sessizce at.
            if (!LocationRequests.isCurrent(token)) return@launch
            if (resolved != null) {
                var applied = false
                repo.settingsStore.update {
                    LocationRequests.commit(token, it) {
                        applied = true
                        it.copy(
                            useGpsLocation = true,
                            cityName = resolved.displayName,
                            latitude = resolved.latitude,
                            longitude = resolved.longitude
                        )
                    }
                }
                if (!applied) return@launch
                notifySync()
                onResolved?.invoke(resolved)
                _effects.send(FasilaUiEffect.ShowMessage(R.string.msg_location_updated, resolved.displayName))
            } else {
                _effects.send(FasilaUiEffect.ShowMessage(R.string.msg_location_failed))
            }
        }
        job.invokeOnCompletion { LocationRequests.finishExplicit(token) }
        gpsRequest = job
    }

    fun exportBackup() {
        viewModelScope.launch {
            val json = withContext(Dispatchers.IO) { repo.exportBackupJson() }
            _effects.send(FasilaUiEffect.ExportJsonReady(json))
        }
    }

    fun writeBackup(uri: Uri, json: String) {
        val app = getApplication<Application>()
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) { Backup.writeToUri(app, uri, json) }
            val message = if (ok) R.string.msg_backup_exported else R.string.msg_backup_export_failed
            _effects.send(FasilaUiEffect.ShowMessage(message))
        }
    }

    fun importBackup(uri: Uri) {
        val app = getApplication<Application>()
        viewModelScope.launch {
            val ok = try {
                val raw = withContext(Dispatchers.IO) { Backup.readFromUri(app, uri) }
                raw != null && repo.importBackupJson(raw)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                android.util.Log.w("FasilaBackup", "Backup could not be restored", e)
                false
            }
            if (ok) {
                Notifier.cancelTransitionAlert(getApplication<Application>())
                notifySync()
                _effects.send(FasilaUiEffect.ShowMessage(R.string.msg_backup_imported))
            } else {
                _effects.send(FasilaUiEffect.ShowMessage(R.string.msg_backup_import_failed))
            }
        }
    }

    fun resetSettings() {
        viewModelScope.launch {
            repo.settingsStore.resetToDefaults(keepOnboarded = true)
            // D-09: Aktif oturum sıfırlanan protokolle uyumsuzsa (ör. CIRCADIAN -> 16:8) protokolü/hedefi uyarla.
            val reset = repo.settingsStore.current()
            val active = repo.getActiveSession()
            if (active != null && active.protocolId != reset.protocolId) {
                repo.switchProtocol(reset.protocol, applyToCurrent = true)
            }
            Notifier.cancelTransitionAlert(getApplication<Application>())
            notifySync()
            _effects.send(FasilaUiEffect.ShowMessage(R.string.msg_settings_reset))
        }
    }

    fun maybeAutoCheckUpdates(currentVersion: String) {
        if (autoCheckAttempted) return
        autoCheckAttempted = true
        viewModelScope.launch {
            val s = repo.settingsStore.current()
            if (!s.onboarded || !s.autoUpdateCheck) return@launch
            val nowMs = System.currentTimeMillis()
            if (nowMs - s.lastUpdateCheckMs < 24L * 3_600_000L) return@launch

            repo.settingsStore.update { it.copy(lastUpdateCheckMs = nowMs) }
            val result = Updater.checkLatest(currentVersion)
            result.onSuccess { rel ->
                if (rel != null) {
                    updateState.update { current ->
                        if (current == UpdateUiState.Idle) UpdateUiState.Available(rel) else current
                    }
                }
            }
        }
    }

    fun checkForUpdates(currentVersion: String) {
        if (updateState.value is UpdateUiState.Downloading ||
            updateState.value == UpdateUiState.Checking
        ) return
        viewModelScope.launch {
            updateState.update { UpdateUiState.Checking }
            val result = Updater.checkLatest(currentVersion)
            repo.settingsStore.update { it.copy(lastUpdateCheckMs = System.currentTimeMillis()) }
            updateState.update {
                result.fold(
                    onSuccess = { rel ->
                        if (rel == null) UpdateUiState.UpToDate else UpdateUiState.Available(rel)
                    },
                    onFailure = { UpdateUiState.Error(R.string.update_error) }
                )
            }
        }
    }

    fun downloadAndInstall(release: ReleaseInfo) {
        if (updateState.value is UpdateUiState.Downloading ||
            updateState.value == UpdateUiState.Checking
        ) return
        val app = getApplication<Application>()
        if (!Updater.canInstallPackages(app)) {
            viewModelScope.launch {
                _effects.send(FasilaUiEffect.ShowMessage(R.string.update_need_install_perm))
                _effects.send(FasilaUiEffect.RequestInstallPermission(Updater.buildInstallPermissionIntent(app)))
            }
            return
        }
        viewModelScope.launch {
            updateState.update { UpdateUiState.Downloading(release, 0L, release.apkSizeBytes) }
            val res = Updater.downloadAndInstallIntent(app, release) { downloaded, total ->
                updateState.update { UpdateUiState.Downloading(release, downloaded, total) }
            }
            res.fold(
                onSuccess = { intent ->
                    updateState.update { UpdateUiState.Available(release) }
                    _effects.send(FasilaUiEffect.LaunchInstall(intent))
                },
                onFailure = { err ->
                    val msgRes = if (err is IntegrityCheckException) {
                        R.string.update_sha_mismatch
                    } else {
                        R.string.update_error
                    }
                    updateState.update { UpdateUiState.Error(msgRes) }
                }
            )
        }
    }

    private fun notifySync() {
        onSystemSyncRequired?.invoke()
    }
}

internal fun adjustStartErrorRes(result: AdjustStartResult): Int? = when (result) {
    AdjustStartResult.OK -> null
    AdjustStartResult.INVALID_TIME -> R.string.edit_start_future_error
    AdjustStartResult.OVERLAP -> R.string.edit_start_overlap_error
}

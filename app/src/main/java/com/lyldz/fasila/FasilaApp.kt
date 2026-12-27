package com.lyldz.fasila

import android.app.Application
import android.content.Context
import com.lyldz.fasila.core.SessionKind
import com.lyldz.fasila.data.AutoBackup
import com.lyldz.fasila.data.FasilaDatabase
import com.lyldz.fasila.data.FasilaRepository
import com.lyldz.fasila.data.FasilaSettings
import com.lyldz.fasila.data.ResolvedLocation
import com.lyldz.fasila.data.LocationHelper
import com.lyldz.fasila.data.LocationRequests
import com.lyldz.fasila.data.SettingsStore
import com.lyldz.fasila.notify.AlertScheduler
import com.lyldz.fasila.notify.Notifier
import com.lyldz.fasila.tile.FasilaTileService
import com.lyldz.fasila.widget.FasilaWidget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class FasilaApp : Application() {

    override fun onCreate() {
        super.onCreate()
        Notifier.ensureChannels(this)
        syncSystemSurfaces(this)
    }

    companion object {
        val appScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

        @Volatile
        private var lastAutoLocationMs: Long = 0L

        private const val AUTO_LOCATION_MIN_INTERVAL_MS = 3L * 60L * 60L * 1000L
        private val surfaceSyncMutex = Mutex()

        fun syncSystemSurfaces(context: Context) {
            val appCtx = context.applicationContext
            appScope.launch {
                try {
                    syncSystemSurfacesNow(appCtx)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    android.util.Log.e("FasilaApp", "System surfaces could not be refreshed", e)
                }
            }
        }

        suspend fun syncSystemSurfacesNow(context: Context) {
            val appCtx = context.applicationContext
            surfaceSyncMutex.withLock {
                val settingsStore = SettingsStore(appCtx)
                val dao = FasilaDatabase.get(appCtx).dao()
                val repo = FasilaRepository(dao, settingsStore)
                var settings = settingsStore.current()
                if (settings.onboarded && settings.protocol.isCircadian) {
                    repo.syncCircadianState()
                    settings = settingsStore.current()
                }
                val active = dao.getActiveSession()
                maybeAutoBackup(appCtx, settingsStore, repo, dao, settings)
                AlertScheduler.rescheduleAll(appCtx, settings, active)
                Notifier.updateOngoingNotification(appCtx, settings, active)
                FasilaWidget.refreshAll(appCtx)
                FasilaTileService.requestRefresh(appCtx)
            }
        }

        private suspend fun maybeAutoBackup(
            context: Context,
            settingsStore: SettingsStore,
            repo: FasilaRepository,
            dao: com.lyldz.fasila.data.FasilaDao,
            settings: FasilaSettings
        ) {
            if (!settings.onboarded || !settings.autoBackupEnabled || settings.autoBackupTreeUri.isBlank()) return
            val latestFastEndMs = dao.getAllSessions()
                .filter { it.phaseType == SessionKind.FASTING.name && it.endEpochMs != null }
                .maxOfOrNull { it.endEpochMs!! } ?: return
            if (latestFastEndMs <= settings.lastAutoBackupFastEndMs) return
            val json = repo.exportBackupJson()
            val ok = withContext(Dispatchers.IO) {
                AutoBackup.writeBackup(context, settings.autoBackupTreeUri, json)
            }
            if (ok) {
                settingsStore.update { it.copy(lastAutoBackupFastEndMs = latestFastEndMs) }
            }
        }

        fun refreshCircadianLocationIfPermitted(context: Context, force: Boolean = false) {
            val appCtx = context.applicationContext
            val nowMs = System.currentTimeMillis()
            if (!force && nowMs - lastAutoLocationMs < AUTO_LOCATION_MIN_INTERVAL_MS) return
            appScope.launch {
                val settingsStore = SettingsStore(appCtx)
                val settings = settingsStore.current()
                // Kullanıcı konumu elle seçtiyse (useGpsLocation=false) asla ezme.
                if (!settings.onboarded || !settings.useGpsLocation) return@launch
                if (!LocationHelper.hasLocationPermission(appCtx)) return@launch

                val token = LocationRequests.begin()
                val resolved = LocationHelper.fetchCurrentLocation(appCtx) ?: return@launch
                // Beklerken manuel seçim ya da daha yeni bir istek başladıysa bu sonuç eskidir.
                if (!LocationRequests.isCurrent(token)) return@launch
                // Geocoder ilçeyi bu sefer çözemediyse (çevrimdışı vb.) 3 saat beklemeden kısa süre sonra tekrar dene.
                lastAutoLocationMs = if (resolved.districtResolved) nowMs
                else nowMs - AUTO_LOCATION_MIN_INTERVAL_MS + 5 * 60_000L
                val shifted = LocationHelper.hasMeaningfulShift(
                    settings.latitude,
                    settings.longitude,
                    resolved.latitude,
                    resolved.longitude
                )
                // Yer değişmedi ve şimdi yalnızca il çözüldüyse, eski (ilçeli) etiketi il adıyla ezme.
                val keepOldLabel = !shifted && !resolved.districtResolved && settings.cityName.contains(", ")
                val newName = if (keepOldLabel) settings.cityName else resolved.displayName
                if (shifted || newName != settings.cityName) {
                    settingsStore.update {
                        LocationRequests.commit(token, it) { it.applyAutoLocation(resolved, newName) }
                    }
                    if (LocationRequests.isCurrent(token)) syncSystemSurfaces(appCtx)
                }
            }
        }
    }
}

internal fun FasilaSettings.applyAutoLocation(resolved: ResolvedLocation, name: String): FasilaSettings {
    // Konum beklenirken kullanıcı elle seçim yapmış olabilir. DataStore içindeki güncel tercihi koru.
    if (!onboarded || !useGpsLocation) return this
    return copy(cityName = name, latitude = resolved.latitude, longitude = resolved.longitude)
}

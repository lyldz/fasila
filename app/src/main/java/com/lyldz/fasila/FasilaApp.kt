package com.lyldz.fasila

import android.app.Application
import android.content.Context
import android.net.Uri
import com.lyldz.fasila.core.FastingProtocol
import com.lyldz.fasila.core.SessionKind
import com.lyldz.fasila.data.AutoBackup
import com.lyldz.fasila.data.FasilaDao
import com.lyldz.fasila.data.FasilaDatabase
import com.lyldz.fasila.data.FasilaRepository
import com.lyldz.fasila.data.FasilaSettings
import com.lyldz.fasila.data.ResolvedLocation
import com.lyldz.fasila.data.LocationHelper
import com.lyldz.fasila.data.LocationRequests
import com.lyldz.fasila.data.SessionEntity
import com.lyldz.fasila.data.SettingsStore
import com.lyldz.fasila.data.targetEpochMs
import com.lyldz.fasila.notify.AlertScheduler
import com.lyldz.fasila.notify.Notifier
import com.lyldz.fasila.notify.TransitionKind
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
import java.time.Instant
import java.time.ZoneId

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
        private const val AUTO_BACKUP_RETRY_BACKOFF_MS = 15L * 60_000L
        private const val AUTO_BACKUP_ERROR_PERMISSION = "permission"
        private const val AUTO_BACKUP_ERROR_WRITE = "write"
        /** Y-06: Kaçırılan geçiş uyarısı için telafi penceresi. */
        private const val MISSED_ALERT_WINDOW_MS = 12L * 3_600_000L
        internal val surfaceSyncMutex = Mutex()

        internal suspend fun <T> withSurfaceSyncLock(block: suspend () -> T): T =
            surfaceSyncMutex.withLock { block() }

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
            withSurfaceSyncLock {
                val settingsStore = SettingsStore(appCtx)
                val dao = FasilaDatabase.get(appCtx).dao()
                val repo = FasilaRepository(dao, settingsStore)
                var settings = settingsStore.current()
                if (settings.onboarded && settings.protocol.isCircadian) {
                    repo.syncCircadianState()
                    settings = settingsStore.current()
                }
                val active = dao.getActiveSession()
                // Y-06: Sirkadiyen sync + settings yenileme sonrası kaçırılan hedef için telafi uyarısı.
                maybeShowMissedAlert(appCtx, settingsStore, dao, settings, active)
                maybeAutoBackup(appCtx, settingsStore, repo, dao, settings)
                val latestSettings = settingsStore.current()
                AlertScheduler.rescheduleAll(appCtx, latestSettings, active)
                Notifier.updateOngoingNotification(appCtx, latestSettings, active)
                FasilaWidget.refreshAll(appCtx)
                FasilaTileService.requestRefresh(appCtx)
            }
        }

        /**
         * Y-06: Cihaz kapalı/force-stop/saat değişimi sonrası hedefi kaçırılmış geçiş uyarısını bir kez gösterir.
         * Aktif oturumun hedefi son 12 saat içindeyse ona; sirkadiyen modda ayrıca sync'in tamamladığı son
         * gece orucuna bakar. Rest gününde ve aynı oturum/hedef için daha önce uyarıldıysa göstermez.
         */
        internal suspend fun maybeShowMissedAlert(
            context: Context,
            settingsStore: SettingsStore,
            dao: FasilaDao,
            settings: FasilaSettings,
            active: SessionEntity?,
            nowMs: Long = System.currentTimeMillis()
        ) {
            if (!settings.onboarded) return
            val appCtx = context.applicationContext
            val zone = ZoneId.systemDefault()
            val todayEpoch = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate().toEpochDay()
            if (settings.protocol.isCircadian && dao.isRestDay(todayEpoch)) return
            val earliestMs = nowMs - MISSED_ALERT_WINDOW_MS
            var kind: TransitionKind? = null
            var sessionId: Long? = null
            var startMs = 0L
            var targetMs = 0L
            var protocolId = settings.protocolId

            if (active != null) {
                val target = active.targetEpochMs(settings, zone)
                if (target in earliestMs..nowMs) {
                    val proto = FastingProtocol.fromId(active.protocolId)
                    kind = when {
                        active.phaseType == SessionKind.FASTING.name -> TransitionKind.FAST_DONE
                        proto.isCircadian -> TransitionKind.CIRCADIAN_SUNSET
                        else -> TransitionKind.EAT_DONE
                    }
                    sessionId = active.id
                    startMs = active.startEpochMs
                    targetMs = target
                    protocolId = active.protocolId
                }
            }
            // Sirkadiyen: sync gece orucunu tamamlayıp yeme oturumu açmış olabilir. Son 12 saatte
            // tamamlanan en son oruç için (henüz uyarılmadıysa) FAST_DONE telafisi.
            if (kind == null && settings.protocol.isCircadian) {
                val candidate = dao.getAllSessions()
                    .asSequence()
                    .filter {
                        it.phaseType == SessionKind.FASTING.name &&
                            it.completedTarget &&
                            it.endEpochMs != null &&
                            it.endEpochMs!! in earliestMs..nowMs
                    }
                    .maxByOrNull { it.endEpochMs!! }
                if (candidate != null) {
                    kind = TransitionKind.FAST_DONE
                    sessionId = candidate.id
                    startMs = candidate.startEpochMs
                    targetMs = candidate.endEpochMs!!
                    protocolId = FastingProtocol.CIRCADIAN.id
                }
            }
            val alertKind = kind ?: return
            val alertSessionId = sessionId ?: return
            if (settings.lastAlertedSessionId == alertSessionId && settings.lastAlertedTargetMs == targetMs) return
            val shown = Notifier.showTransitionAlert(
                context = appCtx,
                settings = settings,
                kind = alertKind,
                protocolId = protocolId,
                startMs = startMs,
                targetMs = targetMs,
                cityName = settings.cityName,
                sessionId = alertSessionId
            )
            if (shown) {
                settingsStore.update {
                    it.copy(lastAlertedSessionId = alertSessionId, lastAlertedTargetMs = targetMs)
                }
            }
        }

        /**
         * Otomatik yerel yedek: yeni oruç bitişi varsa, kalıcı SAF izni varsa ve 15 dk'lık hata
         * backoff'u dolmuşsa yazar. Hata/durum bilgisi ayarlarda kalıcı tutulur (Ayarlar'da gösterilir).
         */
        internal suspend fun maybeAutoBackup(
            context: Context,
            settingsStore: SettingsStore,
            repo: FasilaRepository,
            dao: FasilaDao,
            settings: FasilaSettings,
            nowMs: Long = System.currentTimeMillis()
        ) {
            if (!settings.onboarded || !settings.autoBackupEnabled || settings.autoBackupTreeUri.isBlank()) return
            val latestFastEndMs = dao.getAllSessions()
                .filter { it.phaseType == SessionKind.FASTING.name && it.endEpochMs != null }
                .maxOfOrNull { it.endEpochMs!! } ?: return
            if (latestFastEndMs <= settings.lastAutoBackupFastEndMs) return
            // Başarısız denemeden sonra 15 dk backoff; klasör değişimi/başarılı yazım hatayı temizler.
            if (settings.lastAutoBackupError.isNotEmpty() &&
                settings.lastAutoBackupAttemptMs > 0L &&
                nowMs >= settings.lastAutoBackupAttemptMs &&
                nowMs - settings.lastAutoBackupAttemptMs < AUTO_BACKUP_RETRY_BACKOFF_MS
            ) return
            val appCtx = context.applicationContext
            val treeUri = runCatching { Uri.parse(settings.autoBackupTreeUri) }.getOrNull()
            if (treeUri == null || !AutoBackup.hasPersistedPermission(appCtx, treeUri)) {
                settingsStore.update {
                    it.copy(
                        lastAutoBackupAttemptMs = nowMs,
                        lastAutoBackupError = AUTO_BACKUP_ERROR_PERMISSION
                    )
                }
                return
            }
            val json = repo.exportBackupJson()
            val ok = withContext(Dispatchers.IO) {
                AutoBackup.writeBackup(appCtx, settings.autoBackupTreeUri, json, nowMs)
            }
            if (ok) {
                settingsStore.update {
                    it.copy(
                        lastAutoBackupFastEndMs = latestFastEndMs,
                        lastAutoBackupOkMs = nowMs,
                        lastAutoBackupAttemptMs = nowMs,
                        lastAutoBackupError = ""
                    )
                }
            } else {
                settingsStore.update {
                    it.copy(
                        lastAutoBackupAttemptMs = nowMs,
                        lastAutoBackupError = AUTO_BACKUP_ERROR_WRITE
                    )
                }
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

                // Açık kullanıcı GPS isteği sürerken arka plan yenilemesi başlamaz; onu iptal edemez.
                val token = LocationRequests.beginAuto() ?: return@launch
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

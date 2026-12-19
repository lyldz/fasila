package com.lyldz.fasila.tile

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.lyldz.fasila.FasilaApp
import com.lyldz.fasila.MainActivity
import com.lyldz.fasila.R
import com.lyldz.fasila.core.MetabolicPhase
import com.lyldz.fasila.core.SessionKind
import com.lyldz.fasila.data.FasilaDatabase
import com.lyldz.fasila.data.FasilaRepository
import com.lyldz.fasila.data.FasilaSettings
import com.lyldz.fasila.data.SessionEntity
import com.lyldz.fasila.data.SettingsStore
import com.lyldz.fasila.ui.Format
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Android Hızlı Ayarlar kutucuğu (Quick Settings Tile): İkon 2 ile canlı oruç süresini
 * gösterir ve tek dokunuşla oruç başlatır/bitirir.
 */
class FasilaTileService : TileService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onStartListening() {
        super.onStartListening()
        scope.launch {
            val appCtx = applicationContext
            val settings = SettingsStore(appCtx).current()
            val active = FasilaDatabase.get(appCtx).dao().getActiveSession()
            withContext(Dispatchers.Main) {
                render(settings, active)
            }
        }
    }

    override fun onClick() {
        super.onClick()
        val appCtx = applicationContext
        FasilaApp.appScope.launch {
            val store = SettingsStore(appCtx)
            val settings = store.current()
            if (!settings.onboarded || settings.protocol.isCircadian) {
                withContext(Dispatchers.Main) { openApp() }
                return@launch
            }
            val repo = FasilaRepository(FasilaDatabase.get(appCtx).dao(), store)
            val active = repo.getActiveSession()
            if (active != null && active.phaseType == SessionKind.FASTING.name) {
                repo.endActiveFast(System.currentTimeMillis(), null, null, SessionEntity.SOURCE_TILE)
            } else {
                repo.startFast(System.currentTimeMillis(), SessionEntity.SOURCE_TILE)
            }
            FasilaApp.syncSystemSurfaces(appCtx)
            val updated = repo.getActiveSession()
            withContext(Dispatchers.Main) {
                render(settings, updated)
            }
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun render(settings: FasilaSettings, active: SessionEntity?) {
        val tile = qsTile ?: return
        val nowMs = System.currentTimeMillis()
        tile.label = getString(R.string.tile_label)

        when {
            !settings.onboarded -> {
                tile.state = Tile.STATE_INACTIVE
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.subtitle = settings.protocol.title
                }
            }
            active != null && active.phaseType == SessionKind.FASTING.name -> {
                val elapsedMs = (nowMs - active.startEpochMs).coerceAtLeast(0L)
                val phase = MetabolicPhase.atElapsedMs(elapsedMs)
                tile.state = Tile.STATE_ACTIVE
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.subtitle = "${Format.compactHmFromMs(elapsedMs)} · ${phase.title}"
                }
            }
            active != null && active.phaseType == SessionKind.EATING.name -> {
                val targetMs = active.startEpochMs + active.targetMinutes * 60_000L
                val remMs = (targetMs - nowMs).coerceAtLeast(0L)
                tile.state = Tile.STATE_INACTIVE
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.subtitle = "${getString(R.string.status_eating)} · ${Format.compactHmFromMs(remMs)}"
                }
            }
            else -> {
                tile.state = Tile.STATE_INACTIVE
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.subtitle = settings.protocol.title
                }
            }
        }
        tile.updateTile()
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    private fun openApp() {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val pi = PendingIntent.getActivity(
                this,
                0,
                intent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            startActivityAndCollapse(pi)
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }

    companion object {
        fun requestRefresh(context: Context) {
            runCatching {
                requestListeningState(context, ComponentName(context, FasilaTileService::class.java))
            }.onFailure { android.util.Log.w("FasilaTile", "tile yenilenemedi", it) }
        }
    }
}

package com.lyldz.fasila

import android.app.Application
import android.content.Context
import com.lyldz.fasila.data.FasilaDatabase
import com.lyldz.fasila.data.SettingsStore
import com.lyldz.fasila.notify.AlertScheduler
import com.lyldz.fasila.notify.Notifier
import com.lyldz.fasila.tile.FasilaTileService
import com.lyldz.fasila.widget.FasilaWidget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class FasilaApp : Application() {

    override fun onCreate() {
        super.onCreate()
        Notifier.ensureChannels(this)
        syncSystemSurfaces(this)
    }

    companion object {
        val appScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

        fun syncSystemSurfaces(context: Context) {
            val appCtx = context.applicationContext
            appScope.launch {
                val settings = SettingsStore(appCtx).current()
                val active = FasilaDatabase.get(appCtx).dao().getActiveSession()
                AlertScheduler.rescheduleAll(appCtx, settings, active)
                Notifier.updateOngoingNotification(appCtx, settings, active)
                FasilaWidget.refreshAll(appCtx)
                FasilaTileService.requestRefresh(appCtx)
            }
        }
    }
}

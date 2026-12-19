package com.lyldz.fasila.widget

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.ActionParameters
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import com.lyldz.fasila.FasilaApp
import com.lyldz.fasila.MainActivity
import com.lyldz.fasila.R
import com.lyldz.fasila.core.ActiveSessionState
import com.lyldz.fasila.core.FastingEngine
import com.lyldz.fasila.core.SessionKind
import com.lyldz.fasila.core.SolarCalculator
import com.lyldz.fasila.data.FasilaDatabase
import com.lyldz.fasila.data.FasilaRepository
import com.lyldz.fasila.data.SessionEntity
import com.lyldz.fasila.data.SettingsStore
import com.lyldz.fasila.ui.Format
import java.time.ZoneId

private val WG_BG = ColorProvider(day = Color(0xFFF6F7FB), night = Color(0xFF0B0E1A))
private val WG_TEXT = ColorProvider(day = Color(0xFF111827), night = Color(0xFFF1F5F9))
private val WG_MUTED = ColorProvider(day = Color(0xFF64748B), night = Color(0xFF94A3B8))
private val WG_COPPER = ColorProvider(day = Color(0xFFC2573C), night = Color(0xFFE07A5F))
private val WG_INDIGO = ColorProvider(day = Color(0xFF4F46E5), night = Color(0xFF818CF8))
private val WG_INDIGO_SOFT = ColorProvider(day = Color(0xFFEEF0FA), night = Color(0xFF1C2340))
private val WG_TRACK = ColorProvider(day = Color(0xFFE2E6F0), night = Color(0xFF222945))
private val WG_ON_ACCENT = ColorProvider(day = Color(0xFFFFFFFF), night = Color(0xFF0B0E1A))

class FasilaWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val appCtx = context.applicationContext
        val settings = SettingsStore(appCtx).current()
        val active = FasilaDatabase.get(appCtx).dao().getActiveSession()
        val nowMs = System.currentTimeMillis()
        val activeState = active?.let {
            ActiveSessionState(
                id = it.id,
                kind = if (it.phaseType == SessionKind.EATING.name) SessionKind.EATING else SessionKind.FASTING,
                protocolId = it.protocolId,
                startEpochMs = it.startEpochMs,
                targetMinutes = it.targetMinutes
            )
        }
        val snap = FastingEngine.snapshot(activeState, settings.protocol, nowMs)
        val isCircadian = settings.protocol.isCircadian
        val nextSolarLabel = if (isCircadian) {
            val zone = ZoneId.systemDefault()
            val sched = SolarCalculator.scheduleAt(
                nowEpochMs = nowMs,
                latitude = settings.latitude,
                longitude = settings.longitude,
                zoneId = zone,
                sunsetOffsetMin = settings.sunsetOffsetMin,
                sunriseOffsetMin = settings.sunriseOffsetMin
            )
            if (sched.isCurrentlyFastingWindow) {
                context.getString(R.string.widget_next_sunrise, Format.timeOnly(sched.windowEndMs, zone))
            } else {
                context.getString(R.string.widget_next_sunset, Format.timeOnly(sched.windowEndMs, zone))
            }
        } else null

        provideContent {
            FasilaWidgetContent(
                context = context,
                onboarded = settings.onboarded,
                protocolTitle = settings.protocol.title,
                isCircadian = isCircadian,
                cityName = settings.cityName,
                nextSolarLabel = nextSolarLabel,
                snap = snap
            )
        }
    }

    companion object {
        suspend fun refreshAll(context: Context) {
            runCatching { FasilaWidget().updateAll(context.applicationContext) }
                .onFailure { android.util.Log.w("FasilaWidget", "widget güncellenemedi", it) }
        }
    }
}

class FasilaWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = FasilaWidget()
}

class ToggleFastWidgetAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val appCtx = context.applicationContext
        val store = SettingsStore(appCtx)
        val settings = store.current()
        if (!settings.onboarded || settings.protocol.isCircadian) return
        val repo = FasilaRepository(FasilaDatabase.get(appCtx).dao(), store)
        val active = repo.getActiveSession()
        if (active != null && active.phaseType == SessionKind.FASTING.name) {
            repo.endActiveFast(System.currentTimeMillis(), null, null, SessionEntity.SOURCE_WIDGET)
        } else {
            repo.startFast(System.currentTimeMillis(), SessionEntity.SOURCE_WIDGET)
        }
        FasilaApp.syncSystemSurfaces(appCtx)
    }
}

@Composable
private fun FasilaWidgetContent(
    context: Context,
    onboarded: Boolean,
    protocolTitle: String,
    isCircadian: Boolean,
    cityName: String,
    nextSolarLabel: String?,
    snap: com.lyldz.fasila.core.ActiveTimerSnapshot
) {
    val openIntent = Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
    }
    val openAction = actionStartActivity(openIntent)

    if (!onboarded) {
        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(WG_BG)
                .cornerRadius(20.dp)
                .padding(14.dp)
                .clickable(openAction),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = context.getString(R.string.app_name),
                style = TextStyle(color = WG_TEXT, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            )
            Spacer(GlanceModifier.height(4.dp))
            Text(
                text = context.getString(R.string.onb_start),
                style = TextStyle(color = WG_COPPER, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            )
        }
        return
    }

    val statusText = when (snap.kind) {
        SessionKind.FASTING -> if (snap.isTargetReached) {
            "${context.getString(R.string.status_target_reached)} · +${Format.compactHmFromMs(snap.overtimeMs)}"
        } else {
            "${context.getString(R.string.status_fasting)} · ${snap.currentPhase?.title ?: ""}"
        }
        SessionKind.EATING -> context.getString(R.string.status_eating)
        null -> if (isCircadian) cityName else context.getString(R.string.status_idle)
    }

    val mainTime = when (snap.kind) {
        SessionKind.FASTING -> Format.compactHmFromMs(snap.elapsedMs)
        SessionKind.EATING -> if (snap.isTargetReached) {
            "+${Format.compactHmFromMs(snap.overtimeMs)}"
        } else {
            Format.compactHmFromMs(snap.remainingMs)
        }
        null -> if (isCircadian) (nextSolarLabel ?: protocolTitle) else protocolTitle
    }

    val barColor = if (snap.kind == SessionKind.EATING) WG_INDIGO else WG_COPPER

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(WG_BG)
            .cornerRadius(20.dp)
            .padding(14.dp)
            .clickable(openAction),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = context.getString(R.string.brand_wordmark),
                style = TextStyle(color = WG_TEXT, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            )
            Spacer(GlanceModifier.defaultWeight())
            Text(
                text = if (isCircadian) cityName else protocolTitle,
                style = TextStyle(color = WG_COPPER, fontSize = 12.sp, fontWeight = FontWeight.Bold),
                maxLines = 1
            )
        }

        Spacer(GlanceModifier.height(6.dp))
        Text(
            text = mainTime,
            style = TextStyle(color = WG_TEXT, fontSize = 22.sp, fontWeight = FontWeight.Bold),
            maxLines = 1
        )
        Text(
            text = statusText,
            style = TextStyle(color = WG_MUTED, fontSize = 12.sp),
            maxLines = 1
        )
        Spacer(GlanceModifier.height(8.dp))
        LinearProgressIndicator(
            progress = snap.progressFraction,
            modifier = GlanceModifier.fillMaxWidth(),
            color = barColor,
            backgroundColor = WG_TRACK
        )
        Spacer(GlanceModifier.height(10.dp))
        if (isCircadian) {
            Text(
                text = nextSolarLabel ?: protocolTitle,
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .background(WG_INDIGO_SOFT)
                    .cornerRadius(16.dp)
                    .padding(vertical = 8.dp)
                    .clickable(openAction),
                style = TextStyle(
                    color = WG_INDIGO,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                ),
                maxLines = 1
            )
        } else {
            val actionLabel = if (snap.kind == SessionKind.FASTING) {
                context.getString(R.string.action_end_fast)
            } else {
                context.getString(R.string.action_start_fast)
            }
            Text(
                text = actionLabel,
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .background(WG_COPPER)
                    .cornerRadius(16.dp)
                    .padding(vertical = 8.dp)
                    .clickable(actionRunCallback<ToggleFastWidgetAction>()),
                style = TextStyle(
                    color = WG_ON_ACCENT,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                ),
                maxLines = 1
            )
        }
    }
}

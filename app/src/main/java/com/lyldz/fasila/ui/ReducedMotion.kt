package com.lyldz.fasila.ui

import android.content.Context
import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver

/** Sistem "animasyonları kaldır" (animator_duration_scale = 0) açıksa true. */
fun readReducedMotion(context: Context): Boolean =
    runCatching {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }.getOrDefault(false)

@Composable
fun rememberReducedMotion(): Boolean {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    var reduced by remember { mutableStateOf(readReducedMotion(context)) }
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) reduced = readReducedMotion(context)
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    return reduced
}

/** Basılıyken hafif küçülme (120 ms, yalnız graphicsLayer). Animasyonlar kapalıysa hareketsiz. */
@Composable
fun Modifier.pressScale(source: InteractionSource, reducedMotion: Boolean = rememberReducedMotion()): Modifier {
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && !reducedMotion) 0.97f else 1f,
        animationSpec = tween(durationMillis = 120),
        label = "press-scale"
    )
    return graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/** Sekme/sayfa açılışında 180 ms'lik tek seferlik opaklık geçişi. */
@Composable
fun Modifier.screenEnter(reducedMotion: Boolean = rememberReducedMotion()): Modifier {
    val alpha = remember { Animatable(if (reducedMotion) 1f else 0f) }
    LaunchedEffect(Unit) { alpha.animateTo(1f, tween(durationMillis = 180)) }
    return graphicsLayer { this.alpha = alpha.value }
}

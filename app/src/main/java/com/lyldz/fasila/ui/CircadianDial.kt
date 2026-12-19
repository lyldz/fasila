package com.lyldz.fasila.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.lyldz.fasila.core.SessionKind
import com.lyldz.fasila.ui.theme.CircadianTokens
import com.lyldz.fasila.ui.theme.LocalCircadian
import com.lyldz.fasila.ui.theme.Oklab
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Dial girdisi. Değerler 1/720 adımlara yuvarlanır ki gereksiz yeniden çizim olmasın.
 *
 * @param sunIsDay Güneş gündüz yayında mı (üst yarım daire), değilse gece yayında (alt yarım daire).
 * @param sunFraction Mevcut yay boyunca 0..1 ilerleme.
 * @param progress İç halka (oruç/yeme) ilerlemesi 0..1.
 */
@Immutable
data class DialModel(
    val sunIsDay: Boolean,
    val sunFraction: Float,
    val progress: Float,
    val kind: SessionKind?
)

private const val SUN_GLOW_DP = 72

private fun DialModel.sunAngleDeg(): Float =
    (if (sunIsDay) 180f else 0f) + 180f * sunFraction.coerceIn(0f, 1f)

/** Dış güneş yayı + iç geri sayım halkası; ortadaki içerik [content] ile verilir. */
@Composable
fun CircadianDial(
    model: DialModel,
    reducedMotion: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val tk = LocalCircadian.current
    BoxWithConstraints(modifier = modifier, contentAlignment = Alignment.Center) {
        val density = LocalDensity.current
        val sizePx = with(density) { maxWidth.toPx() }
        val outerR = sizePx / 2f - with(density) { 14.dp.toPx() }

        Canvas(modifier = Modifier.fillMaxSize()) { drawDial(model, tk, outerR) }

        // Güneş parıltısı: küçük, ayrı katman; yalnızca bu alan nabız atar (pil dostu).
        val rad = Math.toRadians(model.sunAngleDeg().toDouble())
        val sx = sizePx / 2f + (cos(rad) * outerR).toFloat()
        val sy = sizePx / 2f + (sin(rad) * outerR).toFloat()
        val glowPx = with(density) { SUN_GLOW_DP.dp.toPx() }
        SunGlow(
            color = if (model.sunIsDay) tk.sun else tk.textMuted,
            reducedMotion = reducedMotion,
            modifier = Modifier
                .align(Alignment.TopStart)
                .offset { IntOffset((sx - glowPx / 2f).roundToInt(), (sy - glowPx / 2f).roundToInt()) }
                .size(SUN_GLOW_DP.dp)
        )

        content()
    }
}

@Composable
private fun SunGlow(color: Color, reducedMotion: Boolean, modifier: Modifier) {
    val alpha = if (reducedMotion) {
        0.5f
    } else {
        val transition = rememberInfiniteTransition(label = "sun-glow")
        val a by transition.animateFloat(
            initialValue = 0.30f,
            targetValue = 0.70f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 3200, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "sun-glow-alpha"
        )
        a
    }
    Canvas(modifier = modifier) {
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(color.copy(alpha = alpha), Color.Transparent),
                center = center,
                radius = size.minDimension / 2f
            ),
            radius = size.minDimension / 2f,
            center = center
        )
    }
}

private fun DrawScope.drawDial(model: DialModel, tk: CircadianTokens, outerR: Float) {
    val c = Offset(size.width / 2f, size.height / 2f)
    val outStroke = 3.dp.toPx()
    val innerR = outerR * 0.78f
    val inStroke = (size.minDimension * 0.052f).coerceIn(10.dp.toPx(), 16.dp.toPx())

    // --- Dış güneş yayı ---
    val outTopLeft = Offset(c.x - outerR, c.y - outerR)
    val outSize = Size(outerR * 2, outerR * 2)
    // Ufuk çizgisi (çok soluk)
    drawLine(
        color = tk.text.copy(alpha = 0.07f),
        start = Offset(0f, c.y),
        end = Offset(size.width, c.y),
        strokeWidth = 1.dp.toPx()
    )
    // Gece yarısı (alt)
    drawArc(
        color = tk.ember.copy(alpha = 0.28f),
        startAngle = 0f, sweepAngle = 180f, useCenter = false,
        topLeft = outTopLeft, size = outSize,
        style = Stroke(width = outStroke, cap = StrokeCap.Round)
    )
    // Gündüz yayı (üst): Oklab geçişli
    val left = Oklab.lerp(tk.ember, tk.amber, 0.45f)
    val mid = Oklab.lerp(tk.amber, tk.sun, 0.5f)
    val right = Oklab.lerp(tk.ember, tk.amber, 0.1f)
    drawArc(
        brush = Brush.sweepGradient(
            0.0f to left,
            0.5f to left,
            0.625f to Oklab.lerp(left, mid, 0.6f),
            0.75f to mid,
            0.875f to Oklab.lerp(mid, right, 0.6f),
            1.0f to right,
            center = c
        ),
        startAngle = 180f, sweepAngle = 180f, useCenter = false,
        topLeft = outTopLeft, size = outSize,
        style = Stroke(width = outStroke, cap = StrokeCap.Round)
    )
    // Doğuş/batış işaretleri
    val tick = 9.dp.toPx()
    drawLine(tk.ember, Offset(c.x - outerR - tick, c.y), Offset(c.x - outerR + tick, c.y), 2.5.dp.toPx(), StrokeCap.Round)
    drawLine(tk.ember, Offset(c.x + outerR - tick, c.y), Offset(c.x + outerR + tick, c.y), 2.5.dp.toPx(), StrokeCap.Round)

    // --- İç halka ---
    val inTopLeft = Offset(c.x - innerR, c.y - innerR)
    val inSize = Size(innerR * 2, innerR * 2)
    drawArc(
        color = tk.track,
        startAngle = -90f, sweepAngle = 360f, useCenter = false,
        topLeft = inTopLeft, size = inSize,
        style = Stroke(width = inStroke, cap = StrokeCap.Round)
    )
    val p = model.progress.coerceIn(0f, 1f)
    if (model.kind != null && p > 0.002f) {
        val sweep = p * 360f
        val base = if (model.kind == SessionKind.EATING) tk.eat else tk.ember
        val head = if (model.kind == SessionKind.EATING) tk.eat else Oklab.lerp(tk.ember, tk.amber, p)
        val tail = Oklab.lerp(base, tk.bg, 0.65f)
        val arcFrac = (sweep / 360f).coerceIn(0.03f, 1f)
        val steps = 5
        val stops = Array(steps + 2) { i ->
            when {
                i <= steps -> (arcFrac * i / steps) to Oklab.lerp(tail, head, i / steps.toFloat())
                else -> 1.0f to head
            }
        }
        if (p > 0.08f) {
            withTransform({ rotate(degrees = -90f, pivot = c) }) {
                drawArc(
                    color = head.copy(alpha = 0.10f + 0.12f * p),
                    startAngle = 0f, sweepAngle = sweep, useCenter = false,
                    topLeft = inTopLeft, size = inSize,
                    style = Stroke(width = inStroke * 1.6f, cap = StrokeCap.Round)
                )
            }
        }
        withTransform({ rotate(degrees = -90f, pivot = c) }) {
            drawArc(
                brush = Brush.sweepGradient(*stops, center = c),
                startAngle = 0f, sweepAngle = sweep, useCenter = false,
                topLeft = inTopLeft, size = inSize,
                style = Stroke(width = inStroke, cap = StrokeCap.Round)
            )
        }
        val tipRad = Math.toRadians((-90f + sweep).toDouble())
        drawCircle(
            color = tk.text.copy(alpha = 0.85f),
            radius = inStroke * 0.34f,
            center = Offset(c.x + (cos(tipRad) * innerR).toFloat(), c.y + (sin(tipRad) * innerR).toFloat())
        )
    }

    // --- Güneş noktası (parıltı ayrı katmanda) ---
    val rad = Math.toRadians(model.sunAngleDeg().toDouble())
    val sun = Offset(c.x + (cos(rad) * outerR).toFloat(), c.y + (sin(rad) * outerR).toFloat())
    val dot = if (model.sunIsDay) tk.sun else tk.textMuted
    drawCircle(tk.bg, radius = 8.dp.toPx(), center = sun)
    drawCircle(dot, radius = 6.dp.toPx(), center = sun)
}

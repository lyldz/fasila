package com.lyldz.fasila.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.lyldz.fasila.core.SessionKind
import com.lyldz.fasila.ui.theme.CircadianTokens
import com.lyldz.fasila.ui.theme.LocalCircadian
import kotlin.math.cos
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

private fun DialModel.sunAngleDeg(): Float =
    (if (sunIsDay) 180f else 0f) + 180f * sunFraction.coerceIn(0f, 1f)

/** Dış güneş yayı + iç geri sayım halkası; ortadaki içerik [content] ile verilir. */
@Composable
fun CircadianDial(
    model: DialModel,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val tk = LocalCircadian.current
    BoxWithConstraints(modifier = modifier, contentAlignment = Alignment.Center) {
        val density = LocalDensity.current
        val sizePx = with(density) { maxWidth.toPx() }
        val outerR = sizePx / 2f - with(density) { 14.dp.toPx() }

        Canvas(modifier = Modifier.fillMaxSize()) { drawDial(model, tk, outerR) }

        content()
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
    // Gündüz yayı (üst)
    drawArc(
        color = tk.amber,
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
        // Düz tek renk: oruçta Kor, yeme penceresinde sakin yeşil.
        drawArc(
            color = if (model.kind == SessionKind.EATING) tk.eat else tk.ember,
            startAngle = -90f, sweepAngle = p * 360f, useCenter = false,
            topLeft = inTopLeft, size = inSize,
            style = Stroke(width = inStroke, cap = StrokeCap.Round)
        )
    }

    // --- Güneş noktası ---
    val rad = Math.toRadians(model.sunAngleDeg().toDouble())
    val sun = Offset(c.x + (cos(rad) * outerR).toFloat(), c.y + (sin(rad) * outerR).toFloat())
    val dot = if (model.sunIsDay) tk.sun else tk.textMuted
    drawCircle(tk.bg, radius = 8.dp.toPx(), center = sun)
    drawCircle(dot, radius = 6.dp.toPx(), center = sun)
}

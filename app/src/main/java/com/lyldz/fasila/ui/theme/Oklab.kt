package com.lyldz.fasila.ui.theme

import androidx.compose.ui.graphics.Color
import kotlin.math.cbrt
import kotlin.math.pow

/** Oklab renk uzayında geçiş: sRGB lerp'e göre koyu/çamurlu ara tonlar üretmez. */
object Oklab {

    private fun toLinear(c: Float): Double {
        val v = c.toDouble()
        return if (v <= 0.04045) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)
    }

    private fun fromLinear(c: Double): Float {
        val v = c.coerceIn(0.0, 1.0)
        return (if (v <= 0.0031308) v * 12.92 else 1.055 * v.pow(1.0 / 2.4) - 0.055).toFloat()
    }

    private data class Lab(val l: Double, val a: Double, val b: Double)

    private fun toLab(c: Color): Lab {
        val r = toLinear(c.red)
        val g = toLinear(c.green)
        val b = toLinear(c.blue)
        val l = cbrt(0.4122214708 * r + 0.5363325363 * g + 0.0514459929 * b)
        val m = cbrt(0.2119034982 * r + 0.6806995451 * g + 0.1073969566 * b)
        val s = cbrt(0.0883024619 * r + 0.2817188376 * g + 0.6299787005 * b)
        return Lab(
            0.2104542553 * l + 0.7936177850 * m - 0.0040720468 * s,
            1.9779984951 * l - 2.4285922050 * m + 0.4505937099 * s,
            0.0259040371 * l + 0.7827717662 * m - 0.8086757660 * s
        )
    }

    private fun fromLab(lab: Lab, alpha: Float): Color {
        val l = (lab.l + 0.3963377774 * lab.a + 0.2158037573 * lab.b).let { it * it * it }
        val m = (lab.l - 0.1055613458 * lab.a - 0.0638541728 * lab.b).let { it * it * it }
        val s = (lab.l - 0.0894841775 * lab.a - 1.2914855480 * lab.b).let { it * it * it }
        val r = 4.0767416621 * l - 3.3077115913 * m + 0.2309699292 * s
        val g = -1.2684380046 * l + 2.6097574011 * m - 0.3413193965 * s
        val b = -0.0041960863 * l - 0.7034186147 * m + 1.7076147010 * s
        return Color(fromLinear(r), fromLinear(g), fromLinear(b), alpha)
    }

    fun lerp(start: Color, stop: Color, fraction: Float): Color {
        val t = fraction.coerceIn(0f, 1f)
        if (t <= 0f) return start
        if (t >= 1f) return stop
        val a = toLab(start)
        val b = toLab(stop)
        val lab = Lab(
            a.l + (b.l - a.l) * t,
            a.a + (b.a - a.a) * t,
            a.b + (b.b - a.b) * t
        )
        return fromLab(lab, start.alpha + (stop.alpha - start.alpha) * t)
    }

    /** Birden çok durak arasında Oklab ile örnekle (t: 0..1). */
    fun ramp(stops: List<Color>, t: Float): Color {
        if (stops.size == 1) return stops[0]
        val x = t.coerceIn(0f, 1f) * (stops.size - 1)
        val i = x.toInt().coerceAtMost(stops.size - 2)
        return lerp(stops[i], stops[i + 1], x - i)
    }
}

package com.lyldz.fasila.core

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** OLED yanma (burn-in) koruması: içeriği dakikada bir birkaç dp kaydırır; animasyon değildir. */
object BurnIn {
    const val MAX_SHIFT_DP = 4

    fun offsetDp(nowEpochMs: Long): Pair<Int, Int> {
        val minute = nowEpochMs / 60_000L
        val x = (MAX_SHIFT_DP * sin(2 * PI * (minute % 37) / 37.0)).roundToInt()
        val y = (MAX_SHIFT_DP * cos(2 * PI * (minute % 53) / 53.0)).roundToInt()
        return x to y
    }
}

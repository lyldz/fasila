package com.lyldz.fasila.core

/**
 * Kilit ekranı canlı bildirimi (Android 16 ProgressStyle) için parça hesabı. Saf Kotlin: birim testlenebilir.
 *
 * Birim: dakika. Parçalar protokol hedefine göre dinamiktir:
 *  - Oruç: erken açlık (0-4 sa) / yağ yakımı (4-12 sa) / derin (12 sa - hedef); hedef kısaysa boş parçalar atılır.
 *  - Yeme penceresi: hedef üç eşit parça.
 */
data class LiveSegments(val lengths: List<Int>, val progress: Int) {
    val total: Int get() = lengths.sum()
}

object LiveProgress {
    private const val EARLY_END_MIN = 4 * 60
    private const val FAT_BURN_END_MIN = 12 * 60

    fun compute(isFasting: Boolean, targetMinutes: Int, elapsedMs: Long): LiveSegments {
        val total = targetMinutes.coerceAtLeast(1)
        val lengths: List<Int> = if (isFasting) {
            val b1 = minOf(EARLY_END_MIN, total)
            val b2 = minOf(FAT_BURN_END_MIN, total)
            listOf(b1, b2 - b1, total - b2).filter { it > 0 }
        } else {
            val third = total / 3
            if (third == 0) listOf(total) else listOf(third, third, total - 2 * third)
        }
        val elapsedMin = (elapsedMs.coerceAtLeast(0L) / 60_000L).toInt()
        return LiveSegments(lengths, elapsedMin.coerceIn(0, total))
    }
}

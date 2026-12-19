package com.lyldz.fasila.core

/**
 * Sayaç zamanlama yardımcıları (saf fonksiyonlar, test edilebilir).
 *
 * Gerçek zaman kaynağı her zaman epoch (`System.currentTimeMillis()`) ve veritabanındaki
 * `startEpochMs`'dir; böylece süreç öldürülse veya cihaz yeniden başlasa bile süre doğru çıkar.
 * Duvar saati elle/ağdan değişirse `elapsedRealtime` ile karşılaştırarak yakalanır.
 */
object TimeEngine {

    /** Bir sonraki saniye sınırına kalan süre; saniye atlamasını önler. En az 20 ms. */
    fun delayToNextSecond(nowMs: Long): Long = (1_000L - Math.floorMod(nowMs, 1_000L)).coerceAtLeast(20L)

    /** Bir sonraki dakika sınırına kalan süre. */
    fun delayToNextMinute(nowMs: Long): Long = (60_000L - Math.floorMod(nowMs, 60_000L)).coerceAtLeast(20L)

    /**
     * Duvar saati sıçraması (ms). Pozitif = saat ileri alındı, negatif = geri.
     * Eşik altında 0 döner.
     */
    fun wallClockJumpMs(
        prevWallMs: Long,
        prevElapsedRealtimeMs: Long,
        wallMs: Long,
        elapsedRealtimeMs: Long,
        thresholdMs: Long = 5_000L
    ): Long {
        val wallDelta = wallMs - prevWallMs
        val monoDelta = elapsedRealtimeMs - prevElapsedRealtimeMs
        val drift = wallDelta - monoDelta
        return if (kotlin.math.abs(drift) >= thresholdMs) drift else 0L
    }
}

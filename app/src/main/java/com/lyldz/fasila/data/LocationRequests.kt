package com.lyldz.fasila.data

import java.util.concurrent.atomic.AtomicLong

/**
 * Otomatik ve açık GPS istekleri ile manuel konum seçimi için ortak sıra numarası (generation).
 * Her yeni istek [begin] ile numara alır; manuel seçim/kurulum bitişi [invalidate] ile bekleyen herkesi eskitir.
 * Sonuç yazılırken [commit] numara hâlâ güncel mi diye bakar; ters sırada dönen ya da seçimden sonra gelen sonuç atılır.
 */
object LocationRequests {
    private val generation = AtomicLong()

    fun begin(): Long = generation.incrementAndGet()

    /** Bekleyen tüm GPS isteklerini ve izin dönüşlerini geçersiz kılar. */
    fun invalidate() {
        generation.incrementAndGet()
    }

    fun isCurrent(token: Long): Boolean = generation.get() == token

    /** Token güncelse [next] sonucunu, değilse [current] değerini döndürür. */
    inline fun <T> commit(token: Long, current: T, next: () -> T): T =
        if (isCurrent(token)) next() else current
}

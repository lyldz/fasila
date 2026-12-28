package com.lyldz.fasila.data

/**
 * Otomatik ve açık GPS istekleri ile manuel konum seçimi için ortak sıra numarası (generation).
 * Her yeni istek numara alır; manuel seçim/kurulum bitişi [invalidate] ile bekleyen herkesi eskitir.
 * Sonuç yazılırken [commit] numara hâlâ güncel mi diye bakar; ters sırada dönen ya da seçimden sonra
 * gelen sonuç atılır.
 *
 * Açık kullanıcı GPS isteği sürerken arka plan [beginAuto] isteği başlatılmaz; böylece otomatik
 * yenileme kullanıcının havadaki açık isteğini sessizce iptal edemez. Açık istek başlatmak veya
 * manuel seçim yapmak bekleyen otomatik istekleri yine geçersiz kılar.
 */
object LocationRequests {
    private val lock = Any()
    private var generation = 0L
    private var activeExplicitToken = 0L

    /** Geriye uyumlu genel amaçlı istek başlatıcı (izin dönüşü vb.). */
    fun begin(): Long = synchronized(lock) {
        generation += 1
        generation
    }

    /** Kullanıcının açık GPS isteği: bekleyen otomatik istekleri geçersiz kılar. */
    fun beginExplicit(): Long = synchronized(lock) {
        generation += 1
        activeExplicitToken = generation
        generation
    }

    /** Arka plan oto-GPS isteği; açık kullanıcı isteği aktifken başlatılmaz ve null döner. */
    fun beginAuto(): Long? = synchronized(lock) {
        if (activeExplicitToken != 0L && activeExplicitToken == generation) {
            null
        } else {
            generation += 1
            generation
        }
    }

    /** Açık isteğin başarı/başarısızlık/iptal sonrası aktif işaretini temizler. */
    fun finishExplicit(token: Long) {
        synchronized(lock) {
            if (activeExplicitToken == token) activeExplicitToken = 0L
        }
    }

    /** Bekleyen tüm GPS isteklerini ve izin dönüşlerini geçersiz kılar. */
    fun invalidate() {
        synchronized(lock) {
            generation += 1
            activeExplicitToken = 0L
        }
    }

    fun isCurrent(token: Long): Boolean = synchronized(lock) { generation == token }

    /** Token güncelse [next] sonucunu, değilse [current] değerini döndürür. */
    inline fun <T> commit(token: Long, current: T, next: () -> T): T =
        if (isCurrent(token)) next() else current
}

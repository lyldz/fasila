package com.lyldz.fasila.ui

import android.content.Intent
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Bildirim eylemi ve derin bağlantıdan gelen "Fazlar ve Geçmiş çekmecesini aç" isteği.
 * Uygulama açıksa MainActivity.onNewIntent, kapalıysa onCreate buraya yazar; HomeScreen tüketir.
 */
object HomeIntents {
    const val EXTRA_OPEN_PHASES = "com.lyldz.fasila.EXTRA_OPEN_PHASES"
    const val DEEP_LINK_SCHEME = "fasila"
    const val DEEP_LINK_PHASES_HOST = "phases"

    val openPhases = MutableStateFlow(false)

    fun isOpenPhasesIntent(intent: Intent?): Boolean {
        if (intent == null) return false
        if (intent.getBooleanExtra(EXTRA_OPEN_PHASES, false)) return true
        val data = intent.data
        return data != null && data.scheme == DEEP_LINK_SCHEME && data.host == DEEP_LINK_PHASES_HOST
    }

    /** true dönerse istek kaydedildi ve çekmece açılacak. */
    fun handle(intent: Intent?): Boolean {
        val open = isOpenPhasesIntent(intent)
        if (open) openPhases.value = true
        return open
    }
}

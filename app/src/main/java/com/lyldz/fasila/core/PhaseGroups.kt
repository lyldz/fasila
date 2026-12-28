package com.lyldz.fasila.core

/**
 * Arayüzdeki 3'lü görsel evre gruplaması. Alarm/bildirim tarafındaki 6'lı [MetabolicPhase]
 * kodu AYNEN kalır; bu yalnızca ekranda gösterim içindir (saatler sabit: 4 ve 12).
 */
enum class PhaseGroup(
    val title: String,
    val hint: String,
    val startHour: Int,
    val baseEndHour: Int
) {
    EARLY("Sindirim", "Son öğünün sindirimi", 0, 4),
    FAT_BURN("Kan Şekeri Dengesi", "Glikojen dengeleniyor", 4, 12),
    DEEP("Derinleşen Açlık", "Yağ yakımı ve otofaji", 12, 16);

    companion object {
        fun atElapsedMs(elapsedMs: Long): PhaseGroup {
            val hours = elapsedMs.coerceAtLeast(0L) / 3_600_000.0
            return entries.lastOrNull { hours >= it.startHour } ?: EARLY
        }

        /** Çubuğun toplam saati: en az 16, hedef daha uzunsa hedef (yukarı yuvarlanır). */
        fun spanHours(targetMinutes: Int): Int =
            maxOf(16, (targetMinutes + 59) / 60)

        /** Grubun bitiş saati; son grup çubuğun sonuna kadar uzar. */
        fun endHour(group: PhaseGroup, targetMinutes: Int): Int =
            if (group == DEEP) spanHours(targetMinutes) else group.baseEndHour
    }
}

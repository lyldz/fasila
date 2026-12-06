package com.lyldz.fasila.core

enum class FastingProtocol(
    val id: String,
    val title: String,
    val subtitle: String,
    val defaultFastHours: Int,
    val defaultEatHours: Int,
    val isCircadian: Boolean = false
) {
    P12_12("12:12", "12:12", "Başlangıç · 12 saat oruç / 12 saat yeme", 12, 12),
    P14_10("14:10", "14:10", "Dengeli · 14 saat oruç / 10 saat yeme", 14, 10),
    P16_8("16:8", "16:8", "Klasik · 16 saat oruç / 8 saat yeme", 16, 8),
    P18_6("18:6", "18:6", "Orta ileri · 18 saat oruç / 6 saat yeme", 18, 6),
    P20_4("20:4", "20:4", "Savaşçı · 20 saat oruç / 4 saat yeme", 20, 4),
    OMAD("OMAD", "OMAD (23:1)", "Tek öğün · 23 saat oruç / 1 saat yeme", 23, 1),
    P36("36s", "36 Saat", "Tam gün uzatılmış · 36 saat oruç", 36, 12),
    P5_2("5:2", "5:2 (24s)", "Haftada 2 gün · 24 saat oruç penceresi", 24, 24),
    CIRCADIAN(
        id = "CIRCADIAN",
        title = "Sirkadiyen",
        subtitle = "Gün batımında başlar, gün doğumunda biter",
        defaultFastHours = 12,
        defaultEatHours = 12,
        isCircadian = true
    ),
    CUSTOM("CUSTOM", "Özel", "Kendi oruç ve yeme saatlerinizi belirleyin", 16, 8);

    companion object {
        fun fromId(id: String?): FastingProtocol =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: P16_8
    }
}

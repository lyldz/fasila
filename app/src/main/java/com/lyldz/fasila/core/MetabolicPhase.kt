package com.lyldz.fasila.core

enum class MetabolicPhase(
    val index: Int,
    val startHour: Int,
    val endHour: Int?,
    val title: String,
    val shortLabel: String,
    val summary: String
) {
    DIGESTION(
        index = 1,
        startHour = 0,
        endHour = 4,
        title = "Sindirim",
        shortLabel = "0–4s",
        summary = "Son öğünün sindirilmesi ve kan şekerinin yükselişten normale dönüş süreci."
    ),
    BLOOD_SUGAR_BALANCE(
        index = 2,
        startHour = 4,
        endHour = 12,
        title = "Kan Şekeri Dengesi",
        shortLabel = "4–12s",
        summary = "İnsülin düzeyi düşmeye başlar; vücut glikojen depolarını dengeli biçimde kullanır."
    ),
    FAT_BURNING(
        index = 3,
        startHour = 12,
        endHour = 16,
        title = "Yağ Yakımı",
        shortLabel = "12–16s",
        summary = "Glikojen azaldıkça enerji ihtiyacı yağ asitlerinden karşılanmaya başlar."
    ),
    MILD_KETOSIS(
        index = 4,
        startHour = 16,
        endHour = 18,
        title = "Hafif Ketozis",
        shortLabel = "16–18s",
        summary = "Yağ yakımı hızlanır ve karaciğerde hafif keton üretimi belirginleşir."
    ),
    AUTOPHAGY_START(
        index = 5,
        startHour = 18,
        endHour = 24,
        title = "Otofaji Başlangıcı",
        shortLabel = "18–24s",
        summary = "Hücresel temizlik ve yıpranmış bileşenlerin geri dönüşüm sinyalleri artar."
    ),
    DEEP_RENEWAL(
        index = 6,
        startHour = 24,
        endHour = null,
        title = "Derin Yenilenme",
        shortLabel = "24s+",
        summary = "Uzun süreli açlıkta insülin minimumdadır; hücresel onarım ve keton kullanımı sürer."
    );

    companion object {
        fun atElapsedMs(elapsedMs: Long): MetabolicPhase {
            val safeMs = elapsedMs.coerceAtLeast(0L)
            val hours = safeMs / 3_600_000.0
            return entries.lastOrNull { hours >= it.startHour } ?: DIGESTION
        }

        fun nextPhaseAfter(current: MetabolicPhase): MetabolicPhase? =
            entries.getOrNull(current.ordinal + 1)

        fun msUntilNextPhase(elapsedMs: Long): Long? {
            val current = atElapsedMs(elapsedMs)
            val next = nextPhaseAfter(current) ?: return null
            val nextStartMs = next.startHour * 3_600_000L
            return (nextStartMs - elapsedMs).coerceAtLeast(0L)
        }
    }
}

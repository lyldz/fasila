package com.lyldz.fasila.core

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToLong
import kotlin.math.sin
import kotlin.math.tan

data class SolarTimes(
    val date: LocalDate,
    val sunriseEpochMs: Long,
    val sunsetEpochMs: Long,
    val isPolarFallback: Boolean = false
)

data class CircadianSchedule(
    val isCurrentlyFastingWindow: Boolean,
    val windowStartMs: Long,
    val windowEndMs: Long,
    val todaySunriseMs: Long,
    val todaySunsetMs: Long
)

/** [startEpochMs, endEpochMs] aralığındaki tek bir gece orucu penceresi (gün batımı -> ertesi gün doğuşu). */
data class FastingWindow(
    val startEpochMs: Long,
    val endEpochMs: Long
)

enum class TwilightKind(val zenithDeg: Double) {
    CIVIL(96.0),
    NAUTICAL(102.0),
    ASTRONOMICAL(108.0)
}

data class TwilightTimes(
    val date: LocalDate,
    val kind: TwilightKind,
    val dawnEpochMs: Long?,
    val duskEpochMs: Long?
)

/**
 * NOAA güneş konumu formülleriyle tamamen çevrimdışı gün doğumu / gün batımı hesaplayıcı.
 */
object SolarCalculator {

    private const val ZENITH_DEG = 90.833 // Resmi atmosferik kırılma + güneş yarıçapı
    private const val MIN_WINDOW_MS = 60_000L

    fun calculate(
        date: LocalDate,
        latitude: Double,
        longitude: Double,
        zoneId: ZoneId
    ): SolarTimes {
        val lat = latitude.coerceIn(-89.9, 89.9)
        val lon = longitude.coerceIn(-180.0, 180.0)
        if (!lat.isFinite() || !lon.isFinite()) {
            return fallbackSolarTimes(date, zoneId)
        }

        // Yerel gün değişiminde ve saat dilimi/boylam uyumsuzluklarında gün batımı ile gün doğumu
        // farklı UTC günlerine düşebilir. Aynı UTC gününe ait (güneş öğlesi çifti) olayları
        // birlikte değerlendirip yerel öğle günü [date] olan çifti seç. Böylece olayların biri
        // düşerken diğeri fallback'e karışmaz ve gün batımı yapay olarak ertesi güne taşınmaz.
        for (offset in listOf(0L, -1L, 1L, -2L, 2L)) {
            val utcDate = date.plusDays(offset)
            val sr = computeEventMs(utcDate, lat, lon, isSunrise = true) ?: continue
            val ss = computeEventMs(utcDate, lat, lon, isSunrise = false) ?: continue
            if (ss <= sr) continue
            val midpoint = sr + (ss - sr) / 2L
            val solarLocalDate = Instant.ofEpochMilli(midpoint).atZone(zoneId).toLocalDate()
            if (solarLocalDate == date) {
                return SolarTimes(
                    date = date,
                    sunriseEpochMs = sr,
                    sunsetEpochMs = ss,
                    isPolarFallback = false
                )
            }
        }

        // Kutup günü/gecesi veya olağan dışı koordinat: yerel öğleye göre simetrik 06:00-18:00.
        return fallbackSolarTimes(date, zoneId)
    }

    private fun fallbackSolarTimes(date: LocalDate, zoneId: ZoneId): SolarTimes {
        val noonFallback = date.atTime(12, 0).atZone(zoneId).toInstant().toEpochMilli()
        return SolarTimes(
            date = date,
            sunriseEpochMs = noonFallback - 6 * 3_600_000L,
            sunsetEpochMs = noonFallback + 6 * 3_600_000L,
            isPolarFallback = true
        )
    }

    /**
     * Verilen an için aktif/sıradaki sirkadiyen oruç veya yeme penceresini hesaplar.
     * Varsayılan kural: Gün batımı -> ertesi gün doğumu oruç; gün doğumu -> gün batımı yeme penceresi.
     */
    fun scheduleAt(
        nowEpochMs: Long,
        latitude: Double,
        longitude: Double,
        zoneId: ZoneId,
        sunsetOffsetMin: Int = 0,
        sunriseOffsetMin: Int = 0
    ): CircadianSchedule {
        val today = Instant.ofEpochMilli(nowEpochMs).atZone(zoneId).toLocalDate()
        val sunsetOffMs = sunsetOffsetMin.coerceIn(-120, 120) * 60_000L
        val sunriseOffMs = sunriseOffsetMin.coerceIn(-120, 120) * 60_000L

        val todaySolar = calculate(today, latitude, longitude, zoneId)
        val todaySunrise = todaySolar.sunriseEpochMs + sunriseOffMs
        val todaySunset = todaySolar.sunsetEpochMs + sunsetOffMs

        // Gün doğumu -> gün batımı (yeme) ve gün batımı -> ertesi gün doğuşu (oruç) sınırlarını
        // kronolojik, en az 1 dakika aralıklı bir zincir olarak kur. Ofsetler veya sub-polar kısa
        // gece/gündüz pencereleri sınırları ters çevirse bile pencere now'u içerir ve start <= now.
        val boundaries = ArrayList<Pair<Long, Boolean>>(16)
        var previous: Long? = null
        for (offset in -3L..3L) {
            val solar = if (offset == 0L) todaySolar else calculate(today.plusDays(offset), latitude, longitude, zoneId)
            val rawSunrise = solar.sunriseEpochMs + sunriseOffMs
            val rawSunset = solar.sunsetEpochMs + sunsetOffMs
            val sunriseBoundary = if (previous == null) rawSunrise
            else maxOf(rawSunrise, previous + MIN_WINDOW_MS)
            val sunsetBoundary = maxOf(rawSunset, sunriseBoundary + MIN_WINDOW_MS)
            boundaries.add(sunriseBoundary to false)
            boundaries.add(sunsetBoundary to true)
            previous = sunsetBoundary
        }

        var index = -1
        for (i in boundaries.indices) {
            if (boundaries[i].first <= nowEpochMs) index = i else break
        }

        val startMs: Long
        val endMs: Long
        val fasting: Boolean
        when {
            index < 0 -> {
                val first = boundaries.first().first
                startMs = minOf(first - MIN_WINDOW_MS, nowEpochMs - MIN_WINDOW_MS)
                endMs = first
                fasting = !boundaries.first().second
            }
            index == boundaries.lastIndex -> {
                val last = boundaries.last()
                startMs = minOf(last.first, nowEpochMs)
                endMs = maxOf(last.first + MIN_WINDOW_MS, nowEpochMs + MIN_WINDOW_MS)
                fasting = last.second
            }
            else -> {
                startMs = boundaries[index].first
                endMs = boundaries[index + 1].first
                fasting = boundaries[index].second
            }
        }

        return CircadianSchedule(
            isCurrentlyFastingWindow = fasting,
            windowStartMs = startMs,
            windowEndMs = endMs,
            todaySunriseMs = todaySunrise,
            todaySunsetMs = todaySunset
        )
    }

    /**
     * Bir oruç oturumu başladığında hedef bitiş anını verir. [scheduleAt] ile aynı ham güneş
     * penceresini kullanır: başlangıç oruç penceresindeyse o pencerenin bitişi; yeme
     * penceresindeyse sıradaki gece penceresinin bitişi (ertesi gün doğuşu + ofset).
     * Yapay 8 saat tabanı yoktur; yalnızca pencerenin en az 1 dakika olması garanti edilir.
     */
    fun nextFastingTargetMs(
        startEpochMs: Long,
        latitude: Double,
        longitude: Double,
        zoneId: ZoneId,
        sunriseOffsetMin: Int = 0,
        sunsetOffsetMin: Int = 0
    ): Long {
        val schedule = scheduleAt(
            nowEpochMs = startEpochMs,
            latitude = latitude,
            longitude = longitude,
            zoneId = zoneId,
            sunsetOffsetMin = sunsetOffsetMin,
            sunriseOffsetMin = sunriseOffsetMin
        )
        if (schedule.isCurrentlyFastingWindow) return schedule.windowEndMs
        var cursor = schedule.windowEndMs
        repeat(3) {
            val next = scheduleAt(
                nowEpochMs = cursor + 1L,
                latitude = latitude,
                longitude = longitude,
                zoneId = zoneId,
                sunsetOffsetMin = sunsetOffsetMin,
                sunriseOffsetMin = sunriseOffsetMin
            )
            if (next.isCurrentlyFastingWindow) return next.windowEndMs
            cursor = next.windowEndMs
        }
        return cursor
    }

    /**
     * Bir yeme penceresi başladığında hedef bitiş anını verir. [scheduleAt] ile aynı ham güneş
     * penceresini kullanır: başlangıç yeme penceresindeyse o pencerenin bitişi; oruç
     * penceresindeyse sıradaki yeme penceresinin bitişi (gün batımı + ofset).
     * Yapay 6 saat tabanı yoktur; yalnızca pencerenin en az 1 dakika olması garanti edilir.
     */
    fun nextEatingTargetMs(
        startEpochMs: Long,
        latitude: Double,
        longitude: Double,
        zoneId: ZoneId,
        sunsetOffsetMin: Int = 0,
        sunriseOffsetMin: Int = 0
    ): Long {
        val schedule = scheduleAt(
            nowEpochMs = startEpochMs,
            latitude = latitude,
            longitude = longitude,
            zoneId = zoneId,
            sunsetOffsetMin = sunsetOffsetMin,
            sunriseOffsetMin = sunriseOffsetMin
        )
        if (!schedule.isCurrentlyFastingWindow) return schedule.windowEndMs
        var cursor = schedule.windowEndMs
        repeat(3) {
            val next = scheduleAt(
                nowEpochMs = cursor + 1L,
                latitude = latitude,
                longitude = longitude,
                zoneId = zoneId,
                sunsetOffsetMin = sunsetOffsetMin,
                sunriseOffsetMin = sunriseOffsetMin
            )
            if (!next.isCurrentlyFastingWindow) return next.windowEndMs
            cursor = next.windowEndMs
        }
        return cursor
    }

    /**
     * [fromMs, toMs] aralığında tamamen kalan gece orucu pencereleri ([gün batımı D, gün doğuşu D+1]).
     * `fromMs <= başlangıç` ve `bitiş <= toMs` koşullarını sağlar; kronolojiktir. Gecikmiş
     * sirkadiyen geçişlerde yalnızca son 7 gün ve en fazla [maxWindows] pencere döndürülür.
     */
    fun fastingWindowsBetween(
        fromMs: Long,
        toMs: Long,
        latitude: Double,
        longitude: Double,
        zoneId: ZoneId,
        sunsetOffsetMin: Int = 0,
        sunriseOffsetMin: Int = 0,
        maxWindows: Int = 8
    ): List<FastingWindow> {
        if (toMs <= fromMs || maxWindows <= 0) return emptyList()
        val sunsetOffMs = sunsetOffsetMin.coerceIn(-120, 120) * 60_000L
        val sunriseOffMs = sunriseOffsetMin.coerceIn(-120, 120) * 60_000L
        val sevenDaysMs = 7L * 86_400_000L
        val earliestStart = maxOf(fromMs, toMs - sevenDaysMs)
        val firstDate = Instant.ofEpochMilli(earliestStart).atZone(zoneId).toLocalDate().minusDays(1)
        val lastDate = Instant.ofEpochMilli(toMs).atZone(zoneId).toLocalDate()
        val windows = mutableListOf<FastingWindow>()
        var date = firstDate
        while (!date.isAfter(lastDate)) {
            val sunset = calculate(date, latitude, longitude, zoneId).sunsetEpochMs + sunsetOffMs
            val nextSunrise = calculate(date.plusDays(1), latitude, longitude, zoneId).sunriseEpochMs + sunriseOffMs
            val start = sunset
            val end = nextSunrise.coerceAtLeast(start + 60_000L)
            if (start >= fromMs && start >= earliestStart && end <= toMs) {
                windows.add(FastingWindow(start, end))
            }
            date = date.plusDays(1)
        }
        return windows.sortedBy { it.startEpochMs }.takeLast(maxWindows)
    }

    private data class SunPos(val declRad: Double, val eqOfTimeMin: Double)

    /** NOAA: Julian günü için güneşin eğimi (rad) ve zaman denklemi (dakika). */
    private fun sunPosition(jd: Double): SunPos {
        val jc = (jd - 2451545.0) / 36525.0

        val geomMeanLong = normalizeDeg(280.46646 + jc * (36000.76983 + jc * 0.0003032))
        val geomMeanAnom = 357.52911 + jc * (35999.05029 - 0.0001537 * jc)
        val eccent = 0.016708634 - jc * (0.000042037 + 0.0000001267 * jc)

        val mRad = Math.toRadians(geomMeanAnom)
        val eqCtr = sin(mRad) * (1.914602 - jc * (0.004817 + 0.000014 * jc)) +
            sin(2.0 * mRad) * (0.019993 - 0.000101 * jc) +
            sin(3.0 * mRad) * 0.000289

        val sunTrueLong = geomMeanLong + eqCtr
        val omega = 125.04 - 1934.136 * jc
        val sunAppLong = sunTrueLong - 0.00569 - 0.00478 * sin(Math.toRadians(omega))

        val meanObliq = 23.0 + (26.0 + (21.448 - jc * (46.8150 + jc * (0.00059 - jc * 0.001813))) / 60.0) / 60.0
        val obliqCorr = meanObliq + 0.00256 * cos(Math.toRadians(omega))
        val declinRad = kotlin.math.asin(sin(Math.toRadians(obliqCorr)) * sin(Math.toRadians(sunAppLong)))

        val y = tan(Math.toRadians(obliqCorr / 2.0)).pow(2)
        val l0Rad = Math.toRadians(geomMeanLong)
        val eqOfTime = 4.0 * Math.toDegrees(
            y * sin(2.0 * l0Rad) -
                2.0 * eccent * sin(mRad) +
                4.0 * eccent * y * sin(mRad) * cos(2.0 * l0Rad) -
                0.5 * y * y * sin(4.0 * l0Rad) -
                1.25 * eccent * eccent * sin(2.0 * mRad)
        )
        return SunPos(declinRad, eqOfTime)
    }

    private fun computeEventMs(
        utcDate: LocalDate,
        lat: Double,
        lon: Double,
        isSunrise: Boolean,
        zenithDeg: Double = ZENITH_DEG
    ): Long? {
        val jd0 = utcDate.toEpochDay() + 2440587.5
        var utcMinutes = if (isSunrise) 360.0 - 4.0 * lon else 1080.0 - 4.0 * lon

        repeat(2) {
            val pos = sunPosition(jd0 + utcMinutes / 1440.0)
            val latRad = Math.toRadians(lat)
            val cosHa = (cos(Math.toRadians(zenithDeg)) / (cos(latRad) * cos(pos.declRad))) -
                tan(latRad) * tan(pos.declRad)

            if (cosHa > 1.0 || cosHa < -1.0 || cosHa.isNaN()) {
                return null
            }

            val haDeg = Math.toDegrees(acos(cosHa))
            val solarNoonMin = 720.0 - 4.0 * lon - pos.eqOfTimeMin
            utcMinutes = if (isSunrise) solarNoonMin - 4.0 * haDeg else solarNoonMin + 4.0 * haDeg
        }

        val utcMidnightMs = utcDate.toEpochDay() * 86_400_000L
        return utcMidnightMs + (utcMinutes * 60_000.0).roundToLong()
    }

    private fun computeSolarNoonMs(utcDate: LocalDate, lon: Double): Long {
        val jd0 = utcDate.toEpochDay() + 2440587.5
        var utcMinutes = 720.0 - 4.0 * lon
        repeat(2) {
            val pos = sunPosition(jd0 + utcMinutes / 1440.0)
            utcMinutes = 720.0 - 4.0 * lon - pos.eqOfTimeMin
        }
        return utcDate.toEpochDay() * 86_400_000L + (utcMinutes * 60_000.0).roundToLong()
    }

    /** [-1, 0, +1] gün tarayıp yerel tarihi [date] olan ilk anı seçer. */
    private fun pickForLocalDate(date: LocalDate, zoneId: ZoneId, compute: (LocalDate) -> Long?): Long? {
        for (offset in -1L..1L) {
            val ms = compute(date.plusDays(offset)) ?: continue
            if (Instant.ofEpochMilli(ms).atZone(zoneId).toLocalDate() == date) return ms
        }
        return null
    }

    /** Güneş öğlesi (güneşin meridyenden geçtiği an); her enlemde tanımlıdır. */
    fun solarNoonMs(date: LocalDate, longitude: Double, zoneId: ZoneId): Long {
        if (!longitude.isFinite()) {
            return date.atTime(12, 0).atZone(zoneId).toInstant().toEpochMilli()
        }
        val lon = longitude.coerceIn(-180.0, 180.0)
        return pickForLocalDate(date, zoneId) { computeSolarNoonMs(it, lon) }
            ?: computeSolarNoonMs(date, lon)
    }

    /**
     * Alacakaranlık başlangıcı/bitişi. Güneş o eşiğe inmiyorsa (beyaz geceler, kutup)
     * ilgili uç `null` döner.
     */
    fun twilight(
        date: LocalDate,
        latitude: Double,
        longitude: Double,
        zoneId: ZoneId,
        kind: TwilightKind
    ): TwilightTimes {
        val lat = latitude.coerceIn(-89.9, 89.9)
        val lon = longitude.coerceIn(-180.0, 180.0)
        val dawn = pickForLocalDate(date, zoneId) { computeEventMs(it, lat, lon, true, kind.zenithDeg) }
        val dusk = pickForLocalDate(date, zoneId) { computeEventMs(it, lat, lon, false, kind.zenithDeg) }
        return TwilightTimes(date, kind, dawn, dusk)
    }

    /** Anlık güneş yüksekliği (derece, geometrik; kırılma düzeltmesi yok). */
    fun solarElevationDeg(epochMs: Long, latitude: Double, longitude: Double): Double {
        val lat = if (latitude.isFinite()) latitude.coerceIn(-89.9, 89.9) else 0.0
        val lon = if (longitude.isFinite()) longitude.coerceIn(-180.0, 180.0) else 0.0
        val jd = epochMs / 86_400_000.0 + 2440587.5
        val pos = sunPosition(jd)
        val minuteOfDayUtc = ((epochMs % 86_400_000L) + 86_400_000L) % 86_400_000L / 60_000.0
        val trueSolarTime = (minuteOfDayUtc + pos.eqOfTimeMin + 4.0 * lon).mod(1440.0)
        val haRad = Math.toRadians(trueSolarTime / 4.0 - 180.0)
        val latRad = Math.toRadians(lat)
        val sinElev = sin(latRad) * sin(pos.declRad) + cos(latRad) * cos(pos.declRad) * cos(haRad)
        val elevation = Math.toDegrees(kotlin.math.asin(sinElev.coerceIn(-1.0, 1.0)))
        return if (elevation.isFinite()) elevation else 0.0
    }

    private fun normalizeDeg(deg: Double): Double {
        val mod = deg % 360.0
        return if (mod < 0.0) mod + 360.0 else mod
    }
}

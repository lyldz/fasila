package com.lyldz.fasila.core

import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

data class District(val name: String, val province: String, val latitude: Double, val longitude: Double)

data class NearestDistrict(val district: District, val distanceKm: Double)

/**
 * Gömülü (çevrimdışı) Türkiye ilçe merkezi listesi; 81 il, ~974 ilçe.
 * Kaynak: GeoNames (geonames.org) ADM2 kayıtları, lisans CC BY 4.0 (bkz. assets/districts_tr.tsv ve docs/NOTICE-districts.md).
 * GPS koordinatı dışarı gönderilmez: en yakın ilçe merkezi cihazda haversine ile bulunur.
 */
class DistrictIndex(private val districts: List<District>) {

    val size: Int get() = districts.size

    /** [maxKm]'den uzaksa (ör. yurt dışı) null. */
    fun nearest(latitude: Double, longitude: Double, maxKm: Double = MAX_DISTANCE_KM): NearestDistrict? {
        var best: District? = null
        var bestKm = Double.MAX_VALUE
        for (d in districts) {
            val km = haversineKm(latitude, longitude, d.latitude, d.longitude)
            if (km < bestKm) {
                bestKm = km
                best = d
            }
        }
        return if (best != null && bestKm <= maxKm) NearestDistrict(best, bestKm) else null
    }

    companion object {
        const val MAX_DISTANCE_KM = 100.0
        const val ASSET_NAME = "districts_tr.tsv"

        @Volatile
        private var cached: DistrictIndex? = null

        /** Asset'ten bir kez yüklenir; okunamazsa null (çağıran Geocoder'a düşer). */
        fun load(context: android.content.Context): DistrictIndex? {
            cached?.let { return it }
            return runCatching {
                context.applicationContext.assets.open(ASSET_NAME).bufferedReader(Charsets.UTF_8).use { r ->
                    parse(r.lineSequence())
                }
            }.getOrNull()?.takeIf { it.size > 0 }?.also { cached = it }
        }

        /** "Ilgın, Konya" biçiminde etiket; 100 km'den uzaksa null. */
        fun labelFor(index: DistrictIndex, latitude: Double, longitude: Double): String? {
            val n = index.nearest(latitude, longitude) ?: return null
            return "${n.district.name}, ${n.district.province}"
        }

        fun parse(lines: Sequence<String>): DistrictIndex {
            val list = lines
                .filter { it.isNotBlank() && !it.startsWith("#") }
                .mapNotNull { line ->
                    val f = line.split('\t')
                    if (f.size < 4) return@mapNotNull null
                    val lat = f[2].toDoubleOrNull() ?: return@mapNotNull null
                    val lon = f[3].toDoubleOrNull() ?: return@mapNotNull null
                    District(f[0].trim(), f[1].trim(), lat, lon)
                }
                .toList()
            return DistrictIndex(list)
        }

        fun haversineKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
            val r = 6371.0
            val dLat = Math.toRadians(lat2 - lat1)
            val dLon = Math.toRadians(lon2 - lon1)
            val a = sin(dLat / 2) * sin(dLat / 2) +
                cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2) * sin(dLon / 2)
            return 2 * r * asin(sqrt(a))
        }
    }
}

package com.lyldz.fasila.core

import java.util.Locale
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sqrt

data class CityCoord(
    val name: String,
    val latitude: Double,
    val longitude: Double
)

object TurkeyCities {

    val all: List<CityCoord> = listOf(
        CityCoord("Adana", 37.0000, 35.3213),
        CityCoord("Adıyaman", 37.7648, 38.2786),
        CityCoord("Afyonkarahisar", 38.7507, 30.5567),
        CityCoord("Ağrı", 39.7191, 43.0503),
        CityCoord("Aksaray", 38.3687, 34.0370),
        CityCoord("Amasya", 40.6499, 35.8353),
        CityCoord("Ankara", 39.9334, 32.8597),
        CityCoord("Antalya", 36.8969, 30.7133),
        CityCoord("Ardahan", 41.1105, 42.7022),
        CityCoord("Artvin", 41.1828, 41.8183),
        CityCoord("Aydın", 37.8560, 27.8416),
        CityCoord("Balıkesir", 39.6484, 27.8826),
        CityCoord("Bartın", 41.6344, 32.3375),
        CityCoord("Batman", 37.8812, 41.1351),
        CityCoord("Bayburt", 40.2552, 40.2249),
        CityCoord("Bilecik", 40.1451, 29.9799),
        CityCoord("Bingöl", 38.8854, 40.4983),
        CityCoord("Bitlis", 38.4006, 42.1095),
        CityCoord("Bolu", 40.7350, 31.6061),
        CityCoord("Burdur", 37.7203, 30.2908),
        CityCoord("Bursa", 40.1885, 29.0610),
        CityCoord("Çanakkale", 40.1553, 26.4142),
        CityCoord("Çankırı", 40.6013, 33.6134),
        CityCoord("Çorum", 40.5506, 34.9556),
        CityCoord("Denizli", 37.7765, 29.0864),
        CityCoord("Diyarbakır", 37.9144, 40.2306),
        CityCoord("Düzce", 40.8438, 31.1565),
        CityCoord("Edirne", 41.6818, 26.5623),
        CityCoord("Elazığ", 38.6810, 39.2264),
        CityCoord("Erzincan", 39.7500, 39.5000),
        CityCoord("Erzurum", 39.9000, 41.2700),
        CityCoord("Eskişehir", 39.7767, 30.5206),
        CityCoord("Gaziantep", 37.0662, 37.3833),
        CityCoord("Giresun", 40.9128, 38.3895),
        CityCoord("Gümüşhane", 40.4603, 39.4814),
        CityCoord("Hakkari", 37.5833, 43.7333),
        CityCoord("Hatay", 36.2021, 36.1604),
        CityCoord("Iğdır", 39.9167, 44.0333),
        CityCoord("Isparta", 37.7648, 30.5566),
        CityCoord("İstanbul", 41.0082, 28.9784),
        CityCoord("İzmir", 38.4237, 27.1428),
        CityCoord("Kahramanmaraş", 37.5858, 36.9371),
        CityCoord("Karabük", 41.2061, 32.6204),
        CityCoord("Karaman", 37.1759, 33.2287),
        CityCoord("Kars", 40.6167, 43.1000),
        CityCoord("Kastamonu", 41.3887, 33.7827),
        CityCoord("Kayseri", 38.7312, 35.4787),
        CityCoord("Kırıkkale", 39.8468, 33.5153),
        CityCoord("Kırklareli", 41.7333, 27.2167),
        CityCoord("Kırşehir", 39.1425, 34.1709),
        CityCoord("Kilis", 36.7184, 37.1212),
        CityCoord("Kocaeli", 40.8533, 29.8815),
        CityCoord("Konya", 37.8667, 32.4833),
        CityCoord("Kütahya", 39.4167, 29.9833),
        CityCoord("Malatya", 38.3552, 38.3095),
        CityCoord("Manisa", 38.6191, 27.4289),
        CityCoord("Mardin", 37.3212, 40.7245),
        CityCoord("Mersin", 36.8000, 34.6333),
        CityCoord("Muğla", 37.2153, 28.3636),
        CityCoord("Muş", 38.9462, 41.7539),
        CityCoord("Nevşehir", 38.6244, 34.7239),
        CityCoord("Niğde", 37.9667, 34.6833),
        CityCoord("Ordu", 40.9839, 37.8764),
        CityCoord("Osmaniye", 37.0742, 36.2478),
        CityCoord("Rize", 41.0201, 40.5234),
        CityCoord("Sakarya", 40.7569, 30.3783),
        CityCoord("Samsun", 41.2867, 36.3300),
        CityCoord("Şanlıurfa", 37.1591, 38.7969),
        CityCoord("Siirt", 37.9333, 41.9500),
        CityCoord("Sinop", 42.0231, 35.1531),
        CityCoord("Şırnak", 37.5164, 42.4611),
        CityCoord("Sivas", 39.7477, 37.0179),
        CityCoord("Tekirdağ", 40.9833, 27.5167),
        CityCoord("Tokat", 40.3167, 36.5500),
        CityCoord("Trabzon", 41.0027, 39.7168),
        CityCoord("Tunceli", 39.1079, 39.5401),
        CityCoord("Uşak", 38.6823, 29.4082),
        CityCoord("Van", 38.4891, 43.4089),
        CityCoord("Yalova", 40.6500, 29.2667),
        CityCoord("Yozgat", 39.8181, 34.8147),
        CityCoord("Zonguldak", 41.4564, 31.7987)
    )

    val defaultCity: CityCoord = all.first { it.name == "İstanbul" }

    fun normalizeTr(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input.trim()) {
            when (ch) {
                'İ', 'I', 'ı' -> sb.append('i')
                'Ş', 'ş' -> sb.append('s')
                'Ğ', 'ğ' -> sb.append('g')
                'Ü', 'ü' -> sb.append('u')
                'Ö', 'ö' -> sb.append('o')
                'Ç', 'ç' -> sb.append('c')
                '\u0307' -> Unit
                else -> sb.append(ch)
            }
        }
        return sb.toString().lowercase(Locale.ROOT)
    }

    fun search(query: String): List<CityCoord> {
        val normalized = normalizeTr(query)
        if (normalized.isEmpty()) return all
        return all.filter { normalizeTr(it.name).contains(normalized) }
    }

    fun findByName(name: String?): CityCoord? {
        if (name.isNullOrBlank()) return null
        val trimmed = name.trim()
        all.firstOrNull { it.name.equals(trimmed, ignoreCase = true) }?.let { return it }
        val normalized = normalizeTr(trimmed)
        return all.firstOrNull { normalizeTr(it.name) == normalized }
    }

    fun nearest(latitude: Double, longitude: Double): CityCoord {
        val cosLat = cos(Math.toRadians(latitude))
        return all.minBy { city ->
            val dLat = city.latitude - latitude
            val dLon = (city.longitude - longitude) * cosLat
            sqrt(dLat.pow(2) + dLon.pow(2))
        }
    }
}

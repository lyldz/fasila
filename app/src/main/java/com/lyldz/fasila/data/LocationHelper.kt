package com.lyldz.fasila.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Address
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import androidx.core.content.ContextCompat
import com.lyldz.fasila.core.DistrictIndex
import com.lyldz.fasila.core.TurkeyCities
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.coroutines.resume

data class ResolvedLocation(
    val latitude: Double,
    val longitude: Double,
    val displayName: String,
    /** Konumun tahmini doğruluğu (metre); bilinmiyorsa null. */
    val accuracyM: Float? = null,
    /** Geocoder ilçeyi çözebildi mi? false ise etiket yalnızca en yakın il adıdır. */
    val districtResolved: Boolean = false
)

/** Geocoder adresinden yalnızca etiket için gereken parçalar (test edilebilir). */
data class AddressParts(
    val adminArea: String?,
    val subAdminArea: String?,
    val locality: String?
)

object LocationHelper {

    fun hasMeaningfulShift(
        oldLat: Double,
        oldLon: Double,
        newLat: Double,
        newLon: Double
    ): Boolean = kotlin.math.abs(oldLat - newLat) > 0.01 || kotlin.math.abs(oldLon - newLon) > 0.01

    fun hasFineLocationPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

    fun hasLocationPermission(context: Context): Boolean {
        val coarse = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        return coarse || hasFineLocationPermission(context)
    }

    fun formatPlaceLabel(province: String?, district: String?, fallbackCity: String): String {
        val cleanProvince = cleanAdminSuffix(province)
        val cleanDistrict = cleanAdminSuffix(district)
        return when {
            cleanProvince.isNotEmpty() && cleanDistrict.isNotEmpty() &&
                !cleanProvince.equals(cleanDistrict, ignoreCase = true) ->
                "$cleanDistrict, $cleanProvince".take(64)
            cleanProvince.isNotEmpty() -> cleanProvince.take(64)
            cleanDistrict.isNotEmpty() -> cleanDistrict.take(64)
            else -> fallbackCity.trim().take(64)
        }
    }

    /**
     * Birden çok Geocoder sonucundan "İlçe, İl" etiketi üretir. Türkiye'de ilçe `subAdminArea`'dır,
     * yoksa il'den farklı `locality` kullanılır. Mahalle (`subLocality`) bilinçli olarak kullanılmaz.
     * İlçe bulunamazsa ikinci değer false olur ve etiket yalnızca il (veya yedek şehir) olur.
     */
    fun labelFromParts(parts: List<AddressParts>, fallbackCity: String): Pair<String, Boolean> {
        val province = parts.firstNotNullOfOrNull { cleanAdminSuffix(it.adminArea).ifEmpty { null } }
        val district = parts.firstNotNullOfOrNull { a ->
            val sub = cleanAdminSuffix(a.subAdminArea)
            val loc = cleanAdminSuffix(a.locality)
            val prov = cleanAdminSuffix(a.adminArea)
            when {
                sub.isNotEmpty() && !sub.equals(prov, ignoreCase = true) -> sub
                loc.isNotEmpty() && !loc.equals(prov, ignoreCase = true) -> loc
                else -> null
            }
        }
        return formatPlaceLabel(province, district, fallbackCity) to (district != null && province != null)
    }

    private fun cleanAdminSuffix(raw: String?): String {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty()) return ""
        return trimmed
            .replace(Regex("\\s+(İli|İlçesi|Province|District)$", RegexOption.IGNORE_CASE), "")
            .trim()
    }

    suspend fun fetchCurrentLocation(context: Context): ResolvedLocation? {
        if (!hasLocationPermission(context)) return null
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null

        val location: Location? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            requestBestCurrentApi30(context, lm) ?: lastKnown(context, lm)
        } else {
            lastKnown(context, lm)
        }

        val loc = location ?: return null
        val (label, districtResolved) = resolvePlace(context, loc.latitude, loc.longitude)
        return ResolvedLocation(
            latitude = loc.latitude,
            longitude = loc.longitude,
            displayName = label,
            accuracyM = if (loc.hasAccuracy()) loc.accuracy else null,
            districtResolved = districtResolved
        )
    }

    /**
     * Koordinattan etiket üretir. Asıl kaynak gömülü ilçe listesi (çevrimdışı, dışarı veri gitmez);
     * liste bulamazsa (100 km'den uzak ya da asset okunamadı) Google Geocoder yedek olarak denenir.
     * İkisi de sonuç vermezse: Türkiye içindeyse en yakın il adı, değilse yalnızca koordinat.
     * İkinci değer: ilçe çözüldü mü.
     */
    suspend fun resolvePlace(context: Context, latitude: Double, longitude: Double): Pair<String, Boolean> {
        DistrictIndex.load(context)?.let { index ->
            DistrictIndex.labelFor(index, latitude, longitude)?.let { return it.take(64) to true }
        }
        val nearestCity = TurkeyCities.nearest(latitude, longitude)
        val parts = geocode(context, latitude, longitude)
        val label = labelFromParts(parts, "")
        if (label.second) return label
        if (parts.isNotEmpty() && label.first.isNotEmpty()) return label
        val cityKm = DistrictIndex.haversineKm(latitude, longitude, nearestCity.latitude, nearestCity.longitude)
        return if (cityKm <= DistrictIndex.MAX_DISTANCE_KM * 3) {
            nearestCity.name to false
        } else {
            coordinateLabel(latitude, longitude) to false
        }
    }

    fun coordinateLabel(latitude: Double, longitude: Double): String =
        String.format(Locale.US, "%.2f, %.2f", latitude, longitude)

    private suspend fun geocode(context: Context, latitude: Double, longitude: Double): List<AddressParts> =
        withContext(Dispatchers.IO) {
            if (!Geocoder.isPresent()) return@withContext emptyList()
            // İlk çağrı soğuk başlangıçta sık düşer; bir kez daha dene.
            repeat(2) {
                val list = withTimeoutOrNull(5_000L) { geocodeOnce(context, latitude, longitude) }
                if (!list.isNullOrEmpty()) {
                    return@withContext list.map { AddressParts(it.adminArea, it.subAdminArea, it.locality) }
                }
            }
            emptyList()
        }

    private suspend fun geocodeOnce(context: Context, latitude: Double, longitude: Double): List<Address>? =
        try {
            val geocoder = Geocoder(context, Locale("tr", "TR"))
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                suspendCancellableCoroutine { cont ->
                    geocoder.getFromLocation(latitude, longitude, 5, object : Geocoder.GeocodeListener {
                        override fun onGeocode(addresses: MutableList<Address>) {
                            if (cont.isActive) cont.resume(addresses)
                        }

                        override fun onError(errorMessage: String?) {
                            if (cont.isActive) cont.resume(null)
                        }
                    })
                }
            } else {
                @Suppress("DEPRECATION")
                geocoder.getFromLocation(latitude, longitude, 5)
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Throwable) {
            null
        }

    private suspend fun requestBestCurrentApi30(
        context: Context,
        lm: LocationManager
    ): Location? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        val providers = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val hasFused = runCatching { lm.allProviders.contains(LocationManager.FUSED_PROVIDER) }.getOrDefault(false)
                if (hasFused) add(LocationManager.FUSED_PROVIDER to 4_500L)
            }
            if (hasFineLocationPermission(context) &&
                runCatching { lm.isProviderEnabled(LocationManager.GPS_PROVIDER) }.getOrDefault(false)
            ) {
                add(LocationManager.GPS_PROVIDER to 4_500L)
            }
            if (runCatching { lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) }.getOrDefault(false)) {
                add(LocationManager.NETWORK_PROVIDER to 3_500L)
            }
        }
        for ((provider, timeoutMs) in providers) {
            val fix = withTimeoutOrNull(timeoutMs) {
                requestSingleApi30(context, lm, provider)
            }
            if (fix != null) return fix
        }
        return null
    }

    private suspend fun requestSingleApi30(
        context: Context,
        lm: LocationManager,
        provider: String
    ): Location? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION)
            != PackageManager.PERMISSION_GRANTED &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION)
            != PackageManager.PERMISSION_GRANTED
        ) {
            return null
        }

        return suspendCancellableCoroutine { cont ->
            val signal = CancellationSignal()
            cont.invokeOnCancellation { signal.cancel() }
            try {
                lm.getCurrentLocation(
                    provider,
                    signal,
                    ContextCompat.getMainExecutor(context)
                ) { result ->
                    if (cont.isActive) cont.resume(result)
                }
            } catch (_: SecurityException) {
                if (cont.isActive) cont.resume(null)
            } catch (_: Throwable) {
                if (cont.isActive) cont.resume(null)
            }
        }
    }

    private fun lastKnown(context: Context, lm: LocationManager): Location? {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION)
            != PackageManager.PERMISSION_GRANTED &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION)
            != PackageManager.PERMISSION_GRANTED
        ) {
            return null
        }
        return try {
            listOf(
                LocationManager.GPS_PROVIDER,
                LocationManager.NETWORK_PROVIDER,
                LocationManager.PASSIVE_PROVIDER
            )
                .mapNotNull { provider ->
                    runCatching { lm.getLastKnownLocation(provider) }.getOrNull()
                }
                .filter { System.currentTimeMillis() - it.time <= 6L * 3_600_000L }
                .maxByOrNull { it.time }
        } catch (_: SecurityException) {
            null
        }
    }
}

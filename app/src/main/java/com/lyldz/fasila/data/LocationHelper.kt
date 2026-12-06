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
    val displayName: String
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
                "$cleanProvince · $cleanDistrict".take(64)
            cleanProvince.isNotEmpty() -> cleanProvince.take(64)
            cleanDistrict.isNotEmpty() -> cleanDistrict.take(64)
            else -> fallbackCity.trim().take(64)
        }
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
        val fallbackCity = TurkeyCities.nearest(loc.latitude, loc.longitude).name
        val displayName = resolvePlaceLabel(context, loc.latitude, loc.longitude, fallbackCity)
        return ResolvedLocation(
            latitude = loc.latitude,
            longitude = loc.longitude,
            displayName = displayName
        )
    }

    private suspend fun resolvePlaceLabel(
        context: Context,
        latitude: Double,
        longitude: Double,
        fallbackCity: String
    ): String = withContext(Dispatchers.IO) {
        if (!Geocoder.isPresent()) return@withContext fallbackCity
        val addr: Address? = withTimeoutOrNull(3_500L) {
            runCatching {
                val geocoder = Geocoder(context, Locale("tr", "TR"))
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    suspendCancellableCoroutine<Address?> { cont ->
                        geocoder.getFromLocation(latitude, longitude, 1) { list ->
                            if (cont.isActive) cont.resume(list.firstOrNull())
                        }
                    }
                } else {
                    @Suppress("DEPRECATION")
                    geocoder.getFromLocation(latitude, longitude, 1)?.firstOrNull()
                }
            }.getOrNull()
        }
        if (addr == null) {
            fallbackCity
        } else {
            val district = addr.subAdminArea?.takeIf { it.isNotBlank() }
                ?: addr.locality?.takeIf { it.isNotBlank() }
                ?: addr.subLocality?.takeIf { it.isNotBlank() }
            formatPlaceLabel(addr.adminArea, district, fallbackCity)
        }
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
                .maxByOrNull { it.time }
        } catch (_: SecurityException) {
            null
        }
    }
}

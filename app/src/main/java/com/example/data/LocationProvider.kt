package com.example.data

import android.annotation.SuppressLint
import android.content.Context
import android.location.Address
import android.location.Geocoder
import android.location.Location
import android.os.Build
import com.example.model.CitySearchResult
import com.example.model.LocationInfo
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.coroutines.resume

class LocationProvider(private val context: Context) {

    private val fusedClient by lazy {
        LocationServices.getFusedLocationProviderClient(context)
    }

    @SuppressLint("MissingPermission")
    suspend fun fetchCurrentLocation(): LocationInfo? {
        val location = getCurrentOrLastLocation() ?: return null
        val name = reverseGeocode(location.latitude, location.longitude)
        return LocationInfo(
            latitude = location.latitude,
            longitude = location.longitude,
            displayName = name,
            isManual = false
        )
    }

    @SuppressLint("MissingPermission")
    private suspend fun getCurrentOrLastLocation(): Location? {
        val fresh = suspendCancellableCoroutine<Location?> { cont ->
            val cts = CancellationTokenSource()
            cont.invokeOnCancellation { cts.cancel() }
            try {
                fusedClient.getCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY, cts.token)
                    .addOnSuccessListener { loc ->
                        if (cont.isActive) cont.resume(loc)
                    }
                    .addOnFailureListener {
                        if (cont.isActive) cont.resume(null)
                    }
            } catch (_: SecurityException) {
                if (cont.isActive) cont.resume(null)
            }
        }
        if (fresh != null) return fresh

        return suspendCancellableCoroutine { cont ->
            try {
                fusedClient.lastLocation
                    .addOnSuccessListener { loc ->
                        if (cont.isActive) cont.resume(loc)
                    }
                    .addOnFailureListener {
                        if (cont.isActive) cont.resume(null)
                    }
            } catch (_: SecurityException) {
                if (cont.isActive) cont.resume(null)
            }
        }
    }

    suspend fun reverseGeocode(latitude: Double, longitude: Double): String =
        withContext(Dispatchers.IO) {
            try {
                val geocoder = Geocoder(context, Locale.getDefault())
                val address: Address? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    suspendCancellableCoroutine { cont ->
                        geocoder.getFromLocation(latitude, longitude, 1) { list ->
                            if (cont.isActive) cont.resume(list.firstOrNull())
                        }
                    }
                } else {
                    @Suppress("DEPRECATION")
                    geocoder.getFromLocation(latitude, longitude, 1)?.firstOrNull()
                }
                if (address != null) {
                    val parts = listOfNotNull(
                        address.locality ?: address.subAdminArea,
                        address.adminArea,
                        address.countryName
                    ).map { it.trim() }.filter { it.isNotEmpty() }.distinct()
                    if (parts.isNotEmpty()) {
                        return@withContext parts.joinToString(", ").uppercase(Locale.getDefault())
                    }
                }
            } catch (_: Exception) {
                // Fallback to formatted coordinates below
            }
            String.format(Locale.US, "%.2f°, %.2f°", latitude, longitude)
        }

    suspend fun searchCities(query: String): List<CitySearchResult> =
        withContext(Dispatchers.IO) {
            val trimmed = query.trim()
            if (trimmed.length < 2) return@withContext emptyList()

            // Try Nominatim public API first for rich global city matching
            try {
                val results = NetworkModule.nominatimApi.searchCity(trimmed)
                if (results.isNotEmpty()) {
                    return@withContext results.mapNotNull { item ->
                        val lat = item.lat.toDoubleOrNull() ?: return@mapNotNull null
                        val lng = item.lon.toDoubleOrNull() ?: return@mapNotNull null
                        val parts = item.displayName.split(",").map { it.trim() }
                            .filter { it.isNotEmpty() }
                        val shortLabel = parts.take(3).joinToString(", ").uppercase(Locale.getDefault())
                        CitySearchResult(
                            displayName = item.displayName,
                            shortName = shortLabel,
                            latitude = lat,
                            longitude = lng
                        )
                    }
                }
            } catch (_: Exception) {
                // Fallback to device Geocoder
            }

            try {
                val geocoder = Geocoder(context, Locale.getDefault())
                val addresses: List<Address> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    suspendCancellableCoroutine { cont ->
                        geocoder.getFromLocationName(trimmed, 6) { list ->
                            if (cont.isActive) cont.resume(list)
                        }
                    }
                } else {
                    @Suppress("DEPRECATION")
                    geocoder.getFromLocationName(trimmed, 6).orEmpty()
                }
                addresses.map { addr ->
                    val parts = listOfNotNull(
                        addr.locality ?: addr.featureName ?: addr.subAdminArea,
                        addr.adminArea,
                        addr.countryName
                    ).map { it.trim() }.filter { it.isNotEmpty() }.distinct()
                    val shortLabel = parts.joinToString(", ").uppercase(Locale.getDefault())
                    CitySearchResult(
                        displayName = shortLabel,
                        shortName = shortLabel,
                        latitude = addr.latitude,
                        longitude = addr.longitude
                    )
                }
            } catch (_: Exception) {
                emptyList()
            }
        }
}

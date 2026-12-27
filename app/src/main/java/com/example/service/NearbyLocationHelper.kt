package com.example.service

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Address
import android.location.Geocoder
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.os.CancellationSignal
import android.os.Looper
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.data.GeminiDiagnosticsLog
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.coroutines.resume

data class ResolvedDevicePlace(
    val latitude: Double,
    val longitude: Double,
    val areaName: String,
    val cityName: String,
    val fullLabel: String
) {
    fun toPromptContext(): String {
        val label = fullLabel.ifBlank { cityName.ifBlank { areaName } }
        return if (label.isNotBlank()) {
            "$label (lat=${"%.4f".format(Locale.US, latitude)}, lng=${"%.4f".format(Locale.US, longitude)})"
        } else {
            "lat=${"%.4f".format(Locale.US, latitude)}, lng=${"%.4f".format(Locale.US, longitude)}"
        }
    }
}

data class NearbyMapsSuggestion(
    val query: String,
    val areaLabel: String,
    val latitude: Double?,
    val longitude: Double?,
    val timestampMs: Long = System.currentTimeMillis()
) {
    fun buildDisplayLabel(): String = if (areaLabel.isNotBlank()) {
        "$query near $areaLabel"
    } else {
        "$query nearby"
    }

    fun buildGeoUri(): Uri {
        val encodedQuery = Uri.encode(if (areaLabel.isNotBlank()) "$query near $areaLabel" else query)
        return if (latitude != null && longitude != null) {
            Uri.parse("geo:$latitude,$longitude?q=${Uri.encode(query)}")
        } else {
            Uri.parse("geo:0,0?q=$encodedQuery")
        }
    }
}

/**
 * Shared state bridge so nearby-places results triggered from either the UI or WakeWordService
 * surface a one-tap "Open in Google Maps" button on AgentScreen and support voice fallback ("open in maps").
 */
object NearbyMapsBridge {
    private val _lastSuggestion = MutableStateFlow<NearbyMapsSuggestion?>(null)
    val lastSuggestion: StateFlow<NearbyMapsSuggestion?> = _lastSuggestion.asStateFlow()

    fun publish(suggestion: NearbyMapsSuggestion) {
        _lastSuggestion.value = suggestion
    }

    fun clear() {
        _lastSuggestion.value = null
    }
}

/**
 * Device location & reverse-geocoding helper for nearby places and live search queries.
 * Tries FusedLocationProviderClient.getCurrentLocation(PRIORITY_HIGH_ACCURACY, token) with a 5s timeout,
 * then falls back to LocationManager.getCurrentLocation (API 30+) and getLastKnownLocation (GPS/Network).
 * All heavy work runs off the Main thread on Dispatchers.IO.
 */
object NearbyLocationHelper {
    private const val TAG = "NearbyLocationHelper"
    private const val FRESH_FIX_TIMEOUT_MS = 5_000L
    private const val GEOCODE_TIMEOUT_MS = 4_000L

    fun hasLocationPermission(context: Context): Boolean {
        val fine = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    fun isAnyLocationProviderEnabled(context: Context): Boolean {
        val lm = context.getSystemService(LocationManager::class.java) ?: return false
        return runCatching {
            lm.isProviderEnabled(LocationManager.GPS_PROVIDER) ||
                lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
        }.getOrDefault(false)
    }

    @SuppressLint("MissingPermission")
    suspend fun fetchCurrentPlace(context: Context): ResolvedDevicePlace? = withContext(Dispatchers.IO) {
        if (!hasLocationPermission(context)) {
            GeminiDiagnosticsLog.recordLocationStatus("Permission denied (grant Location access)")
            return@withContext null
        }

        val lm = context.getSystemService(LocationManager::class.java)
        var sourceLabel = "Fused-HighAcc"

        // 1. Primary: FusedLocationProviderClient.getCurrentLocation(PRIORITY_HIGH_ACCURACY, token) with 5s timeout
        var location: Location? = fetchFusedCurrentLocation(context)

        // 2. Fallback: LocationManager fresh fix (GPS/Network)
        if (location == null && lm != null) {
            location = fetchFreshLocationManagerFix(context, lm)
            if (location != null) sourceLabel = "LM-Current(${location.provider ?: "?"})"
        }

        // 3. Final fallback: LocationManager.getLastKnownLocation (GPS / Network / Passive)
        if (location == null && lm != null) {
            location = pickBestLastKnownLocation(lm)
            if (location != null) sourceLabel = "LastKnown(${location.provider ?: "?"})"
        }

        if (location == null) {
            val providersOn = isAnyLocationProviderEnabled(context)
            GeminiDiagnosticsLog.recordLocationStatus(
                if (providersOn) "No GPS/Network fix within 5s" else "Device Location (GPS) is OFF"
            )
            return@withContext null
        }

        val (rawArea, rawCity, rawFull) = reverseGeocode(context, location.latitude, location.longitude)
        val coords = "${"%.4f".format(Locale.US, location.latitude)}, ${"%.4f".format(Locale.US, location.longitude)}"
        val city = rawCity.ifBlank { rawArea }.ifBlank { "Current Location ($coords)" }
        val area = rawArea.ifBlank { rawCity }.ifBlank { "Current Location ($coords)" }
        val full = rawFull.ifBlank {
            if (rawArea.isNotBlank() && rawCity.isNotBlank() && !rawArea.equals(rawCity, ignoreCase = true)) {
                "$rawArea, $rawCity"
            } else {
                city
            }
        }
        GeminiDiagnosticsLog.recordLocationStatus(
            if (rawFull.isNotBlank()) "$full [$sourceLabel · $coords]" else "$full (Geocoder fallback) [$sourceLabel]"
        )

        ResolvedDevicePlace(
            latitude = location.latitude,
            longitude = location.longitude,
            areaName = area,
            cityName = city,
            fullLabel = full
        )
    }

    @SuppressLint("MissingPermission")
    private suspend fun fetchFusedCurrentLocation(context: Context): Location? {
        return withTimeoutOrNull(FRESH_FIX_TIMEOUT_MS) {
            suspendCancellableCoroutine { cont ->
                val cts = CancellationTokenSource()
                cont.invokeOnCancellation { runCatching { cts.cancel() } }
                try {
                    val client = LocationServices.getFusedLocationProviderClient(context)
                    client.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, cts.token)
                        .addOnSuccessListener { loc ->
                            if (cont.isActive) cont.resume(loc)
                        }
                        .addOnFailureListener { err ->
                            Log.w(TAG, "Fused getCurrentLocation failed", err)
                            if (cont.isActive) cont.resume(null)
                        }
                        .addOnCanceledListener {
                            if (cont.isActive) cont.resume(null)
                        }
                } catch (e: Exception) {
                    Log.w(TAG, "FusedLocationProviderClient unavailable", e)
                    if (cont.isActive) cont.resume(null)
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun pickBestLastKnownLocation(lm: LocationManager): Location? {
        val providers = listOf(
            LocationManager.GPS_PROVIDER,
            LocationManager.NETWORK_PROVIDER,
            LocationManager.PASSIVE_PROVIDER
        )
        var best: Location? = null
        for (provider in providers) {
            val loc = runCatching { lm.getLastKnownLocation(provider) }.getOrNull() ?: continue
            if (best == null) {
                best = loc
                continue
            }
            val isSignificantlyNewer = loc.time > best.time + 120_000L
            val isMoreAccurate = loc.hasAccuracy() && best.hasAccuracy() && loc.accuracy < best.accuracy
            if (isSignificantlyNewer || (isMoreAccurate && loc.time >= best.time - 300_000L)) {
                best = loc
            }
        }
        return best
    }

    @SuppressLint("MissingPermission")
    private suspend fun fetchFreshLocationManagerFix(context: Context, lm: LocationManager): Location? {
        val provider = when {
            runCatching { lm.isProviderEnabled(LocationManager.GPS_PROVIDER) }.getOrDefault(false) ->
                LocationManager.GPS_PROVIDER
            runCatching { lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) }.getOrDefault(false) ->
                LocationManager.NETWORK_PROVIDER
            else -> return null
        }

        return withTimeoutOrNull(FRESH_FIX_TIMEOUT_MS) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                suspendCancellableCoroutine { cont ->
                    val cancellation = CancellationSignal()
                    cont.invokeOnCancellation { runCatching { cancellation.cancel() } }
                    try {
                        lm.getCurrentLocation(
                            provider,
                            cancellation,
                            ContextCompat.getMainExecutor(context)
                        ) { loc ->
                            if (cont.isActive) cont.resume(loc)
                        }
                    } catch (e: Exception) {
                        Log.w(TAG, "getCurrentLocation failed for $provider", e)
                        if (cont.isActive) cont.resume(null)
                    }
                }
            } else {
                withContext(Dispatchers.Main) {
                    suspendCancellableCoroutine { cont ->
                        val listener = object : LocationListener {
                            override fun onLocationChanged(location: Location) {
                                runCatching { lm.removeUpdates(this) }
                                if (cont.isActive) cont.resume(location)
                            }
                            override fun onProviderEnabled(provider: String) = Unit
                            override fun onProviderDisabled(provider: String) = Unit
                        }
                        cont.invokeOnCancellation { runCatching { lm.removeUpdates(listener) } }
                        try {
                            @Suppress("DEPRECATION")
                            lm.requestSingleUpdate(provider, listener, Looper.getMainLooper())
                        } catch (e: Exception) {
                            Log.w(TAG, "requestSingleUpdate failed for $provider", e)
                            if (cont.isActive) cont.resume(null)
                        }
                    }
                }
            }
        }
    }

    private suspend fun reverseGeocode(
        context: Context,
        latitude: Double,
        longitude: Double
    ): Triple<String, String, String> {
        if (!Geocoder.isPresent()) return Triple("", "", "")
        val geocoder = Geocoder(context, Locale.ENGLISH)

        val address: Address? = withTimeoutOrNull(GEOCODE_TIMEOUT_MS) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                suspendCancellableCoroutine { cont ->
                    try {
                        geocoder.getFromLocation(
                            latitude,
                            longitude,
                            1,
                            object : Geocoder.GeocodeListener {
                                override fun onGeocode(addresses: MutableList<Address>) {
                                    if (cont.isActive) cont.resume(addresses.firstOrNull())
                                }

                                override fun onError(errorMessage: String?) {
                                    val msg = errorMessage ?: "Unknown geocoder error"
                                    Log.w(TAG, "Geocoder error: $msg")
                                    GeminiDiagnosticsLog.recordFailure("Geocoder", null, msg)
                                    if (cont.isActive) cont.resume(null)
                                }
                            }
                        )
                    } catch (e: Exception) {
                        Log.w(TAG, "Geocoder failed", e)
                        GeminiDiagnosticsLog.recordFailure("Geocoder", null, e.localizedMessage ?: "Geocoder failed")
                        if (cont.isActive) cont.resume(null)
                    }
                }
            } else {
                try {
                    @Suppress("DEPRECATION")
                    geocoder.getFromLocation(latitude, longitude, 1)?.firstOrNull()
                } catch (e: Exception) {
                    Log.w(TAG, "Legacy Geocoder failed", e)
                    GeminiDiagnosticsLog.recordFailure("Geocoder", null, e.localizedMessage ?: "Legacy geocoder failed")
                    null
                }
            }
        }

        if (address == null) return Triple("", "", "")
        val area = address.subLocality?.trim().orEmpty()
            .ifBlank { address.featureName?.trim()?.takeIf { !it.all { ch -> ch.isDigit() || ch == '-' || ch == ' ' } }.orEmpty() }
        val city = address.locality?.trim().orEmpty()
            .ifBlank { address.subAdminArea?.trim().orEmpty() }
        val state = address.adminArea?.trim().orEmpty()
        val parts = listOf(area, city, state)
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase(Locale.ROOT) }
        return Triple(area, city, parts.joinToString(", "))
    }

    /**
     * Opens the suggested nearby-places query directly in Google Maps (`geo:lat,lng?q=...`),
     * with a safe fallback to any maps handler or browser if Google Maps isn't installed.
     */
    fun openInGoogleMaps(context: Context, suggestion: NearbyMapsSuggestion): Boolean {
        val geoUri = suggestion.buildGeoUri()
        val mapsIntent = Intent(Intent.ACTION_VIEW, geoUri).apply {
            setPackage("com.google.android.apps.maps")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val openedMaps = runCatching {
            context.startActivity(mapsIntent)
            true
        }.getOrDefault(false)
        if (openedMaps) return true

        val genericGeoIntent = Intent(Intent.ACTION_VIEW, geoUri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val openedGeneric = runCatching {
            context.startActivity(genericGeoIntent)
            true
        }.getOrDefault(false)
        if (openedGeneric) return true

        val webFallbackUrl = if (suggestion.latitude != null && suggestion.longitude != null) {
            "https://www.google.com/maps/search/${Uri.encode(suggestion.query)}/@${suggestion.latitude},${suggestion.longitude},14z"
        } else {
            val q = if (suggestion.areaLabel.isNotBlank()) "${suggestion.query} near ${suggestion.areaLabel}" else suggestion.query
            "https://www.google.com/maps/search/${Uri.encode(q)}"
        }
        return runCatching {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse(webFallbackUrl)).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            )
            true
        }.getOrDefault(false)
    }
}

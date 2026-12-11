package com.example.hardware

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.os.Looper
import android.util.Log
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

data class LiveGpsFix(
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Float,
    val speedMps: Float,
    val bearingDegrees: Float,
    val timestampMillis: Long
)

class LocationTracker(context: Context) {

    private val fusedClient =
        LocationServices.getFusedLocationProviderClient(context.applicationContext)

    @SuppressLint("MissingPermission")
    suspend fun getLastKnownFix(): LiveGpsFix? {
        return try {
            val loc = fusedClient.lastLocation.await() ?: return null
            loc.toFix()
        } catch (e: Exception) {
            Log.w(TAG, "Unable to retrieve last known GPS location: ${e.message}")
            null
        }
    }

    @SuppressLint("MissingPermission")
    fun observeHighPrecisionLocation(): Flow<LiveGpsFix> = callbackFlow {
        // Emit last known location immediately for rapid lock display
        fusedClient.lastLocation.addOnSuccessListener { loc ->
            loc?.let { trySend(it.toFix()) }
        }

        val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 2_000L)
            .setMinUpdateIntervalMillis(1_000L)
            .setWaitForAccurateLocation(false)
            .build()

        val callback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                val latest = result.lastLocation ?: return
                trySend(latest.toFix())
            }
        }

        try {
            fusedClient.requestLocationUpdates(request, callback, Looper.getMainLooper())
        } catch (e: SecurityException) {
            Log.w(TAG, "Location permission missing while starting updates", e)
            close()
            return@callbackFlow
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start high-precision GPS updates", e)
            close()
            return@callbackFlow
        }

        awaitClose {
            fusedClient.removeLocationUpdates(callback)
        }
    }

    private fun Location.toFix(): LiveGpsFix = LiveGpsFix(
        latitude = latitude,
        longitude = longitude,
        accuracyMeters = accuracy.coerceAtLeast(0f),
        speedMps = speed.coerceAtLeast(0f),
        bearingDegrees = bearing,
        timestampMillis = if (time > 0L) time else System.currentTimeMillis()
    )

    private companion object {
        const val TAG = "LocationTracker"
    }
}

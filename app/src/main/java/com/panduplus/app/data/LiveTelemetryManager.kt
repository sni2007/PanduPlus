
package com.panduplus.app.data

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.os.Looper
import androidx.core.content.ContextCompat
import com.google.android.gms.location.*
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

data class TelemetryReading(
    val speedKmh: Int = 0,
    val lat: Double = 3.1390,
    val lon: Double = 101.6869
)

class LiveTelemetryManager(context: Context) {

    private val appContext = context.applicationContext

    private val fusedClient =
        LocationServices.getFusedLocationProviderClient(appContext)

    fun telemetryFlow(): Flow<TelemetryReading> = callbackFlow {

        val hasFinePermission =
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED

        val hasCoarsePermission =
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.ACCESS_COARSE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED

        if (!hasFinePermission && !hasCoarsePermission) {
            trySend(TelemetryReading())
            close()
            return@callbackFlow
        }

        val priority = if (hasFinePermission) {
            Priority.PRIORITY_HIGH_ACCURACY
        } else {
            Priority.PRIORITY_BALANCED_POWER_ACCURACY
        }

        val request = LocationRequest.Builder(
            priority,
            1500L
        )
            .setMinUpdateIntervalMillis(1000L)
            .setWaitForAccurateLocation(false)
            .build()

        val callback = object : LocationCallback() {

            override fun onLocationResult(
                result: LocationResult
            ) {
                val location = result.lastLocation ?: return

                val speed = if (location.hasSpeed()) {
                    (location.speed * 3.6f)
                        .roundToInt()
                        .coerceAtLeast(0)
                } else {
                    0
                }

                trySend(
                    TelemetryReading(
                        speedKmh = speed,
                        lat = location.latitude,
                        lon = location.longitude
                    )
                )
            }
        }

        try {
            fusedClient.requestLocationUpdates(
                request,
                callback,
                Looper.getMainLooper()
            ).addOnFailureListener { error ->
                close(error)
            }
        } catch (error: SecurityException) {
            close(error)
        }

        awaitClose {
            fusedClient.removeLocationUpdates(callback)
        }
    }

    fun formattedTimeNow(): String {
        return SimpleDateFormat(
            "HH:mm",
            Locale.getDefault()
        ).format(Date())
    }
}

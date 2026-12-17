
package com.panduplus.app.service

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri

import androidx.car.app.CarAppService
import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.Session
import androidx.car.app.model.Action
import androidx.car.app.model.ActionStrip
import androidx.car.app.model.Pane
import androidx.car.app.model.PaneTemplate
import androidx.car.app.model.Row
import androidx.car.app.model.Template
import androidx.car.app.validation.HostValidator
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver

import com.panduplus.app.BuildConfig
import com.panduplus.app.data.ExternalDataRepository
import com.panduplus.app.data.ExternalLiveData
import com.panduplus.app.data.LiveTelemetryManager
import com.panduplus.app.data.TelemetryReading

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

private const val PREFS_NAME = "pandup_plus_settings"
private const val KEY_NAV_DESTINATION = "navigation_destination"

class PanduPlusService : CarAppService() {

    override fun createHostValidator(): HostValidator {
        return if (BuildConfig.DEBUG) {
            HostValidator.ALLOW_ALL_HOSTS_VALIDATOR
        } else {
            HostValidator.Builder(this)
                .addAllowedHosts(
                    androidx.car.app.R.array.hosts_allowlist_sample
                )
                .build()
        }
    }

    override fun onCreateSession(): Session {
        return PanduPlusSession()
    }
}

class PanduPlusSession : Session() {

    override fun onCreateScreen(intent: Intent): Screen {
        return PanduPlusCarScreen(carContext)
    }
}

class PanduPlusCarScreen(
    carContext: CarContext
) : Screen(carContext) {

    private val telemetryManager =
        LiveTelemetryManager(carContext.applicationContext)

    private val externalRepository =
        ExternalDataRepository()

    private val screenScope = CoroutineScope(
        SupervisorJob() + Dispatchers.Main.immediate
    )

    private var gpsJob: Job? = null
    private var clockJob: Job? = null
    private var externalDataJob: Job? = null

    private var reading = TelemetryReading()
    private var liveData = ExternalLiveData()

    private var currentTime = getCurrentTime()

    private var lastFetchLatitude = Double.NaN
    private var lastFetchLongitude = Double.NaN
    private var lastFetchTime = 0L

    private var gpsAvailable = false
    private var isRefreshing = false

    init {
        lifecycle.addObserver(
            LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_START -> {
                        startLiveUpdates()
                    }

                    Lifecycle.Event.ON_STOP -> {
                        stopLiveUpdates()
                    }

                    Lifecycle.Event.ON_DESTROY -> {
                        stopLiveUpdates()
                        screenScope.cancel()
                    }

                    else -> Unit
                }
            }
        )
    }

    private fun hasLocationPermission(): Boolean {
        val finePermission =
            ContextCompat.checkSelfPermission(
                carContext,
                Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED

        val coarsePermission =
            ContextCompat.checkSelfPermission(
                carContext,
                Manifest.permission.ACCESS_COARSE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED

        return finePermission || coarsePermission
    }

    private fun startLiveUpdates() {
        if (gpsJob?.isActive == true) return

        gpsAvailable = false

        gpsJob = screenScope.launch {
            try {
                telemetryManager.telemetryFlow().collect { newReading ->

                    reading = newReading

                    gpsAvailable =
                        hasLocationPermission()

                    if (gpsAvailable) {
                        maybeRefreshExternalData(
                            latitude = newReading.lat,
                            longitude = newReading.lon
                        )
                    }

                    invalidate()
                }

            } catch (error: CancellationException) {
                throw error

            } catch (_: SecurityException) {
                gpsAvailable = false
                invalidate()

            } catch (_: Exception) {
                gpsAvailable = false
                invalidate()
            }
        }

        clockJob = screenScope.launch {
            while (true) {
                currentTime = getCurrentTime()
                invalidate()
                delay(15_000L)
            }
        }
    }

    private fun stopLiveUpdates() {
        gpsJob?.cancel()
        gpsJob = null

        clockJob?.cancel()
        clockJob = null

        externalDataJob?.cancel()
        externalDataJob = null

        isRefreshing = false
    }

    private fun maybeRefreshExternalData(
        latitude: Double,
        longitude: Double,
        force: Boolean = false
    ) {
        if (!gpsAvailable) return

        val now = System.currentTimeMillis()

        val locationChanged =
            lastFetchLatitude.isNaN() ||
            lastFetchLongitude.isNaN() ||
            abs(latitude - lastFetchLatitude) >= 0.02 ||
            abs(longitude - lastFetchLongitude) >= 0.02

        val fiveMinutesPassed =
            now - lastFetchTime >= 5 * 60 * 1000L

        if (!force && !locationChanged && !fiveMinutesPassed) {
            return
        }

        if (externalDataJob?.isActive == true) {
            return
        }

        lastFetchLatitude = latitude
        lastFetchLongitude = longitude
        lastFetchTime = now

        externalDataJob = screenScope.launch {
            isRefreshing = true
            invalidate()

            try {
                liveData = externalRepository.fetchAllLiveData(
                    lat = latitude,
                    lon = longitude
                )

            } catch (error: CancellationException) {
                throw error

            } catch (_: Exception) {
                // Kekalkan data terakhir jika rangkaian gagal.

            } finally {
                isRefreshing = false
                invalidate()
            }
        }
    }

    private fun refreshExternalData() {
        if (!gpsAvailable) return

        maybeRefreshExternalData(
            latitude = reading.lat,
            longitude = reading.lon,
            force = true
        )
    }

    private fun launchGoogleMaps() {
        val destination = carContext
            .getSharedPreferences(
                PREFS_NAME,
                Context.MODE_PRIVATE
            )
            .getString(KEY_NAV_DESTINATION, "")
            ?.trim()
            .orEmpty()

        val navigationUri = if (destination.isNotBlank()) {
            Uri.parse(
                "geo:0,0?q=${Uri.encode(destination)}"
            )
        } else {
            Uri.parse("geo:0,0")
        }

        try {
            val navigationIntent = Intent(
                CarContext.ACTION_NAVIGATE,
                navigationUri
            )

            carContext.startCarApp(navigationIntent)

        } catch (_: Exception) {
            // Pelancaran navigasi dikawal oleh host Android Auto.
        }
    }

    private fun createNavigationAction(): Action {
        return Action.Builder()
            .setTitle("Google Maps")
            .setOnClickListener {
                launchGoogleMaps()
            }
            .build()
    }

    private fun createRefreshAction(): Action {
        return Action.Builder()
            .setTitle(
                if (isRefreshing) {
                    "Memuatkan..."
                } else {
                    "Segar"
                }
            )
            .setOnClickListener {
                refreshExternalData()
            }
            .build()
    }

    override fun onGetTemplate(): Template {

        val speedText = if (gpsAvailable) {
            "Kelajuan: ${reading.speedKmh} km/j"
        } else {
            "Kelajuan: -- km/j"
        }

        val locationText = if (gpsAvailable) {
            String.format(
                Locale.US,
                "GPS %.5f, %.5f",
                reading.lat,
                reading.lon
            )
        } else {
            "GPS belum tersedia / kebenaran lokasi diperlukan"
        }

        val weatherText =
            "Cuaca: ${liveData.weatherTempText}"

        val informationText =
            "Solat: ${liveData.nextPrayerText} | " +
            liveData.fuelSummaryText

        val pane = Pane.Builder()

            .addAction(createNavigationAction())

            .addRow(
                Row.Builder()
                    .setTitle(speedText)
                    .addText(
                        "$currentTime | $locationText"
                    )
                    .build()
            )

            .addRow(
                Row.Builder()
                    .setTitle(weatherText)
                    .addText(informationText)
                    .build()
            )

            .build()

        val actionStrip = ActionStrip.Builder()
            .addAction(createRefreshAction())
            .build()

        return PaneTemplate.Builder(pane)
            .setHeaderAction(Action.APP_ICON)
            .setActionStrip(actionStrip)
            .build()
    }

    private fun getCurrentTime(): String {
        return SimpleDateFormat(
            "HH:mm",
            Locale.getDefault()
        ).format(Date())
    }
}

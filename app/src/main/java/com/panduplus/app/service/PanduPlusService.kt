
package com.panduplus.app.service

import android.content.Context
import android.content.Intent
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

    private fun startLiveUpdates() {
        if (gpsJob?.isActive == true) return

        gpsJob = screenScope.launch {
            try {
                telemetryManager.telemetryFlow().collect { newReading ->

                    reading = newReading
                    gpsAvailable = true

                    maybeRefreshExternalData(
                        latitude = newReading.lat,
                        longitude = newReading.lon
                    )

                    invalidate()
                }

            } catch (error: CancellationException) {
                throw error

            } catch (error: Exception) {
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

        if (lastFetchTime == 0L) {
            maybeRefreshExternalData(
                latitude = reading.lat,
                longitude = reading.lon,
                force = true
            )
        }
    }

    private fun stopLiveUpdates() {
        gpsJob?.cancel()
        gpsJob = null

        clockJob?.cancel()
        clockJob = null

        externalDataJob?.cancel()
        externalDataJob = null
    }

    private fun maybeRefreshExternalData(
        latitude: Double,
        longitude: Double,
        force: Boolean = false
    ) {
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
                // Kekalkan data terdahulu jika rangkaian gagal.

            } finally {
                isRefreshing = false
                invalidate()
            }
        }
    }

    private fun refreshExternalData() {
        maybeRefreshExternalData(
            latitude = reading.lat,
            longitude = reading.lon,
            force = true
        )
    }

    private fun createNavigationRow(): Row {
        val destination = carContext
            .getSharedPreferences(
                PREFS_NAME,
                Context.MODE_PRIVATE
            )
            .getString(KEY_NAV_DESTINATION, "")
            ?.trim()
            .orEmpty()

        val row = Row.Builder()
            .setTitle("Navigasi Google Maps")

        if (destination.isNotBlank()) {
            row.addText("Destinasi: $destination")

            row.setOnClickListener {
                try {
                    val navigationIntent = Intent(
                        CarContext.ACTION_NAVIGATE,
                        Uri.parse(
                            "geo:0,0?q=${Uri.encode(destination)}"
                        )
                    )

                    carContext.startCarApp(navigationIntent)

                } catch (_: Exception) {
                    // Host Android Auto mengawal pelancaran navigasi.
                }
            }
        } else {
            row.addText(
                "Simpan destinasi melalui aplikasi telefon dahulu"
            )
        }

        return row.build()
    }

    override fun onGetTemplate(): Template {

        val gpsText = if (gpsAvailable) {
            "GPS aktif"
        } else {
            "Menunggu GPS / kebenaran lokasi"
        }

        val pane = Pane.Builder()

            .addRow(
                Row.Builder()
                    .setTitle("Kelajuan")
                    .addText("${reading.speedKmh} km/j")
                    .build()
            )

            .addRow(
                Row.Builder()
                    .setTitle("Masa")
                    .addText(currentTime)
                    .build()
            )

            .addRow(
                Row.Builder()
                    .setTitle("Lokasi")
                    .addText(gpsText)
                    .addText(
                        String.format(
                            Locale.US,
                            "%.5f, %.5f",
                            reading.lat,
                            reading.lon
                        )
                    )
                    .build()
            )

            .addRow(createNavigationRow())

            .addRow(
                Row.Builder()
                    .setTitle("Cuaca")
                    .addText(liveData.weatherTempText)
                    .build()
            )

            .addRow(
                Row.Builder()
                    .setTitle("Waktu solat seterusnya")
                    .addText(liveData.nextPrayerText)
                    .build()
            )

            .addRow(
                Row.Builder()
                    .setTitle("Harga bahan api")
                    .addText(liveData.fuelSummaryText)
                    .addText(liveData.fuelSubText)
                    .build()
            )

            .build()

        val refreshAction = Action.Builder()
            .setTitle(
                if (isRefreshing) "Memuatkan..." else "Segar"
            )
            .setOnClickListener {
                refreshExternalData()
            }
            .build()

        val actionStrip = ActionStrip.Builder()
            .addAction(refreshAction)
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

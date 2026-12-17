
package com.panduplus.app

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.panduplus.app.data.LiveTelemetryManager
import com.panduplus.app.data.TelemetryReading
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val PREFS_NAME = "pandup_plus_settings"
private const val KEY_FULL_SCREEN = "full_screen"
private const val KEY_AUTO_SPLIT = "auto_split"
private const val KEY_NAV_DESTINATION = "navigation_destination"

private val BgDark = Color(0xFF0D1118)
private val CardDark = Color(0xFF17232D)
private val AccentTeal = Color(0xFF00D1B2)
private val TextPrimary = Color(0xFFF3F4F6)
private val TextMuted = Color(0xFF9CA3AF)

class MainActivity : ComponentActivity() {

    private lateinit var telemetryManager: LiveTelemetryManager

    private var fullScreenEnabled = true

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val preferences = getSharedPreferences(
            PREFS_NAME,
            Context.MODE_PRIVATE
        )

        fullScreenEnabled = preferences.getBoolean(
            KEY_FULL_SCREEN,
            true
        )

        applyFullScreen(fullScreenEnabled)

        telemetryManager = LiveTelemetryManager(applicationContext)

        setContent {
            MaterialTheme {
                PanduPlusHome(
                    telemetryManager = telemetryManager,
                    initialFullScreen = fullScreenEnabled,
                    onFullScreenChanged = { enabled ->
                        fullScreenEnabled = enabled

                        preferences.edit()
                            .putBoolean(KEY_FULL_SCREEN, enabled)
                            .apply()

                        applyFullScreen(enabled)
                    }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        applyFullScreen(fullScreenEnabled)
    }

    private fun applyFullScreen(enabled: Boolean) {
        val controller = WindowCompat.getInsetsController(
            window,
            window.decorView
        )

        if (enabled) {
            controller.hide(WindowInsetsCompat.Type.systemBars())

            controller.systemBarsBehavior =
                WindowInsetsControllerCompat
                    .BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }
}

@Composable
private fun PanduPlusHome(
    telemetryManager: LiveTelemetryManager,
    initialFullScreen: Boolean,
    onFullScreenChanged: (Boolean) -> Unit
) {
    val context = LocalContext.current

    val preferences = remember(context) {
        context.getSharedPreferences(
            PREFS_NAME,
            Context.MODE_PRIVATE
        )
    }

    var fullScreen by remember {
        mutableStateOf(initialFullScreen)
    }

    var autoSplit by remember {
        mutableStateOf(
            preferences.getBoolean(KEY_AUTO_SPLIT, true)
        )
    }

    var destination by remember {
        mutableStateOf(
            preferences.getString(KEY_NAV_DESTINATION, "") ?: ""
        )
    }

    var hasLocationPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_COARSE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
        )
    }

    var reading by remember {
        mutableStateOf(TelemetryReading())
    }

    var currentTime by remember {
        mutableStateOf(getCurrentTime())
    }

    var gpsStatus by remember {
        mutableStateOf("GPS belum diaktifkan")
    }

    val permissionLauncher =
        rememberLauncherForActivityResult(
            ActivityResultContracts.RequestMultiplePermissions()
        ) { results ->

            hasLocationPermission =
                results[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                results[Manifest.permission.ACCESS_COARSE_LOCATION] == true

            gpsStatus = if (hasLocationPermission) {
                "GPS dibenarkan"
            } else {
                "Kebenaran lokasi tidak diberikan"
            }
        }

    LaunchedEffect(Unit) {
        while (true) {
            currentTime = getCurrentTime()
            delay(1000L)
        }
    }

    LaunchedEffect(hasLocationPermission) {
        if (hasLocationPermission) {
            gpsStatus = "Mendapatkan lokasi..."

            try {
                telemetryManager.telemetryFlow().collect { newReading ->
                    reading = newReading
                    gpsStatus = "GPS aktif"
                }
            } catch (error: Exception) {
                gpsStatus = "GPS tidak tersedia"
            }
        } else {
            gpsStatus = "GPS belum diaktifkan"
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = BgDark
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "PANDUPLUS",
                    color = AccentTeal,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold
                )

                Text(
                    text = currentTime,
                    color = TextPrimary,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(modifier = Modifier.height(20.dp))

            DashboardCard {
                Text(
                    text = "KELAJUAN GPS",
                    color = TextMuted,
                    fontSize = 12.sp
                )

                Text(
                    text = "${reading.speedKmh}",
                    color = AccentTeal,
                    fontSize = 76.sp,
                    fontWeight = FontWeight.Bold
                )

                Text(
                    text = "KM/J",
                    color = TextPrimary,
                    fontSize = 16.sp
                )

                Text(
                    text = gpsStatus,
                    color = if (hasLocationPermission) {
                        AccentTeal
                    } else {
                        TextMuted
                    },
                    fontSize = 12.sp
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            DashboardCard {
                Text(
                    text = "MAKLUMAT LOKASI",
                    color = AccentTeal,
                    fontWeight = FontWeight.Bold
                )

                Text(
                    text = "Latitude: ${
                        String.format(Locale.US, "%.6f", reading.lat)
                    }",
                    color = TextPrimary
                )

                Text(
                    text = "Longitude: ${
                        String.format(Locale.US, "%.6f", reading.lon)
                    }",
                    color = TextPrimary
                )

                if (!hasLocationPermission) {
                    Button(
                        onClick = {
                            permissionLauncher.launch(
                                arrayOf(
                                    Manifest.permission.ACCESS_FINE_LOCATION,
                                    Manifest.permission.ACCESS_COARSE_LOCATION
                                )
                            )
                        }
                    ) {
                        Text("Aktifkan GPS")
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            DashboardCard {
                Text(
                    text = "NAVIGASI GOOGLE MAPS",
                    color = AccentTeal,
                    fontWeight = FontWeight.Bold
                )

                OutlinedTextField(
                    value = destination,
                    onValueChange = { destination = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = {
                        Text("Destinasi perjalanan")
                    },
                    placeholder = {
                        Text("Contoh: KLCC, Kuala Lumpur")
                    },
                    singleLine = true
                )

                Button(
                    onClick = {
                        preferences.edit()
                            .putString(
                                KEY_NAV_DESTINATION,
                                destination.trim()
                            )
                            .apply()

                        Toast.makeText(
                            context,
                            "Destinasi disimpan",
                            Toast.LENGTH_SHORT
                        ).show()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Simpan destinasi")
                }

                Button(
                    onClick = {
                        openGoogleMaps(
                            context = context,
                            destination = destination.trim(),
                            autoSplit = autoSplit
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AccentTeal,
                        contentColor = BgDark
                    )
                ) {
                    Text(
                        "BUKA GOOGLE MAPS",
                        fontWeight = FontWeight.Bold
                    )
                }

                Text(
                    text = if (autoSplit) {
                        "Auto Split diminta apabila peranti menyokong multi-window."
                    } else {
                        "Google Maps akan dibuka seperti biasa."
                    },
                    color = TextMuted,
                    fontSize = 11.sp
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            DashboardCard {
                Text(
                    text = "TETAPAN PAPARAN",
                    color = AccentTeal,
                    fontWeight = FontWeight.Bold
                )

                SettingSwitch(
                    title = "Full Screen",
                    description = "Sembunyikan bar sistem telefon",
                    checked = fullScreen,
                    onCheckedChange = {
                        fullScreen = it
                        onFullScreenChanged(it)
                    }
                )

                HorizontalDivider(color = Color.DarkGray)

                SettingSwitch(
                    title = "Auto Split Navigation",
                    description = "Minta Maps dibuka bersebelahan",
                    checked = autoSplit,
                    onCheckedChange = {
                        autoSplit = it

                        preferences.edit()
                            .putBoolean(KEY_AUTO_SPLIT, it)
                            .apply()
                    }
                )

                HorizontalDivider(color = Color.DarkGray)

                Text(
                    text = "Nisbah sasaran: 65% Peta / 35% Dashboard",
                    color = TextPrimary,
                    fontSize = 13.sp
                )

                Text(
                    text = "Nisbah sebenar bergantung pada sistem Android dan kawalan split-screen peranti.",
                    color = TextMuted,
                    fontSize = 11.sp
                )
            }

            Spacer(modifier = Modifier.height(20.dp))

            Text(
                text = "PanduPlus • Smart Driving Malaysia",
                color = TextMuted,
                fontSize = 11.sp
            )
        }
    }
}

@Composable
private fun DashboardCard(
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(CardDark)
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        content = content
    )
}

@Composable
private fun SettingSwitch(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = TextPrimary,
                fontWeight = FontWeight.SemiBold
            )

            Text(
                text = description,
                color = TextMuted,
                fontSize = 11.sp
            )
        }

        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
    }
}

private fun openGoogleMaps(
    context: Context,
    destination: String,
    autoSplit: Boolean
) {
    val mapsPackage = "com.google.android.apps.maps"

    val intent = if (destination.isNotBlank()) {
        Intent(
            Intent.ACTION_VIEW,
            Uri.parse(
                "google.navigation:q=${Uri.encode(destination)}&mode=d"
            )
        ).setPackage(mapsPackage)
    } else {
        context.packageManager.getLaunchIntentForPackage(mapsPackage)
    }

    val launchIntent = intent ?: Intent(
        Intent.ACTION_VIEW,
        Uri.parse("https://www.google.com/maps")
    )

    if (autoSplit) {
        launchIntent.addFlags(
            Intent.FLAG_ACTIVITY_NEW_TASK or
            Intent.FLAG_ACTIVITY_LAUNCH_ADJACENT
        )
    }

    try {
        context.startActivity(launchIntent)
    } catch (error: Exception) {
        Toast.makeText(
            context,
            "Google Maps tidak dapat dibuka.",
            Toast.LENGTH_LONG
        ).show()
    }
}

private fun getCurrentTime(): String {
    return SimpleDateFormat(
        "HH:mm:ss",
        Locale.getDefault()
    ).format(Date())
}

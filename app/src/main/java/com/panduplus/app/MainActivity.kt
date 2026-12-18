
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
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.panduplus.app.data.ExternalDataRepository
import com.panduplus.app.data.ExternalLiveData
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

private val Bg = Color(0xFF09121B)
private val Panel = Color(0xFF142330)
private val PanelLight = Color(0xFF1C3040)
private val Accent = Color(0xFF00D1B2)
private val White = Color(0xFFF4F8FA)
private val Muted = Color(0xFF91A5B3)
private val Orange = Color(0xFFFFB45E)

class MainActivity : ComponentActivity() {

    private lateinit var telemetryManager: LiveTelemetryManager
    private var fullScreenEnabled = true

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val prefs = getSharedPreferences(
            PREFS_NAME,
            Context.MODE_PRIVATE
        )

        fullScreenEnabled = prefs.getBoolean(
            KEY_FULL_SCREEN,
            true
        )

        telemetryManager = LiveTelemetryManager(
            applicationContext
        )

        applyFullScreen(fullScreenEnabled)

        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Accent,
                    background = Bg,
                    surface = Panel,
                    onPrimary = Bg,
                    onBackground = White,
                    onSurface = White
                )
            ) {
                PanduPlusCockpit(
                    telemetryManager = telemetryManager,
                    initialFullScreen = fullScreenEnabled,
                    onFullScreenChanged = { enabled ->
                        fullScreenEnabled = enabled

                        prefs.edit()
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
            controller.hide(
                WindowInsetsCompat.Type.systemBars()
            )

            controller.systemBarsBehavior =
                WindowInsetsControllerCompat
                    .BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        } else {
            controller.show(
                WindowInsetsCompat.Type.systemBars()
            )
        }
    }
}

@Composable
private fun PanduPlusCockpit(
    telemetryManager: LiveTelemetryManager,
    initialFullScreen: Boolean,
    onFullScreenChanged: (Boolean) -> Unit
) {
    val context = LocalContext.current

    val prefs = remember(context) {
        context.getSharedPreferences(
            PREFS_NAME,
            Context.MODE_PRIVATE
        )
    }

    val repository = remember {
        ExternalDataRepository()
    }

    var reading by remember {
        mutableStateOf(TelemetryReading())
    }

    var liveData by remember {
        mutableStateOf(ExternalLiveData())
    }

    var currentTime by remember {
        mutableStateOf(getClock())
    }

    var currentDate by remember {
        mutableStateOf(getDate())
    }

    var gpsStatus by remember {
        mutableStateOf("MENUNGGU GPS")
    }

    var fullScreen by remember {
        mutableStateOf(initialFullScreen)
    }

    var autoSplit by remember {
        mutableStateOf(
            prefs.getBoolean(KEY_AUTO_SPLIT, true)
        )
    }

    var destination by remember {
        mutableStateOf(
            prefs.getString(
                KEY_NAV_DESTINATION,
                ""
            ) ?: ""
        )
    }

    var showSettings by remember {
        mutableStateOf(false)
    }

    // Paparan waktu solat.
    var showPrayerTimes by remember {
        mutableStateOf(false)
    }

    // Dialog navigasi.
    var showNavigationDialog by remember {
        mutableStateOf(false)
    }

    var routeGeometry by remember {
        mutableStateOf<String?>(null)
    }

    var hasLocationPermission by remember {
        mutableStateOf(hasLocationPermission(context))
    }

    val permissionLauncher =
        rememberLauncherForActivityResult(
            ActivityResultContracts.RequestMultiplePermissions()
        ) { result ->

            hasLocationPermission =
                result[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                result[Manifest.permission.ACCESS_COARSE_LOCATION] == true

            gpsStatus = if (hasLocationPermission) {
                "GPS DISAHKAN"
            } else {
                "KEBENARAN GPS DITOLAK"
            }
        }

    // Jam dan tarikh.
    LaunchedEffect(Unit) {
        while (true) {
            currentTime = getClock()
            currentDate = getDate()
            delay(1000L)
        }
    }

    // GPS dan telemetry.
    LaunchedEffect(hasLocationPermission) {
        if (hasLocationPermission) {
            gpsStatus = "MENCARI SATELIT"

            try {
                telemetryManager.telemetryFlow().collect {
                    reading = it
                    gpsStatus = "GPS AKTIF"
                }
            } catch (_: Exception) {
                gpsStatus = "GPS TIDAK TERSEDIA"
            }
        } else {
            gpsStatus = "GPS BELUM DIBENARKAN"
        }
    }

    // Cuaca, waktu solat ringkas dan harga petrol.
    LaunchedEffect(Unit) {
        while (true) {
            try {
                liveData = repository.fetchAllLiveData(
                    lat = reading.lat,
                    lon = reading.lon
                )
            } catch (_: Exception) {
                // Kekalkan data terakhir jika internet gagal.
            }

            delay(5 * 60 * 1000L)
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = Bg
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp)
        ) {

            CockpitHeader(
                time = currentTime,
                date = currentDate,
                onSettings = {
                    showSettings = true
                }
            )

            Spacer(Modifier.height(10.dp))

            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                val landscape = maxWidth > maxHeight

                if (landscape) {
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        MapPanel(
                            modifier = Modifier
                                .weight(0.65f)
                                .fillMaxHeight(),
                            reading = reading,
                            gpsStatus = gpsStatus,
                            destination = destination,
                            routeGeometry = routeGeometry,
                            onOpenMaps = {
                                openInternalNavigation(
                                    context = context,
                                    gpsStatus = gpsStatus,
                                    onOpenNavigation = {
                                        showNavigationDialog = true
                                    }
                                )
                            },
                            onEnableGps = {
                                permissionLauncher.launch(
                                    arrayOf(
                                        Manifest.permission.ACCESS_FINE_LOCATION,
                                        Manifest.permission.ACCESS_COARSE_LOCATION
                                    )
                                )
                            },
                            gpsPermission = hasLocationPermission
                        )

                        WidgetGrid(
                            modifier = Modifier
                                .weight(0.35f)
                                .fillMaxHeight(),
                            liveData = liveData,
                            onPrayerTimesClick = {
                                if (gpsStatus != "GPS AKTIF") {
                                    Toast.makeText(
                                        context,
                                        "GPS belum aktif. Koordinat lalai digunakan untuk jadual waktu solat.",
                                        Toast.LENGTH_LONG
                                    ).show()
                                }

                                showPrayerTimes = true
                            }
                        )
                    }
                } else {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        MapPanel(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(0.65f),
                            reading = reading,
                            gpsStatus = gpsStatus,
                            destination = destination,
                            routeGeometry = routeGeometry,
                            onOpenMaps = {
                                openInternalNavigation(
                                    context = context,
                                    gpsStatus = gpsStatus,
                                    onOpenNavigation = {
                                        showNavigationDialog = true
                                    }
                                )
                            },
                            onEnableGps = {
                                permissionLauncher.launch(
                                    arrayOf(
                                        Manifest.permission.ACCESS_FINE_LOCATION,
                                        Manifest.permission.ACCESS_COARSE_LOCATION
                                    )
                                )
                            },
                            gpsPermission = hasLocationPermission
                        )

                        WidgetGrid(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(0.35f),
                            liveData = liveData,
                            onPrayerTimesClick = {
                                if (gpsStatus != "GPS AKTIF") {
                                    Toast.makeText(
                                        context,
                                        "GPS belum aktif. Koordinat lalai digunakan untuk jadual waktu solat.",
                                        Toast.LENGTH_LONG
                                    ).show()
                                }

                                showPrayerTimes = true
                            }
                        )
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            CockpitFooter()
        }
    }

    // Paparan penuh waktu solat.
    if (showPrayerTimes) {
        PrayerTimesPanel(
            latitude = reading.lat,
            longitude = reading.lon,
            onClose = {
                showPrayerTimes = false
            }
        )
    }

    // Tetapan PanduPlus.
    if (showSettings) {
        SettingsDialog(
            fullScreen = fullScreen,
            autoSplit = autoSplit,
            destination = destination,
            onFullScreenChange = {
                fullScreen = it
                onFullScreenChanged(it)
            },
            onAutoSplitChange = {
                autoSplit = it
                prefs.edit()
                    .putBoolean(KEY_AUTO_SPLIT, it)
                    .apply()
            },
            onDestinationChange = {
                destination = it
            },
            onSave = {
                prefs.edit()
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
            onOpenMaps = {
                openInternalNavigation(
                    context = context,
                    gpsStatus = gpsStatus,
                    onOpenNavigation = {
                        showSettings = false
                        showNavigationDialog = true
                    }
                )
            },
            onDismiss = {
                showSettings = false
            }
        )
    }

    // Dialog carian destinasi dan pengiraan laluan.
    if (showNavigationDialog) {
        NavigationDialog(
            currentLatitude = reading.lat,
            currentLongitude = reading.lon,
            onRouteReady = { route ->
                routeGeometry = route.geometry

                Toast.makeText(
                    context,
                    "Laluan berjaya dipaparkan pada peta.",
                    Toast.LENGTH_SHORT
                ).show()
            },
            onDismiss = {
                showNavigationDialog = false
            }
        )
    }
}

@Composable
private fun CockpitHeader(
    time: String,
    date: String,
    onSettings: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(54.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier.weight(1f)
        ) {
            Text(
                "PANDUPLUS",
                color = Accent,
                fontSize = 22.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 1.5.sp
            )

            Text(
                "SMART COCKPIT",
                color = Muted,
                fontSize = 9.sp,
                letterSpacing = 2.sp
            )
        }

        Column(
            horizontalAlignment = Alignment.End
        ) {
            Text(
                time,
                color = White,
                fontSize = 23.sp,
                fontWeight = FontWeight.Bold
            )

            Text(
                date,
                color = Muted,
                fontSize = 10.sp
            )
        }

        Spacer(Modifier.width(12.dp))

        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(CircleShape)
                .background(PanelLight)
                .clickable(onClick = onSettings),
            contentAlignment = Alignment.Center
        ) {
            Text(
                "⚙",
                fontSize = 22.sp,
                color = Accent
            )
        }
    }
}

@Composable
private fun MapPanel(
    modifier: Modifier,
    reading: TelemetryReading,
    gpsStatus: String,
    destination: String,
    routeGeometry: String?,
    onOpenMaps: () -> Unit,
    onEnableGps: () -> Unit,
    gpsPermission: Boolean
) {
    var recenterSignal by remember {
        mutableStateOf(0)
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(22.dp))
            .background(Color(0xFF152B35))
            .border(
                1.dp,
                Color(0xFF294452),
                RoundedCornerShape(22.dp)
            )
    ) {
        OpenStreetMapView(
            modifier = Modifier.fillMaxSize(),
            latitude = reading.lat,
            longitude = reading.lon,
            gpsActive = gpsStatus == "GPS AKTIF",
            recenterSignal = recenterSignal,
            routeGeometry = routeGeometry
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
            verticalArrangement = Arrangement.Top
        ) {

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "PANDUPLUS MAP",
                    color = White,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(Color(0xDD0A1820))
                        .padding(
                            horizontal = 10.dp,
                            vertical = 8.dp
                        )
                )

                Spacer(Modifier.weight(1f))

                TextButton(
                    onClick = {
                        recenterSignal++
                    }
                ) {
                    Text(
                        text = "PUSAT GPS",
                        color = Accent,
                        fontSize = 10.sp
                    )
                }

                if (gpsPermission) {
                    Text(
                        text = gpsStatus,
                        color = if (gpsStatus == "GPS AKTIF") {
                            Accent
                        } else {
                            Orange
                        },
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(Color(0xDD0A1820))
                            .padding(
                                horizontal = 9.dp,
                                vertical = 7.dp
                            )
                    )
                } else {
                    TextButton(
                        onClick = onEnableGps
                    ) {
                        Text(
                            text = "BENARKAN GPS",
                            color = Orange,
                            fontSize = 9.sp
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            Column(
                modifier = Modifier
                    .widthIn(max = 190.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xDD0A1820))
                    .padding(12.dp)
            ) {
                Text(
                    text = "KELAJUAN",
                    color = Muted,
                    fontSize = 10.sp,
                    letterSpacing = 1.5.sp
                )

                Row(
                    verticalAlignment = Alignment.Bottom
                ) {
                    Text(
                        text = reading.speedKmh.toString(),
                        color = Accent,
                        fontSize = 48.sp,
                        fontWeight = FontWeight.Black
                    )

                    Spacer(Modifier.width(6.dp))

                    Text(
                        text = "km/j",
                        color = White,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(bottom = 9.dp)
                    )
                }

                Text(
                    text = String.format(
                        Locale.US,
                        "%.5f, %.5f",
                        reading.lat,
                        reading.lon
                    ),
                    color = White,
                    fontSize = 9.sp
                )

                if (destination.isNotBlank()) {
                    Spacer(Modifier.height(5.dp))

                    Text(
                        text = "Destinasi: $destination",
                        color = Accent,
                        fontSize = 10.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (routeGeometry != null) {
                    Spacer(Modifier.height(5.dp))

                    Text(
                        text = "LALUAN AKTIF",
                        color = Accent,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Spacer(Modifier.height(8.dp))

            TextButton(
                onClick = onOpenMaps,
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xDD0A1820))
            ) {
                Text(
                    text = "CARI & NAVIGASI PERCUMA",
                    color = White,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun WidgetGrid(
    modifier: Modifier,
    liveData: ExternalLiveData,
    onPrayerTimesClick: () -> Unit
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            WidgetTile(
                modifier = Modifier.weight(1f),
                title = "CUACA",
                icon = "☀",
                value = liveData.weatherTempText,
                subtitle = "Suhu semasa",
                accent = Orange
            )

            WidgetTile(
                modifier = Modifier.weight(1f),
                title = "WAKTU SOLAT",
                icon = "☪",
                value = liveData.nextPrayerText,
                subtitle = "Sentuh untuk jadual penuh",
                accent = Accent,
                onClick = onPrayerTimesClick
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            WidgetTile(
                modifier = Modifier.weight(1f),
                title = "HARGA MINYAK",
                icon = "⛽",
                value = liveData.fuelSummaryText,
                subtitle = liveData.fuelSubText,
                accent = Orange
            )

            WidgetTile(
                modifier = Modifier.weight(1f),
                title = "MEDIA",
                icon = "♫",
                value = "Pemain audio",
                subtitle = "Buka aplikasi muzik",
                accent = Accent
            )
        }
    }
}

@Composable
private fun WidgetTile(
    modifier: Modifier,
    title: String,
    icon: String,
    value: String,
    subtitle: String,
    accent: Color,
    onClick: (() -> Unit)? = null
) {
    Column(
        modifier = modifier
            .fillMaxHeight()
            .clip(RoundedCornerShape(17.dp))
            .background(Panel)
            .border(
                1.dp,
                Color(0xFF263B49),
                RoundedCornerShape(17.dp)
            )
            .then(
                if (onClick != null) {
                    Modifier.clickable {
                        onClick()
                    }
                } else {
                    Modifier
                }
            )
            .padding(10.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                icon,
                color = accent,
                fontSize = 18.sp
            )

            Spacer(Modifier.width(6.dp))

            Text(
                title,
                color = Muted,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.5.sp,
                maxLines = 1
            )
        }

        Text(
            value,
            color = White,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )

        Text(
            subtitle,
            color = Muted,
            fontSize = 9.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun CockpitFooter() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(24.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            "PanduPlus Smart Driving",
            color = Muted,
            fontSize = 9.sp
        )

        Text(
            "GPS • MAPS • WIDGETS",
            color = Accent,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun SettingsDialog(
    fullScreen: Boolean,
    autoSplit: Boolean,
    destination: String,
    onFullScreenChange: (Boolean) -> Unit,
    onAutoSplitChange: (Boolean) -> Unit,
    onDestinationChange: (String) -> Unit,
    onSave: () -> Unit,
    onOpenMaps: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Panel,
        title = {
            Text(
                "TETAPAN PANDUPLUS",
                color = Accent,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                SettingItem(
                    title = "Full Screen",
                    description = "Sembunyikan bar sistem telefon",
                    checked = fullScreen,
                    onCheckedChange = onFullScreenChange
                )

                HorizontalDivider(
                    color = Color(0xFF304654)
                )

                SettingItem(
                    title = "Auto Split Navigation",
                    description = "Susun peta dan dashboard mengikut ruang paparan",
                    checked = autoSplit,
                    onCheckedChange = onAutoSplitChange
                )

                HorizontalDivider(
                    color = Color(0xFF304654)
                )

                Text(
                    "DESTINASI NAVIGASI",
                    color = Accent,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )

                OutlinedTextField(
                    value = destination,
                    onValueChange = onDestinationChange,
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = {
                        Text("Nama destinasi")
                    },
                    placeholder = {
                        Text("Contoh: KLCC")
                    },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = White,
                        unfocusedTextColor = White,
                        focusedBorderColor = Accent,
                        unfocusedBorderColor = Muted,
                        focusedLabelColor = Accent
                    )
                )

                Text(
                    "Nisbah sasaran: 65% peta / 35% dashboard. Susun atur Android Auto ditentukan oleh sistem Android.",
                    color = Muted,
                    fontSize = 10.sp
                )
            }
        },
        confirmButton = {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        onSave()
                        onDismiss()
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Accent,
                        contentColor = Bg
                    )
                ) {
                    Text("SIMPAN TETAPAN")
                }

                OutlinedButton(
                    onClick = onOpenMaps,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("CARI & NAVIGASI PERCUMA")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("TUTUP", color = Muted)
            }
        }
    )
}

@Composable
private fun SettingItem(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier.weight(1f)
        ) {
            Text(
                title,
                color = White,
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.sp
            )

            Text(
                description,
                color = Muted,
                fontSize = 10.sp
            )
        }

        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
    }
}

private fun hasLocationPermission(
    context: Context
): Boolean {
    return ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.ACCESS_FINE_LOCATION
    ) == PackageManager.PERMISSION_GRANTED ||
    ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.ACCESS_COARSE_LOCATION
    ) == PackageManager.PERMISSION_GRANTED
}

private fun openInternalNavigation(
    context: Context,
    gpsStatus: String,
    onOpenNavigation: () -> Unit
) {
    if (gpsStatus == "GPS AKTIF") {
        onOpenNavigation()
    } else {
        Toast.makeText(
            context,
            "Sila tunggu GPS aktif sebelum mencari laluan.",
            Toast.LENGTH_LONG
        ).show()
    }
}

private fun getClock(): String {
    return SimpleDateFormat(
        "HH:mm",
        Locale.getDefault()
    ).format(Date())
}

private fun getDate(): String {
    return SimpleDateFormat(
        "EEE, dd MMM yyyy",
        Locale.getDefault()
    ).format(Date())
}

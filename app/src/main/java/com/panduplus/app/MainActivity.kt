
package com.panduplus.app

import androidx.compose.ui.draw.clip
import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.panduplus.app.data.LiveTelemetryManager
import com.panduplus.app.data.TelemetryReading
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val BgDark = Color(0xFF0D0F12)
private val CardDark = Color(0xFF171A21)
private val AccentTeal = Color(0xFF00D1B2)
private val TextPrimary = Color(0xFFF3F4F6)
private val TextMuted = Color(0xFF9CA3AF)

class MainActivity : ComponentActivity() {

    private lateinit var telemetryManager: LiveTelemetryManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        telemetryManager = LiveTelemetryManager(applicationContext)

        setContent {
            MaterialTheme {
                PanduPlusHome(
                    telemetryManager = telemetryManager
                )
            }
        }
    }
}

@Composable
private fun PanduPlusHome(
    telemetryManager: LiveTelemetryManager
) {
    val context = androidx.compose.ui.platform.LocalContext.current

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

    // Jam dikemas kini setiap 15 saat.
    LaunchedEffect(Unit) {
        while (true) {
            currentTime = getCurrentTime()
            delay(15_000L)
        }
    }

    // GPS hanya dikumpul apabila kebenaran diberikan.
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
            reading = TelemetryReading()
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
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = "PANDUPLUS",
                color = AccentTeal,
                fontSize = 30.sp,
                fontWeight = FontWeight.Bold
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = "Aplikasi sokongan pemanduan",
                color = TextMuted,
                fontSize = 15.sp
            )

            Spacer(modifier = Modifier.height(24.dp))

            Text(
                text = currentTime,
                color = TextPrimary,
                fontSize = 36.sp,
                fontWeight = FontWeight.Bold
            )

            Spacer(modifier = Modifier.height(20.dp))

            DashboardCard {
                Text(
                    text = "${reading.speedKmh} km/j",
                    color = AccentTeal,
                    fontSize = 38.sp,
                    fontWeight = FontWeight.Bold
                )

                Text(
                    text = "Kelajuan semasa",
                    color = TextMuted,
                    fontSize = 13.sp
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            DashboardCard {
                Text(
                    text = gpsStatus,
                    color = if (hasLocationPermission) {
                        AccentTeal
                    } else {
                        TextMuted
                    },
                    fontWeight = FontWeight.SemiBold
                )

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = "Latitude: ${
                        String.format(Locale.US, "%.6f", reading.lat)
                    }",
                    color = TextPrimary,
                    fontSize = 13.sp
                )

                Text(
                    text = "Longitude: ${
                        String.format(Locale.US, "%.6f", reading.lon)
                    }",
                    color = TextPrimary,
                    fontSize = 13.sp
                )
            }

            Spacer(modifier = Modifier.height(20.dp))

            if (!hasLocationPermission) {
                Button(
                    onClick = {
                        permissionLauncher.launch(
                            arrayOf(
                                Manifest.permission.ACCESS_FINE_LOCATION,
                                Manifest.permission.ACCESS_COARSE_LOCATION
                            )
                        )
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AccentTeal
                    )
                ) {
                    Text(
                        text = "Aktifkan GPS",
                        color = BgDark,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            Text(
                text = "Sambungkan Android Auto untuk menggunakan fungsi dashboard yang disokong.",
                color = TextMuted,
                fontSize = 13.sp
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
            .clip(RoundedCornerShape(16.dp))
            .background(CardDark)
            .padding(18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        content = content
    )
}

private fun getCurrentTime(): String {
    return SimpleDateFormat(
        "HH:mm",
        Locale.getDefault()
    ).format(Date())
}

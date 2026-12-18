
package com.panduplus.app

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.sin

private val SolatBg = Color(0xFF09121B)
private val SolatPanel = Color(0xFF142330)
private val SolatAccent = Color(0xFF00D1B2)
private val SolatWhite = Color(0xFFF4F8FA)
private val SolatMuted = Color(0xFF91A5B3)
private val SolatOrange = Color(0xFFFFB45E)
private val SolatBlue = Color(0xFF58B9FF)

private const val SOLAT_PREFS = "pandup_plus_prayer_cache"
private const val MODE_AUTO = "AUTO"
private const val MODE_MANUAL = "MANUAL"

private data class PrayerDay(
    val day: Int,
    val fajr: Long,
    val syuruk: Long,
    val dhuhr: Long,
    val asr: Long,
    val maghrib: Long,
    val isha: Long
)

private data class PrayerMonth(
    val zone: String,
    val days: List<PrayerDay>
)

private data class PrayerZone(
    val code: String,
    val state: String,
    val district: String
)

private data class NextPrayer(
    val name: String,
    val epoch: Long
)

// ============================================================
// MAIN PRAYER PANEL
// ============================================================

@Composable
fun PrayerTimesPanel(
    latitude: Double,
    longitude: Double,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val activity = remember(context) {
        context.findActivity()
    }

    // Paksa landscape dan pulihkan orientasi apabila ditutup.
    DisposableEffect(activity) {
        val previousOrientation =
            activity?.requestedOrientation
                ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED

        activity?.requestedOrientation =
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE

        onDispose {
            activity?.requestedOrientation = previousOrientation
        }
    }

    val prefs = remember {
        context.getSharedPreferences(
            SOLAT_PREFS,
            Context.MODE_PRIVATE
        )
    }

    var mode by remember {
        mutableStateOf(
            prefs.getString("zone_mode", MODE_AUTO) ?: MODE_AUTO
        )
    }

    var manualZone by remember {
        mutableStateOf(
            prefs.getString("manual_zone", "") ?: ""
        )
    }

    var zones by remember {
        mutableStateOf<List<PrayerZone>>(emptyList())
    }

    var schedule by remember {
        mutableStateOf<PrayerMonth?>(null)
    }

    var loading by remember { mutableStateOf(true) }
    var zonesLoading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf("") }
    var zoneError by remember { mutableStateOf("") }

    var retryKey by remember { mutableIntStateOf(0) }
    var showZonePicker by remember { mutableStateOf(false) }
    var stateFilter by remember {
        mutableStateOf("Semua negeri")
    }

    var now by remember {
        mutableLongStateOf(System.currentTimeMillis() / 1000L)
    }

    // Kemas kini jam setiap saat.
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis() / 1000L
            delay(1000L)
        }
    }

    // Muatkan senarai zon JAKIM.
    LaunchedEffect(Unit) {
        zonesLoading = true

        try {
            zones = fetchPrayerZones(context)
            zoneError = ""

            if (
                manualZone.isNotBlank() &&
                zones.none { it.code == manualZone }
            ) {
                manualZone = ""
                prefs.edit().remove("manual_zone").apply()
            }
        } catch (e: Exception) {
            zoneError = "Senarai zon tidak dapat dimuatkan."
        }

        zonesLoading = false
    }

    // Muatkan jadual waktu solat.
    LaunchedEffect(
        latitude,
        longitude,
        mode,
        manualZone,
        retryKey
    ) {
        loading = true
        error = ""

        try {
            schedule = if (mode == MODE_MANUAL) {
                if (manualZone.isBlank()) {
                    null
                } else {
                    fetchPrayerMonthByZone(context, manualZone)
                }
            } else {
                fetchPrayerMonthByGps(
                    context,
                    latitude,
                    longitude
                )
            }

            if (schedule == null) {
                error = if (
                    mode == MODE_MANUAL && manualZone.isBlank()
                ) {
                    "Sila pilih zon JAKIM terlebih dahulu."
                } else {
                    "Jadual waktu solat tidak tersedia."
                }
            }
        } catch (e: Exception) {
            schedule = null
            error = "Tidak dapat memuatkan jadual. Semak internet dan cuba semula."
        }

        loading = false
    }

    val calendar = remember(now) {
        Calendar.getInstance(
            TimeZone.getTimeZone("Asia/Kuala_Lumpur")
        ).apply {
            timeInMillis = now * 1000L
        }
    }

    val today = calendar.get(Calendar.DAY_OF_MONTH)

    val todaySchedule = schedule?.days?.firstOrNull {
        it.day == today
    }

    val nextPrayer = remember(schedule, todaySchedule, now) {
        findNextPrayer(schedule, todaySchedule, now)
    }

    val activeZoneCode = if (mode == MODE_MANUAL) {
        manualZone
    } else {
        schedule?.zone ?: ""
    }

    val activeZone = zones.firstOrNull {
        it.code.equals(activeZoneCode, ignoreCase = true)
    }

    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(
            usePlatformDefaultWidth = false
        )
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = SolatBg
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(
                        horizontal = 12.dp,
                        vertical = 5.dp
                    )
            ) {
                val landscape = maxWidth > maxHeight
                val compact = maxHeight < 400.dp

                Column(
                    modifier = Modifier.fillMaxSize()
                ) {

                    // HEADER
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(if (compact) 38.dp else 46.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                "WAKTU SOLAT",
                                color = SolatAccent,
                                fontSize = if (compact) 17.sp else 20.sp,
                                fontWeight = FontWeight.Black
                            )

                            Text(
                                "PANDUPLUS SMART COCKPIT",
                                color = SolatMuted,
                                fontSize = 8.sp,
                                letterSpacing = 1.5.sp
                            )
                        }

                        TextButton(
                            onClick = onClose,
                            contentPadding = PaddingValues(
                                horizontal = 10.dp,
                                vertical = 0.dp
                            )
                        ) {
                            Text(
                                "TUTUP  ✕",
                                color = SolatOrange,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp
                            )
                        }
                    }

                    HorizontalDivider(
                        color = SolatAccent.copy(alpha = 0.35f)
                    )

                    Spacer(Modifier.height(5.dp))

                    if (landscape) {

                        // ====================================
                        // LANDSCAPE: DUA PANEL
                        // KIRI: ZON
                        // KANAN: COUNTDOWN + MATAHARI + SOLAT
                        // ====================================

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(9.dp)
                        ) {

                            // PANEL KIRI: MAKLUMAT ZON
                            Column(
                                modifier = Modifier
                                    .weight(0.31f)
                                    .fillMaxHeight(),
                                verticalArrangement = Arrangement.spacedBy(7.dp)
                            ) {
                                ZoneModeCard(
                                    mode = mode,
                                    onModeChange = {
                                        mode = it
                                        prefs.edit()
                                            .putString("zone_mode", it)
                                            .apply()
                                    },
                                    onChooseZone = {
                                        showZonePicker = true
                                    },
                                    selectedZone = manualZone,
                                    zonesLoading = zonesLoading,
                                    compact = true
                                )

                                ZoneDetailsCard(
                                    mode = mode,
                                    zoneCode = activeZoneCode,
                                    zone = activeZone,
                                    latitude = latitude,
                                    longitude = longitude,
                                    zoneError = zoneError,
                                    compact = true
                                )
                            }

                            // PANEL KANAN
                            Column(
                                modifier = Modifier
                                    .weight(0.69f)
                                    .fillMaxHeight(),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (loading) {
                                    LoadingCard(compact = true)
                                } else if (todaySchedule != null) {

                                    // KIRA DETIK
                                    nextPrayer?.let {
                                        CountdownCard(
                                            prayer = it,
                                            now = now,
                                            compact = true
                                        )
                                    }

                                    // GRAFIK MATAHARI
                                    SunPositionGraphic(
                                        sunrise = todaySchedule.syuruk,
                                        sunset = todaySchedule.maghrib,
                                        now = now,
                                        compact = true
                                    )

                                    // ENAM WAKTU SOLAT SEBARIS
                                    PrayerTimeStrip(
                                        day = todaySchedule,
                                        nextPrayer = nextPrayer,
                                        now = now,
                                        compact = true
                                    )

                                } else {
                                    ErrorCard(
                                        error = error,
                                        onRetry = { retryKey++ },
                                        compact = true
                                    )
                                }

                                Spacer(Modifier.weight(1f, fill = false))

                                Text(
                                    "Data API Waktu Solat • Waktu Malaysia",
                                    color = SolatMuted,
                                    fontSize = 8.sp
                                )
                            }
                        }

                    } else {

                        // PAPARAN POTRET SOKONGAN
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .weight(1f)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(9.dp)
                        ) {
                            ZoneModeCard(
                                mode = mode,
                                onModeChange = {
                                    mode = it
                                    prefs.edit()
                                        .putString("zone_mode", it)
                                        .apply()
                                },
                                onChooseZone = {
                                    showZonePicker = true
                                },
                                selectedZone = manualZone,
                                zonesLoading = zonesLoading
                            )

                            ZoneDetailsCard(
                                mode = mode,
                                zoneCode = activeZoneCode,
                                zone = activeZone,
                                latitude = latitude,
                                longitude = longitude,
                                zoneError = zoneError
                            )

                            if (loading) {
                                LoadingCard()
                            } else if (todaySchedule != null) {
                                nextPrayer?.let {
                                    CountdownCard(
                                        prayer = it,
                                        now = now
                                    )
                                }

                                SunPositionGraphic(
                                    sunrise = todaySchedule.syuruk,
                                    sunset = todaySchedule.maghrib,
                                    now = now
                                )

                                PrayerSchedule(
                                    day = todaySchedule,
                                    next = nextPrayer,
                                    now = now
                                )
                            } else {
                                ErrorCard(
                                    error = error,
                                    onRetry = { retryKey++ }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // ================================================
    // DIALOG PILIH ZON JAKIM
    // ================================================

    if (showZonePicker) {
        AlertDialog(
            onDismissRequest = {
                showZonePicker = false
            },
            containerColor = SolatBg,
            title = {
                Text(
                    "PILIH ZON JAKIM",
                    color = SolatAccent,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (zonesLoading) {
                        CircularProgressIndicator(
                            color = SolatAccent
                        )
                    } else if (zones.isEmpty()) {
                        Text(
                            zoneError.ifBlank {
                                "Senarai zon belum tersedia."
                            },
                            color = SolatOrange
                        )
                    } else {
                        val states = zones
                            .map { it.state }
                            .filter { it.isNotBlank() }
                            .distinct()
                            .sorted()

                        var expanded by remember {
                            mutableStateOf(false)
                        }

                        Box {
                            OutlinedButton(
                                onClick = { expanded = true },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    stateFilter,
                                    color = SolatWhite
                                )
                            }

                            DropdownMenu(
                                expanded = expanded,
                                onDismissRequest = {
                                    expanded = false
                                }
                            ) {
                                DropdownMenuItem(
                                    text = {
                                        Text("Semua negeri")
                                    },
                                    onClick = {
                                        stateFilter = "Semua negeri"
                                        expanded = false
                                    }
                                )

                                states.forEach { state ->
                                    DropdownMenuItem(
                                        text = { Text(state) },
                                        onClick = {
                                            stateFilter = state
                                            expanded = false
                                        }
                                    )
                                }
                            }
                        }

                        val filteredZones = if (
                            stateFilter == "Semua negeri"
                        ) {
                            zones
                        } else {
                            zones.filter {
                                it.state.equals(
                                    stateFilter,
                                    ignoreCase = true
                                )
                            }
                        }

                        filteredZones.forEach { zone ->
                            Surface(
                                onClick = {
                                    manualZone = zone.code

                                    prefs.edit()
                                        .putString("manual_zone", zone.code)
                                        .putString("manual_state", zone.state)
                                        .putString("zone_mode", MODE_MANUAL)
                                        .apply()

                                    mode = MODE_MANUAL
                                    showZonePicker = false
                                },
                                color = if (manualZone == zone.code) {
                                    SolatAccent.copy(alpha = 0.16f)
                                } else {
                                    SolatPanel
                                },
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(11.dp)
                                ) {
                                    Text(
                                        "${zone.code} - ${zone.state}",
                                        color = SolatWhite,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp
                                    )

                                    Text(
                                        zone.district.ifBlank {
                                            "Kawasan tidak dinyatakan"
                                        },
                                        color = SolatMuted,
                                        fontSize = 10.sp
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { showZonePicker = false }
                ) {
                    Text("TUTUP", color = SolatAccent)
                }
            }
        )
    }
}

// ============================================================
// JADUAL WAKTU SOLAT POTRET
// ============================================================

@Composable
private fun PrayerSchedule(
    day: PrayerDay,
    next: NextPrayer?,
    now: Long
) {
    Text(
        "JADUAL WAKTU SOLAT HARI INI",
        color = SolatAccent,
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold
    )

    PrayerTimeRow("Subuh", day.fajr, next, now)
    PrayerTimeRow("Syuruk", day.syuruk, null, now)
    PrayerTimeRow("Zohor", day.dhuhr, next, now)
    PrayerTimeRow("Asar", day.asr, next, now)
    PrayerTimeRow("Maghrib", day.maghrib, next, now)
    PrayerTimeRow("Isyak", day.isha, next, now)
}

// ============================================================
// JADUAL LANDSCAPE: ENAM WAKTU SEBARIS
// ============================================================

@Composable
private fun PrayerTimeStrip(
    day: PrayerDay,
    nextPrayer: NextPrayer?,
    now: Long,
    compact: Boolean = false
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                SolatPanel,
                RoundedCornerShape(12.dp)
            )
            .padding(if (compact) 7.dp else 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            "JADUAL WAKTU SOLAT HARI INI",
            color = SolatAccent,
            fontSize = if (compact) 9.sp else 12.sp,
            fontWeight = FontWeight.Bold
        )

        val prayers = listOf(
            Triple("SUBUH", day.fajr, "Subuh"),
            Triple("SYURUK", day.syuruk, "Syuruk"),
            Triple("ZOHOR", day.dhuhr, "Zohor"),
            Triple("ASAR", day.asr, "Asar"),
            Triple("MAGHRIB", day.maghrib, "Maghrib"),
            Triple("ISYAK", day.isha, "Isyak")
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            prayers.forEach { prayer ->
                val label = prayer.first
                val epoch = prayer.second
                val prayerName = prayer.third

                val isNext = nextPrayer?.name == prayerName
                val isPassed = epoch <= now

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .background(
                            if (isNext) {
                                SolatAccent.copy(alpha = 0.15f)
                            } else {
                                SolatBg
                            },
                            RoundedCornerShape(8.dp)
                        )
                        .padding(
                            horizontal = 2.dp,
                            vertical = if (compact) 7.dp else 10.dp
                        ),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        label,
                        color = if (isNext) {
                            SolatAccent
                        } else {
                            SolatMuted
                        },
                        fontSize = if (compact) 7.sp else 9.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )

                    Text(
                        formatPrayerTime(epoch),
                        color = if (isNext) {
                            SolatAccent
                        } else if (isPassed) {
                            SolatMuted
                        } else {
                            SolatWhite
                        },
                        fontSize = if (compact) 10.sp else 13.sp,
                        fontWeight = FontWeight.Black,
                        maxLines = 1
                    )

                    if (isNext) {
                        Text(
                            "SETERUSNYA",
                            color = SolatAccent,
                            fontSize = 5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    } else {
                        Spacer(
                            Modifier.height(
                                if (compact) 7.dp else 9.dp
                            )
                        )
                    }
                }
            }
        }
    }
}

// ============================================================
// LOADING DAN ERROR
// ============================================================

@Composable
private fun LoadingCard(
    compact: Boolean = false
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(if (compact) 55.dp else 100.dp)
            .background(
                SolatPanel,
                RoundedCornerShape(12.dp)
            ),
        contentAlignment = Alignment.Center
    ) {
        CircularProgressIndicator(
            color = SolatAccent,
            modifier = Modifier.size(
                if (compact) 25.dp else 35.dp
            ),
            strokeWidth = 3.dp
        )
    }
}

@Composable
private fun ErrorCard(
    error: String,
    onRetry: () -> Unit,
    compact: Boolean = false
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                SolatPanel,
                RoundedCornerShape(12.dp)
            )
            .padding(if (compact) 9.dp else 14.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Text(
            error.ifBlank {
                "Data waktu solat belum tersedia."
            },
            color = SolatOrange,
            fontSize = if (compact) 9.sp else 12.sp
        )

        Button(
            onClick = onRetry,
            contentPadding = PaddingValues(
                horizontal = 10.dp,
                vertical = 4.dp
            ),
            colors = ButtonDefaults.buttonColors(
                containerColor = SolatAccent,
                contentColor = SolatBg
            )
        ) {
            Text(
                "CUBA SEMULA",
                fontSize = 10.sp
            )
        }
    }
}

// ============================================================
// TETAPAN ZON
// ============================================================

@Composable
private fun ZoneModeCard(
    mode: String,
    onModeChange: (String) -> Unit,
    onChooseZone: () -> Unit,
    selectedZone: String,
    zonesLoading: Boolean,
    compact: Boolean = false
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                SolatPanel,
                RoundedCornerShape(12.dp)
            )
            .padding(if (compact) 8.dp else 12.dp),
        verticalArrangement = Arrangement.spacedBy(
            if (compact) 5.dp else 8.dp
        )
    ) {
        Text(
            "TETAPAN ZON WAKTU SOLAT",
            color = SolatAccent,
            fontWeight = FontWeight.Bold,
            fontSize = if (compact) 9.sp else 10.sp
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            FilterChip(
                selected = mode == MODE_AUTO,
                onClick = {
                    onModeChange(MODE_AUTO)
                },
                label = {
                    Text(
                        if (compact) "GPS" else "Automatik GPS",
                        fontSize = if (compact) 9.sp else 11.sp
                    )
                },
                modifier = Modifier.weight(1f),
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = SolatAccent,
                    selectedLabelColor = SolatBg
                )
            )

            FilterChip(
                selected = mode == MODE_MANUAL,
                onClick = {
                    onModeChange(MODE_MANUAL)
                },
                label = {
                    Text(
                        "Manual",
                        fontSize = if (compact) 9.sp else 11.sp
                    )
                },
                modifier = Modifier.weight(1f),
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = SolatAccent,
                    selectedLabelColor = SolatBg
                )
            )
        }

        if (mode == MODE_MANUAL) {
            OutlinedButton(
                onClick = onChooseZone,
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(
                    horizontal = 5.dp,
                    vertical = if (compact) 2.dp else 6.dp
                )
            ) {
                Text(
                    if (selectedZone.isBlank()) {
                        if (zonesLoading) {
                            "Memuatkan zon..."
                        } else {
                            "PILIH ZON JAKIM"
                        }
                    } else {
                        "ZON: $selectedZone  •  TUKAR"
                    },
                    color = SolatWhite,
                    fontSize = if (compact) 8.sp else 11.sp
                )
            }
        } else {
            Text(
                "Zon ditentukan secara automatik menggunakan GPS.",
                color = SolatMuted,
                fontSize = if (compact) 8.sp else 10.sp
            )
        }
    }
}

// ============================================================
// MAKLUMAT ZON
// Latitud dan longitud tidak dipaparkan.
// GPS masih digunakan untuk mendapatkan zon automatik.
// ============================================================

@Composable
private fun ZoneDetailsCard(
    mode: String,
    zoneCode: String,
    zone: PrayerZone?,
    latitude: Double,
    longitude: Double,
    zoneError: String,
    compact: Boolean = false
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                SolatPanel,
                RoundedCornerShape(12.dp)
            )
            .padding(if (compact) 8.dp else 12.dp),
        verticalArrangement = Arrangement.spacedBy(
            if (compact) 5.dp else 7.dp
        )
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "MAKLUMAT ZON",
                color = SolatAccent,
                fontSize = if (compact) 9.sp else 10.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )

            Text(
                if (mode == MODE_AUTO) "GPS AUTO" else "MANUAL",
                color = SolatBlue,
                fontSize = 8.sp,
                fontWeight = FontWeight.Bold
            )
        }

        ZoneInfoRow(
            "Kod JAKIM",
            zoneCode.ifBlank { "Belum dikenal pasti" },
            compact
        )

        ZoneInfoRow(
            "Negeri",
            zone?.state?.ifBlank { "Tidak dinyatakan" }
                ?: "Belum tersedia",
            compact
        )

        ZoneInfoRow(
            "Daerah",
            zone?.district?.ifBlank { "Tidak dinyatakan" }
                ?: "Belum tersedia",
            compact
        )

        HorizontalDivider(
            color = SolatMuted.copy(alpha = 0.25f)
        )

        Text(
            if (mode == MODE_AUTO) {
                if (latitude == 0.0 && longitude == 0.0) {
                    "Menunggu pengesanan GPS..."
                } else {
                    "Lokasi GPS aktif. Zon ditentukan secara automatik."
                }
            } else {
                "Zon manual JAKIM sedang digunakan."
            },
            color = SolatMuted,
            fontSize = if (compact) 8.sp else 9.sp
        )

        if (zoneError.isNotBlank()) {
            Text(
                zoneError,
                color = SolatOrange,
                fontSize = 8.sp
            )
        }
    }
}

@Composable
private fun ZoneInfoRow(
    label: String,
    value: String,
    compact: Boolean = false
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top
    ) {
        Text(
            label,
            color = SolatMuted,
            fontSize = if (compact) 8.sp else 10.sp,
            modifier = Modifier.weight(0.85f)
        )

        Text(
            value,
            color = SolatWhite,
            fontSize = if (compact) 8.sp else 10.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1.15f)
        )
    }
}

// ============================================================
// COUNTDOWN WAKTU SOLAT
// ============================================================

@Composable
private fun CountdownCard(
    prayer: NextPrayer,
    now: Long,
    compact: Boolean = false
) {
    val remaining = (prayer.epoch - now).coerceAtLeast(0L)

    val hours = remaining / 3600L
    val minutes = (remaining % 3600L) / 60L
    val seconds = remaining % 60L

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                SolatPanel,
                RoundedCornerShape(12.dp)
            )
            .padding(
                horizontal = 10.dp,
                vertical = if (compact) 6.dp else 14.dp
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(
            if (compact) 1.dp else 4.dp
        )
    ) {
        Text(
            "WAKTU SOLAT BERIKUTNYA",
            color = SolatMuted,
            fontSize = if (compact) 8.sp else 10.sp
        )

        Text(
            prayer.name,
            color = SolatAccent,
            fontSize = if (compact) 15.sp else 22.sp,
            fontWeight = FontWeight.Bold
        )

        Text(
            String.format(
                Locale.US,
                "%02d:%02d:%02d",
                hours,
                minutes,
                seconds
            ),
            color = SolatWhite,
            fontSize = if (compact) 23.sp else 30.sp,
            fontWeight = FontWeight.Black,
            maxLines = 1
        )

        Text(
            "Jam : Minit : Saat",
            color = SolatMuted,
            fontSize = 7.sp
        )
    }
}

// ============================================================
// GRAFIK KEDUDUKAN MATAHARI
// ============================================================

@Composable
private fun SunPositionGraphic(
    sunrise: Long,
    sunset: Long,
    now: Long,
    compact: Boolean = false
) {
    val progress = if (sunset > sunrise) {
        (
            (now - sunrise).toFloat() /
                (sunset - sunrise).toFloat()
        ).coerceIn(0f, 1f)
    } else {
        0f
    }

    val isDaylight = now in sunrise..sunset

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                SolatPanel,
                RoundedCornerShape(12.dp)
            )
            .padding(if (compact) 7.dp else 12.dp),
        verticalArrangement = Arrangement.spacedBy(
            if (compact) 2.dp else 5.dp
        )
    ) {
        Text(
            "KEDUDUKAN MATAHARI",
            color = SolatAccent,
            fontSize = if (compact) 9.sp else 11.sp,
            fontWeight = FontWeight.Bold
        )

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (compact) 65.dp else 105.dp)
        ) {
            val left = 18f
            val right = size.width - 18f
            val base = size.height - 9f
            val top = 7f

            val arc = Path().apply {
                moveTo(left, base)
                cubicTo(
                    left,
                    top - 8f,
                    right,
                    top - 8f,
                    right,
                    base
                )
            }

            drawPath(
                path = arc,
                color = SolatMuted.copy(alpha = 0.8f),
                style = Stroke(width = 2.5f)
            )

            drawLine(
                color = SolatMuted.copy(alpha = 0.35f),
                start = Offset(left, base),
                end = Offset(right, base),
                strokeWidth = 2f
            )

            val sunX = left + (right - left) * progress

            val sunY = base -
                (base - top) *
                sin(Math.PI.toFloat() * progress)

            drawCircle(
                color = SolatOrange.copy(alpha = 0.25f),
                radius = if (compact) 13f else 17f,
                center = Offset(sunX, sunY)
            )

            drawCircle(
                color = SolatOrange,
                radius = if (compact) 7f else 10f,
                center = Offset(sunX, sunY)
            )

            drawCircle(
                color = Color.White,
                radius = 3f,
                center = Offset(sunX, sunY)
            )

            drawCircle(
                color = SolatAccent,
                radius = 3.5f,
                center = Offset(left, base)
            )

            drawCircle(
                color = SolatOrange,
                radius = 3.5f,
                center = Offset(right, base)
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    "SYURUK",
                    color = SolatMuted,
                    fontSize = 7.sp
                )

                Text(
                    formatPrayerTime(sunrise),
                    color = SolatWhite,
                    fontSize = if (compact) 9.sp else 12.sp
                )
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    if (isDaylight) "SIANG" else "MALAM",
                    color = SolatAccent,
                    fontSize = if (compact) 8.sp else 10.sp,
                    fontWeight = FontWeight.Bold
                )

                Text(
                    if (isDaylight) {
                        "${(progress * 100).toInt()}% perjalanan siang"
                    } else {
                        "Di luar tempoh siang"
                    },
                    color = SolatMuted,
                    fontSize = 7.sp
                )
            }

            Column(
                horizontalAlignment = Alignment.End
            ) {
                Text(
                    "MAGHRIB",
                    color = SolatMuted,
                    fontSize = 7.sp
                )

                Text(
                    formatPrayerTime(sunset),
                    color = SolatWhite,
                    fontSize = if (compact) 9.sp else 12.sp
                )
            }
        }
    }
}

// ============================================================
// BARIS WAKTU SOLAT POTRET
// ============================================================

@Composable
private fun PrayerTimeRow(
    name: String,
    epoch: Long,
    nextPrayer: NextPrayer?,
    now: Long
) {
    val isNext = nextPrayer?.name == name
    val isPassed = epoch <= now

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                if (isNext) {
                    SolatAccent.copy(alpha = 0.12f)
                } else {
                    SolatPanel
                },
                RoundedCornerShape(12.dp)
            )
            .padding(
                horizontal = 16.dp,
                vertical = 13.dp
            ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            name,
            color = if (isNext) SolatAccent else SolatWhite,
            fontSize = 15.sp,
            fontWeight = if (isNext) {
                FontWeight.Bold
            } else {
                FontWeight.Normal
            },
            modifier = Modifier.weight(1f)
        )

        if (isNext) {
            Text(
                "SETERUSNYA",
                color = SolatAccent,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold
            )

            Spacer(Modifier.width(10.dp))
        }

        Text(
            formatPrayerTime(epoch),
            color = if (isNext) {
                SolatAccent
            } else if (isPassed) {
                SolatMuted
            } else {
                SolatWhite
            },
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

// ============================================================
// API: SENARAI ZON JAKIM
// ============================================================

private suspend fun fetchPrayerZones(
    context: Context
): List<PrayerZone> = withContext(Dispatchers.IO) {

    val prefs = context.getSharedPreferences(
        SOLAT_PREFS,
        Context.MODE_PRIVATE
    )

    val cached = prefs.getString("zones_cache", null)

    val raw = if (!cached.isNullOrBlank()) {
        cached
    } else {
        val response = httpGet(
            "https://api.waktusolat.app/zones"
        )

        prefs.edit()
            .putString("zones_cache", response)
            .apply()

        response
    }

    val root = raw.trim()

    val array = when {
        root.startsWith("[") -> JSONArray(root)

        root.startsWith("{") -> {
            val obj = JSONObject(root)

            obj.optJSONArray("zones")
                ?: obj.optJSONArray("data")
                ?: obj.optJSONArray("results")
                ?: JSONArray()
        }

        else -> JSONArray()
    }

    val result = mutableListOf<PrayerZone>()

    for (i in 0 until array.length()) {
        val item = array.optJSONObject(i) ?: continue

        val code = item.optString(
            "jakimCode",
            item.optString(
                "zone",
                item.optString("code", "")
            )
        ).trim()

        val state = item.optString(
            "negeri",
            item.optString(
                "state",
                item.optString("name", "")
            )
        ).trim()

        val district = item.optString(
            "daerah",
            item.optString(
                "district",
                item.optString(
                    "area",
                    item.optString("kawasan", "")
                )
            )
        ).trim()

        if (code.isNotBlank()) {
            result.add(
                PrayerZone(
                    code = code,
                    state = state,
                    district = district
                )
            )
        }
    }

    result.distinctBy { it.code }.sortedBy { it.code }
}

// ============================================================
// API: WAKTU SOLAT GPS
// ============================================================

private suspend fun fetchPrayerMonthByGps(
    context: Context,
    latitude: Double,
    longitude: Double
): PrayerMonth = withContext(Dispatchers.IO) {

    require(latitude in -90.0..90.0)
    require(longitude in -180.0..180.0)

    val calendar = Calendar.getInstance(
        TimeZone.getTimeZone("Asia/Kuala_Lumpur")
    )

    val year = calendar.get(Calendar.YEAR)
    val month = calendar.get(Calendar.MONTH) + 1

    val locationKey = String.format(
        Locale.US,
        "%.2f_%.2f",
        latitude,
        longitude
    ).replace('.', '_')

    val cacheKey = "prayer_gps_${locationKey}_${year}_${month}"

    fetchAndParsePrayerMonth(
        context,
        cacheKey,
        "https://api.waktusolat.app/v2/solat/gps/" +
            "$latitude/$longitude?year=$year&month=$month"
    )
}

// ============================================================
// API: WAKTU SOLAT ZON MANUAL
// ============================================================

private suspend fun fetchPrayerMonthByZone(
    context: Context,
    zone: String
): PrayerMonth = withContext(Dispatchers.IO) {

    require(zone.matches(Regex("[A-Za-z0-9_-]+"))) {
        "Kod zon tidak sah"
    }

    val calendar = Calendar.getInstance(
        TimeZone.getTimeZone("Asia/Kuala_Lumpur")
    )

    val year = calendar.get(Calendar.YEAR)
    val month = calendar.get(Calendar.MONTH) + 1

    val cacheKey = "prayer_zone_${zone}_${year}_${month}"

    fetchAndParsePrayerMonth(
        context,
        cacheKey,
        "https://api.waktusolat.app/v2/solat/" +
            "$zone?year=$year&month=$month"
    )
}

// ============================================================
// API: PARSE DAN CACHE JADUAL
// ============================================================

private suspend fun fetchAndParsePrayerMonth(
    context: Context,
    cacheKey: String,
    url: String
): PrayerMonth = withContext(Dispatchers.IO) {

    val prefs = context.getSharedPreferences(
        SOLAT_PREFS,
        Context.MODE_PRIVATE
    )

    val cachedJson = prefs.getString(cacheKey, null)

    val cachedAt = prefs.getLong(
        "${cacheKey}_time",
        0L
    )

    val rawJson = if (
        cachedJson != null &&
        System.currentTimeMillis() - cachedAt <
        24L * 60L * 60L * 1000L
    ) {
        cachedJson
    } else {
        val response = httpGet(url)

        prefs.edit()
            .putString(cacheKey, response)
            .putLong(
                "${cacheKey}_time",
                System.currentTimeMillis()
            )
            .apply()

        response
    }

    val root = JSONObject(rawJson)

    val zone = root.optString(
        "zone",
        root.optString("jakimCode", "")
    )

    val prayers = root.optJSONArray("prayers")
        ?: error("Data jadual solat tidak sah")

    val days = mutableListOf<PrayerDay>()

    for (i in 0 until prayers.length()) {
        val item = prayers.optJSONObject(i) ?: continue

        days.add(
            PrayerDay(
                day = item.optInt("day"),
                fajr = item.optLong("fajr"),
                syuruk = item.optLong("syuruk"),
                dhuhr = item.optLong("dhuhr"),
                asr = item.optLong("asr"),
                maghrib = item.optLong("maghrib"),
                isha = item.optLong("isha")
            )
        )
    }

    check(days.isNotEmpty()) {
        "Jadual waktu solat kosong"
    }

    PrayerMonth(
        zone = zone,
        days = days
    )
}

// ============================================================
// HTTP REQUEST
// ============================================================

private fun httpGet(url: String): String {
    val connection =
        URL(url).openConnection() as HttpURLConnection

    connection.connectTimeout = 15000
    connection.readTimeout = 15000
    connection.requestMethod = "GET"

    connection.setRequestProperty(
        "Accept",
        "application/json"
    )

    return try {
        val status = connection.responseCode

        check(status in 200..299) {
            "API HTTP $status"
        }

        connection.inputStream
            .bufferedReader()
            .use { it.readText() }
    } finally {
        connection.disconnect()
    }
}

// ============================================================
// CARI WAKTU SOLAT BERIKUTNYA
// ============================================================

private fun findNextPrayer(
    month: PrayerMonth?,
    today: PrayerDay?,
    now: Long
): NextPrayer? {
    if (month == null || today == null) return null

    val candidates = mutableListOf<NextPrayer>()

    candidates.add(NextPrayer("Subuh", today.fajr))
    candidates.add(NextPrayer("Zohor", today.dhuhr))
    candidates.add(NextPrayer("Asar", today.asr))
    candidates.add(NextPrayer("Maghrib", today.maghrib))
    candidates.add(NextPrayer("Isyak", today.isha))

    val tomorrowDay = if (
        today.day == month.days.maxOfOrNull { it.day }
    ) {
        1
    } else {
        today.day + 1
    }

    val tomorrow = month.days.firstOrNull {
        it.day == tomorrowDay
    }

    if (tomorrow != null) {
        candidates.add(
            NextPrayer("Subuh", tomorrow.fajr)
        )
    }

    return candidates
        .filter { it.epoch > now }
        .minByOrNull { it.epoch }
}

// ============================================================
// FORMAT MASA
// ============================================================

private fun formatPrayerTime(epoch: Long): String {
    if (epoch <= 0L) return "--:--"

    val formatter = SimpleDateFormat(
        "HH:mm",
        Locale.getDefault()
    )

    formatter.timeZone = TimeZone.getTimeZone(
        "Asia/Kuala_Lumpur"
    )

    return formatter.format(Date(epoch * 1000L))
}

// ============================================================
// CARI ACTIVITY
// ============================================================

private fun Context.findActivity(): Activity? {
    var current = this

    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }

    return null
}

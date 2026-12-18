
package com.panduplus.app

import android.content.Context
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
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

private const val SOLAT_PREFS = "pandup_plus_prayer_cache"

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

private data class NextPrayer(
    val name: String,
    val epoch: Long
)

@Composable
fun PrayerTimesPanel(
    latitude: Double,
    longitude: Double,
    onClose: () -> Unit
) {
    val context = LocalContext.current

    var schedule by remember {
        mutableStateOf<PrayerMonth?>(null)
    }

    var loading by remember {
        mutableStateOf(true)
    }

    var error by remember {
        mutableStateOf("")
    }

    var retryKey by remember {
        mutableStateOf(0)
    }

    var now by remember {
        mutableLongStateOf(System.currentTimeMillis() / 1000L)
    }

    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis() / 1000L
            delay(1000L)
        }
    }

    LaunchedEffect(latitude, longitude, retryKey) {
        loading = true
        error = ""

        try {
            schedule = fetchPrayerMonth(
                context = context,
                latitude = latitude,
                longitude = longitude
            )

            if (schedule == null) {
                error = "Jadual waktu solat tidak tersedia."
            }
        } catch (e: Exception) {
            schedule = null
            error = "Tidak dapat memuatkan waktu solat. Semak internet dan lokasi GPS."
        }

        loading = false
    }

    val todayCalendar = remember(now) {
        Calendar.getInstance(
            TimeZone.getTimeZone("Asia/Kuala_Lumpur")
        ).apply {
            timeInMillis = now * 1000L
        }
    }

    val today = todayCalendar.get(Calendar.DAY_OF_MONTH)

    val todaySchedule = schedule?.days?.firstOrNull {
        it.day == today
    }

    val nextPrayer = remember(todaySchedule, schedule, now) {
        findNextPrayer(schedule, todaySchedule, now)
    }

    AlertDialog(
        onDismissRequest = onClose,
        containerColor = SolatBg,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        "WAKTU SOLAT",
                        color = SolatAccent,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )

                    Text(
                        "Jadual harian dan kedudukan matahari",
                        color = SolatMuted,
                        fontSize = 10.sp
                    )
                }

                TextButton(onClick = onClose) {
                    Text("TUTUP", color = SolatMuted)
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 560.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                when {
                    loading -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(160.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(
                                color = SolatAccent
                            )
                        }
                    }

                    todaySchedule != null -> {
                        Text(
                            "ZON ${schedule?.zone ?: "--"}",
                            color = SolatMuted,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )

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

                        Text(
                            "JADUAL WAKTU SOLAT HARI INI",
                            color = SolatAccent,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )

                        PrayerTimeRow(
                            "Subuh",
                            todaySchedule.fajr,
                            nextPrayer,
                            now
                        )

                        PrayerTimeRow(
                            "Syuruk",
                            todaySchedule.syuruk,
                            null,
                            now
                        )

                        PrayerTimeRow(
                            "Zohor",
                            todaySchedule.dhuhr,
                            nextPrayer,
                            now
                        )

                        PrayerTimeRow(
                            "Asar",
                            todaySchedule.asr,
                            nextPrayer,
                            now
                        )

                        PrayerTimeRow(
                            "Maghrib",
                            todaySchedule.maghrib,
                            nextPrayer,
                            now
                        )

                        PrayerTimeRow(
                            "Isyak",
                            todaySchedule.isha,
                            nextPrayer,
                            now
                        )
                    }

                    else -> {
                        Text(
                            error.ifBlank {
                                "Data waktu solat belum tersedia."
                            },
                            color = SolatOrange,
                            fontSize = 12.sp
                        )

                        Button(
                            onClick = {
                                loading = true
                                retryKey++
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = SolatAccent,
                                contentColor = SolatBg
                            )
                        ) {
                            Text("CUBA SEMULA")
                        }
                    }
                }
            }
        },
        confirmButton = {}
    )
}

@Composable
private fun CountdownCard(
    prayer: NextPrayer,
    now: Long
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
                RoundedCornerShape(16.dp)
            )
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            "WAKTU SOLAT BERIKUTNYA",
            color = SolatMuted,
            fontSize = 10.sp
        )

        Spacer(Modifier.height(5.dp))

        Text(
            prayer.name,
            color = SolatAccent,
            fontSize = 22.sp,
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
            fontSize = 32.sp,
            fontWeight = FontWeight.Black
        )

        Text(
            "Jam : Minit : Saat",
            color = SolatMuted,
            fontSize = 9.sp
        )
    }
}

@Composable
private fun SunPositionGraphic(
    sunrise: Long,
    sunset: Long,
    now: Long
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
                RoundedCornerShape(16.dp)
            )
            .padding(12.dp)
    ) {
        Text(
            "KEDUDUKAN MATAHARI",
            color = SolatAccent,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold
        )

        Spacer(Modifier.height(8.dp))

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(105.dp)
        ) {
            val left = 22f
            val right = size.width - 22f
            val base = size.height - 12f
            val top = 8f

            val arc = Path().apply {
                moveTo(left, base)

                // Gunakan cubicTo untuk melukis lengkung matahari.
                cubicTo(
                    left,
                    top - 20f,
                    right,
                    top - 20f,
                    right,
                    base
                )
            }

            drawPath(
                path = arc,
                color = SolatMuted,
                style = Stroke(width = 3f)
            )

            drawLine(
                color = SolatMuted.copy(alpha = 0.5f),
                start = Offset(left, base),
                end = Offset(right, base),
                strokeWidth = 2f
            )

            val sunX = left + (right - left) * progress

            val sunY = base -
                (base - top) * sin(
                    Math.PI.toFloat() * progress
                )

            drawCircle(
                color = SolatOrange,
                radius = 7f,
                center = Offset(left, base)
            )

            drawCircle(
                color = SolatOrange,
                radius = 7f,
                center = Offset(right, base)
            )

            if (isDaylight) {
                drawCircle(
                    color = SolatOrange,
                    radius = 11f,
                    center = Offset(sunX, sunY)
                )

                drawCircle(
                    color = Color.White,
                    radius = 4f,
                    center = Offset(sunX, sunY)
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    "TERBIT",
                    color = SolatMuted,
                    fontSize = 9.sp
                )

                Text(
                    formatPrayerTime(sunrise),
                    color = SolatWhite,
                    fontSize = 12.sp
                )
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    if (isDaylight) "SIANG" else "MALAM",
                    color = SolatAccent,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold
                )

                Text(
                    if (isDaylight) {
                        "${(progress * 100).toInt()}% perjalanan siang"
                    } else {
                        "Matahari di luar laluan siang"
                    },
                    color = SolatMuted,
                    fontSize = 9.sp
                )
            }

            Column(
                horizontalAlignment = Alignment.End
            ) {
                Text(
                    "TERBENAM",
                    color = SolatMuted,
                    fontSize = 9.sp
                )

                Text(
                    formatPrayerTime(sunset),
                    color = SolatWhite,
                    fontSize = 12.sp
                )
            }
        }
    }
}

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
                RoundedCornerShape(9.dp)
            )
            .padding(
                horizontal = 12.dp,
                vertical = 9.dp
            ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            name,
            color = if (isNext) SolatAccent else SolatWhite,
            fontSize = 12.sp,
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
                fontSize = 8.sp,
                fontWeight = FontWeight.Bold
            )

            Spacer(Modifier.width(8.dp))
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
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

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

private suspend fun fetchPrayerMonth(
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

    // Cache diasingkan mengikut lokasi.
    val locationKey = String.format(
        Locale.US,
        "%.2f_%.2f",
        latitude,
        longitude
    ).replace('.', '_')

    val cacheKey = "prayer_${locationKey}_${year}_${month}"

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
        val url =
            "https://api.waktusolat.app/v2/solat/gps/" +
                "$latitude/$longitude?year=$year&month=$month"

        val connection =
            URL(url).openConnection() as HttpURLConnection

        connection.connectTimeout = 12000
        connection.readTimeout = 12000
        connection.requestMethod = "GET"
        connection.setRequestProperty(
            "Accept",
            "application/json"
        )

        try {
            val status = connection.responseCode

            check(status in 200..299) {
                "Waktu Solat API HTTP $status"
            }

            val response = connection.inputStream
                .bufferedReader()
                .use { it.readText() }

            prefs.edit()
                .putString(cacheKey, response)
                .putLong(
                    "${cacheKey}_time",
                    System.currentTimeMillis()
                )
                .apply()

            response
        } finally {
            connection.disconnect()
        }
    }

    val root = JSONObject(rawJson)

    val zone = root.optString("zone", "--")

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

private fun formatPrayerTime(epoch: Long): String {
    if (epoch <= 0L) return "--:--"

    val formatter = SimpleDateFormat(
        "HH:mm",
        Locale.getDefault()
    )

    formatter.timeZone = TimeZone.getTimeZone(
        "Asia/Kuala_Lumpur"
    )

    return formatter.format(
        Date(epoch * 1000L)
    )
}

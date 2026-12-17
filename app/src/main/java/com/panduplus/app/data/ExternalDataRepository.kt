
package com.panduplus.app.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

data class ExternalLiveData(
    val nextPrayerText: String = "Waktu solat tidak tersedia",
    val weatherTempText: String = "--°C",
    val fuelSummaryText: String = "Harga petrol tidak tersedia",
    val fuelSubText: String = "Sumber: data.gov.my"
)

class ExternalDataRepository {

    suspend fun fetchAllLiveData(
        lat: Double = 3.1390,
        lon: Double = 101.6869,
        zone: String = "WLY01"
    ): ExternalLiveData = withContext(Dispatchers.IO) {

        val prayer = fetchNextPrayer(zone)
        val weather = fetchCurrentWeather(lat, lon)
        val fuel = fetchMalaysiaFuelPrice()

        ExternalLiveData(
            nextPrayerText = prayer,
            weatherTempText = weather,
            fuelSummaryText = fuel.first,
            fuelSubText = fuel.second
        )
    }

    private fun fetchNextPrayer(zone: String): String {
        return runCatching {
            val url = "https://api.waktusolat.app/v2/solat/$zone"
            val root = JSONObject(httpGet(url))

            val prayers = when {
                root.has("prayers") ->
                    root.optJSONArray("prayers")

                root.has("prayerTime") ->
                    root.optJSONArray("prayerTime")

                root.has("data") ->
                    root.optJSONArray("data")

                else -> null
            } ?: return@runCatching "Waktu solat tidak tersedia"

            val today = SimpleDateFormat(
                "yyyy-MM-dd",
                Locale.US
            ).format(Date())

            val todayDay = SimpleDateFormat(
                "d",
                Locale.US
            ).format(Date()).toInt()

            val now = System.currentTimeMillis() / 1000L

            for (i in 0 until prayers.length()) {
                val item = prayers.optJSONObject(i) ?: continue

                val dateText = item.optString("date", "")
                val day = item.optInt("day", -1)

                val isToday =
                    dateText.contains(today) ||
                    day == todayDay

                if (!isToday) continue

                val slots = listOf(
                    "Subuh" to "fajr",
                    "Zohor" to "dhuhr",
                    "Asar" to "asr",
                    "Maghrib" to "maghrib",
                    "Isyak" to "isha"
                )

                for ((name, key) in slots) {
                    val prayerTime = readEpoch(item, key)

                    if (prayerTime > now) {
                        val formatted = SimpleDateFormat(
                            "HH:mm",
                            Locale.US
                        ).format(Date(prayerTime * 1000L))

                        return@runCatching "$name $formatted"
                    }
                }
            }

            "Waktu solat seterusnya tidak ditemui"

        }.getOrElse {
            "Waktu solat tidak tersedia"
        }
    }

    private fun readEpoch(
        item: JSONObject,
        key: String
    ): Long {
        val value = item.opt(key) ?: return 0L

        return when (value) {
            is Number -> {
                val number = value.toLong()
                if (number > 10_000_000_000L) {
                    number / 1000L
                } else {
                    number
                }
            }

            is String -> {
                value.toLongOrNull()
                    ?: parseTimeString(value)
            }

            else -> 0L
        }
    }

    private fun parseTimeString(value: String): Long {
        val formats = listOf(
            "HH:mm",
            "HH:mm:ss",
            "yyyy-MM-dd'T'HH:mm:ss"
        )

        for (pattern in formats) {
            try {
                val formatter = SimpleDateFormat(
                    pattern,
                    Locale.US
                )
                formatter.timeZone = TimeZone.getTimeZone(
                    "Asia/Kuala_Lumpur"
                )

                val parsed = formatter.parse(value)
                    ?: continue

                return parsed.time / 1000L

            } catch (_: Exception) {
                // Cuba format seterusnya.
            }
        }

        return 0L
    }

    private fun fetchCurrentWeather(
        lat: Double,
        lon: Double
    ): String {
        return runCatching {
            require(lat in -90.0..90.0)
            require(lon in -180.0..180.0)

            val url =
                "https://api.open-meteo.com/v1/forecast" +
                "?latitude=$lat" +
                "&longitude=$lon" +
                "&current=temperature_2m" +
                "&timezone=Asia%2FKuala_Lumpur"

            val root = JSONObject(httpGet(url))
            val current = root.getJSONObject("current")
            val temperature = current.getDouble("temperature_2m")

            String.format(
                Locale.US,
                "%.0f°C",
                temperature
            )

        }.getOrDefault("--°C")
    }

    private fun fetchMalaysiaFuelPrice(): Pair<String, String> {
        return runCatching {
            val url =
                "https://api.data.gov.my/data-catalogue" +
                "?id=fuelprice&limit=100"

            val response = JSONArray(httpGet(url))

            if (response.length() == 0) {
                return@runCatching Pair(
                    "Harga petrol tidak tersedia",
                    "Sumber: data.gov.my"
                )
            }

            var latest: JSONObject? = null
            var latestDate = ""

            for (i in 0 until response.length()) {
                val item = response.optJSONObject(i) ?: continue

                if (
                    item.optString("series_type")
                        .isNotBlank() &&
                    item.optString("series_type") != "level"
                ) {
                    continue
                }

                val date = item.optString("date", "")

                if (date > latestDate) {
                    latestDate = date
                    latest = item
                }
            }

            val item = latest
                ?: response.optJSONObject(0)
                ?: return@runCatching Pair(
                    "Harga petrol tidak tersedia",
                    "Sumber: data.gov.my"
                )

            val ron95 = item.optDouble("ron95", Double.NaN)
            val ron97 = item.optDouble("ron97", Double.NaN)
            val budi95 = item.optDouble(
                "ron95_budi95",
                Double.NaN
            )

            val main = if (ron95.isFinite()) {
                if (budi95.isFinite()) {
                    String.format(
                        Locale.US,
                        "RON95 RM%.2f | BUDI95 RM%.2f",
                        ron95,
                        budi95
                    )
                } else {
                    String.format(
                        Locale.US,
                        "RON95 RM%.2f",
                        ron95
                    )
                }
            } else {
                "Harga RON95 tidak tersedia"
            }

            val sub = if (ron97.isFinite()) {
                String.format(
                    Locale.US,
                    "RON97 RM%.2f | %s",
                    ron97,
                    latestDate
                )
            } else {
                "Tarikh data: $latestDate"
            }

            Pair(main, sub)

        }.getOrElse {
            Pair(
                "Harga petrol tidak tersedia",
                "Sumber: data.gov.my"
            )
        }
    }

    private fun httpGet(urlString: String): String {
        val connection = (
            URL(urlString).openConnection() as HttpURLConnection
        ).apply {
            requestMethod = "GET"
            connectTimeout = 10000
            readTimeout = 10000
            setRequestProperty(
                "Accept",
                "application/json"
            )
            setRequestProperty(
                "User-Agent",
                "PanduPlus-Android/1.0"
            )
        }

        try {
            val status = connection.responseCode

            val stream = if (status in 200..299) {
                connection.inputStream
            } else {
                connection.errorStream
            } ?: error("HTTP $status")

            val body = stream.bufferedReader().use {
                it.readText()
            }

            if (status !in 200..299) {
                error("HTTP $status: $body")
            }

            return body

        } finally {
            connection.disconnect()
        }
    }
}

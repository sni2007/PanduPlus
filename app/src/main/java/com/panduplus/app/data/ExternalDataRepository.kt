package com.panduplus.app.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

data class ExternalLiveData(
    val nextPrayerText: String = "Maghrib 19:21",
    val weatherTempText: String = "31°C",
    val fuelSummaryText: String = "RON95: RM3.42 (BUDI: RM1.99)",
    val fuelSubText: String = "RON97: RM3.75 • Sumber: data.gov.my"
)

class ExternalDataRepository {

    suspend fun fetchAllLiveData(
        lat: Double = 3.1390,
        lon: Double = 101.6869,
        zone: String = "WLY01"
    ): ExternalLiveData = withContext(Dispatchers.IO) {
        val prayer = fetchNextPrayer(zone)
        val weather = fetchCurrentWeather(lat, lon)
        val (fuelMain, fuelSub) = fetchMalaysiaFuelPrice()

        ExternalLiveData(
            nextPrayerText = prayer,
            weatherTempText = weather,
            fuelSummaryText = fuelMain,
            fuelSubText = fuelSub
        )
    }

    private fun fetchNextPrayer(zone: String): String {
        return runCatching {
            val jsonStr = httpGet("https://waktusolat.app")
            val root = JSONObject(jsonStr)
            val prayers = root.getJSONArray("prayers")
            val todayDay = Calendar.getInstance().get(Calendar.DAY_OF_MONTH)

            for (i in 0 until prayers.length()) {
                val item = prayers.getJSONObject(i)
                if (item.optInt("day") == todayDay) {
                    val nowEpoch = System.currentTimeMillis() / 1000L
                    val slots = listOf(
                        "Subuh" to item.optLong("fajr"),
                        "Zohor" to item.optLong("dhuhr"),
                        "Asar" to item.optLong("asr"),
                        "Maghrib" to item.optLong("maghrib"),
                        "Isyak" to item.optLong("isha")
                    )
                    val fmt = SimpleDateFormat("HH:mm", Locale.getDefault())
                    for ((name, epoch) in slots) {
                        if (epoch > nowEpoch) {
                            return@runCatching "$name ${fmt.format(epoch * 1000L)}"
                        }
                    }
                    return@runCatching "Subuh Esok"
                }
            }
            "JAKIM ($zone)"
        }.getOrDefault("JAKIM ($zone)")
    }

    private fun fetchCurrentWeather(lat: Double, lon: Double): String {
        return runCatching {
            val url = "https://open-meteo.com"
            val jsonStr = httpGet(url)
            val current = JSONObject(jsonStr).getJSONObject("current")
            val temp = current.getDouble("temperature_2m")
            "${String.format(Locale.US, "%.0f", temp)}°C"
        }.getOrDefault("31°C")
    }

    private fun fetchMalaysiaFuelPrice(): Pair<String, String> {
        return runCatching {
            val url = "https://data.gov.my"
            val arr = JSONArray(httpGet(url))
            if (arr.length() > 0) {
                val latest = arr.getJSONObject(0)
                val ron95 = latest.optDouble("ron95", 3.42)
                val budi95 = latest.optDouble("ron95_budi95", 1.99)
                val ron97 = latest.optDouble("ron97", 3.75)
                val main = String.format(Locale.US, "RON95: RM%.2f (BUDI: RM%.2f)", ron95, budi95)
                val sub = String.format(Locale.US, "RON97: RM%.2f • data.gov.my", ron97)
                return@runCatching Pair(main, sub)
            }
            Pair("RON95: RM3.42 (BUDI: RM1.99)", "RON97: RM3.75")
        }.getOrDefault(Pair("RON95: RM3.42 (BUDI: RM1.99)", "RON97: RM3.75"))
    }

    private fun httpGet(urlString: String): String {
        val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 5000
            readTimeout = 5000
            setRequestProperty("Accept", "application/json")
        }
        return try {
            conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }
}

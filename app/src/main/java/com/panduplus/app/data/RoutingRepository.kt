
package com.panduplus.app.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale

data class RouteStep(
    val instruction: String,
    val distanceMeters: Double,
    val durationSeconds: Double,
    val type: String
)

data class RouteResult(
    val distanceMeters: Double,
    val durationSeconds: Double,
    val geometry: String,
    val steps: List<RouteStep>
)

class RoutingRepository {

    suspend fun searchDestination(query: String): List<String> =
        withContext(Dispatchers.IO) {
            require(query.isNotBlank()) { "Destinasi kosong" }

            val encoded = URLEncoder.encode(query, "UTF-8")
            val url = URL(
                "https://nominatim.openstreetmap.org/search" +
                    "?q=$encoded&format=json&limit=5"
            )

            val connection = url.openConnection() as HttpURLConnection
            try {
                connection.connectTimeout = 10000
                connection.readTimeout = 10000
                connection.setRequestProperty(
                    "User-Agent",
                    "PanduPlus/1.0 (Android navigation)"
                )

                val body = connection.inputStream.bufferedReader().use {
                    it.readText()
                }

                val array = org.json.JSONArray(body)
                (0 until array.length()).mapNotNull { index ->
                    val item = array.optJSONObject(index)
                    item?.optString("display_name")
                        ?.takeIf { it.isNotBlank() }
                }
            } finally {
                connection.disconnect()
            }
        }

    suspend fun calculateRoute(
        startLat: Double,
        startLon: Double,
        endLat: Double,
        endLon: Double
    ): RouteResult = withContext(Dispatchers.IO) {

        require(startLat in -90.0..90.0)
        require(endLat in -90.0..90.0)
        require(startLon in -180.0..180.0)
        require(endLon in -180.0..180.0)

        val url = URL(
            "https://router.project-osrm.org/route/v1/driving/" +
                "$startLon,$startLat;$endLon,$endLat" +
                "?overview=full&geometries=geojson&steps=true"
        )

        val connection = url.openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 15000
            connection.readTimeout = 20000
            connection.setRequestProperty(
                "User-Agent",
                "PanduPlus/1.0"
            )

            val status = connection.responseCode
            val stream = if (status in 200..299) {
                connection.inputStream
            } else {
                connection.errorStream
            } ?: error("Pelayan laluan tidak memberi respons")

            val body = stream.bufferedReader().use { it.readText() }
            check(status in 200..299) { "Ralat pelayan laluan: HTTP $status" }

            val root = JSONObject(body)
            check(root.optString("code") == "Ok") {
                "Laluan tidak ditemui: ${root.optString("code")}"
            }

            val route = root.getJSONArray("routes").getJSONObject(0)
            val geometry = route.getJSONObject("geometry").toString()
            val legs = route.getJSONArray("legs")
            val steps = mutableListOf<RouteStep>()

            for (legIndex in 0 until legs.length()) {
                val leg = legs.getJSONObject(legIndex)
                val routeSteps = leg.getJSONArray("steps")

                for (stepIndex in 0 until routeSteps.length()) {
                    val step = routeSteps.getJSONObject(stepIndex)
                    val maneuver = step.optJSONObject("maneuver")
                    val modifier = maneuver?.optString("modifier", "")
                        .orEmpty()
                    val type = maneuver?.optString("type", "")
                        .orEmpty()

                    val instruction = buildInstruction(type, modifier)

                    steps.add(
                        RouteStep(
                            instruction = instruction,
                            distanceMeters = step.optDouble("distance"),
                            durationSeconds = step.optDouble("duration"),
                            type = type
                        )
                    )
                }
            }

            RouteResult(
                distanceMeters = route.optDouble("distance"),
                durationSeconds = route.optDouble("duration"),
                geometry = geometry,
                steps = steps
            )
        } finally {
            connection.disconnect()
        }
    }

    private fun buildInstruction(type: String, modifier: String): String {
        val direction = when (modifier.lowercase(Locale.ROOT)) {
            "left" -> "ke kiri"
            "slight left" -> "sedikit ke kiri"
            "sharp left" -> "tajam ke kiri"
            "right" -> "ke kanan"
            "slight right" -> "sedikit ke kanan"
            "sharp right" -> "tajam ke kanan"
            "straight" -> "terus"
            "uturn" -> "pusing balik"
            else -> ""
        }

        return when (type.lowercase(Locale.ROOT)) {
            "depart" -> "Mulakan perjalanan"
            "arrive" -> "Anda tiba di destinasi"
            "turn" -> "Belok $direction"
            "continue" -> if (direction.isNotBlank()) {
                "Terus $direction"
            } else "Teruskan perjalanan"
            "new name" -> "Ikut jalan baharu"
            "merge" -> "Masuk ke laluan $direction"
            "roundabout", "rotary" -> "Masuk bulatan"
            "fork" -> "Ikut cabang $direction"
            "end of road" -> "Di hujung jalan, belok $direction"
            "on ramp" -> "Masuk susur $direction"
            "off ramp" -> "Keluar susur $direction"
            else -> "Teruskan perjalanan"
        }
    }
}

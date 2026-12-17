
package com.panduplus.app.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale

data class DestinationResult(
    val name: String,
    val latitude: Double,
    val longitude: Double
)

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

    companion object {
        private const val USER_AGENT =
            "PanduPlus/1.0 (https://github.com/sni2007/PanduPlus)"

        // Malaysia dan negara jiran.
        private const val SUPPORTED_COUNTRIES =
            "my,sg,th,bn,id"
    }

    suspend fun searchDestination(
        query: String
    ): List<DestinationResult> = withContext(Dispatchers.IO) {

        require(query.isNotBlank()) {
            "Sila masukkan nama destinasi"
        }

        val encoded = URLEncoder.encode(
            query.trim(),
            "UTF-8"
        )

        val url = URL(
            "https://nominatim.openstreetmap.org/search" +
                "?q=$encoded" +
                "&format=jsonv2" +
                "&limit=8" +
                "&countrycodes=$SUPPORTED_COUNTRIES" +
                "&accept-language=ms,en"
        )

        val connection = url.openConnection() as HttpURLConnection

        try {
            connection.connectTimeout = 10000
            connection.readTimeout = 10000
            connection.requestMethod = "GET"

            connection.setRequestProperty(
                "User-Agent",
                USER_AGENT
            )

            connection.setRequestProperty(
                "Accept",
                "application/json"
            )

            val status = connection.responseCode

            check(status in 200..299) {
                "Carian destinasi gagal. HTTP $status"
            }

            val body = connection.inputStream.bufferedReader().use {
                it.readText()
            }

            val array = JSONArray(body)
            val results = mutableListOf<DestinationResult>()

            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue

                val name = item.optString("display_name")
                val lat = item.optString("lat").toDoubleOrNull()
                val lon = item.optString("lon").toDoubleOrNull()

                if (
                    name.isNotBlank() &&
                    lat != null &&
                    lon != null &&
                    lat in -90.0..90.0 &&
                    lon in -180.0..180.0
                ) {
                    results.add(
                        DestinationResult(
                            name = name,
                            latitude = lat,
                            longitude = lon
                        )
                    )
                }
            }

            results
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
            connection.requestMethod = "GET"

            connection.setRequestProperty(
                "User-Agent",
                USER_AGENT
            )

            val status = connection.responseCode

            val stream = if (status in 200..299) {
                connection.inputStream
            } else {
                connection.errorStream
            } ?: error("Pelayan laluan tidak memberi respons")

            val body = stream.bufferedReader().use {
                it.readText()
            }

            check(status in 200..299) {
                "Pengiraan laluan gagal. HTTP $status"
            }

            val root = JSONObject(body)

            check(root.optString("code") == "Ok") {
                when (root.optString("code")) {
                    "NoRoute" ->
                        "Tiada laluan jalan raya ditemui"

                    "NoSegment" ->
                        "Lokasi tidak berhampiran jalan raya"

                    else ->
                        "Laluan gagal dikira: ${root.optString("code")}"
                }
            }

            val routes = root.getJSONArray("routes")

            check(routes.length() > 0) {
                "Tiada laluan ditemui"
            }

            val route = routes.getJSONObject(0)

            val geometry = route
                .getJSONObject("geometry")
                .toString()

            val legs = route.getJSONArray("legs")
            val steps = mutableListOf<RouteStep>()

            for (legIndex in 0 until legs.length()) {
                val leg = legs.getJSONObject(legIndex)
                val routeSteps = leg.getJSONArray("steps")

                for (stepIndex in 0 until routeSteps.length()) {
                    val step = routeSteps.getJSONObject(stepIndex)

                    val maneuver = step.optJSONObject("maneuver")

                    val modifier = maneuver
                        ?.optString("modifier", "")
                        .orEmpty()

                    val type = maneuver
                        ?.optString("type", "")
                        .orEmpty()

                    steps.add(
                        RouteStep(
                            instruction = buildInstruction(
                                type,
                                modifier
                            ),
                            distanceMeters = step.optDouble(
                                "distance",
                                0.0
                            ),
                            durationSeconds = step.optDouble(
                                "duration",
                                0.0
                            ),
                            type = type
                        )
                    )
                }
            }

            RouteResult(
                distanceMeters = route.optDouble("distance", 0.0),
                durationSeconds = route.optDouble("duration", 0.0),
                geometry = geometry,
                steps = steps
            )
        } finally {
            connection.disconnect()
        }
    }

    private fun buildInstruction(
        type: String,
        modifier: String
    ): String {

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

            "turn" -> if (direction.isNotBlank()) {
                "Belok $direction"
            } else {
                "Ikut arahan belokan"
            }

            "continue" -> if (direction.isNotBlank()) {
                "Terus $direction"
            } else {
                "Teruskan perjalanan"
            }

            "new name" -> "Ikut jalan baharu"

            "merge" -> if (direction.isNotBlank()) {
                "Masuk ke laluan $direction"
            } else {
                "Masuk ke laluan utama"
            }

            "roundabout", "rotary" -> "Masuk bulatan"

            "fork" -> if (direction.isNotBlank()) {
                "Ikut cabang $direction"
            } else {
                "Ikut cabang jalan"
            }

            "end of road" -> if (direction.isNotBlank()) {
                "Di hujung jalan, belok $direction"
            } else {
                "Di hujung jalan"
            }

            "on ramp" -> "Masuk susur $direction"
            "off ramp" -> "Keluar susur $direction"

            else -> "Teruskan perjalanan"
        }
    }
}

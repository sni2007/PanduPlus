
package com.panduplus.app

import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

import org.json.JSONObject
import org.maplibre.android.MapLibre
import org.maplibre.android.annotations.Marker
import org.maplibre.android.annotations.MarkerOptions
import org.maplibre.android.annotations.Polyline
import org.maplibre.android.annotations.PolylineOptions
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView

private const val OPEN_FREE_MAP_STYLE =
    "https://tiles.openfreemap.org/styles/liberty"

@Composable
fun OpenStreetMapView(
    modifier: Modifier = Modifier,
    latitude: Double,
    longitude: Double,
    gpsActive: Boolean,
    recenterSignal: Int,
    routeGeometry: String? = null
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val mapView = remember(context) {
        MapLibre.getInstance(context.applicationContext)

        MapView(context).apply {
            onCreate(null)
        }
    }

    var mapInstance by remember(mapView) {
        mutableStateOf<MapLibreMap?>(null)
    }

    var userMarker by remember(mapView) {
        mutableStateOf<Marker?>(null)
    }

    var routeLine by remember(mapView) {
        mutableStateOf<Polyline?>(null)
    }

    var styleReady by remember(mapView) {
        mutableStateOf(false)
    }

    var initialCameraSet by remember(mapView) {
        mutableStateOf(false)
    }

    var autoCentered by remember(mapView) {
        mutableStateOf(false)
    }

    // Urus lifecycle MapView.
    DisposableEffect(mapView, lifecycleOwner) {
        var started = false
        var resumed = false
        var destroyed = false

        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> {
                    if (!started && !destroyed) {
                        mapView.onStart()
                        started = true
                    }
                }

                Lifecycle.Event.ON_RESUME -> {
                    if (!resumed && !destroyed) {
                        mapView.onResume()
                        resumed = true
                    }
                }

                Lifecycle.Event.ON_PAUSE -> {
                    if (resumed && !destroyed) {
                        mapView.onPause()
                        resumed = false
                    }
                }

                Lifecycle.Event.ON_STOP -> {
                    if (started && !destroyed) {
                        mapView.onStop()
                        started = false
                    }
                }

                Lifecycle.Event.ON_DESTROY -> {
                    if (!destroyed) {
                        mapView.onDestroy()
                        destroyed = true
                    }
                }

                else -> Unit
            }
        }

        lifecycleOwner.lifecycle.addObserver(observer)

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)

            if (!destroyed) {
                if (resumed) {
                    mapView.onPause()
                }

                if (started) {
                    mapView.onStop()
                }

                mapView.onDestroy()
                destroyed = true
            }
        }
    }

    // Muatkan peta.
    LaunchedEffect(mapView) {
        mapView.getMapAsync { map ->
            mapInstance = map

            map.setStyle(OPEN_FREE_MAP_STYLE) {
                styleReady = true
            }
        }
    }

    // Penanda lokasi GPS.
    LaunchedEffect(
        mapInstance,
        styleReady,
        latitude,
        longitude,
        gpsActive
    ) {
        val map = mapInstance ?: return@LaunchedEffect

        if (!styleReady) return@LaunchedEffect

        if (
            latitude !in -90.0..90.0 ||
            longitude !in -180.0..180.0
        ) {
            return@LaunchedEffect
        }

        val position = LatLng(latitude, longitude)

        if (userMarker == null) {
            userMarker = map.addMarker(
                MarkerOptions()
                    .position(position)
                    .title("Lokasi semasa")
            )
        } else {
            userMarker?.position = position
        }

        if (!initialCameraSet) {
            map.cameraPosition =
                CameraPosition.Builder()
                    .target(position)
                    .zoom(14.0)
                    .build()

            initialCameraSet = true
        }

        if (gpsActive && !autoCentered) {
            map.animateCamera(
                CameraUpdateFactory.newLatLngZoom(
                    position,
                    15.0
                ),
                500
            )

            autoCentered = true
        }
    }

    // Paparkan laluan daripada OSRM.
    LaunchedEffect(
        mapInstance,
        styleReady,
        routeGeometry
    ) {
        val map = mapInstance ?: return@LaunchedEffect

        if (!styleReady) return@LaunchedEffect

        routeLine?.let {
            map.removePolyline(it)
            routeLine = null
        }

        if (routeGeometry.isNullOrBlank()) {
            return@LaunchedEffect
        }

        try {
            val geometry = JSONObject(routeGeometry)

            if (geometry.optString("type") != "LineString") {
                return@LaunchedEffect
            }

            val coordinates = geometry.getJSONArray("coordinates")
            val points = mutableListOf<LatLng>()

            for (index in 0 until coordinates.length()) {
                val coordinate = coordinates.getJSONArray(index)

                val lon = coordinate.getDouble(0)
                val lat = coordinate.getDouble(1)

                if (
                    lat in -90.0..90.0 &&
                    lon in -180.0..180.0
                ) {
                    points.add(LatLng(lat, lon))
                }
            }

            if (points.size >= 2) {
                routeLine = map.addPolyline(
                    PolylineOptions()
                        .addAll(points)
                        .color(android.graphics.Color.CYAN)
                        .width(5f)
                )
            }
        } catch (_: Exception) {
            routeLine = null
        }
    }

    // Pusatkan semula peta.
    LaunchedEffect(
        recenterSignal,
        mapInstance,
        styleReady,
        latitude,
        longitude
    ) {
        if (recenterSignal <= 0 || !styleReady) {
            return@LaunchedEffect
        }

        val map = mapInstance ?: return@LaunchedEffect

        if (
            latitude !in -90.0..90.0 ||
            longitude !in -180.0..180.0
        ) {
            return@LaunchedEffect
        }

        map.animateCamera(
            CameraUpdateFactory.newLatLngZoom(
                LatLng(latitude, longitude),
                15.0
            ),
            500
        )
    }

    AndroidView(
        factory = {
            mapView
        },
        modifier = modifier
    )
}

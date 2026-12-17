
package com.panduplus.app

import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

import org.maplibre.android.MapLibre
import org.maplibre.android.annotations.Marker
import org.maplibre.android.annotations.MarkerOptions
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
    recenterSignal: Int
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

    var styleReady by remember(mapView) {
        mutableStateOf(false)
    }

    var initialCameraSet by remember(mapView) {
        mutableStateOf(false)
    }

    var autoCentered by remember(mapView) {
        mutableStateOf(false)
    }

    // Urus lifecycle MapView mengikut Activity.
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

    // Bina peta dan muatkan style OpenFreeMap.
    LaunchedEffect(mapView) {
        mapView.getMapAsync { map ->

            mapInstance = map

            map.setStyle(OPEN_FREE_MAP_STYLE) {
                styleReady = true
            }
        }
    }

    // Letakkan dan kemas kini penanda lokasi GPS.
    LaunchedEffect(
        mapInstance,
        styleReady,
        latitude,
        longitude,
        gpsActive
    ) {
        val map = mapInstance ?: return@LaunchedEffect

        if (!styleReady) {
            return@LaunchedEffect
        }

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

        // Tetapkan kamera awal.
        if (!initialCameraSet) {
            map.cameraPosition =
                CameraPosition.Builder()
                    .target(position)
                    .zoom(14.0)
                    .build()

            initialCameraSet = true
        }

        // Ikut lokasi GPS sekali apabila GPS mula mendapat lokasi sebenar.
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

    // Pusatkan semula peta apabila pengguna menekan butang GPS.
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

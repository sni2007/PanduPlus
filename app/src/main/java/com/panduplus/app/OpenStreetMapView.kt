
package com.panduplus.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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

private val MapAccent = Color(0xFF00D1B2)
private val MapBackground = Color(0xFF09121B)
private val MapText = Color(0xFFF4F8FA)
private val MapMuted = Color(0xFF91A5B3)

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

    val validLocation =
        latitude in -90.0..90.0 &&
        longitude in -180.0..180.0 &&
        !(latitude == 0.0 && longitude == 0.0)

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

    var mapError by remember(mapView) {
        mutableStateOf("")
    }

    var initialCameraSet by remember(mapView) {
        mutableStateOf(false)
    }

    var autoCentered by remember(mapView) {
        mutableStateOf(false)
    }

    // =====================================================
    // MAPVIEW LIFECYCLE
    // Pastikan MapView menerima keadaan lifecycle semasa.
    // =====================================================

    DisposableEffect(mapView, lifecycleOwner) {

        var started = false
        var resumed = false
        var destroyed = false

        fun syncLifecycle(state: Lifecycle.State) {

            if (destroyed) return

            val shouldStart =
                state.isAtLeast(Lifecycle.State.STARTED)

            val shouldResume =
                state.isAtLeast(Lifecycle.State.RESUMED)

            if (shouldStart && !started) {
                mapView.onStart()
                started = true
            }

            if (shouldResume && !resumed) {
                mapView.onResume()
                resumed = true
            }

            if (!shouldResume && resumed) {
                mapView.onPause()
                resumed = false
            }

            if (!shouldStart && started) {
                mapView.onStop()
                started = false
            }
        }

        val observer = LifecycleEventObserver { _, _ ->
            val state = lifecycleOwner.lifecycle.currentState

            if (state == Lifecycle.State.DESTROYED) {
                if (!destroyed) {
                    if (resumed) {
                        mapView.onPause()
                        resumed = false
                    }

                    if (started) {
                        mapView.onStop()
                        started = false
                    }

                    mapView.onDestroy()
                    destroyed = true
                }
            } else {
                syncLifecycle(state)
            }
        }

        lifecycleOwner.lifecycle.addObserver(observer)

        // Penting: observer mungkin ditambah ketika Activity
        // sudah STARTED atau RESUMED. Aktifkan MapView terus.
        syncLifecycle(lifecycleOwner.lifecycle.currentState)

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)

            if (!destroyed) {
                if (resumed) {
                    mapView.onPause()
                    resumed = false
                }

                if (started) {
                    mapView.onStop()
                    started = false
                }

                mapView.onDestroy()
                destroyed = true
            }
        }
    }

    // =====================================================
    // LOAD MAP
    // =====================================================

    LaunchedEffect(mapView) {

        mapError = ""
        styleReady = false

        try {
            mapView.getMapAsync { map ->

                mapInstance = map

                // Tetapan kawalan peta.
                map.uiSettings.apply {
                    isCompassEnabled = true
                    isRotateGesturesEnabled = true
                    isZoomGesturesEnabled = true
                    isScrollGesturesEnabled = true
                    isTiltGesturesEnabled = false
                    isDoubleTapGesturesEnabled = true
                }

                // Gaya peta OpenFreeMap.
                try {
                    map.setStyle(OPEN_FREE_MAP_STYLE) {

                        styleReady = true
                        mapError = ""

                    }
                } catch (error: Exception) {
                    mapError =
                        error.message ?: "Gagal memuatkan gaya peta."
                }
            }
        } catch (error: Exception) {
            mapError =
                error.message ?: "Peta tidak dapat dimulakan."
        }
    }

    // =====================================================
    // GPS MARKER
    // =====================================================

    LaunchedEffect(
        mapInstance,
        styleReady,
        latitude,
        longitude,
        gpsActive
    ) {

        val map = mapInstance ?: return@LaunchedEffect

        if (!styleReady || !validLocation) {
            return@LaunchedEffect
        }

        val position = LatLng(
            latitude,
            longitude
        )

        try {

            if (userMarker == null) {

                userMarker = map.addMarker(
                    MarkerOptions()
                        .position(position)
                        .title("Lokasi semasa")
                        .snippet("PanduPlus GPS")
                )

            } else {

                userMarker?.position = position
            }

            // Tetapkan kamera pertama kali.
            if (!initialCameraSet) {

                map.cameraPosition =
                    CameraPosition.Builder()
                        .target(position)
                        .zoom(15.0)
                        .build()

                initialCameraSet = true
            }

            // Pusatkan kamera apabila GPS mula aktif.
            if (gpsActive && !autoCentered) {

                map.animateCamera(
                    CameraUpdateFactory.newLatLngZoom(
                        position,
                        16.0
                    ),
                    700
                )

                autoCentered = true
            }

        } catch (error: Exception) {
            mapError =
                error.message ?: "Gagal memaparkan lokasi GPS."
        }
    }

    // =====================================================
    // PAPARAN LALUAN
    // =====================================================

    LaunchedEffect(
        mapInstance,
        styleReady,
        routeGeometry
    ) {

        val map = mapInstance ?: return@LaunchedEffect

        if (!styleReady) return@LaunchedEffect

        routeLine?.let {
            try {
                map.removePolyline(it)
            } catch (_: Exception) {
            }

            routeLine = null
        }

        if (routeGeometry.isNullOrBlank()) {
            return@LaunchedEffect
        }

        try {

            val geometry = JSONObject(routeGeometry)

            if (
                geometry.optString("type") != "LineString"
            ) {
                return@LaunchedEffect
            }

            val coordinates =
                geometry.getJSONArray("coordinates")

            val points = mutableListOf<LatLng>()

            for (index in 0 until coordinates.length()) {

                val coordinate =
                    coordinates.getJSONArray(index)

                val lon = coordinate.getDouble(0)
                val lat = coordinate.getDouble(1)

                if (
                    lat in -90.0..90.0 &&
                    lon in -180.0..180.0
                ) {
                    points.add(
                        LatLng(lat, lon)
                    )
                }
            }

            if (points.size >= 2) {

                routeLine = map.addPolyline(
                    PolylineOptions()
                        .addAll(points)
                        .color(
                            android.graphics.Color.rgb(
                                0,
                                209,
                                178
                            )
                        )
                        .width(6f)
                )

                // Paparkan keseluruhan laluan.
                val bounds =
                    org.maplibre.android.geometry.LatLngBounds
                        .fromLatLngs(points)

                map.animateCamera(
                    CameraUpdateFactory.newLatLngBounds(
                        bounds,
                        70
                    ),
                    700
                )
            }

        } catch (error: Exception) {
            mapError =
                error.message ?: "Gagal memaparkan laluan."
        }
    }

    // =====================================================
    // BUTANG PUSAT GPS
    // =====================================================

    LaunchedEffect(
        recenterSignal,
        mapInstance,
        styleReady,
        latitude,
        longitude
    ) {

        if (recenterSignal <= 0) {
            return@LaunchedEffect
        }

        val map = mapInstance ?: return@LaunchedEffect

        if (!styleReady || !validLocation) {
            return@LaunchedEffect
        }

        try {

            map.animateCamera(
                CameraUpdateFactory.newLatLngZoom(
                    LatLng(latitude, longitude),
                    16.0
                ),
                600
            )

        } catch (error: Exception) {
            mapError =
                error.message ?: "Gagal memusatkan GPS."
        }
    }

    // =====================================================
    // PAPARAN MAP
    // =====================================================

    Box(
        modifier = modifier
            .background(MapBackground)
    ) {

        AndroidView(
            factory = {
                mapView
            },
            modifier = Modifier.fillMaxSize()
        )

        // Status peta.
        if (!styleReady) {

            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .background(
                        MapBackground.copy(alpha = 0.85f),
                        RoundedCornerShape(12.dp)
                    )
                    .padding(
                        horizontal = 18.dp,
                        vertical = 12.dp
                    )
            ) {
                Text(
                    text = if (mapError.isNotBlank()) {
                        "PETA TIDAK DAPAT DIMUATKAN"
                    } else {
                        "MEMUATKAN PETA..."
                    },
                    color = if (mapError.isNotBlank()) {
                        Color(0xFFFFB45E)
                    } else {
                        MapAccent
                    },
                    fontSize = 11.sp
                )
            }
        }

        // Status lokasi.
        if (styleReady && !validLocation) {

            Text(
                text = "MENUNGGU KOORDINAT GPS",
                color = MapText,
                fontSize = 10.sp,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(12.dp)
                    .background(
                        MapBackground.copy(alpha = 0.85f),
                        RoundedCornerShape(8.dp)
                    )
                    .padding(9.dp)
            )
        }

        if (mapError.isNotBlank() && styleReady) {

            Text(
                text = mapError,
                color = Color(0xFFFFB45E),
                fontSize = 9.sp,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(10.dp)
                    .background(
                        MapBackground.copy(alpha = 0.9f),
                        RoundedCornerShape(8.dp)
                    )
                    .padding(8.dp)
            )
        }
    }
}

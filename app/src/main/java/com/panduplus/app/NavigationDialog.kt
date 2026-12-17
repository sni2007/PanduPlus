
package com.panduplus.app

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.panduplus.app.data.DestinationResult
import com.panduplus.app.data.RouteResult
import com.panduplus.app.data.RoutingRepository
import kotlinx.coroutines.launch
import java.util.Locale

@Composable
fun NavigationDialog(
    currentLatitude: Double,
    currentLongitude: Double,
    onRouteReady: (RouteResult) -> Unit,
    onDismiss: () -> Unit
) {
    val repository = remember {
        RoutingRepository()
    }

    val scope = rememberCoroutineScope()

    var query by remember {
        mutableStateOf("")
    }

    var destinations by remember {
        mutableStateOf<List<DestinationResult>>(emptyList())
    }

    var selectedDestination by remember {
        mutableStateOf<DestinationResult?>(null)
    }

    var loading by remember {
        mutableStateOf(false)
    }

    var errorMessage by remember {
        mutableStateOf("")
    }

    var routeSummary by remember {
        mutableStateOf("")
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF142330),
        title = {
            Text(
                "PANDUPLUS NAVIGATION",
                color = Color(0xFF00D1B2)
            )
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {

                OutlinedTextField(
                    value = query,
                    onValueChange = {
                        query = it
                        errorMessage = ""
                        selectedDestination = null
                        routeSummary = ""
                    },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = {
                        Text("Cari destinasi")
                    },
                    placeholder = {
                        Text("Contoh: KLCC, Johor Bahru, Singapore")
                    }
                )

                Button(
                    onClick = {
                        if (query.isBlank() || loading) {
                            return@Button
                        }

                        scope.launch {
                            loading = true
                            errorMessage = ""
                            destinations = emptyList()
                            selectedDestination = null

                            try {
                                destinations =
                                    repository.searchDestination(query)

                                if (destinations.isEmpty()) {
                                    errorMessage =
                                        "Tiada destinasi ditemui."
                                }
                            } catch (exception: Exception) {
                                errorMessage =
                                    exception.message
                                        ?: "Carian gagal. Cuba lagi."
                            } finally {
                                loading = false
                            }
                        }
                    },
                    enabled = query.isNotBlank() && !loading,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        if (loading) "SEDANG MENCARI..."
                        else "CARI DESTINASI"
                    )
                }

                if (destinations.isNotEmpty()) {
                    Text(
                        "PILIH DESTINASI",
                        color = Color(0xFF00D1B2),
                        fontSize = 11.sp
                    )

                    LazyColumn(
                        modifier = Modifier.heightIn(max = 190.dp)
                    ) {
                        items(destinations) { destination ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        selectedDestination = destination
                                        errorMessage = ""
                                        routeSummary = ""
                                    }
                                    .padding(vertical = 9.dp)
                            ) {
                                Text(
                                    destination.name,
                                    color = Color.White,
                                    fontSize = 12.sp
                                )

                                Text(
                                    String.format(
                                        Locale.US,
                                        "%.5f, %.5f",
                                        destination.latitude,
                                        destination.longitude
                                    ),
                                    color = Color(0xFF91A5B3),
                                    fontSize = 10.sp
                                )
                            }

                            HorizontalDivider(
                                color = Color(0xFF304654)
                            )
                        }
                    }
                }

                selectedDestination?.let { destination ->
                    Text(
                        "DESTINASI DIPILIH",
                        color = Color(0xFF00D1B2),
                        fontSize = 11.sp
                    )

                    Text(
                        destination.name,
                        color = Color.White,
                        fontSize = 12.sp
                    )

                    Button(
                        onClick = {
                            if (loading) {
                                return@Button
                            }

                            scope.launch {
                                loading = true
                                errorMessage = ""
                                routeSummary = ""

                                try {
                                    val route =
                                        repository.calculateRoute(
                                            startLat = currentLatitude,
                                            startLon = currentLongitude,
                                            endLat = destination.latitude,
                                            endLon = destination.longitude
                                        )

                                    val distanceKm =
                                        route.distanceMeters / 1000.0

                                    val durationMinutes =
                                        (route.durationSeconds / 60.0).toInt()

                                    routeSummary = String.format(
                                        Locale.US,
                                        "Jarak: %.1f km\nAnggaran masa: %d minit",
                                        distanceKm,
                                        durationMinutes
                                    )

                                    onRouteReady(route)
                                } catch (exception: Exception) {
                                    errorMessage =
                                        exception.message
                                            ?: "Laluan gagal dikira."
                                } finally {
                                    loading = false
                                }
                            }
                        },
                        enabled = !loading,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            if (loading) "MENGIRA LALUAN..."
                            else "KIRA LALUAN"
                        )
                    }
                }

                if (routeSummary.isNotBlank()) {
                    Text(
                        routeSummary,
                        color = Color(0xFF00D1B2),
                        fontSize = 13.sp
                    )
                }

                if (errorMessage.isNotBlank()) {
                    Text(
                        errorMessage,
                        color = Color(0xFFFFB45E),
                        fontSize = 12.sp
                    )
                }

                Text(
                    "Carian meliputi Malaysia, Singapura, Thailand, Brunei dan Indonesia.",
                    color = Color(0xFF91A5B3),
                    fontSize = 10.sp
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    "TUTUP",
                    color = Color(0xFF00D1B2)
                )
            }
        }
    )
}

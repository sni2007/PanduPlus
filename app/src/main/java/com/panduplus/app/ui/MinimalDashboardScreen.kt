package com.panduplus.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.panduplus.app.data.DashboardState
import com.panduplus.app.data.SideWidgetType

val BgDark = Color(0xFF0D0F12)
val CardDark = Color(0xFF171A21)
val AccentTeal = Color(0xFF00D1B2)
val TextPrimary = Color(0xFFF3F4F6)
val TextMuted = Color(0xFF9CA3AF)

@Composable
fun MinimalDashboardScreen(
    state: DashboardState,
    onNavigateQuery: (String) -> Unit,
    onCycleSideWidget: () -> Unit
) {
    var activeTab by remember { mutableStateOf("THEATER") }
    var isFullscreen by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgDark)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(CardDark)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (state.isProUser) "PANDUPLUS PRO" else "PANDUPLUS",
                    color = AccentTeal,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
                Text(state.currentTime, color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Text("•  ${state.nextPrayer}", color = TextMuted, fontSize = 13.sp)
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TabChip("Teater", activeTab == "THEATER") { activeTab = "THEATER" }
                TabChip("Info", activeTab == "MEDIA") { activeTab = "MEDIA" }
                if (state.isProUser) {
                    TabChip(if (isFullscreen) "Kecilkan" else "Penuh", isFullscreen) {
                        isFullscreen = !isFullscreen
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .weight(0.7f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(16.dp))
                    .background(CardDark)
                    .padding(14.dp),
                contentAlignment = Alignment.Center
            ) {
                if (activeTab == "MEDIA") {
                    Text(
                        text = state.currentLyrics,
                        color = TextPrimary,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.SemiBold,
                        lineHeight = 32.sp
                    )
                } else {
                    WebTheaterView(
                        isCarMoving = state.isMoving,
                        passengerMode = state.passengerMode && state.isProUser
                    )
                }
            }

            if (!isFullscreen) {
                Column(
                    modifier = Modifier
                        .weight(0.3f)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(CardDark)
                            .clickable { onCycleSideWidget() }
                            .padding(14.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        when (state.activeSideWidget) {
                            SideWidgetType.SPEED_WEATHER -> {
                                Column {
                                    Text(
                                        text = "${state.speedKmh} km/j",
                                        color = AccentTeal,
                                        fontSize = 28.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "Cuaca: ${state.weatherTemp} • Sentuh tukar",
                                        color = TextMuted,
                                        fontSize = 12.sp
                                    )
                                }
                            }
                            SideWidgetType.FUEL_PRICE -> {
                                Column {
                                    Text(
                                        text = state.fuelMainText,
                                        color = TextPrimary,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = state.fuelSubText,
                                        color = TextMuted,
                                        fontSize = 11.sp
                                    )
                                }
                            }
                            SideWidgetType.EV_CHARGER -> {
                                Column {
                                    Text(
                                        text = "Pengecas EV",
                                        color = AccentTeal,
                                        fontSize = 17.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "Guna Singgah di bawah",
                                        color = TextMuted,
                                        fontSize = 12.sp
                                    )
                                }
                            }
                        }
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(CardDark)
                            .padding(12.dp),
                        verticalArrangement = Arrangement.SpaceEvenly
                    ) {
                        Text(
                            text = "SINGGAH PANTAS",
                            color = TextMuted,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                        QuickStopButton("Masjid Terdekat") {
                            onNavigateQuery("geo:0,0?q=Masjid")
                        }
                        QuickStopButton("Stesen Minyak / EV") {
                            onNavigateQuery("geo:0,0?q=Petrol+Station+EV+Charger")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TabChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) AccentTeal else Color(0xFF222731))
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Text(
            text = label,
            color = if (selected) BgDark else TextPrimary,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun QuickStopButton(label: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFF222731))
            .clickable { onClick() }
            .padding(vertical = 8.dp, horizontal = 10.dp)
    ) {
        Text(
            text = label,
            color = TextPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

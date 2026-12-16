package com.panduplus.app.data

enum class SideWidgetType {
    SPEED_WEATHER,
    FUEL_PRICE,
    EV_CHARGER
}

data class DashboardState(
    val speedKmh: Int = 0,
    val isMoving: Boolean = false,
    val currentTime: String = "--:--",
    val nextPrayer: String = "Memuatkan...",
    val weatherTemp: String = "--°C",
    val fuelMainText: String = "RON95: RM3.42 (BUDI: RM1.99)",
    val fuelSubText: String = "RON97: RM3.75",
    val currentLyrics: String = "PanduPlus Sedia • Pilih Teater untuk YouTube/TV",
    val passengerMode: Boolean = false,
    val isProUser: Boolean = false,
    val activeSideWidget: SideWidgetType = SideWidgetType.SPEED_WEATHER
)

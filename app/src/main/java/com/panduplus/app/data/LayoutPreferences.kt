package com.panduplus.app.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "panduplus_prefs")

data class UserSettings(
    val passengerMode: Boolean = false,
    val sideWidget: SideWidgetType = SideWidgetType.SPEED_WEATHER,
    val tncAccepted: Boolean = false
)

class LayoutPreferences(private val context: Context) {
    private val passengerModeKey = booleanPreferencesKey("passenger_mode")
    private val sideWidgetKey = stringPreferencesKey("side_widget")
    private val tncAcceptedKey = booleanPreferencesKey("tnc_accepted")

    val settingsFlow: Flow<UserSettings> = context.dataStore.data.map { prefs ->
        val passenger = prefs[passengerModeKey] ?: false
        val tnc = prefs[tncAcceptedKey] ?: false
        val widgetName = prefs[sideWidgetKey] ?: SideWidgetType.SPEED_WEATHER.name
        val widget = runCatching { SideWidgetType.valueOf(widgetName) }
            .getOrDefault(SideWidgetType.SPEED_WEATHER)
        UserSettings(
            passengerMode = passenger,
            sideWidget = widget,
            tncAccepted = tnc
        )
    }

    suspend fun setPassengerMode(enabled: Boolean) {
        context.dataStore.edit { it[passengerModeKey] = enabled }
    }

    suspend fun setSideWidget(type: SideWidgetType) {
        context.dataStore.edit { it[sideWidgetKey] = type.name }
    }

    suspend fun setTncAccepted(accepted: Boolean) {
        context.dataStore.edit { it[tncAcceptedKey] = accepted }
    }
}

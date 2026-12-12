package com.familiasegura.platform

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.cash.sqldelight.db.SqlDriver
import com.familiasegura.domain.model.GeoPoint
import io.ktor.client.engine.HttpClientEngine

const val OPENFREEMAP_STYLE_URL = "https://tiles.openfreemap.org/styles/liberty"

expect fun createDatabaseDriver(): SqlDriver

expect fun createHttpClientEngine(): HttpClientEngine

expect fun currentEpochSeconds(): Long

interface SecureStorage {
    fun saveAuthToken(token: String)
    fun getAuthToken(): String?
    fun clear()
}

interface LocationTracker {
    fun startTracking(tripId: String)
    fun stopTracking()
}

interface GeofenceEngine {
    fun registerDestination(placeId: String, center: GeoPoint, radiusMeters: Int)
    fun clearAll()
}

interface AlertSoundController {
    fun playSosTone()
    fun stopTone()
}

interface WhatsAppShareLauncher {
    fun shareText(message: String)
}

expect fun provideSecureStorage(): SecureStorage
expect fun provideLocationTracker(): LocationTracker
expect fun provideGeofenceEngine(): GeofenceEngine
expect fun provideAlertSoundController(): AlertSoundController
expect fun provideWhatsAppShareLauncher(): WhatsAppShareLauncher

@Composable
expect fun MapPickerView(
    center: GeoPoint,
    radiusMeters: Int,
    onCenterChanged: (GeoPoint) -> Unit,
    modifier: Modifier = Modifier,
)

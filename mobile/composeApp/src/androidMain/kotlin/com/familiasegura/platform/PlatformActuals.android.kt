package com.familiasegura.platform

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.android.AndroidSqliteDriver
import com.familiasegura.data.local.db.FamiliaSeguraDb
import com.familiasegura.domain.model.GeoPoint
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.okhttp.OkHttp
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style

object AndroidPlatformHolder {
    lateinit var appContext: Context
        private set

    fun init(context: Context) {
        appContext = context.applicationContext
    }
}

actual fun createDatabaseDriver(): SqlDriver {
    return AndroidSqliteDriver(
        schema = FamiliaSeguraDb.Schema,
        context = AndroidPlatformHolder.appContext,
        name = "familia_segura.db",
    )
}

actual fun createHttpClientEngine(): HttpClientEngine = OkHttp.create()

actual fun currentEpochSeconds(): Long = System.currentTimeMillis() / 1000L

private class AndroidSecureStorage(private val context: Context) : SecureStorage {
    private val prefs by lazy {
        context.getSharedPreferences("familia_segura_secure_prefs", Context.MODE_PRIVATE)
    }

    override fun saveAuthToken(token: String) {
        prefs.edit().putString("auth_token", token).apply()
    }

    override fun getAuthToken(): String? = prefs.getString("auth_token", null)

    override fun clear() {
        prefs.edit().clear().apply()
    }
}

private class AndroidLocationTrackerStub : LocationTracker {
    override fun startTracking(tripId: String) {
        // Se conectará al ForegroundService en Fase 3.
    }

    override fun stopTracking() {
        // Se conectará al ForegroundService en Fase 3.
    }
}

private class AndroidGeofenceEngineStub : GeofenceEngine {
    override fun registerDestination(placeId: String, center: GeoPoint, radiusMeters: Int) {
        // Se conectará a GeofencingClient en Fase 3.
    }

    override fun clearAll() {
        // Se conectará a GeofencingClient en Fase 3.
    }
}

private class AndroidAlertSoundStub : AlertSoundController {
    override fun playSosTone() {
        // Se implementará con RingtoneManager/AudioAttributes en Fase 3.
    }

    override fun stopTone() = Unit
}

private class AndroidWhatsAppShareLauncher(private val context: Context) : WhatsAppShareLauncher {
    override fun shareText(message: String) {
        val intent = Intent(Intent.ACTION_VIEW).apply {
            data = Uri.parse("https://wa.me/?text=${Uri.encode(message)}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}

actual fun provideSecureStorage(): SecureStorage = AndroidSecureStorage(AndroidPlatformHolder.appContext)

actual fun provideLocationTracker(): LocationTracker = AndroidLocationTrackerStub()

actual fun provideGeofenceEngine(): GeofenceEngine = AndroidGeofenceEngineStub()

actual fun provideAlertSoundController(): AlertSoundController = AndroidAlertSoundStub()

actual fun provideWhatsAppShareLauncher(): WhatsAppShareLauncher =
    AndroidWhatsAppShareLauncher(AndroidPlatformHolder.appContext)

@Composable
actual fun MapPickerView(
    center: GeoPoint,
    radiusMeters: Int,
    onCenterChanged: (GeoPoint) -> Unit,
    modifier: Modifier,
) {
    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            MapLibre.getInstance(ctx)
            MapView(ctx).apply {
                onCreate(null)
                getMapAsync { map ->
                    map.setStyle(Style.Builder().fromUri(OPENFREEMAP_STYLE_URL))
                    map.cameraPosition = CameraPosition.Builder()
                        .target(LatLng(center.lat, center.lng))
                        .zoom(15.0)
                        .build()
                    map.addOnMapClickListener { point ->
                        onCenterChanged(GeoPoint(point.latitude, point.longitude))
                        true
                    }
                }
            }
        },
        update = { mapView ->
            mapView.getMapAsync { map ->
                map.cameraPosition = CameraPosition.Builder()
                    .target(LatLng(center.lat, center.lng))
                    .zoom(15.0)
                    .build()
            }
        },
    )
}

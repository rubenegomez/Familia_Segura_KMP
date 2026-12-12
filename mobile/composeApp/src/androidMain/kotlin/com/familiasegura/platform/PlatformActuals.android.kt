package com.familiasegura.platform

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.Ringtone
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.android.AndroidSqliteDriver
import com.familiasegura.data.local.db.FamiliaSeguraDb
import com.familiasegura.domain.model.GeoPoint
import com.google.android.gms.location.Geofence
import com.google.android.gms.location.GeofencingRequest
import com.google.android.gms.location.LocationServices
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.okhttp.OkHttp
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

object AndroidPlatformHolder {
    lateinit var appContext: Context
        private set

    var onRequestRuntimePermissions: (() -> Unit)? = null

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

actual fun currentPlatformName(): String = "ANDROID"

actual fun requestRuntimePermissions() {
    AndroidPlatformHolder.onRequestRuntimePermissions?.invoke()
}

private class AndroidSecureStorage(private val context: Context) : SecureStorage {
    private val prefs by lazy {
        context.getSharedPreferences("familia_segura_secure_prefs", Context.MODE_PRIVATE)
    }

    override fun saveAuthToken(token: String) {
        val encoded = runCatching { encryptWithKeystore(token) }.getOrElse {
            Base64.encodeToString(token.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
        }
        prefs.edit().putString(KEY_AUTH_TOKEN, encoded).apply()
    }

    override fun getAuthToken(): String? {
        val stored = prefs.getString(KEY_AUTH_TOKEN, null) ?: return null
        return runCatching { decryptWithKeystore(stored) }.getOrElse {
            runCatching {
                String(Base64.decode(stored, Base64.NO_WRAP), Charsets.UTF_8)
            }.getOrNull()
        }
    }

    override fun saveServerUrl(url: String) {
        prefs.edit().putString(KEY_SERVER_URL, url).apply()
    }

    override fun getServerUrl(): String? = prefs.getString(KEY_SERVER_URL, null)

    override fun clear() {
        val currentUrl = getServerUrl()
        prefs.edit().clear().apply()
        if (currentUrl != null) {
            saveServerUrl(currentUrl)
        }
    }

    private fun getOrCreateSecretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    private fun encryptWithKeystore(plain: String): String {
        val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
        val iv = Base64.encodeToString(cipher.iv, Base64.NO_WRAP)
        val ct = Base64.encodeToString(cipher.doFinal(plain.toByteArray(Charsets.UTF_8)), Base64.NO_WRAP)
        return "$iv:$ct"
    }

    private fun decryptWithKeystore(encoded: String): String {
        val parts = encoded.split(":", limit = 2)
        require(parts.size == 2)
        val iv = Base64.decode(parts[0], Base64.NO_WRAP)
        val ct = Base64.decode(parts[1], Base64.NO_WRAP)
        val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateSecretKey(), GCMParameterSpec(128, iv))
        return String(cipher.doFinal(ct), Charsets.UTF_8)
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "familia_segura_token_key"
        private const val AES_GCM_TRANSFORMATION = "AES/GCM/NoPadding"
        private const val KEY_AUTH_TOKEN = "auth_token_enc"
        private const val KEY_SERVER_URL = "server_url"
    }
}

private class AndroidLocationTracker(private val context: Context) : LocationTracker {
    override fun startTracking(tripId: String) {
        if (!LocationForegroundService.hasLocationPermission(context)) return
        val intent = Intent(context, LocationForegroundService::class.java).apply {
            action = LocationForegroundService.ACTION_START
        }
        ContextCompat.startForegroundService(context, intent)
    }

    override fun stopTracking() {
        val intent = Intent(context, LocationForegroundService::class.java).apply {
            action = LocationForegroundService.ACTION_STOP
        }
        runCatching { context.startService(intent) }
    }
}

private class AndroidGeofenceEngine(private val context: Context) : GeofenceEngine {
    private val client by lazy { LocationServices.getGeofencingClient(context) }

    private fun geofencePendingIntent(): PendingIntent {
        val intent = Intent(context, GeofenceBroadcastReceiver::class.java)
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
        return PendingIntent.getBroadcast(context, 4103, intent, flags)
    }

    override fun registerDestination(placeId: String, center: GeoPoint, radiusMeters: Int) {
        if (!LocationForegroundService.hasLocationPermission(context)) return
        val geofence = Geofence.Builder()
            .setRequestId(placeId)
            .setCircularRegion(center.lat, center.lng, radiusMeters.toFloat())
            .setExpirationDuration(Geofence.NEVER_EXPIRE)
            .setTransitionTypes(Geofence.GEOFENCE_TRANSITION_ENTER or Geofence.GEOFENCE_TRANSITION_DWELL)
            .setLoiteringDelay(150_000)
            .build()

        val request = GeofencingRequest.Builder()
            .setInitialTrigger(GeofencingRequest.INITIAL_TRIGGER_ENTER)
            .addGeofence(geofence)
            .build()

        runCatching {
            client.addGeofences(request, geofencePendingIntent())
        }
    }

    override fun clearAll() {
        runCatching {
            client.removeGeofences(geofencePendingIntent())
        }
    }
}

private class AndroidAlertSoundController(private val context: Context) : AlertSoundController {
    private var activeRingtone: Ringtone? = null

    override fun playSosTone() {
        stopTone()
        val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        val ringtone = RingtoneManager.getRingtone(context, uri) ?: return
        ringtone.audioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        ringtone.play()
        activeRingtone = ringtone
    }

    override fun stopTone() {
        runCatching { activeRingtone?.stop() }
        activeRingtone = null
    }
}

private class AndroidWhatsAppShareLauncher(private val context: Context) : WhatsAppShareLauncher {
    override fun shareText(message: String) {
        val intent = Intent(Intent.ACTION_VIEW).apply {
            data = Uri.parse("https://wa.me/?text=${Uri.encode(message)}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }
}

actual fun provideSecureStorage(): SecureStorage = AndroidSecureStorage(AndroidPlatformHolder.appContext)

actual fun provideLocationTracker(): LocationTracker = AndroidLocationTracker(AndroidPlatformHolder.appContext)

actual fun provideGeofenceEngine(): GeofenceEngine = AndroidGeofenceEngine(AndroidPlatformHolder.appContext)

actual fun provideAlertSoundController(): AlertSoundController =
    AndroidAlertSoundController(AndroidPlatformHolder.appContext)

actual fun provideWhatsAppShareLauncher(): WhatsAppShareLauncher =
    AndroidWhatsAppShareLauncher(AndroidPlatformHolder.appContext)

@Composable
actual fun MapPickerView(
    center: GeoPoint,
    radiusMeters: Int,
    onCenterChanged: (GeoPoint) -> Unit,
    modifier: Modifier,
) {
    Box(modifier = modifier) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                MapLibre.getInstance(ctx)
                MapView(ctx).apply {
                    onCreate(null)
                    onStart()
                    onResume()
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
            onRelease = { mapView ->
                mapView.onPause()
                mapView.onStop()
                mapView.onDestroy()
            },
        )

        Surface(
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
            shape = MaterialTheme.shapes.small,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(8.dp),
        ) {
            Text(
                text = "Pin: ${((center.lat * 10000).toInt() / 10000.0)}, ${((center.lng * 10000).toInt() / 10000.0)} (${radiusMeters}m)",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }
    }
}

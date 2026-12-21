package com.familiasegura.platform

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.media.AudioAttributes
import android.media.Ringtone
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.view.MotionEvent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Place
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.android.AndroidSqliteDriver
import com.familiasegura.app.MainActivity
import com.familiasegura.app.R
import com.familiasegura.app.SosAlarmDismissReceiver
import com.familiasegura.data.local.db.FamiliaSeguraDb
import com.familiasegura.domain.model.GeoPoint
import com.familiasegura.domain.model.TripRoutine
import com.google.android.gms.location.Geofence
import com.google.android.gms.location.GeofencingRequest
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.firebase.messaging.FirebaseMessaging
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.okhttp.OkHttp
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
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
    var onPermissionsGranted: (() -> Unit)? = null
    var onPickContact: (() -> Unit)? = null
    var pendingContactCallback: ((PickedContact?) -> Unit)? = null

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

private const val CHANNEL_ALERTS = "familia_segura_alerts_v3"
private const val CHANNEL_SOS = "familia_segura_sos_v3"
const val NOTIFICATION_ID_SOS = 9110
internal const val SECURE_PREFS_NAME = "familia_segura_secure_prefs"
internal const val KEY_TRIP_ROUTINES_JSON = "trip_routines_json"

private fun ensureNotificationChannels(context: Context) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        runCatching {
            manager.deleteNotificationChannel("familia_segura_alerts")
            manager.deleteNotificationChannel("familia_segura_sos")
            manager.deleteNotificationChannel("familia_segura_alerts_v2")
            manager.deleteNotificationChannel("familia_segura_sos_v2")
        }

        val normal = NotificationChannel(
            CHANNEL_ALERTS,
            "Avisos de viaje y llegada",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            setSound(null, null)
            enableVibration(true)
            vibrationPattern = longArrayOf(0L, 180L, 90L, 180L)
        }

        val sos = NotificationChannel(
            CHANNEL_SOS,
            "Alarma crítica SOS y ETA vencido",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            setSound(null, null)
            enableVibration(true)
            vibrationPattern = longArrayOf(0L, 500L, 150L, 500L, 150L, 500L, 150L, 500L)
            setBypassDnd(true)
        }
        manager.createNotificationChannel(normal)
        manager.createNotificationChannel(sos)
    }
}

actual fun initializePushNotifications() {
    val context = AndroidPlatformHolder.appContext
    ensureNotificationChannels(context)
    runCatching {
        FirebaseMessaging.getInstance().token.addOnSuccessListener { token ->
            if (!token.isNullOrBlank()) {
                NotificationBridge.updateFcmToken(token)
            }
        }
    }
}

actual fun showLocalStatusBarNotification(
    title: String,
    body: String,
    isCritical: Boolean,
    playChime: Boolean,
    mapUrl: String?,
) {
    val context = AndroidPlatformHolder.appContext
    ensureNotificationChannels(context)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) return
    }
    val channelId = if (isCritical) CHANNEL_SOS else CHANNEL_ALERTS
    val openIntent = Intent(context, MainActivity::class.java).apply {
        putExtra("open_notifications", true)
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
    }
    val pendingIntent = PendingIntent.getActivity(
        context,
        (System.currentTimeMillis() and 0x7FFF).toInt(),
        openIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
    val largeIcon = runCatching {
        BitmapFactory.decodeResource(context.resources, R.mipmap.ic_launcher)
    }.getOrNull()

    val builder = NotificationCompat.Builder(context, channelId)
        .setSmallIcon(R.drawable.ic_stat_familia)
        .apply {
            if (largeIcon != null) setLargeIcon(largeIcon)
        }
        .setContentTitle(title)
        .setContentText(body)
        .setStyle(NotificationCompat.BigTextStyle().bigText(body))
        .setSound(null)
        .setAutoCancel(!isCritical)
        .setContentIntent(pendingIntent)

    if (isCritical) {
        val dismissIntent = Intent(context, SosAlarmDismissReceiver::class.java)
        val dismissPending = PendingIntent.getBroadcast(
            context,
            NOTIFICATION_ID_SOS,
            dismissIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        builder
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setOngoing(true)
            .addAction(
                android.R.drawable.ic_menu_close_clear_cancel,
                "Detener alarma",
                dismissPending,
            )
        if (!mapUrl.isNullOrBlank()) {
            val mapsIntent = Intent(Intent.ACTION_VIEW, Uri.parse(mapUrl)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val mapsPending = PendingIntent.getActivity(
                context,
                NOTIFICATION_ID_SOS + 1,
                mapsIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            builder.addAction(
                android.R.drawable.ic_menu_directions,
                "Cómo llegar",
                mapsPending,
            )
        }
    } else {
        builder
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
    }

    val notification = builder.build()

    val manager = context.getSystemService(NotificationManager::class.java) ?: return
    val id = if (isCritical) {
        NOTIFICATION_ID_SOS
    } else {
        val candidate = (System.currentTimeMillis() and 0x7FFFFFFF).toInt()
        if (candidate == NOTIFICATION_ID_SOS || candidate == 4102) candidate + 1 else candidate
    }
    manager.notify(id, notification)
    if (!isCritical && playChime) {
        SosAlarmPlayer.playTravelChimeOnly(context)
    }
}

actual fun openLocationInMaps(lat: Double, lng: Double, label: String?) {
    val context = AndroidPlatformHolder.appContext
    val navUri = Uri.parse("https://www.google.com/maps/dir/?api=1&destination=$lat,$lng&travelmode=driving")
    val googleMapsIntent = Intent(Intent.ACTION_VIEW, navUri).apply {
        setPackage("com.google.android.apps.maps")
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    if (runCatching { context.startActivity(googleMapsIntent) }.isSuccess) {
        return
    }
    val geoLabel = Uri.encode(label?.takeIf { it.isNotBlank() } ?: "Ubicación")
    val geoIntent = Intent(Intent.ACTION_VIEW, Uri.parse("geo:$lat,$lng?q=$lat,$lng($geoLabel)")).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    if (runCatching { context.startActivity(geoIntent) }.isSuccess) {
        return
    }
    val webIntent = Intent(
        Intent.ACTION_VIEW,
        Uri.parse("https://www.google.com/maps/dir/?api=1&destination=$lat,$lng"),
    ).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(webIntent) }
}

actual fun pickDeviceContact(onResult: (PickedContact?) -> Unit) {
    val launcher = AndroidPlatformHolder.onPickContact
    if (launcher == null) {
        onResult(null)
        return
    }
    AndroidPlatformHolder.pendingContactCallback = onResult
    launcher()
}

@SuppressLint("MissingPermission")
actual fun fetchCurrentLocation(onResult: (GeoPoint?) -> Unit) {
    val context = AndroidPlatformHolder.appContext
    if (!LocationForegroundService.hasLocationPermission(context)) {
        AndroidPlatformHolder.onPermissionsGranted = { fetchCurrentLocation(onResult) }
        requestRuntimePermissions()
        return
    }
    val client = LocationServices.getFusedLocationProviderClient(context)
    try {
        client.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, null)
            .addOnSuccessListener { loc ->
                if (loc != null) {
                    onResult(GeoPoint(loc.latitude, loc.longitude))
                } else {
                    client.lastLocation
                        .addOnSuccessListener { last ->
                            onResult(last?.let { GeoPoint(it.latitude, it.longitude) })
                        }
                        .addOnFailureListener { onResult(null) }
                }
            }
            .addOnFailureListener {
                client.lastLocation
                    .addOnSuccessListener { last ->
                        onResult(last?.let { GeoPoint(it.latitude, it.longitude) })
                    }
                    .addOnFailureListener { onResult(null) }
            }
    } catch (_: SecurityException) {
        onResult(null)
    }
}

private class AndroidSecureStorage(private val context: Context) : SecureStorage {
    private val prefs by lazy {
        context.getSharedPreferences(SECURE_PREFS_NAME, Context.MODE_PRIVATE)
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

    override fun saveEmergencyContact(name: String, phone: String) {
        prefs.edit()
            .putString(KEY_EMERGENCY_NAME, name)
            .putString(KEY_EMERGENCY_PHONE, phone)
            .apply()
    }

    override fun getEmergencyContact(): Pair<String, String> {
        val name = prefs.getString(KEY_EMERGENCY_NAME, "").orEmpty()
        val phone = prefs.getString(KEY_EMERGENCY_PHONE, "").orEmpty()
        return name to phone
    }

    override fun saveEmergencyContactsJson(json: String) {
        prefs.edit().putString(KEY_EMERGENCY_CONTACTS_JSON, json).apply()
    }

    override fun getEmergencyContactsJson(): String? =
        prefs.getString(KEY_EMERGENCY_CONTACTS_JSON, null)

    override fun saveSavedCirclesJson(json: String) {
        val encoded = runCatching { encryptWithKeystore(json) }.getOrElse {
            Base64.encodeToString(json.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
        }
        prefs.edit().putString(KEY_SAVED_CIRCLES_JSON, encoded).apply()
    }

    override fun getSavedCirclesJson(): String? {
        val stored = prefs.getString(KEY_SAVED_CIRCLES_JSON, null) ?: return null
        return runCatching { decryptWithKeystore(stored) }.getOrElse {
            runCatching {
                String(Base64.decode(stored, Base64.NO_WRAP), Charsets.UTF_8)
            }.getOrNull()
        }
    }

    override fun saveSoundEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SOUND_ENABLED, enabled).apply()
    }

    override fun isSoundEnabled(): Boolean = prefs.getBoolean(KEY_SOUND_ENABLED, true)

    override fun hasCompletedTutorial(): Boolean = prefs.getBoolean(KEY_TUTORIAL_COMPLETED, false)

    override fun setTutorialCompleted(completed: Boolean) {
        prefs.edit().putBoolean(KEY_TUTORIAL_COMPLETED, completed).apply()
    }

    override fun getDismissedAlertIds(): Set<String> =
        prefs.getStringSet(KEY_DISMISSED_ALERT_IDS, emptySet()) ?: emptySet()

    override fun saveDismissedAlertIds(ids: Set<String>) {
        prefs.edit().putStringSet(KEY_DISMISSED_ALERT_IDS, ids.toSet()).apply()
    }

    override fun isAdminModeEnabled(): Boolean = prefs.getBoolean(KEY_ADMIN_MODE, false)

    override fun setAdminModeEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_ADMIN_MODE, enabled).apply()
    }

    override fun saveTripRoutinesJson(json: String) {
        prefs.edit().putString(KEY_TRIP_ROUTINES_JSON, json).apply()
    }

    override fun getTripRoutinesJson(): String? =
        prefs.getString(KEY_TRIP_ROUTINES_JSON, null)

    override fun isSosAllCirclesEnabled(): Boolean =
        prefs.getBoolean(KEY_SOS_ALL_CIRCLES, false)

    override fun setSosAllCirclesEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SOS_ALL_CIRCLES, enabled).apply()
    }

    override fun clear() {
        val currentUrl = getServerUrl()
        val tutorialDone = hasCompletedTutorial()
        val adminMode = isAdminModeEnabled()
        prefs.edit().clear().apply()
        if (currentUrl != null) {
            saveServerUrl(currentUrl)
        }
        if (tutorialDone) {
            setTutorialCompleted(true)
        }
        if (adminMode) {
            setAdminModeEnabled(true)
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
        private const val KEY_EMERGENCY_NAME = "emergency_name"
        private const val KEY_EMERGENCY_PHONE = "emergency_phone"
        private const val KEY_EMERGENCY_CONTACTS_JSON = "emergency_contacts_json"
        private const val KEY_SAVED_CIRCLES_JSON = "saved_circles_json_enc"
        private const val KEY_SOUND_ENABLED = "sound_enabled_pref"
        private const val KEY_TUTORIAL_COMPLETED = "tutorial_completed_pref"
        private const val KEY_DISMISSED_ALERT_IDS = "dismissed_alert_ids_pref"
        private const val KEY_ADMIN_MODE = "admin_mode_enabled_pref"
        private const val KEY_SOS_ALL_CIRCLES = "sos_all_circles_pref"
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
        val packages = listOf("com.whatsapp", "com.whatsapp.w4b")
        for (pkg in packages) {
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, message)
                setPackage(pkg)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (runCatching { context.startActivity(sendIntent) }.isSuccess) {
                return
            }
        }
        shareTextToPhone(null, message)
    }

    override fun shareTextToPhone(phoneDigits: String?, message: String) {
        val cleanPhone = phoneDigits?.filter { it.isDigit() }?.takeIf { it.isNotEmpty() }
        val base = if (cleanPhone != null) "https://wa.me/$cleanPhone" else "https://wa.me/"
        val intent = Intent(Intent.ACTION_VIEW).apply {
            data = Uri.parse("$base?text=${Uri.encode(message)}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }
}

private class AndroidEmergencyDialer(private val context: Context) : EmergencyDialer {
    override fun dial(phone: String) {
        val clean = phone.filter { it.isDigit() || it == '+' }
        if (clean.isEmpty()) return
        val intent = Intent(Intent.ACTION_DIAL).apply {
            data = Uri.parse("tel:$clean")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }
}

private class AndroidRoutineScheduler(private val context: Context) : RoutineScheduler {
    override fun syncRoutines(routines: List<TripRoutine>) {
        RoutineAlarmScheduler.syncAll(context, routines)
    }

    override fun cancelAll() {
        RoutineAlarmScheduler.cancelAll(context)
    }
}

actual fun provideSecureStorage(): SecureStorage = AndroidSecureStorage(AndroidPlatformHolder.appContext)

actual fun provideLocationTracker(): LocationTracker = AndroidLocationTracker(AndroidPlatformHolder.appContext)

actual fun provideGeofenceEngine(): GeofenceEngine = AndroidGeofenceEngine(AndroidPlatformHolder.appContext)

actual fun provideAlertSoundController(): AlertSoundController =
    AndroidAlertSoundController(AndroidPlatformHolder.appContext)

actual fun provideWhatsAppShareLauncher(): WhatsAppShareLauncher =
    AndroidWhatsAppShareLauncher(AndroidPlatformHolder.appContext)

actual fun provideEmergencyDialer(): EmergencyDialer =
    AndroidEmergencyDialer(AndroidPlatformHolder.appContext)

actual fun provideRoutineScheduler(): RoutineScheduler =
    AndroidRoutineScheduler(AndroidPlatformHolder.appContext)

@Composable
actual fun MapPickerView(
    center: GeoPoint,
    radiusMeters: Int,
    onCenterChanged: (GeoPoint) -> Unit,
    modifier: Modifier,
) {
    var lastAppliedCenter by remember { mutableStateOf<GeoPoint?>(null) }

    Box(modifier = modifier) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                MapLibre.getInstance(ctx)
                MapView(ctx).apply {
                    onCreate(null)
                    onStart()
                    onResume()
                    setOnTouchListener { v, event ->
                        when (event.actionMasked) {
                            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE ->
                                v.parent?.requestDisallowInterceptTouchEvent(true)

                            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                                v.parent?.requestDisallowInterceptTouchEvent(false)
                        }
                        false
                    }
                    getMapAsync { map ->
                        map.setStyle(Style.Builder().fromUri(OPENFREEMAP_STYLE_URL))
                        map.cameraPosition = CameraPosition.Builder()
                            .target(LatLng(center.lat, center.lng))
                            .zoom(16.0)
                            .build()
                        lastAppliedCenter = center
                        map.addOnMapClickListener { point ->
                            onCenterChanged(GeoPoint(point.latitude, point.longitude))
                            true
                        }
                    }
                }
            },
            update = { mapView ->
                if (lastAppliedCenter != center) {
                    lastAppliedCenter = center
                    mapView.getMapAsync { map ->
                        map.animateCamera(
                            CameraUpdateFactory.newLatLngZoom(
                                LatLng(center.lat, center.lng),
                                16.0,
                            ),
                        )
                    }
                }
            },
            onRelease = { mapView ->
                mapView.onPause()
                mapView.onStop()
                mapView.onDestroy()
            },
        )

        Icon(
            imageVector = Icons.Default.Place,
            contentDescription = "Pin seleccionado",
            tint = MaterialTheme.colorScheme.error,
            modifier = Modifier
                .align(Alignment.Center)
                .size(36.dp),
        )

        Surface(
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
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

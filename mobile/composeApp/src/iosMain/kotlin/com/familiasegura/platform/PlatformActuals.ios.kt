package com.familiasegura.platform

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.interop.UIKitView
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.native.NativeSqliteDriver
import com.familiasegura.data.local.db.FamiliaSeguraDb
import com.familiasegura.domain.model.GeoPoint
import com.familiasegura.domain.model.TripRoutine
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.darwin.Darwin
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import platform.CoreLocation.CLCircularRegion
import platform.CoreLocation.CLLocation
import platform.CoreLocation.CLLocationCoordinate2DMake
import platform.CoreLocation.CLLocationManager
import platform.CoreLocation.CLLocationManagerDelegateProtocol
import platform.CoreLocation.kCLLocationAccuracyBest
import platform.Foundation.NSDate
import platform.Foundation.NSURL
import platform.Foundation.NSUserDefaults
import platform.Foundation.timeIntervalSince1970
import platform.UIKit.UIApplication
import platform.UIKit.UIColor
import platform.UIKit.UIDevice
import platform.UIKit.UIView
import platform.darwin.NSObject

actual fun createDatabaseDriver(): SqlDriver {
    return NativeSqliteDriver(
        schema = FamiliaSeguraDb.Schema,
        name = "familia_segura.db",
    )
}

actual fun createHttpClientEngine(): HttpClientEngine = Darwin.create()

actual fun currentEpochSeconds(): Long = NSDate().timeIntervalSince1970.toLong()

actual fun currentPlatformName(): String = "IOS"

actual fun requestRuntimePermissions() {
    IosLocationCoordinator.shared.requestPermissions()
}

actual fun fetchCurrentLocation(onResult: (GeoPoint?) -> Unit) {
    IosLocationCoordinator.shared.fetchSingleLocation(onResult)
}

actual fun pickDeviceContact(onResult: (PickedContact?) -> Unit) {
    // Pendiente de conectar CNContactPickerViewController en iOS.
    onResult(null)
}

private class IosSecureStorage : SecureStorage {
    private val defaults = NSUserDefaults.standardUserDefaults

    override fun saveAuthToken(token: String) {
        defaults.setObject(token, forKey = "familia_segura_auth_token")
    }

    override fun getAuthToken(): String? =
        defaults.stringForKey("familia_segura_auth_token")

    override fun saveServerUrl(url: String) {
        defaults.setObject(url, forKey = "familia_segura_server_url")
    }

    override fun getServerUrl(): String? =
        defaults.stringForKey("familia_segura_server_url")

    override fun saveEmergencyContact(name: String, phone: String) {
        defaults.setObject(name, forKey = "familia_segura_emergency_name")
        defaults.setObject(phone, forKey = "familia_segura_emergency_phone")
    }

    override fun getEmergencyContact(): Pair<String, String> {
        val name = defaults.stringForKey("familia_segura_emergency_name").orEmpty()
        val phone = defaults.stringForKey("familia_segura_emergency_phone").orEmpty()
        return name to phone
    }

    override fun saveEmergencyContactsJson(json: String) {
        defaults.setObject(json, forKey = "familia_segura_emergency_contacts_json")
    }

    override fun getEmergencyContactsJson(): String? =
        defaults.stringForKey("familia_segura_emergency_contacts_json")

    override fun saveSavedCirclesJson(json: String) {
        defaults.setObject(json, forKey = "familia_segura_saved_circles_json")
    }

    override fun getSavedCirclesJson(): String? =
        defaults.stringForKey("familia_segura_saved_circles_json")

    override fun saveSoundEnabled(enabled: Boolean) {
        defaults.setBool(enabled, forKey = "familia_segura_sound_enabled")
    }

    override fun isSoundEnabled(): Boolean {
        return if (defaults.objectForKey("familia_segura_sound_enabled") == null) true
        else defaults.boolForKey("familia_segura_sound_enabled")
    }

    override fun hasCompletedTutorial(): Boolean =
        defaults.boolForKey("familia_segura_tutorial_completed")

    override fun setTutorialCompleted(completed: Boolean) {
        defaults.setBool(completed, forKey = "familia_segura_tutorial_completed")
    }

    override fun getDismissedAlertIds(): Set<String> {
        val raw = defaults.stringForKey("familia_segura_dismissed_alert_ids").orEmpty()
        return raw.split(",").map { it.trim() }.filter { it.isNotEmpty() }.toSet()
    }

    override fun saveDismissedAlertIds(ids: Set<String>) {
        defaults.setObject(ids.joinToString(","), forKey = "familia_segura_dismissed_alert_ids")
    }

    override fun isAdminModeEnabled(): Boolean =
        defaults.boolForKey("familia_segura_admin_mode")

    override fun setAdminModeEnabled(enabled: Boolean) {
        defaults.setBool(enabled, forKey = "familia_segura_admin_mode")
    }

    override fun saveTripRoutinesJson(json: String) {
        defaults.setObject(json, forKey = "familia_segura_trip_routines_json")
    }

    override fun getTripRoutinesJson(): String? =
        defaults.stringForKey("familia_segura_trip_routines_json")

    override fun isSosAllCirclesEnabled(): Boolean =
        defaults.boolForKey("familia_segura_sos_all_circles")

    override fun setSosAllCirclesEnabled(enabled: Boolean) {
        defaults.setBool(enabled, forKey = "familia_segura_sos_all_circles")
    }

    override fun clear() {
        defaults.removeObjectForKey("familia_segura_auth_token")
        defaults.removeObjectForKey("familia_segura_emergency_name")
        defaults.removeObjectForKey("familia_segura_emergency_phone")
        defaults.removeObjectForKey("familia_segura_emergency_contacts_json")
        defaults.removeObjectForKey("familia_segura_saved_circles_json")
        defaults.removeObjectForKey("familia_segura_trip_routines_json")
    }
}

private class IosLocationCoordinator : NSObject(), CLLocationManagerDelegateProtocol {
    private val manager = CLLocationManager().apply {
        desiredAccuracy = kCLLocationAccuracyBest
        distanceFilter = 20.0
    }

    private var pendingOneShotCallback: ((GeoPoint?) -> Unit)? = null

    init {
        manager.delegate = this
    }

    fun requestPermissions() {
        manager.requestWhenInUseAuthorization()
    }

    @OptIn(ExperimentalForeignApi::class)
    fun fetchSingleLocation(onResult: (GeoPoint?) -> Unit) {
        manager.requestWhenInUseAuthorization()
        val cached = manager.location
        if (cached != null) {
            val pt = cached.coordinate.useContents { GeoPoint(latitude, longitude) }
            onResult(pt)
            return
        }
        pendingOneShotCallback = onResult
        manager.requestLocation()
    }

    fun startTracking() {
        manager.requestWhenInUseAuthorization()
        manager.allowsBackgroundLocationUpdates = true
        manager.startUpdatingLocation()
    }

    fun stopTracking() {
        manager.stopUpdatingLocation()
        manager.allowsBackgroundLocationUpdates = false
    }

    @OptIn(ExperimentalForeignApi::class)
    fun registerRegion(placeId: String, center: GeoPoint, radiusMeters: Int) {
        val region = CLCircularRegion(
            center = CLLocationCoordinate2DMake(center.lat, center.lng),
            radius = radiusMeters.toDouble(),
            identifier = placeId,
        )
        region.notifyOnEntry = true
        region.notifyOnExit = false
        manager.startMonitoringForRegion(region)
    }

    fun clearRegions() {
        manager.monitoredRegions.forEach { region ->
            (region as? CLCircularRegion)?.let { manager.stopMonitoringForRegion(it) }
        }
    }

    @OptIn(ExperimentalForeignApi::class)
    override fun locationManager(manager: CLLocationManager, didUpdateLocations: List<*>) {
        val loc = didUpdateLocations.lastOrNull() as? CLLocation ?: return
        val point = loc.coordinate.useContents { GeoPoint(latitude, longitude) }
        pendingOneShotCallback?.let { cb ->
            pendingOneShotCallback = null
            cb(point)
        }
        UIDevice.currentDevice.batteryMonitoringEnabled = true
        val rawBattery = UIDevice.currentDevice.batteryLevel
        val batteryPct = if (rawBattery >= 0f) (rawBattery * 100f).toInt() else null

        LocationEventBridge.emitSample(
            DeviceLocationSample(
                point = point,
                accuracyMeters = loc.horizontalAccuracy.toFloat(),
                batteryPct = batteryPct,
                epochSec = currentEpochSeconds(),
            ),
        )
    }

    companion object {
        val shared = IosLocationCoordinator()
    }
}

private class IosLocationTracker : LocationTracker {
    override fun startTracking(tripId: String) {
        IosLocationCoordinator.shared.startTracking()
    }

    override fun stopTracking() {
        IosLocationCoordinator.shared.stopTracking()
    }
}

private class IosGeofenceEngine : GeofenceEngine {
    override fun registerDestination(placeId: String, center: GeoPoint, radiusMeters: Int) {
        IosLocationCoordinator.shared.registerRegion(placeId, center, radiusMeters)
    }

    override fun clearAll() {
        IosLocationCoordinator.shared.clearRegions()
    }
}

private class IosAlertSoundStub : AlertSoundController {
    override fun playSosTone() = Unit
    override fun stopTone() = Unit
}

private class IosWhatsAppShareLauncher : WhatsAppShareLauncher {
    override fun shareText(message: String) {
        shareTextToPhone(null, message)
    }

    override fun shareTextToPhone(phoneDigits: String?, message: String) {
        val cleanPhone = phoneDigits?.filter { it.isDigit() }?.takeIf { it.isNotEmpty() }
        val base = if (cleanPhone != null) "https://wa.me/$cleanPhone" else "https://wa.me/"
        val url = NSURL.URLWithString(base)
        if (url != null) {
            UIApplication.sharedApplication.openURL(url)
        }
    }
}

private class IosEmergencyDialer : EmergencyDialer {
    override fun dial(phone: String) {
        val clean = phone.filter { it.isDigit() || it == '+' }
        if (clean.isEmpty()) return
        val url = NSURL.URLWithString("tel://$clean")
        if (url != null) {
            UIApplication.sharedApplication.openURL(url)
        }
    }
}

private class IosRoutineScheduler : RoutineScheduler {
    override fun syncRoutines(routines: List<TripRoutine>) = Unit
    override fun cancelAll() = Unit
}

actual fun provideSecureStorage(): SecureStorage = IosSecureStorage()

actual fun provideLocationTracker(): LocationTracker = IosLocationTracker()

actual fun provideGeofenceEngine(): GeofenceEngine = IosGeofenceEngine()

actual fun provideAlertSoundController(): AlertSoundController = IosAlertSoundStub()

actual fun provideWhatsAppShareLauncher(): WhatsAppShareLauncher = IosWhatsAppShareLauncher()

actual fun provideEmergencyDialer(): EmergencyDialer = IosEmergencyDialer()

actual fun provideRoutineScheduler(): RoutineScheduler = IosRoutineScheduler()

actual fun initializePushNotifications() {
    // Pendiente de conectar UNUserNotificationCenter / APNs en iOS.
}

actual fun showLocalStatusBarNotification(
    title: String,
    body: String,
    isCritical: Boolean,
    playChime: Boolean,
    mapUrl: String?,
) {
    // Pendiente de conectar UNUserNotificationCenter en iOS.
}

actual fun openLocationInMaps(lat: Double, lng: Double, label: String?) {
    val url = NSURL.URLWithString("https://www.google.com/maps/dir/?api=1&destination=$lat,$lng")
    if (url != null) {
        UIApplication.sharedApplication.openURL(url)
    }
}

@Composable
actual fun MapPickerView(
    center: GeoPoint,
    radiusMeters: Int,
    onCenterChanged: (GeoPoint) -> Unit,
    modifier: Modifier,
) {
    UIKitView(
        factory = {
            UIView().apply {
                backgroundColor = UIColor.systemGray5Color
            }
        },
        modifier = modifier,
    )
}

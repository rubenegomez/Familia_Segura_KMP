package com.familiasegura.platform

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.cash.sqldelight.db.SqlDriver
import com.familiasegura.domain.model.GeoPoint
import com.familiasegura.domain.model.TripRoutine
import io.ktor.client.engine.HttpClientEngine
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

const val OPENFREEMAP_STYLE_URL = "https://tiles.openfreemap.org/styles/liberty"

data class DeviceLocationSample(
    val point: GeoPoint,
    val accuracyMeters: Float? = null,
    val batteryPct: Int? = null,
    val epochSec: Long,
)

object LocationEventBridge {
    private val _samples = MutableSharedFlow<DeviceLocationSample>(extraBufferCapacity = 16)
    val samples: SharedFlow<DeviceLocationSample> = _samples.asSharedFlow()

    fun emitSample(sample: DeviceLocationSample) {
        _samples.tryEmit(sample)
    }
}

object SosLaunchBridge {
    private val _trigger = MutableStateFlow(false)
    val trigger: StateFlow<Boolean> = _trigger.asStateFlow()

    fun requestSosLaunch() {
        _trigger.value = true
    }

    fun consumeSosLaunch() {
        _trigger.value = false
    }
}

data class IncomingPushNotice(
    val title: String,
    val body: String,
    val eventType: String,
    val isCritical: Boolean,
    val alertId: String? = null,
    val mapUrl: String? = null,
)

object NotificationBridge {
    private val _fcmToken = MutableStateFlow<String?>(null)
    val fcmToken: StateFlow<String?> = _fcmToken.asStateFlow()

    private val _incomingPushes = MutableSharedFlow<IncomingPushNotice>(extraBufferCapacity = 16)
    val incomingPushes: SharedFlow<IncomingPushNotice> = _incomingPushes.asSharedFlow()

    private val _openNotifications = MutableStateFlow(false)
    val openNotifications: StateFlow<Boolean> = _openNotifications.asStateFlow()

    fun updateFcmToken(token: String) {
        val clean = token.trim()
        if (clean.isNotEmpty()) {
            _fcmToken.value = clean
        }
    }

    fun emitIncomingPush(notice: IncomingPushNotice) {
        _incomingPushes.tryEmit(notice)
    }

    fun requestOpenNotifications() {
        _openNotifications.value = true
    }

    fun consumeOpenNotifications() {
        _openNotifications.value = false
    }
}

object InviteDeepLinkBridge {
    private val _pendingCode = MutableStateFlow<String?>(null)
    val pendingCode: StateFlow<String?> = _pendingCode.asStateFlow()

    fun emitCode(code: String) {
        val clean = code.trim().uppercase().filter { it.isLetterOrDigit() }.take(6)
        if (clean.length == 6) {
            _pendingCode.value = clean
        }
    }

    fun consumeCode() {
        _pendingCode.value = null
    }
}

data class PendingRoutineStart(
    val routineId: String,
)

object RoutineActionBridge {
    private val _pending = MutableStateFlow<PendingRoutineStart?>(null)
    val pending: StateFlow<PendingRoutineStart?> = _pending.asStateFlow()

    fun requestStart(routineId: String) {
        if (routineId.isNotBlank()) {
            _pending.value = PendingRoutineStart(routineId)
        }
    }

    fun consume() {
        _pending.value = null
    }
}

expect fun initializePushNotifications()

expect fun showLocalStatusBarNotification(
    title: String,
    body: String,
    isCritical: Boolean = false,
    playChime: Boolean = false,
    mapUrl: String? = null,
)

expect fun openLocationInMaps(lat: Double, lng: Double, label: String? = null)

expect fun createDatabaseDriver(): SqlDriver

expect fun createHttpClientEngine(): HttpClientEngine

expect fun currentEpochSeconds(): Long

expect fun currentPlatformName(): String

expect fun requestRuntimePermissions()

expect fun fetchCurrentLocation(onResult: (GeoPoint?) -> Unit)

data class PickedContact(
    val name: String,
    val phone: String,
)

expect fun pickDeviceContact(onResult: (PickedContact?) -> Unit)

interface SecureStorage {
    fun saveAuthToken(token: String)
    fun getAuthToken(): String?
    fun saveServerUrl(url: String)
    fun getServerUrl(): String?
    fun saveEmergencyContact(name: String, phone: String)
    fun getEmergencyContact(): Pair<String, String>
    fun saveEmergencyContactsJson(json: String)
    fun getEmergencyContactsJson(): String?
    fun saveSavedCirclesJson(json: String)
    fun getSavedCirclesJson(): String?
    fun saveSoundEnabled(enabled: Boolean)
    fun isSoundEnabled(): Boolean
    fun hasCompletedTutorial(): Boolean = false
    fun setTutorialCompleted(completed: Boolean) {}
    fun getDismissedAlertIds(): Set<String> = emptySet()
    fun saveDismissedAlertIds(ids: Set<String>) {}
    fun isAdminModeEnabled(): Boolean = false
    fun setAdminModeEnabled(enabled: Boolean) {}
    fun saveTripRoutinesJson(json: String) {}
    fun getTripRoutinesJson(): String? = null
    fun isSosAllCirclesEnabled(): Boolean = false
    fun setSosAllCirclesEnabled(enabled: Boolean) {}
    fun clear()
}

interface RoutineScheduler {
    fun syncRoutines(routines: List<TripRoutine>)
    fun cancelAll()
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
    fun shareTextToPhone(phoneDigits: String?, message: String)
}

interface EmergencyDialer {
    fun dial(phone: String)
}

expect fun provideSecureStorage(): SecureStorage
expect fun provideLocationTracker(): LocationTracker
expect fun provideGeofenceEngine(): GeofenceEngine
expect fun provideAlertSoundController(): AlertSoundController
expect fun provideWhatsAppShareLauncher(): WhatsAppShareLauncher
expect fun provideEmergencyDialer(): EmergencyDialer
expect fun provideRoutineScheduler(): RoutineScheduler

@Composable
expect fun MapPickerView(
    center: GeoPoint,
    radiusMeters: Int,
    onCenterChanged: (GeoPoint) -> Unit,
    modifier: Modifier = Modifier,
)

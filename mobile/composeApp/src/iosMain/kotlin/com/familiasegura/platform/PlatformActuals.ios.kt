package com.familiasegura.platform

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.interop.UIKitView
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.native.NativeSqliteDriver
import com.familiasegura.data.local.db.FamiliaSeguraDb
import com.familiasegura.domain.model.GeoPoint
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.darwin.Darwin
import platform.Foundation.NSDate
import platform.Foundation.NSURL
import platform.Foundation.NSUserDefaults
import platform.Foundation.timeIntervalSince1970
import platform.UIKit.UIApplication
import platform.UIKit.UIColor
import platform.UIKit.UIView

actual fun createDatabaseDriver(): SqlDriver {
    return NativeSqliteDriver(
        schema = FamiliaSeguraDb.Schema,
        name = "familia_segura.db",
    )
}

actual fun createHttpClientEngine(): HttpClientEngine = Darwin.create()

actual fun currentEpochSeconds(): Long = NSDate().timeIntervalSince1970.toLong()

private class IosSecureStorageStub : SecureStorage {
    private val defaults = NSUserDefaults.standardUserDefaults

    override fun saveAuthToken(token: String) {
        defaults.setObject(token, forKey = "familia_segura_auth_token")
    }

    override fun getAuthToken(): String? =
        defaults.stringForKey("familia_segura_auth_token")

    override fun clear() {
        defaults.removeObjectForKey("familia_segura_auth_token")
    }
}

private class IosLocationTrackerStub : LocationTracker {
    override fun startTracking(tripId: String) = Unit
    override fun stopTracking() = Unit
}

private class IosGeofenceEngineStub : GeofenceEngine {
    override fun registerDestination(placeId: String, center: GeoPoint, radiusMeters: Int) = Unit
    override fun clearAll() = Unit
}

private class IosAlertSoundStub : AlertSoundController {
    override fun playSosTone() = Unit
    override fun stopTone() = Unit
}

private class IosWhatsAppShareLauncher : WhatsAppShareLauncher {
    override fun shareText(message: String) {
        val url = NSURL.URLWithString("https://wa.me/")
        if (url != null) {
            UIApplication.sharedApplication.openURL(url)
        }
    }
}

actual fun provideSecureStorage(): SecureStorage = IosSecureStorageStub()

actual fun provideLocationTracker(): LocationTracker = IosLocationTrackerStub()

actual fun provideGeofenceEngine(): GeofenceEngine = IosGeofenceEngineStub()

actual fun provideAlertSoundController(): AlertSoundController = IosAlertSoundStub()

actual fun provideWhatsAppShareLauncher(): WhatsAppShareLauncher = IosWhatsAppShareLauncher()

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

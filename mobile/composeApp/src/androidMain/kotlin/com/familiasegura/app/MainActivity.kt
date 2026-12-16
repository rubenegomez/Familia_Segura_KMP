package com.familiasegura.app

import android.Manifest
import android.app.Activity
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.ContactsContract
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import com.familiasegura.ads.FamiliaUnityAdsManager
import com.familiasegura.domain.model.extractInviteCode
import com.familiasegura.platform.AndroidPlatformHolder
import com.familiasegura.platform.InviteDeepLinkBridge
import com.familiasegura.platform.NOTIFICATION_ID_SOS
import com.familiasegura.platform.NotificationBridge
import com.familiasegura.platform.PickedContact
import com.familiasegura.platform.RoutineActionBridge
import com.familiasegura.platform.RoutineAlarmScheduler
import com.familiasegura.platform.SosAlarmPlayer
import com.familiasegura.platform.SosLaunchBridge
import com.familiasegura.platform.TripRoutineReceiver
import com.familiasegura.platform.initializePushNotifications
import com.familiasegura.ui.App

class MainActivity : ComponentActivity() {

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { results ->
        val locationGranted =
            results[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                results[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (locationGranted) {
            AndroidPlatformHolder.onPermissionsGranted?.invoke()
            AndroidPlatformHolder.onPermissionsGranted = null
        }
    }

    private val contactPickerLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        val callback = AndroidPlatformHolder.pendingContactCallback
        AndroidPlatformHolder.pendingContactCallback = null
        if (callback == null) return@registerForActivityResult
        if (result.resultCode != Activity.RESULT_OK) {
            callback(null)
            return@registerForActivityResult
        }
        val uri = result.data?.data
        if (uri == null) {
            callback(null)
            return@registerForActivityResult
        }
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER,
        )
        val picked = runCatching {
            contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                    val numIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                    val name = if (nameIdx >= 0) cursor.getString(nameIdx).orEmpty() else ""
                    val number = if (numIdx >= 0) cursor.getString(numIdx).orEmpty() else ""
                    if (number.isNotBlank()) {
                        PickedContact(name = name.ifBlank { "Contacto" }, phone = number)
                    } else {
                        null
                    }
                } else {
                    null
                }
            }
        }.getOrNull()
        callback(picked)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AndroidPlatformHolder.init(applicationContext)
        AndroidPlatformHolder.onRequestRuntimePermissions = {
            requestSafetyPermissions()
        }
        AndroidPlatformHolder.onPickContact = {
            val intent = Intent(Intent.ACTION_PICK, ContactsContract.CommonDataKinds.Phone.CONTENT_URI)
            runCatching { contactPickerLauncher.launch(intent) }.onFailure {
                val cb = AndroidPlatformHolder.pendingContactCallback
                AndroidPlatformHolder.pendingContactCallback = null
                cb?.invoke(null)
            }
        }
        handleWidgetIntent(intent)
        FamiliaUnityAdsManager.init(this)
        initializePushNotifications()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val notifGranted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!notifGranted) {
                permissionLauncher.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
            }
        }
        setContent {
            App()
        }
    }

    override fun onResume() {
        super.onResume()
        FamiliaUnityAdsManager.onActivityResume(this)
        getSystemService(NotificationManager::class.java)?.cancel(NOTIFICATION_ID_SOS)
        SosAlarmPlayer.stop()
    }

    override fun onPause() {
        super.onPause()
        FamiliaUnityAdsManager.onActivityPause(this)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleWidgetIntent(intent)
    }

    private fun handleWidgetIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(SosAppWidgetProvider.EXTRA_START_SOS_COUNTDOWN, false) == true) {
            SosLaunchBridge.requestSosLaunch()
        }
        val routineId = intent?.getStringExtra(TripRoutineReceiver.EXTRA_START_ROUTINE_ID)
        if (!routineId.isNullOrBlank()) {
            getSystemService(NotificationManager::class.java)
                ?.cancel(RoutineAlarmScheduler.notificationIdFor(routineId))
            RoutineActionBridge.requestStart(routineId)
        }
        if (intent?.getBooleanExtra("open_notifications", false) == true ||
            intent?.hasExtra("event_type") == true
        ) {
            getSystemService(NotificationManager::class.java)?.cancel(NOTIFICATION_ID_SOS)
            SosAlarmPlayer.stop()
            NotificationBridge.requestOpenNotifications()
        }
        val dataUri = intent?.data?.toString()
        if (!dataUri.isNullOrBlank()) {
            val code = extractInviteCode(dataUri)
            if (code.length == 6) {
                InviteDeepLinkBridge.emitCode(code)
            }
        }
    }

    override fun onDestroy() {
        AndroidPlatformHolder.onRequestRuntimePermissions = null
        AndroidPlatformHolder.onPermissionsGranted = null
        AndroidPlatformHolder.onPickContact = null
        AndroidPlatformHolder.pendingContactCallback = null
        super.onDestroy()
    }

    private fun requestSafetyPermissions() {
        val permissions = buildList {
            add(Manifest.permission.ACCESS_FINE_LOCATION)
            add(Manifest.permission.ACCESS_COARSE_LOCATION)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }.toTypedArray()
        permissionLauncher.launch(permissions)
    }
}

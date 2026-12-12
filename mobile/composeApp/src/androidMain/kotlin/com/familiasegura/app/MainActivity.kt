package com.familiasegura.app

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import com.familiasegura.platform.AndroidPlatformHolder
import com.familiasegura.platform.SosLaunchBridge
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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AndroidPlatformHolder.init(applicationContext)
        AndroidPlatformHolder.onRequestRuntimePermissions = {
            requestSafetyPermissions()
        }
        handleWidgetIntent(intent)
        setContent {
            App()
        }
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
    }

    override fun onDestroy() {
        AndroidPlatformHolder.onRequestRuntimePermissions = null
        AndroidPlatformHolder.onPermissionsGranted = null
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

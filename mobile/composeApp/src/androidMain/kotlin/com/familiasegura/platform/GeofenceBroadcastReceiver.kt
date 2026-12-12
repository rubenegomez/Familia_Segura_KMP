package com.familiasegura.platform

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.familiasegura.data.repo.SafetyRepositoryHolder
import com.familiasegura.domain.model.GeoPoint
import com.google.android.gms.location.Geofence
import com.google.android.gms.location.GeofencingEvent

class GeofenceBroadcastReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val event = GeofencingEvent.fromIntent(intent) ?: return
        if (event.hasError()) return
        val transition = event.geofenceTransition
        if (transition == Geofence.GEOFENCE_TRANSITION_ENTER ||
            transition == Geofence.GEOFENCE_TRANSITION_DWELL
        ) {
            val loc = event.triggeringLocation ?: return
            AndroidPlatformHolder.init(context)
            SafetyRepositoryHolder.ensureInitialized()
            LocationEventBridge.emitSample(
                DeviceLocationSample(
                    point = GeoPoint(loc.latitude, loc.longitude),
                    accuracyMeters = if (loc.hasAccuracy()) loc.accuracy else null,
                    batteryPct = LocationForegroundService.readBatteryPct(context),
                    epochSec = System.currentTimeMillis() / 1000L,
                ),
            )
        }
    }
}

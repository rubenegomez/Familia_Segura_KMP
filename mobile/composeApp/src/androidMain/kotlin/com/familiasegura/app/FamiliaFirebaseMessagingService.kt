package com.familiasegura.app

import android.app.NotificationManager
import com.familiasegura.platform.AndroidPlatformHolder
import com.familiasegura.platform.IncomingPushNotice
import com.familiasegura.platform.NOTIFICATION_ID_SOS
import com.familiasegura.platform.NotificationBridge
import com.familiasegura.platform.SosAlarmPlayer
import com.familiasegura.platform.showLocalStatusBarNotification
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

class FamiliaFirebaseMessagingService : FirebaseMessagingService() {

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        NotificationBridge.updateFcmToken(token)
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)
        AndroidPlatformHolder.init(applicationContext)
        val data = message.data
        val title = message.notification?.title
            ?: data["title"]
            ?: "Familia Segura"
        val body = message.notification?.body
            ?: data["body"]
            ?: ""
        val eventType = data["event_type"].orEmpty()
        // Solo SOS debe sonar en bucle persistente; llegadas y demás avisos suenan una sola vez.
        val isPersistentSos = eventType == "SOS"
        val alertId = data["alert_id"]?.takeIf { it.isNotBlank() }
        val mapUrl = data["map_url"]?.takeIf { it.isNotBlank() }

        if (eventType == "ARRIVED" || eventType == "SOS_CANCELLED") {
            getSystemService(NotificationManager::class.java)?.cancel(NOTIFICATION_ID_SOS)
        }

        showLocalStatusBarNotification(
            title = title,
            body = body.ifBlank { title },
            isCritical = isPersistentSos,
            mapUrl = mapUrl,
        )
        if (isPersistentSos) {
            val cleanSender = title.substringAfter("—", "").trim()
            val criticalSpeech = if (cleanSender.isNotEmpty()) {
                "Atención. Alerta de emergencia de $cleanSender"
            } else {
                "Atención. $title"
            }
            SosAlarmPlayer.startCriticalAlarm(
                context = applicationContext,
                spokenText = criticalSpeech,
            )
        } else {
            SosAlarmPlayer.playTravelNotice(
                context = applicationContext,
                spokenText = "Familia Segura. $title",
            )
        }
        NotificationBridge.emitIncomingPush(
            IncomingPushNotice(
                title = title,
                body = body,
                eventType = eventType,
                isCritical = isPersistentSos,
                alertId = alertId,
                mapUrl = mapUrl,
            ),
        )
    }
}

package com.familiasegura.app

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.familiasegura.platform.NOTIFICATION_ID_SOS
import com.familiasegura.platform.SosAlarmPlayer

class SosAlarmDismissReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager?.cancel(NOTIFICATION_ID_SOS)
        SosAlarmPlayer.stop()
    }
}

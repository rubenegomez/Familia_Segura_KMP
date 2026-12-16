package com.familiasegura.platform

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.familiasegura.app.MainActivity
import com.familiasegura.app.R
import com.familiasegura.data.repo.SafetyRepositoryHolder
import com.familiasegura.domain.model.TripRoutine

class TripRoutineReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val routineId = intent.getStringExtra(EXTRA_ROUTINE_ID).orEmpty()
        when (intent.action) {
            ACTION_TRIGGER_ROUTINE -> handleTrigger(
                context = context,
                routineId = routineId,
                isSnooze = intent.getBooleanExtra(EXTRA_IS_SNOOZE, false),
            )

            ACTION_SNOOZE_ROUTINE -> {
                if (routineId.isNotBlank()) {
                    dismissNotification(context, routineId)
                    RoutineAlarmScheduler.scheduleSnooze(context, routineId, delayMinutes = 10)
                }
            }

            ACTION_DISMISS_ROUTINE -> {
                if (routineId.isNotBlank()) {
                    dismissNotification(context, routineId)
                }
            }
        }
    }

    private fun handleTrigger(context: Context, routineId: String, isSnooze: Boolean) {
        val routines = RoutineAlarmScheduler.loadStoredRoutines(context)
        if (!isSnooze) {
            RoutineAlarmScheduler.syncAll(context, routines)
        }
        val routine = routines.firstOrNull { it.id == routineId } ?: return
        if (!routine.enabled) return

        AndroidPlatformHolder.init(context)
        SafetyRepositoryHolder.ensureInitialized()
        val repo = SafetyRepositoryHolder.getInstance()
        val uiState = repo.uiState.value
        if (repo.isBusyWithTripOrSos() || uiState.session == null || uiState.session.circleId != routine.circleId) {
            return
        }

        showRoutinePromptNotification(context, routine)
    }

    private fun showRoutinePromptNotification(context: Context, routine: TripRoutine) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        ensureRoutineChannel(manager)

        val notifId = RoutineAlarmScheduler.notificationIdFor(routine.id)
        val startIntent = Intent(context, MainActivity::class.java).apply {
            putExtra(EXTRA_START_ROUTINE_ID, routine.id)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val startPending = PendingIntent.getActivity(
            context,
            notifId,
            startIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val snoozeIntent = Intent(context, TripRoutineReceiver::class.java).apply {
            action = ACTION_SNOOZE_ROUTINE
            putExtra(EXTRA_ROUTINE_ID, routine.id)
        }
        val snoozePending = PendingIntent.getBroadcast(
            context,
            notifId + 100,
            snoozeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val dismissIntent = Intent(context, TripRoutineReceiver::class.java).apply {
            action = ACTION_DISMISS_ROUTINE
            putExtra(EXTRA_ROUTINE_ID, routine.id)
        }
        val dismissPending = PendingIntent.getBroadcast(
            context,
            notifId + 200,
            dismissIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val largeIcon = runCatching {
            BitmapFactory.decodeResource(context.resources, R.mipmap.ic_launcher)
        }.getOrNull()

        val title = "¿Iniciás tu viaje a ${routine.destLabel}?"
        val body = "Rutina ${routine.formattedTime()} · ETA ${routine.etaMinutes} min. Tocá para avisar a tu círculo."

        val notification = NotificationCompat.Builder(context, CHANNEL_ROUTINES)
            .setSmallIcon(R.drawable.ic_stat_familia)
            .apply {
                if (largeIcon != null) setLargeIcon(largeIcon)
            }
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setSound(null)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(startPending)
            .addAction(android.R.drawable.ic_media_play, "Iniciar viaje", startPending)
            .addAction(android.R.drawable.ic_popup_reminder, "Posponer 10 min", snoozePending)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Hoy no", dismissPending)
            .build()

        manager.notify(notifId, notification)
        SosAlarmPlayer.playTravelChimeOnly(context)
    }

    private fun dismissNotification(context: Context, routineId: String) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.cancel(RoutineAlarmScheduler.notificationIdFor(routineId))
    }

    private fun ensureRoutineChannel(manager: NotificationManager) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ROUTINES,
                "Rutinas de viaje",
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                setSound(null, null)
                enableVibration(true)
                vibrationPattern = longArrayOf(0L, 180L, 90L, 180L)
            }
            manager.createNotificationChannel(channel)
        }
    }

    companion object {
        const val ACTION_TRIGGER_ROUTINE = "com.familiasegura.action.TRIGGER_ROUTINE"
        const val ACTION_SNOOZE_ROUTINE = "com.familiasegura.action.SNOOZE_ROUTINE"
        const val ACTION_DISMISS_ROUTINE = "com.familiasegura.action.DISMISS_ROUTINE"
        const val EXTRA_ROUTINE_ID = "extra_routine_id"
        const val EXTRA_IS_SNOOZE = "extra_is_snooze"
        const val EXTRA_START_ROUTINE_ID = "extra_start_routine_id"
        private const val CHANNEL_ROUTINES = "familia_segura_routines_v1"
    }
}

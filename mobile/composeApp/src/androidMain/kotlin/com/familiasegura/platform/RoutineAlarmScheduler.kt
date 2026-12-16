package com.familiasegura.platform

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.familiasegura.domain.model.TripRoutine
import com.familiasegura.domain.model.computeNextTriggerEpochMillis
import kotlinx.serialization.json.Json

object RoutineAlarmScheduler {
    private const val PREFS_ALARMS = "familia_segura_routine_alarms"
    private const val KEY_SCHEDULED_IDS = "scheduled_ids"
    private const val WINDOW_LENGTH_MS = 5 * 60 * 1000L
    private const val SNOOZE_WINDOW_MS = 2 * 60 * 1000L

    private val json = Json { ignoreUnknownKeys = true }

    fun alarmRequestCode(routineId: String): Int = 7000 + (routineId.hashCode() and 0x0FFF)

    fun snoozeRequestCode(routineId: String): Int = 9000 + (routineId.hashCode() and 0x0FFF)

    fun notificationIdFor(routineId: String): Int = 8000 + (routineId.hashCode() and 0x0FFF)

    fun syncAll(context: Context, routines: List<TripRoutine>) {
        val appCtx = context.applicationContext
        val alarmManager = appCtx.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val prefs = appCtx.getSharedPreferences(PREFS_ALARMS, Context.MODE_PRIVATE)
        val previousIds = prefs.getStringSet(KEY_SCHEDULED_IDS, emptySet()).orEmpty()

        previousIds.forEach { oldId ->
            alarmManager.cancel(buildTriggerPendingIntent(appCtx, oldId, isSnooze = false))
        }

        val nowMillis = System.currentTimeMillis()
        val newScheduledIds = mutableSetOf<String>()
        routines.filter { it.enabled }.forEach { routine ->
            val triggerAt = computeNextTriggerEpochMillis(
                hour = routine.hour,
                minute = routine.minute,
                daysOfWeek = routine.daysOfWeek,
                nowEpochMillis = nowMillis,
            )
            if (triggerAt != null) {
                alarmManager.setWindow(
                    AlarmManager.RTC_WAKEUP,
                    triggerAt,
                    WINDOW_LENGTH_MS,
                    buildTriggerPendingIntent(appCtx, routine.id, isSnooze = false),
                )
                newScheduledIds.add(routine.id)
            }
        }
        prefs.edit().putStringSet(KEY_SCHEDULED_IDS, newScheduledIds).apply()
    }

    fun scheduleSnooze(context: Context, routineId: String, delayMinutes: Int = 10) {
        val appCtx = context.applicationContext
        val alarmManager = appCtx.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val triggerAt = System.currentTimeMillis() + delayMinutes.coerceAtLeast(1) * 60_000L
        alarmManager.setWindow(
            AlarmManager.RTC_WAKEUP,
            triggerAt,
            SNOOZE_WINDOW_MS,
            buildTriggerPendingIntent(appCtx, routineId, isSnooze = true),
        )
    }

    fun cancelAll(context: Context) {
        val appCtx = context.applicationContext
        val alarmManager = appCtx.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val prefs = appCtx.getSharedPreferences(PREFS_ALARMS, Context.MODE_PRIVATE)
        val previousIds = prefs.getStringSet(KEY_SCHEDULED_IDS, emptySet()).orEmpty()
        previousIds.forEach { oldId ->
            alarmManager.cancel(buildTriggerPendingIntent(appCtx, oldId, isSnooze = false))
            alarmManager.cancel(buildTriggerPendingIntent(appCtx, oldId, isSnooze = true))
        }
        prefs.edit().remove(KEY_SCHEDULED_IDS).apply()
    }

    fun loadStoredRoutines(context: Context): List<TripRoutine> {
        val prefs = context.applicationContext.getSharedPreferences(SECURE_PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_TRIP_ROUTINES_JSON, null) ?: return emptyList()
        return runCatching { json.decodeFromString<List<TripRoutine>>(raw) }.getOrDefault(emptyList())
    }

    fun rescheduleFromStorage(context: Context) {
        syncAll(context, loadStoredRoutines(context))
    }

    private fun buildTriggerPendingIntent(
        context: Context,
        routineId: String,
        isSnooze: Boolean,
    ): PendingIntent {
        val intent = Intent(context, TripRoutineReceiver::class.java).apply {
            action = TripRoutineReceiver.ACTION_TRIGGER_ROUTINE
            putExtra(TripRoutineReceiver.EXTRA_ROUTINE_ID, routineId)
            putExtra(TripRoutineReceiver.EXTRA_IS_SNOOZE, isSnooze)
        }
        val reqCode = if (isSnooze) snoozeRequestCode(routineId) else alarmRequestCode(routineId)
        return PendingIntent.getBroadcast(
            context,
            reqCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}

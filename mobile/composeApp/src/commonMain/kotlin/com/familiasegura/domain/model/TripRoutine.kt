package com.familiasegura.domain.model

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.Serializable

private const val MAX_TRIP_ROUTINES = 15

@Serializable
enum class RoutineRepeatMode {
    WEEKLY,
    EVERY_N_DAYS,
}

@Serializable
data class TripRoutine(
    val id: String,
    val circleId: String,
    val destPlaceId: String,
    val destLabel: String,
    val etaMinutes: Int = 25,
    val hour: Int,
    val minute: Int,
    val daysOfWeek: Set<Int> = setOf(1, 2, 3, 4, 5),
    val enabled: Boolean = true,
    val repeatMode: RoutineRepeatMode = RoutineRepeatMode.WEEKLY,
    val intervalDays: Int = 2,
    val anchorEpochDay: Long? = null,
) {
    fun formattedTime(): String {
        val h = hour.coerceIn(0, 23).toString().padStart(2, '0')
        val m = minute.coerceIn(0, 59).toString().padStart(2, '0')
        return "$h:$m"
    }

    fun formattedDays(): String {
        if (repeatMode == RoutineRepeatMode.EVERY_N_DAYS) {
            val step = intervalDays.coerceAtLeast(2)
            return if (step == 2) "Día por medio" else "Cada $step días"
        }
        val clean = daysOfWeek.filter { it in 1..7 }.toSet()
        return when (clean) {
            setOf(1, 2, 3, 4, 5, 6, 7) -> "Todos los días"
            setOf(1, 2, 3, 4, 5) -> "Lun a Vie"
            setOf(6, 7) -> "Fines de semana"
            else -> clean.sorted().joinToString(", ") { dayShortLabel(it) }
        }
    }
}

private fun dayShortLabel(isoDay: Int): String = when (isoDay) {
    1 -> "Lun"
    2 -> "Mar"
    3 -> "Mié"
    4 -> "Jue"
    5 -> "Vie"
    6 -> "Sáb"
    7 -> "Dom"
    else -> ""
}

fun List<TripRoutine>.upsertRoutine(routine: TripRoutine): List<TripRoutine> {
    val idx = indexOfFirst { it.id == routine.id }
    return if (idx >= 0) {
        toMutableList().apply { set(idx, routine) }
    } else {
        (this + routine).takeLast(MAX_TRIP_ROUTINES)
    }
}

fun List<TripRoutine>.toggleRoutine(id: String, enabled: Boolean): List<TripRoutine> =
    map { if (it.id == id) it.copy(enabled = enabled) else it }

fun List<TripRoutine>.removeRoutine(id: String): List<TripRoutine> =
    filterNot { it.id == id }

fun computeNextTriggerEpochMillis(
    hour: Int,
    minute: Int,
    daysOfWeek: Set<Int>,
    nowEpochMillis: Long,
    timeZone: TimeZone = TimeZone.currentSystemDefault(),
): Long? {
    val validDays = daysOfWeek.filter { it in 1..7 }.toSet()
    if (validDays.isEmpty() || hour !in 0..23 || minute !in 0..59) return null

    val nowDateTime = Instant.fromEpochMilliseconds(nowEpochMillis).toLocalDateTime(timeZone)
    val baseDate = nowDateTime.date
    val targetTime = LocalTime(hour, minute)
    val minEpochMillis = nowEpochMillis + 30_000L

    for (dayOffset in 0..7) {
        val candidateDate = baseDate.plus(dayOffset, DateTimeUnit.DAY)
        if (candidateDate.dayOfWeek.isoDayNumber !in validDays) continue
        val candidateMillis = LocalDateTime(candidateDate, targetTime)
            .toInstant(timeZone)
            .toEpochMilliseconds()
        if (candidateMillis > minEpochMillis) {
            return candidateMillis
        }
    }
    return null
}

fun computeNextTriggerEpochMillis(
    routine: TripRoutine,
    nowEpochMillis: Long,
    timeZone: TimeZone = TimeZone.currentSystemDefault(),
): Long? {
    if (routine.hour !in 0..23 || routine.minute !in 0..59) return null
    return when (routine.repeatMode) {
        RoutineRepeatMode.WEEKLY -> computeNextTriggerEpochMillis(
            hour = routine.hour,
            minute = routine.minute,
            daysOfWeek = routine.daysOfWeek,
            nowEpochMillis = nowEpochMillis,
            timeZone = timeZone,
        )

        RoutineRepeatMode.EVERY_N_DAYS -> {
            val step = routine.intervalDays.coerceAtLeast(2).toLong()
            val baseDate = Instant.fromEpochMilliseconds(nowEpochMillis).toLocalDateTime(timeZone).date
            val baseEpochDay = baseDate.toEpochDays().toLong()
            val anchorDay = routine.anchorEpochDay ?: baseEpochDay
            val startDay = if (anchorDay >= baseEpochDay) {
                anchorDay
            } else {
                val diff = baseEpochDay - anchorDay
                val rem = diff % step
                if (rem == 0L) baseEpochDay else baseEpochDay + (step - rem)
            }
            val targetTime = LocalTime(routine.hour, routine.minute)
            val minEpochMillis = nowEpochMillis + 30_000L
            val firstMillis = LocalDateTime(LocalDate.fromEpochDays(startDay.toInt()), targetTime)
                .toInstant(timeZone)
                .toEpochMilliseconds()
            if (firstMillis > minEpochMillis) {
                firstMillis
            } else {
                LocalDateTime(LocalDate.fromEpochDays((startDay + step).toInt()), targetTime)
                    .toInstant(timeZone)
                    .toEpochMilliseconds()
            }
        }
    }
}

fun formatEpochDayShort(epochDay: Long): String {
    val date = LocalDate.fromEpochDays(epochDay.toInt())
    val d = date.dayOfMonth.toString().padStart(2, '0')
    val m = date.monthNumber.toString().padStart(2, '0')
    val wd = dayShortLabel(date.dayOfWeek.isoDayNumber)
    return "$wd $d/$m"
}

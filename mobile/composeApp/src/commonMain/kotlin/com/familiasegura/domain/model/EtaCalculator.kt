package com.familiasegura.domain.model

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime

const val MIN_ETA_MINUTES = 5
const val MAX_ETA_MINUTES = 360

data class ClockEtaResult(
    val rawMinutes: Int,
    val clampedMinutes: Int,
    val wasClamped: Boolean,
)

fun formatEtaLabel(minutes: Int): String {
    val clean = minutes.coerceAtLeast(1)
    val h = clean / 60
    val m = clean % 60
    return when {
        h == 0 -> "$m min"
        m == 0 -> "$h h"
        else -> "$h h $m min"
    }
}

fun formatEtaChipLabel(minutes: Int): String {
    val h = minutes / 60
    val m = minutes % 60
    return when {
        h == 0 -> "$m min"
        m == 0 -> "$h h"
        else -> "$h h $m"
    }
}

fun computeEtaUntilClockTime(
    targetHour: Int,
    targetMinute: Int,
    nowEpochMillis: Long,
    timeZone: TimeZone = TimeZone.currentSystemDefault(),
    minMinutes: Int = MIN_ETA_MINUTES,
    maxMinutes: Int = MAX_ETA_MINUTES,
): ClockEtaResult {
    val safeHour = targetHour.coerceIn(0, 23)
    val safeMinute = targetMinute.coerceIn(0, 59)
    val nowDateTime = Instant.fromEpochMilliseconds(nowEpochMillis).toLocalDateTime(timeZone)
    val targetTime = LocalTime(safeHour, safeMinute)

    var candidateMillis = LocalDateTime(nowDateTime.date, targetTime)
        .toInstant(timeZone)
        .toEpochMilliseconds()
    if (candidateMillis <= nowEpochMillis) {
        val tomorrow = nowDateTime.date.plus(1, DateTimeUnit.DAY)
        candidateMillis = LocalDateTime(tomorrow, targetTime)
            .toInstant(timeZone)
            .toEpochMilliseconds()
    }

    val diffMillis = candidateMillis - nowEpochMillis
    val rawMinutes = ((diffMillis + 59_999L) / 60_000L).toInt().coerceAtLeast(1)
    val clamped = rawMinutes.coerceIn(minMinutes, maxMinutes)
    return ClockEtaResult(
        rawMinutes = rawMinutes,
        clampedMinutes = clamped,
        wasClamped = rawMinutes != clamped,
    )
}

package com.familiasegura.domain.model

import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class TripRoutineTest {

    @Test
    fun formatsTimeAndDaysCorrectly() {
        val weekdays = TripRoutine(
            id = "r1",
            circleId = "c1",
            destPlaceId = "p1",
            destLabel = "Trabajo",
            hour = 7,
            minute = 5,
            daysOfWeek = setOf(1, 2, 3, 4, 5),
        )
        assertEquals("07:05", weekdays.formattedTime())
        assertEquals("Lun a Vie", weekdays.formattedDays())

        val everyDay = weekdays.copy(hour = 19, minute = 30, daysOfWeek = setOf(1, 2, 3, 4, 5, 6, 7))
        assertEquals("19:30", everyDay.formattedTime())
        assertEquals("Todos los días", everyDay.formattedDays())

        val weekend = weekdays.copy(daysOfWeek = setOf(6, 7))
        assertEquals("Fines de semana", weekend.formattedDays())

        val custom = weekdays.copy(daysOfWeek = setOf(5, 1, 3))
        assertEquals("Lun, Mié, Vie", custom.formattedDays())
    }

    @Test
    fun upsertsTogglesAndRemovesRoutines() {
        val r1 = TripRoutine(
            id = "r1",
            circleId = "c1",
            destPlaceId = "p1",
            destLabel = "Casa",
            hour = 18,
            minute = 0,
        )
        val r2 = r1.copy(id = "r2", destLabel = "Trabajo", hour = 8, minute = 30)

        var list = emptyList<TripRoutine>().upsertRoutine(r1).upsertRoutine(r2)
        assertEquals(2, list.size)

        list = list.toggleRoutine("r1", false)
        assertEquals(false, list.first { it.id == "r1" }.enabled)

        list = list.upsertRoutine(r1.copy(hour = 19, enabled = true))
        assertEquals(2, list.size)
        assertEquals(19, list.first { it.id == "r1" }.hour)

        list = list.removeRoutine("r1")
        assertEquals(listOf("r2"), list.map { it.id })
    }

    @Test
    fun computesNextTriggerForSameDayNextDayAndWeekendSkip() {
        // 2026-12-18 is a Friday (ISO day 5)
        val fridayMorning = Instant.parse("2026-12-18T07:00:00Z").toEpochMilliseconds()
        val sameDayTrigger = computeNextTriggerEpochMillis(
            hour = 8,
            minute = 30,
            daysOfWeek = setOf(1, 2, 3, 4, 5),
            nowEpochMillis = fridayMorning,
            timeZone = TimeZone.UTC,
        )
        assertEquals(
            Instant.parse("2026-12-18T08:30:00Z").toEpochMilliseconds(),
            sameDayTrigger,
        )

        // Within 30s buffer of target time -> jumps to next valid day (Monday 2026-12-21)
        val fridayJustBefore = Instant.parse("2026-12-18T08:29:45Z").toEpochMilliseconds()
        val mondayTrigger = computeNextTriggerEpochMillis(
            hour = 8,
            minute = 30,
            daysOfWeek = setOf(1, 2, 3, 4, 5),
            nowEpochMillis = fridayJustBefore,
            timeZone = TimeZone.UTC,
        )
        assertEquals(
            Instant.parse("2026-12-21T08:30:00Z").toEpochMilliseconds(),
            mondayTrigger,
        )

        // Empty days -> null
        assertNull(
            computeNextTriggerEpochMillis(
                hour = 8,
                minute = 30,
                daysOfWeek = emptySet(),
                nowEpochMillis = fridayMorning,
                timeZone = TimeZone.UTC,
            ),
        )
    }
}

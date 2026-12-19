package com.familiasegura.domain.model

import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class EtaCalculatorTest {

    @Test
    fun formatsEtaLabelsReadable() {
        assertEquals("15 min", formatEtaLabel(15))
        assertEquals("1 h", formatEtaLabel(60))
        assertEquals("1 h 30 min", formatEtaLabel(90))
        assertEquals("2 h 5 min", formatEtaLabel(125))
    }

    @Test
    fun computesEtaUntilClockTimeSameDayAndOvernight() {
        val now = Instant.parse("2026-12-19T22:00:00Z").toEpochMilliseconds()

        val sameDay = computeEtaUntilClockTime(23, 15, now, TimeZone.UTC)
        assertEquals(75, sameDay.clampedMinutes)
        assertFalse(sameDay.wasClamped)

        // Next day 00:30 -> 2h30 = 150 min
        val overnight = computeEtaUntilClockTime(0, 30, now, TimeZone.UTC)
        assertEquals(150, overnight.clampedMinutes)
        assertFalse(overnight.wasClamped)
    }

    @Test
    fun clampsClockEtaToMinAndMaxRange() {
        val now = Instant.parse("2026-12-19T12:00:00Z").toEpochMilliseconds()

        val tooShort = computeEtaUntilClockTime(12, 2, now, TimeZone.UTC)
        assertEquals(MIN_ETA_MINUTES, tooShort.clampedMinutes)
        assertTrue(tooShort.wasClamped)

        val tooLong = computeEtaUntilClockTime(20, 0, now, TimeZone.UTC)
        assertEquals(MAX_ETA_MINUTES, tooLong.clampedMinutes)
        assertTrue(tooLong.wasClamped)
    }
}

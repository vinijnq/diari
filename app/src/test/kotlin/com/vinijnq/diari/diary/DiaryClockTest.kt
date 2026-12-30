package com.vinijnq.diari.diary

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DiaryClockTest {
    private val zone = ZoneId.of("America/Sao_Paulo")
    private fun at(text: String): Instant = LocalDateTime.parse(text).atZone(zone).toInstant()
    private val first = LocalDate.of(2027, 1, 1)

    @Test
    fun `the small hours still belong to the day before`() {
        assertEquals(first, DiaryClock.dayOf(at("2027-01-02T01:00"), zone))
        assertEquals(first, DiaryClock.dayOf(at("2027-01-02T03:59:59"), zone))
        assertEquals(first.plusDays(1), DiaryClock.dayOf(at("2027-01-02T04:00"), zone))
    }

    @Test
    fun `a sentence being written at the turn is not cut`() {
        val now = at("2027-01-02T04:05")
        assertEquals(first, DiaryClock.openDay(now, zone, first, at("2027-01-02T04:04")))
        assertEquals(first.plusDays(1), DiaryClock.openDay(now, zone, first, at("2027-01-02T03:40")))
        assertEquals(first.plusDays(1), DiaryClock.openDay(now, zone, first, null))
        // An older day never comes back.
        assertEquals(first.plusDays(1), DiaryClock.openDay(now, zone, first.minusDays(1), at("2027-01-02T04:04")))
    }

    @Test
    fun `an hour away is a pause`() {
        val now = at("2027-01-01T15:00")
        assertTrue(DiaryClock.isPause(at("2027-01-01T14:00"), now))
        assertFalse(DiaryClock.isPause(at("2027-01-01T14:01"), now))
        assertFalse(DiaryClock.isPause(null, now))
    }
}

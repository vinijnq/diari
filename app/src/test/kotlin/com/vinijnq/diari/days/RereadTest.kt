package com.vinijnq.diari.days

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RereadTest {
    /** A Thursday, in the first week of the year. */
    private val today = LocalDate.of(2027, 1, 7)
    private val all = generateSequence(today.minusYears(3)) { it.plusDays(1) }.takeWhile { it < today }.toList()

    private fun Reread.ends(from: LocalDate = today) = daysIn(all, from).let { it.first() to it.last() }

    @Test
    fun `one week, one month and one year ago are that very day`() {
        assertEquals(listOf(LocalDate.of(2026, 12, 31)), Reread.WeekAgo.daysIn(all, today))
        assertEquals(listOf(LocalDate.of(2026, 12, 7)), Reread.MonthAgo.daysIn(all, today))
        assertEquals(listOf(LocalDate.of(2026, 1, 7)), Reread.YearAgo.daysIn(all, today))
        assertEquals("nothing written that day", emptyList<LocalDate>(), Reread.MonthAgo.daysIn(all - LocalDate.of(2026, 12, 7), today))
    }

    @Test
    fun `last week, month and year are the ones of the calendar`() {
        assertEquals(LocalDate.of(2026, 12, 28) to LocalDate.of(2027, 1, 3), Reread.LastWeek.ends())
        assertEquals(LocalDate.of(2026, 12, 1) to LocalDate.of(2026, 12, 31), Reread.LastMonth.ends())
        assertEquals(LocalDate.of(2026, 1, 1) to LocalDate.of(2026, 12, 31), Reread.LastYear.ends())
        assertEquals(all, Reread.Any.daysIn(all + today, today))
        // On a Monday, last week ended yesterday.
        assertEquals(LocalDate.of(2026, 12, 28) to LocalDate.of(2027, 1, 3), Reread.LastWeek.ends(LocalDate.of(2027, 1, 4)))
    }

    @Test
    fun `every day comes up once before any comes again`() {
        val cameUp = mutableSetOf<LocalDate>()
        repeat(7) { cameUp += Reread.LastWeek.pick(all, today, cameUp)!! }
        assertEquals(Reread.LastWeek.daysIn(all, today).toSet(), cameUp)
        repeat(30) { assertEquals(false, Reread.LastWeek.pick(all, today, cameUp) == cameUp.last()) }
        assertNull(Reread.LastWeek.pick(emptyList(), today, emptySet()))
    }
}

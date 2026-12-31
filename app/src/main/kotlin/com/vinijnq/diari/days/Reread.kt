package com.vinijnq.diari.days

import java.time.LocalDate
import java.time.YearMonth
import kotlin.random.Random

/** Which days to read again. The first three are one day exactly, and the others any day in that stretch of the calendar. */
enum class Reread(val title: String, val exact: Boolean, private val fits: (day: LocalDate, today: LocalDate) -> Boolean) {
    WeekAgo("Há uma semana", true, { day, today -> day == today.minusWeeks(1) }),
    MonthAgo("Há um mês", true, { day, today -> day == today.minusMonths(1) }),
    YearAgo("Há um ano", true, { day, today -> day == today.minusYears(1) }),
    LastWeek("Semana passada", false, { day, today ->
        val monday = today.minusDays(today.dayOfWeek.value - 1L)
        day < monday && day >= monday.minusWeeks(1)
    }),
    LastMonth("Mês passado", false, { day, today -> YearMonth.from(day) == YearMonth.from(today).minusMonths(1) }),
    LastYear("Ano passado", false, { day, today -> day.year == today.year - 1 }),
    Any("Qualquer dia", false, { day, today -> day < today });

    fun daysIn(days: List<LocalDate>, today: LocalDate): List<LocalDate> = days.filter { fits(it, today) }

    /** One that is not in [cameUp], until all of them came up. Then any but the last one. Null when nothing was written. */
    fun pick(days: List<LocalDate>, today: LocalDate, cameUp: Set<LocalDate>, random: Random = Random): LocalDate? {
        val all = daysIn(days, today)
        return (all - cameUp).ifEmpty { all.filter { it != cameUp.lastOrNull() } }.ifEmpty { all }.randomOrNull(random)
    }
}

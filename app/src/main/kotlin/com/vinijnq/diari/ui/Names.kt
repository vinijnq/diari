package com.vinijnq.diari.ui

import java.time.LocalDate

private val WEEKDAYS = listOf("Segunda", "Terça", "Quarta", "Quinta", "Sexta", "Sábado", "Domingo")
private val MONTHS = listOf(
    "janeiro", "fevereiro", "março", "abril", "maio", "junho",
    "julho", "agosto", "setembro", "outubro", "novembro", "dezembro",
)

val LocalDate.weekday: String get() = WEEKDAYS[dayOfWeek.value - 1]
val LocalDate.monthName: String get() = MONTHS[monthValue - 1]

/** The year only shows up when it is not the one of [today]. */
fun LocalDate.monthSeenFrom(today: LocalDate): String =
    if (year == today.year) monthName else "$monthName de $year"

private fun LocalDate.isInTheMonthOf(today: LocalDate) = year == today.year && month == today.month

/** "no dia 4", or "em 4 de março" when it is in another month than [today]. */
fun LocalDate.onDayFrom(today: LocalDate): String =
    if (isInTheMonthOf(today)) "no dia $dayOfMonth" else "em $dayOfMonth de ${monthSeenFrom(today)}"

/** "quinta, dia 4", or "quinta, 4 de março" when it is in another month than [today]. */
fun LocalDate.weekdayFrom(today: LocalDate): String =
    "${weekday.lowercase()}, " + if (isInTheMonthOf(today)) "dia $dayOfMonth" else "$dayOfMonth de ${monthSeenFrom(today)}"

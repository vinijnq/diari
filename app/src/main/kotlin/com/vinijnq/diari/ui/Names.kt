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

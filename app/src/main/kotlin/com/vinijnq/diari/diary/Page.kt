package com.vinijnq.diari.diary

import java.time.Instant
import java.time.LocalDate

/**
 * One day of the diary.
 *
 * [pauses] are the offsets in [text] of the paragraphs that were started after a long pause.
 */
data class Page(
    val date: LocalDate,
    val text: String = "",
    val pauses: List<Int> = emptyList(),
    val finished: Boolean = false,
    val editedAt: Instant? = null,
)

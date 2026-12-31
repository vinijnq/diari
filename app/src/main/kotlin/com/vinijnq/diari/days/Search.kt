package com.vinijnq.diari.days

import java.text.Normalizer
import java.time.LocalDate

/**
 * A place in a day where the words were found. [words] are offsets in the day's text. [piece] is what is around
 * them, and [inPiece] is everywhere the words are in it.
 */
data class Passage(val words: IntRange, val piece: String, val inPiece: List<IntRange>)

/** What was found in one day. [more] is how many passages were left out, so one day never fills the list. */
data class Found(val date: LocalDate, val passages: List<Passage>, val more: Int)

/** The text of every day, ready to be looked through. Small enough to stay in memory while the list is open. */
class Shelf(days: List<Pair<LocalDate, String>>) {
    private class Day(val date: LocalDate, val text: String) {
        val plain = plain(text)
    }

    private val days = days.map { (date, text) -> Day(date, text) }.sortedByDescending { it.date }

    /** Newest days first, and inside a day in the order it was written. Accents and capitals make no difference. */
    fun find(typed: String): List<Found> {
        val words = plain(typed.trim())
        if (words.length < MIN) return emptyList()
        return days.mapNotNull { day ->
            val passages = passages(day, words)
            if (passages.isEmpty()) null
            else Found(day.date, passages.take(PER_DAY), more = (passages.size - PER_DAY).coerceAtLeast(0))
        }
    }

    /** Words that come again in a piece that is already shown are marked there, and not listed twice. */
    private fun passages(day: Day, words: String): List<Passage> = buildList {
        var at = day.plain.indexOf(words)
        while (at >= 0) {
            val piece = pieceAround(day.text, at until at + words.length)
            val cut = if (piece.first > 0 && day.text[piece.first - 1] != '\n') "…" else ""
            val first = at until at + words.length
            val inPiece = mutableListOf<IntRange>()
            while (at >= 0 && at + words.length <= piece.last + 1) {
                val start = cut.length + at - piece.first
                inPiece += start until start + words.length
                at = day.plain.indexOf(words, at + words.length)
            }
            add(Passage(first, cut + day.text.substring(piece), inPiece))
        }
    }

    companion object {
        /** A single letter is everywhere. */
        const val MIN = 2
        private const val PER_DAY = 3
        private const val BEFORE = 32
        private const val AFTER = 120

        /** Starts at a word, a little before, and never leaves the paragraph. */
        private fun pieceAround(text: String, words: IntRange): IntRange {
            val paragraph = if (words.first == 0) 0 else text.lastIndexOf('\n', words.first - 1) + 1
            val from = if (words.first - paragraph <= BEFORE) paragraph
            else text.indexOf(' ', words.first - BEFORE).let { if (it in 0 until words.first) it + 1 else words.first }
            val end = text.indexOf('\n', words.last + 1).let { if (it < 0) text.length else it }
            return from until minOf(end, words.last + 1 + AFTER)
        }

        /** One letter for each letter, so that a place in one is the same place in the other. */
        internal fun plain(text: String): String = buildString(text.length) {
            for (letter in text) append(
                when {
                    letter.code < 128 -> letter.lowercaseChar()
                    letter.isSurrogate() -> letter
                    else -> Normalizer.normalize(letter.toString(), Normalizer.Form.NFD)[0].lowercaseChar()
                },
            )
        }
    }
}

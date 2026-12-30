package com.vinijnq.diari.ai

import java.time.LocalDate

/** One question and what he wrote back. */
data class Turn(
    val question: String,
    val answer: String = "",
    /** The older day the question leans on, when it does. */
    val from: LocalDate? = null,
)

/**
 * A stretch of the page and the questions it opened, one under the other.
 *
 * [start] is where [quote] was the last time anyone looked. The text can change after that, so it is only a hint.
 */
data class Mark(
    val id: String,
    val quote: String,
    val start: Int,
    val turns: List<Turn>,
    /** The AI has nothing else to ask here. */
    val done: Boolean = false,
) {
    val isAnswered: Boolean get() = turns.any { it.answer.isNotBlank() }
}

/** What the AI made of one day. Everything he wrote in it is in the answers and nowhere else. */
data class Reading(
    val marks: List<Mark> = emptyList(),
    /** The text it was made from, reduced to its letters. Null while the day was not read. */
    val readFrom: String? = null,
    /** The older days it was read with, to have them at hand again when he goes deeper. */
    val past: List<LocalDate> = emptyList(),
    /** The day has signs that he may be in danger. */
    val care: Boolean = false,
)

/** Where a mark is on the page as it is now. An empty [range] is an answer whose words are gone from the text. */
data class Place(val mark: Mark, val range: IntRange)

/** Finds each mark in [text]. One without an answer goes away with its words. One with an answer never does. */
fun Reading.placesIn(text: String): List<Place> = marks.mapNotNull { mark ->
    val at = text.nearest(mark.quote, mark.start)
    when {
        at != null -> Place(mark, at until at + mark.quote.length)
        !mark.isAnswered -> null
        else -> {
            // The end of the paragraph where it used to be.
            val end = text.indexOf('\n', mark.start.coerceIn(0, text.length)).let { if (it < 0) text.length else it }
            Place(mark, IntRange(end, end - 1))
        }
    }
}.sortedBy { it.range.first }

/** The same words can be on the page more than once: the ones closest to [hint] are the marked ones. */
private fun String.nearest(quote: String, hint: Int): Int? {
    if (quote.isEmpty()) return null
    var best: Int? = null
    var at = indexOf(quote)
    while (at >= 0) {
        if (best == null || kotlin.math.abs(at - hint) < kotlin.math.abs(best - hint)) best = at
        at = indexOf(quote, at + 1)
    }
    return best
}

/**
 * Finds what a model quoted. Models change quotation marks, spaces, capitals and the last full stop, so those do not
 * count, but every letter does. Null when these words are not in the text.
 */
fun findQuote(text: String, quoted: String): IntRange? {
    val wanted = quoted.trim().trim('"', '“', '”', '\'', '«', '»', '.', ',', ';', ':', '…', ' ', '\n')
    if (wanted.count(Char::isLetterOrDigit) < 3) return null
    val (page, at) = text.plain()
    val (words, _) = wanted.plain()
    if (words.isEmpty()) return null
    var found = text.indexOf(wanted)
    if (found >= 0 && text.isWhole(found, wanted.length)) return found until found + wanted.length
    found = page.indexOf(words)
    while (found >= 0) {
        if (page.isWhole(found, words.length)) return at[found]..at[found + words.length - 1]
        found = page.indexOf(words, found + 1)
    }
    return null
}

/** Whole words only: "ela" is not inside "aquela". */
private fun String.isWhole(at: Int, length: Int): Boolean =
    getOrNull(at - 1)?.isLetterOrDigit() != true && getOrNull(at + length)?.isLetterOrDigit() != true

/** Lower case, one space between words and plain punctuation, with where each character came from. */
private fun String.plain(): Pair<String, IntArray> {
    val out = StringBuilder(length)
    val from = IntArray(length)
    forEachIndexed { i, c ->
        val plain = when {
            c.isWhitespace() -> ' '
            c in "“”„«»" -> '"'
            c in "‘’´`" -> '\''
            c in "–—" -> '-'
            c == '‹' -> '<'
            c == '›' -> '>'
            else -> c.lowercaseChar()
        }
        if (plain == ' ' && (out.isEmpty() || out.last() == ' ')) return@forEachIndexed
        from[out.length] = i
        out.append(plain)
    }
    return out.toString() to from
}

/** Only what matters to tell whether a day changed: fixing a comma does not make it another day. */
fun String.letters(): String = filter(Char::isLetterOrDigit).lowercase()

/** True when what changed since [before] is too little to read the day again. */
fun String.isAboutTheSameAs(before: String): Boolean {
    val now = letters()
    if (now == before) return true
    val start = now.commonPrefixWith(before).length
    val left = minOf(now.length, before.length) - start
    val end = now.commonSuffixWith(before).length.coerceAtMost(left)
    return maxOf(now.length, before.length) - start - end < SMALL_CHANGE
}

private const val SMALL_CHANGE = 25

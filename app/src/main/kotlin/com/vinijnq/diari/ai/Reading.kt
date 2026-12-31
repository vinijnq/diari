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
 * A whole thought of the page and the questions it opened, one under the other.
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
    /** Null in what was saved before answers had a place of their own. */
    val seam: Seam? = null,
) {
    val isAnswered: Boolean get() = turns.any { it.answer.isNotBlank() }
}

/**
 * Where the answers of a mark go: after the words [after], which were at [at] the last time anyone looked.
 *
 * It is always the end of a sentence, so that with the questions gone the page still reads as one text.
 */
data class Seam(val after: String, val at: Int) {
    companion object {
        private const val WORDS = 16

        /** The one that is at [at] in [text]. */
        fun of(text: String, at: Int): Seam {
            val line = text.lastIndexOf('\n', at - 1) + 1
            return Seam(text.substring(maxOf(line, at - WORDS), at), at)
        }
    }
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

/**
 * Where a mark is on the page as it is now, and [seam], where its answers go.
 *
 * An empty [range] is an answer whose words are gone from the text.
 */
data class Place(val mark: Mark, val range: IntRange, val seam: Int)

/**
 * Finds each mark in [text], in the order they are read. One without an answer goes away with its words. One with an
 * answer never does.
 */
fun Reading.placesIn(text: String): List<Place> = marks.mapNotNull { mark ->
    val range = text.trace(mark.quote, mark.start)?.let { thoughtAround(text, it) }
    if (range == null && !mark.isAnswered) return@mapNotNull null
    // Without its words, the end of the paragraph where it used to be.
    val near = range?.let { it.last + 1 }
        ?: text.indexOf('\n', mark.start.coerceIn(0, text.length)).let { if (it < 0) text.length else it }
    val kept = mark.seam?.let { text.nearest(it.after, it.at - it.after.length)?.plus(it.after.length) }
    val seam = seamFrom(text, if (kept != null && (range == null || kept > near)) kept else near)
    Place(mark, range ?: IntRange(seam, seam - 1), seam)
}.sortedWith(compareBy({ it.seam }, { it.range.first }))

/** The mark as [text] has it now, so that the next change is looked for from here. */
fun Place.settledIn(text: String): Mark = mark.copy(
    quote = if (range.isEmpty()) mark.quote else text.substring(range),
    start = range.first,
    seam = Seam.of(text, seam),
)

/** The page down to the answers of [mark], with every answer in its place and no question: what he will read later. */
fun List<Place>.wovenUpTo(mark: String, text: String): String = buildString {
    var at = 0
    for (place in this@wovenUpTo) {
        append(text, at, place.seam)
        at = place.seam
        for (turn in place.mark.turns) if (turn.answer.isNotBlank()) append('\n').append(turn.answer.trim())
        if (place.mark.id == mark) break
    }
}

/** The whole page as he reads it later, with every answer in its place and no question. */
fun Reading.wovenIn(text: String): String {
    val places = placesIn(text)
    val last = places.lastOrNull() ?: return text
    return places.wovenUpTo(last.mark.id, text) + "\n" + text.substring(last.seam)
}

/** What was marked, or, when a word in it was fixed, the half of it that is still the same. */
private fun String.trace(quote: String, hint: Int): IntRange? {
    nearest(quote, hint)?.let { return it until it + quote.length }
    val middle = quote.indexOf(' ', quote.length / 2)
    if (middle < HALF || quote.length - middle < HALF) return null
    return listOf(0 to quote.take(middle), middle to quote.substring(middle)).firstNotNullOfOrNull { (at, half) ->
        nearest(half, hint + at)?.let { it until it + half.length }
    }
}

/** Fewer letters than this could be anywhere. */
private const val HALF = 12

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
internal fun String.isWhole(at: Int, length: Int): Boolean =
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

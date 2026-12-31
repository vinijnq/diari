package com.vinijnq.diari.ai

/**
 * One sentence of a page, without the spaces around it.
 *
 * [closes] is false when what comes next still belongs to it, like a line that ends in a colon.
 */
data class Sentence(val range: IntRange, val paragraph: Int, val closes: Boolean) {
    val end: Int get() = range.last + 1
}

/**
 * The sentences of a page, written the way people type on a phone: dots that trail off, laughter after the full stop,
 * whole paragraphs without a single one. When in doubt two sentences stay one, because nothing may ever part one.
 */
fun sentencesOf(text: String): List<Sentence> = buildList {
    var paragraph = 0
    var lineStart = 0
    while (lineStart <= text.length) {
        val lineEnd = text.indexOf('\n', lineStart).let { if (it < 0) text.length else it }
        val end = (lineEnd downTo lineStart + 1).firstOrNull { !text[it - 1].isWhitespace() }
        if (end != null) {
            var from = text.skipSpaces(lineStart, end)
            var at = from
            while (at < end) {
                if (text[at] !in STOPS) {
                    at++
                    continue
                }
                var after = at
                while (after < end && text[after] in STOPS) after++
                val stop = text.substring(at, after)
                while (after < end && text[after] in CLOSERS) after++
                val beforeTail = after
                after = text.skipTail(after, end)
                if (after < end && text.endsHere(from, at, stop, beforeTail, after, end)) {
                    add(Sentence(from until after, paragraph, closes = true))
                    from = text.skipSpaces(after, end)
                    after = from
                }
                at = after
            }
            if (from < end) add(Sentence(from until end, paragraph, closes = text[end - 1] !in LEADS_ON))
            paragraph++
        }
        lineStart = lineEnd + 1
    }
}

/** The first place from [at] on where something can be written without cutting a sentence in two. */
fun seamFrom(text: String, at: Int): Int {
    // From the spaces after a sentence, its end is still the closest one.
    val from = (at.coerceIn(0, text.length) downTo 1).firstOrNull { !text[it - 1].isWhitespace() } ?: 0
    return sentencesOf(text).firstOrNull { it.closes && it.end >= from }?.end ?: text.trimEnd().length
}

/**
 * The whole thought that [words] are part of: their sentence, or, in a sentence that runs on for lines, everything
 * between the commas around them.
 */
fun thoughtAround(text: String, words: IntRange): IntRange {
    val sentence = sentencesOf(text).firstOrNull { it.range.last >= words.first }?.range ?: return words
    if (sentence.last - sentence.first < LONG) return sentence
    val pieces = text.clausesOf(sentence)
    var first = pieces.indexOfFirst { it.last >= words.first }.coerceAtLeast(0)
    var last = pieces.indexOfLast { it.first <= words.last }.coerceAtLeast(first)
    while (pieces[last].last - pieces[first].first < SHORT && (last < pieces.lastIndex || first > 0)) {
        if (last < pieces.lastIndex) last++ else first--
    }
    return pieces[first].first..pieces[last].last
}

/** Where the page has to go to a new line so that something can stand after [seam]. Null when it already does. */
fun breakAfter(text: String, seam: Int): Int? {
    var next = seam
    while (next < text.length && text[next].isWhitespace()) {
        if (text[next] == '\n') return null
        next++
    }
    return (next - 1).takeIf { next < text.length && it >= seam }
}

/** He wrote that he does not know, so asking him the same thing back leads nowhere. */
fun saysNotKnowing(words: String): Boolean = NOT_KNOWING.containsMatchIn(words)

private fun String.clausesOf(sentence: IntRange): List<IntRange> = buildList {
    var from = sentence.first
    for (i in sentence) {
        val ends = this@clausesOf[i] in ",;:" && i < sentence.last && this@clausesOf[i + 1].isWhitespace()
        if (!ends) continue
        if (i > from) add(from until i)
        from = skipSpaces(i + 1, sentence.last + 1)
    }
    if (from <= sentence.last) add(from..sentence.last)
}

private fun String.skipSpaces(from: Int, end: Int): Int {
    var at = from
    while (at < end && this[at].isWhitespace()) at++
    return at
}

/** Laughter and faces after the full stop belong to what was just said. */
private fun String.skipTail(from: Int, end: Int): Int = TAIL.matchAt(subSequence(0, end), from)?.let { it.range.last + 1 } ?: from

private fun String.endsHere(from: Int, at: Int, stop: String, beforeTail: Int, after: Int, end: Int): Boolean {
    if (!this[after].isWhitespace()) return false
    val next = this[skipSpaces(after, end)]
    val word = substring(from, at).takeLastWhile { !it.isWhitespace() }.trimStart('(', '"', '“').lowercase()
    if (stop == "." && beforeTail == at + 1) {
        if (word in TITLES || word.length == 1 && this[at - 1].isUpperCase()) return false
        if (word.all(Char::isDigit) && at - word.length == from) return false
        if (next.isLowerCase()) return word !in SHORTENED
    } else if (next.isLowerCase()) {
        return false
    }
    return !isInsideSomething(from, after, end)
}

/** Between quotation marks or brackets that only close further on. */
private fun String.isInsideSomething(from: Int, at: Int, end: Int): Boolean {
    val before = subSequence(from, at)
    val rest = subSequence(at, end)
    return before.count { it == '"' } % 2 == 1 && '"' in rest ||
        listOf('(' to ')', '“' to '”', '«' to '»').any { (open, close) ->
            before.count { it == open } > before.count { it == close } && close in rest
        }
}

private const val STOPS = ".!?…"
private const val CLOSERS = "\"”’'»)]*"
private const val LEADS_ON = ",;:-–—("

/** In letters. A sentence up to this long is marked whole, and no mark is shorter than [SHORT] if there is more. */
private const val LONG = 150
private const val SHORT = 40

private val TITLES = setOf("sr", "sra", "srta", "dr", "dra", "prof", "profa", "av", "sto", "sta", "vs")
private val SHORTENED = setOf("etc", "ex", "obs", "pág", "pag", "min", "hr", "hrs", "h", "tel", "nº", "aprox")
private val TAIL = Regex(
    """(?:\s*(?:(?:k{2,}\w*|(?:ha|he|hua|rs|ah|eh){2,}\w*|rs)(?![\p{L}\p{N}])[.!?…]*|[:;=]['-]?[)(DPp/]+(?=\s|$)|<3|[\p{So}\p{Sk}\x{FE0F}\x{200D}]+))+""",
    RegexOption.IGNORE_CASE,
)
private val NOT_KNOWING = Regex(
    """(?<!\p{L})(?:(?:n[ãa]o|nem|n)\s+(?:sei|sabia|soube|entendi|entendo|lembro|(?:fa[çc]o|fazia)\s+(?:a\s+m[íi]nima\s+)?ideia)|sei\s+l[áa]|sem\s+(?:motivo|raz[ãa]o|saber)|vai\s+saber)(?!\p{L})""",
    RegexOption.IGNORE_CASE,
)

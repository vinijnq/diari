package com.vinijnq.diari.ai

import com.vinijnq.diari.ui.weekday
import java.time.LocalDate
import java.util.UUID
import org.json.JSONArray
import org.json.JSONObject

/** One day as the AI sees it: the text and, apart from it, what he answered. */
data class DayText(val date: LocalDate, val text: String, val answers: List<Turn> = emptyList()) {
    val words: String get() = text + answers.joinToString("") { "\n" + it.question + "\n" + it.answer }
    val size: Int get() = words.length
}

/**
 * Thinks about a day: which older ones matter, what is worth asking, and what to ask next.
 *
 * It holds nothing and saves nothing. Whatever a model says goes through here before anyone sees it, and what it
 * claims that is not on the page is dropped.
 */
class Reader(private val mind: Mind) {

    class Read(
        val marks: List<Mark>,
        val care: Boolean,
        val pins: Pinned = Pinned(emptyList(), emptyList()),
        val notes: Map<LocalDate, Note> = emptyMap(),
    )

    /** What starts today and what today ends. */
    class Pinned(val starts: List<Pin>, val ends: List<Ending>)

    /**
     * Everything there is to find in a day, asked only once: the questions, the pins, and the notes of the notebook.
     *
     * [past] are the days to have at hand, whole. [open] are the pins today may end, and [refused] the words he did not
     * want to pin. [people] is who is who. [toNote] are older days that need a note again. Today always gets one.
     */
    suspend fun read(
        today: DayText,
        past: List<DayText>,
        open: List<OpenPin> = emptyList(),
        refused: List<String> = emptyList(),
        toNote: List<DayText> = emptyList(),
        people: List<Person> = emptyList(),
    ): Read {
        val found = mind.think(
            Ask("leitura_do_dia", Prompts.READ, readRequest(today, past, open, refused, toNote, people), Schemas.READ, Effort.High),
        )
        val notes = notesIn(found.optJSONArray("caderno"), toNote + today, people)
        if (found.optBoolean("risco")) return Read(emptyList(), care = true, notes = notes)

        val sentences = sentencesOf(today.text)
        val marks = mutableListOf<Draft>()
        for (json in found.optJSONArray("perguntas")?.objects().orEmpty()) {
            val draft = draft(json, today, sentences, past) ?: continue
            // Two answers in one place would not know about each other.
            if (marks.none { it.seam == draft.seam || it.range.first <= draft.range.last && draft.range.first <= it.range.last }) marks += draft
        }
        return Read(
            marks.sortedBy { it.range.first }.map {
                Mark(
                    id = UUID.randomUUID().toString(),
                    quote = today.text.substring(it.range),
                    start = it.range.first,
                    turns = listOf(Turn(it.question, from = it.old?.first)),
                    seam = Seam.of(today.text, it.seam),
                )
            },
            care = false,
            pins = pinsIn(found, today, sentences, open),
            notes = notes,
        )
    }

    class Next(val turn: Turn?, val care: Boolean)

    /** The next question under [mark], or none when this spot has given what it had. */
    suspend fun deeper(
        today: DayText, reading: Reading, mark: Mark, past: List<DayText>, people: List<Person> = emptyList(),
    ): Next {
        val next = mind.think(
            Ask("mais_fundo", Prompts.DEEPER, deeperRequest(today, reading, mark, past, people), Schemas.DEEPER, Effort.High),
        )
        if (next.optBoolean("risco")) return Next(null, care = true)
        val question = next.text("pergunta")?.asQuestion() ?: return Next(null, care = false)
        if (mark.turns.any { it.question.letters() == question.letters() }) return Next(null, care = false)
        val old = next.optJSONObject("antigo")
        // It says it leans on a day and that day does not have those words: better no question than a false memory.
        val from = if (old == null) null else checkOld(old, past)?.first ?: return Next(null, care = false)
        return Next(Turn(question, from = from), care = false)
    }

    /** Which days of the notebook are worth reading whole tonight. */
    suspend fun choose(today: DayText, notes: Map<LocalDate, Note>): List<LocalDate> {
        // After a year or so the notebook does not fit in one look, so the best of each part meet in another one.
        val parts = notes.toSortedMap().entries.toList().inPartsOf(NOTEBOOK_LOOK) { it.value.lines().length }
        if (parts.size > 1) {
            val best = parts.flatMap { part -> choose(today, part.associate { it.toPair() }) }.toSet()
            return choose(today, notes.filterKeys { it in best })
        }
        if (notes.isEmpty()) return emptyList()
        val choice = mind.think(
            Ask("dias_antigos", Prompts.CHOOSE, chooseRequest(today, notes), Schemas.CHOOSE, Effort.Medium),
        )
        return choice.optJSONArray("dias")?.objects().orEmpty()
            .mapNotNull { dateOf(it.text("data")) }
            .filter { it in notes }
            .distinct()
            .take(MOST_OLD_DAYS)
            .sorted()
    }

    /** One note for each of [days] that the model gave back. */
    suspend fun note(days: List<DayText>, people: List<Person> = emptyList()): Map<LocalDate, Note> {
        val notes = mind.think(Ask("caderno", Prompts.NOTE, noteRequest(days, people), Schemas.NOTE, Effort.Low))
        return notesIn(notes.optJSONArray("dias"), days, people)
    }

    private fun notesIn(json: JSONArray?, days: List<DayText>, people: List<Person>): Map<LocalDate, Note> {
        val known = people.associateBy { nameKey(it.name) }
        return json?.objects().orEmpty().mapNotNull { one ->
            val day = days.find { it.date == dateOf(one.text("data")) } ?: return@mapNotNull null
            val note = Note.from(one)
            day.date to note.copy(people = note.people.mapNotNull { checkSomeone(it, day, known) }.distinct())
        }.toMap()
    }

    /** Someone who is on the page by the words that were given, with who it is only if the page says it. */
    private fun checkSomeone(one: Someone, day: DayText, known: Map<String, Person>): Someone? {
        val pages = listOf(day.text) + day.answers.map { it.answer }
        val called = listOf(one.called, one.name).firstOrNull { words -> pages.any { it.hasName(words) } } ?: return null
        val name = known[nameKey(one.name)]?.name ?: one.name.takeIf { name -> pages.any { it.hasName(name) } } ?: called
        val who = one.who?.let { quoted -> pages.firstNotNullOfOrNull { page -> findQuote(page, quoted)?.let(page::substring) } }
        return one.copy(name = name, called = called, who = who)
    }

    private fun pinsIn(found: JSONObject, today: DayText, sentences: List<Sentence>, open: List<OpenPin>): Pinned {
        fun quote(json: JSONObject): String? {
            val words = wordsOf(json, today.text, sentences) ?: return null
            // A piece this small says nothing days later.
            val whole = if (words.last - words.first < SMALL_QUOTE) thoughtAround(today.text, words) else words
            return today.text.substring(whole)
        }
        val ends = found.optJSONArray("termina")?.objects().orEmpty().filter { it.optBoolean("passa", true) }.mapNotNull { json ->
            val pin = json.number("pin")?.let { open.getOrNull(it - 1) }?.pin ?: return@mapNotNull null
            quote(json)?.let { Ending(pin.id, it) }
        }.distinctBy { it.pin }
        val starts = found.optJSONArray("comeca")?.objects().orEmpty().filter { it.optBoolean("passa", true) }.mapNotNull { json ->
            val due = dateOf(json.text("quando"))?.takeIf { it >= today.date && it <= today.date.plusYears(2) }
            quote(json)?.let { Pin(UUID.randomUUID().toString(), today.date, it, due) }
        }.distinctBy { it.quote }.take(MOST_NEW_PINS)
        return Pinned(starts, ends)
    }

    private data class Draft(
        val range: IntRange,
        /** Where the answer goes. */
        val seam: Int,
        val question: String,
        val old: Pair<LocalDate, String>?,
    )

    private fun draft(json: JSONObject, today: DayText, sentences: List<Sentence>, past: List<DayText>): Draft? {
        // It said itself that this one is not good enough.
        if (!json.optBoolean("passa", true)) return null
        val text = today.text
        val numbered = json.number("frase")?.let { sentences.getOrNull(it - 1) }
        val words = wordsOf(json, text, sentences) ?: return null
        val range = thoughtAround(text, words)
        val seam = seamFor(text, sentences, range, json.number("depois_da")) ?: return null
        val support = json.number("apoio")?.let { sentences.getOrNull(it - 1) }?.takeIf { it != numbered }
        // It would be answered before the page gets to what it is about.
        if (support != null && support.range.first >= seam) return null
        val question = json.text("pergunta")?.asQuestion() ?: return null
        val whole = sentences.first { it.range.last >= range.first }.range.first
        val unsure = saysNotKnowing(text.substring(whole, seam))
        if (unsure && support == null && ASKS_WHY.containsMatchIn(question)) return null
        val old = json.optJSONObject("antigo")?.let { checkOld(it, past) ?: return null }
        return Draft(range, seam, question, old)
    }

    /** Small models get a number or a letter wrong. The words in the sentence they named, then anywhere, then all of it. */
    private fun wordsOf(json: JSONObject, text: String, sentences: List<Sentence>): IntRange? {
        val numbered = json.number("frase")?.let { sentences.getOrNull(it - 1) }
        return json.text("trecho")?.let { quote ->
            numbered?.let { findQuote(text.substring(it.range), quote)?.let { at -> at.first + it.range.first..at.last + it.range.first } }
                ?: findQuote(text, quote)
        } ?: numbered?.range
    }

    /** After the sentence that was asked for, if it is in the same paragraph and not before the mark. If not, right after the mark. */
    private fun seamFor(text: String, sentences: List<Sentence>, mark: IntRange, wanted: Int?): Int? {
        val own = sentences.firstOrNull { it.end > mark.last } ?: return null
        val asked = wanted?.let { sentences.getOrNull(it - 1) }?.takeIf { it.paragraph == own.paragraph && it.end >= own.end }
        return seamFrom(text, (asked ?: own).end)
    }

    /** The day and the words, taken from the page itself. Null when they are not there. */
    private fun checkOld(json: JSONObject, past: List<DayText>): Pair<LocalDate, String>? {
        val day = past.find { it.date == dateOf(json.text("data")) } ?: return null
        val quoted = json.text("trecho") ?: return null
        return (listOf(day.text) + day.answers.map { it.answer }).firstNotNullOfOrNull { text ->
            findQuote(text, quoted)?.let { day.date to text.substring(it) }
        }
    }

    companion object {
        private const val MOST_OLD_DAYS = 4
        private const val NOTEBOOK_LOOK = 160_000
        private const val MOST_NEW_PINS = 3
        private const val MOST_NAMES = 4
        private const val SMALL_QUOTE = 12

        /** How many days ahead go written out, so that "quinta" is looked up and not counted. */
        private const val DAYS_AHEAD = 14L

        /** Null for something that is not one short question to show on a page, and for the ones that fit any diary. */
        private fun String.asQuestion(): String? {
            val text = trim().trim('"', '“', '”', '*').replace(Regex("\\s+"), " ").replace(Regex(" ?— ?"), ", ")
            return text.takeIf { it.length in 6..320 && it.count { c -> c == '?' } <= 2 && !WORN_OUT.containsMatchIn(it) }
        }

        /** What a form or a therapist would ask, and the numbers of the sentences, which nobody else can see. */
        private val WORN_OUT = Regex(
            """(?<!\p{L})(?:como (?:tu|voc[êe]) se sentiu|(?:diz|revela) sobre (?:ti|tu|voc[êe])|(?:tu|voc[êe]) aprendeu com|significa pra (?:ti|voc[êe])|(?:faria|teria feito) (?:de )?diferente|mais te marcou|quer(?:ia)? (?:re)?lembrar|será que no fundo|frase \d+)|\[\d+]""",
            RegexOption.IGNORE_CASE,
        )
        private val ASKS_WHY = Regex(
            """(?<!\p{L})(?:por ?qu[eê]|pq|motivo|raz[ãa]o|o que (?:te )?(?:fez|deixou|causou))(?!\p{L})""",
            RegexOption.IGNORE_CASE,
        )

        internal fun readRequest(
            today: DayText, past: List<DayText>, open: List<OpenPin>, refused: List<String>, toNote: List<DayText>,
            people: List<Person>,
        ) = buildString {
            people(people)
            old(past)
            // The ones that are already there to be read do not go twice.
            val onlyToNote = toNote.filter { day -> past.none { it.date == day.date } }
            if (onlyToNote.isNotEmpty()) {
                append("<so_anotar>\n")
                onlyToNote.forEach { dayWithAnswers(it) }
                append("</so_anotar>\n\n")
            }
            pins(open, refused)
            numbered(today)
            if (today.answers.isNotEmpty()) append(answered(today))
            val unsure = sentencesOf(today.text).withIndex().filter { saysNotKnowing(today.text.substring(it.value.range)) }
            if (unsure.isNotEmpty()) {
                append("Onde ela diz que não sabe: ").append(unsure.joinToString { "[${it.index + 1}]" })
                append(". Se perguntar aí, precisa de \"apoio\".\n")
            }
            append("Hoje é ").append(today.date.said()).append(". Depois vem: ")
            append((1..DAYS_AHEAD).joinToString("; ") { today.date.plusDays(it).said() }).append(".\n")
            append("Dias pra anotar no caderno: ").append((toNote + today).joinToString { it.date.toString() }).append('.')
        }

        /** The two sentences after [seam]. */
        private fun String.next(seam: Int): String =
            sentencesOf(substring(seam)).take(2).joinToString(" ") { substring(seam + it.range.first, seam + it.end) }

        private fun deeperRequest(
            today: DayText, reading: Reading, mark: Mark, past: List<DayText>, people: List<Person>,
        ) = buildString {
            people(people)
            old(past)
            val places = reading.placesIn(today.text)
            val seam = places.find { it.mark.id == mark.id }?.seam ?: today.text.length
            append("<ate_aqui>\n").append(places.wovenUpTo(mark.id, today.text).trim().tame()).append("\n</ate_aqui>\n\n")
            append("<logo_depois>\n").append(today.text.next(seam).ifEmpty { "O texto acaba aqui." }.tame()).append("\n</logo_depois>\n\n")
            append("<este_ponto marca=\"").append(mark.quote.tame()).append("\">\n")
            mark.turns.forEachIndexed { i, turn ->
                append("pergunta ").append(i + 1).append(": ").append(turn.question).append('\n')
                append("ela respondeu: ").append(turn.answer.trim().tame()).append('\n')
            }
            append("</este_ponto>\n\n")
            if (saysNotKnowing(mark.turns.last().answer)) append("Ela disse que não sabe: dá uma coisa concreta de onde puxar, ou para.\n")
            append("Hoje é ").append(today.date.said()).append(". ")
            append("Ela já respondeu ").append(mark.turns.size).append(" nesse ponto e pediu pra ir mais fundo.")
        }

        private fun chooseRequest(today: DayText, notes: Map<LocalDate, Note>) = buildString {
            append("<caderno>\n")
            for ((date, note) in notes.toSortedMap()) {
                append("## ").append(date).append(", ").append(date.weekday.lowercase()).append('\n')
                append(note.lines().ifEmpty { "nada anotado" }).append("\n\n")
            }
            append("</caderno>\n\n")
            day("hoje", today)
            append("Hoje é ").append(today.date.said()).append(".")
        }

        private fun noteRequest(days: List<DayText>, people: List<Person>) = buildString {
            people(people)
            days.forEach { dayWithAnswers(it) }
            append("Dias pra anotar: ").append(days.joinToString { it.date.toString() }).append(".")
        }

        private fun StringBuilder.people(people: List<Person>) {
            if (people.isEmpty()) return
            append("<pessoas>\n")
            for (person in people) {
                append("- ").append(person.name.tame())
                person.who?.let { append(": ").append(it.tame()) }
                val also = person.alsoCalled.take(MOST_NAMES)
                if (also.isNotEmpty()) append(". Ela também chama de: ").append(also.joinToString { it.tame() })
                append('\n')
            }
            append("</pessoas>\n\n")
        }

        private fun StringBuilder.pins(open: List<OpenPin>, refused: List<String>) {
            if (open.isNotEmpty()) {
                append("<pins>\n")
                open.forEachIndexed { i, (pin, around) ->
                    append("pin ").append(i + 1).append(", de ").append(pin.date.said())
                    pin.due?.let { append(", pra ").append(it.said()) }
                    append(": ").append(pin.quote.tame()).append('\n')
                    if (around != pin.quote) append("no meio de: ").append(around.tame()).append('\n')
                }
                append("</pins>\n\n")
            }
            if (refused.isNotEmpty()) {
                append("<recusados>\n")
                refused.forEach { append("- ").append(it.tame()).append('\n') }
                append("</recusados>\n\n")
            }
        }

        private fun StringBuilder.old(past: List<DayText>) {
            if (past.isEmpty()) return
            append("<antigos>\n")
            past.sortedBy { it.date }.forEach { dayWithAnswers(it) }
            append("</antigos>\n\n")
        }

        private fun StringBuilder.dayWithAnswers(day: DayText) {
            day(day.date.toString(), day)
            if (day.answers.isNotEmpty()) append(answered(day))
        }

        private fun StringBuilder.day(name: String, day: DayText) {
            append("<dia qual=\"").append(name).append("\" data=\"").append(day.date).append("\" semana=\"")
                .append(day.date.weekday.lowercase()).append("\">\n")
            append(day.text.trim().tame()).append("\n</dia>\n\n")
        }

        /** Today with a number before each sentence, so that a place on the page is only a number. */
        private fun StringBuilder.numbered(day: DayText) {
            append("<dia qual=\"hoje\" data=\"").append(day.date).append("\" semana=\"")
                .append(day.date.weekday.lowercase()).append("\">\n")
            var paragraph = 0
            sentencesOf(day.text).forEachIndexed { i, it ->
                if (i > 0) append(if (it.paragraph == paragraph) "\n" else "\n\n")
                paragraph = it.paragraph
                append('[').append(i + 1).append("] ").append(day.text.substring(it.range).tame())
            }
            append("\n</dia>\n\n")
        }

        private fun answered(day: DayText) = buildString {
            append("<respondidas data=\"").append(day.date).append("\">\n")
            for (turn in day.answers) {
                append("pergunta: ").append(turn.question).append('\n')
                append("ela escreveu: ").append(turn.answer.trim().tame()).append('\n')
            }
            append("</respondidas>\n\n")
        }

        private fun LocalDate.said() = "$this, ${weekday.lowercase()}"
    }
}

/** Cuts a list where the sizes add up to [most]. Something bigger than that goes alone. */
internal fun <T> List<T>.inPartsOf(most: Int, size: (T) -> Int): List<List<T>> {
    val parts = mutableListOf<MutableList<T>>()
    var left = 0
    for (item in this) {
        if (parts.isEmpty() || size(item) > left) {
            parts += mutableListOf<T>()
            left = most
        }
        parts.last() += item
        left -= size(item)
    }
    return parts
}

/** Nothing written in the diary can look like one of the tags around it. */
internal fun String.tame(): String = replace('<', '‹').replace('>', '›')

/** The shape of each answer, in the form that models with structured outputs are held to. */
internal object Schemas {
    private fun type(name: String) = JSONObject().put("type", name)
    private val text get() = type("string")
    private val number get() = type("integer")
    private val texts get() = list(text)
    private fun list(of: JSONObject) = type("array").put("items", of)
    private fun orNull(of: JSONObject) = JSONObject().put("anyOf", JSONArray().put(of).put(type("null")))
    private fun thing(vararg fields: Pair<String, JSONObject>) = type("object")
        .put("properties", JSONObject().apply { fields.forEach { (name, of) -> put(name, of) } })
        .put("required", JSONArray(fields.map { it.first }))
        .put("additionalProperties", false)

    private val old get() = orNull(thing("data" to text, "trecho" to text))

    private val someone get() = thing("nome" to text, "como" to text, "quem" to orNull(text), "houve" to text)
    private val note get() = thing(
        "data" to text, "cenas" to texts, "pessoas" to list(someone), "aberto" to texts, "vai_fazer" to texts, "mudou" to texts,
    )

    val READ = thing(
        "leitura" to text,
        "risco" to type("boolean"),
        "perguntas" to list(
            thing(
                "frase" to number, "trecho" to text, "falta" to text, "apoio" to orNull(number), "depois_da" to number,
                "pergunta" to text, "resposta" to text, "antigo" to old, "passa" to type("boolean"),
            ),
        ),
        "termina" to list(thing("pin" to number, "frase" to number, "trecho" to text, "passa" to type("boolean"))),
        "comeca" to list(thing("frase" to number, "trecho" to text, "quando" to orNull(text), "passa" to type("boolean"))),
        "caderno" to list(note),
    )
    val DEEPER = thing(
        "leitura" to text, "risco" to type("boolean"), "resposta" to orNull(text), "pergunta" to orNull(text), "antigo" to old,
    )
    val CHOOSE = thing("leitura" to text, "dias" to list(thing("data" to text, "porque" to text)))
    val NOTE = thing("dias" to list(note))
}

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

    class Read(val marks: List<Mark>, val care: Boolean)

    /** [past] are the days to have at hand, whole. */
    suspend fun read(today: DayText, past: List<DayText>): Read {
        val found = mind.think(
            Ask("leitura_do_dia", Prompts.READ, readRequest(today, past), Schemas.READ, Effort.High),
        )
        if (found.optBoolean("risco")) return Read(emptyList(), care = true)

        val drafts = found.optJSONArray("candidatas")?.objects().orEmpty()
            .mapNotNull { draft(it, today, past) }
            .distinctBy { it.range }
        if (drafts.isEmpty()) return Read(emptyList(), care = false)

        val verdict = mind.think(
            Ask("escolha", Prompts.JUDGE, judgeRequest(today, past, drafts), Schemas.JUDGE, Effort.Medium),
        )
        val chosen = verdict.optJSONArray("escolhidas")?.objects().orEmpty().mapNotNull {
            val draft = drafts.getOrNull(it.optInt("numero") - 1) ?: return@mapNotNull null
            draft.copy(question = it.text("pergunta")?.asQuestion() ?: draft.question)
        }
        val marks = mutableListOf<Draft>()
        for (draft in chosen) {
            if (marks.size == MOST_MARKS) break
            if (marks.none { it.range.first <= draft.range.last && draft.range.first <= it.range.last }) marks += draft
        }
        return Read(
            marks.sortedBy { it.range.first }.map {
                Mark(
                    id = UUID.randomUUID().toString(),
                    quote = today.text.substring(it.range),
                    start = it.range.first,
                    turns = listOf(Turn(it.question, from = it.old?.first)),
                )
            },
            care = false,
        )
    }

    class Next(val turn: Turn?, val care: Boolean)

    /** The next question under [mark], or none when this spot has given what it had. */
    suspend fun deeper(today: DayText, mark: Mark, past: List<DayText>): Next {
        val next = mind.think(
            Ask("mais_fundo", Prompts.DEEPER, deeperRequest(today, mark, past), Schemas.DEEPER, Effort.High),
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
    suspend fun note(days: List<DayText>): Map<LocalDate, Note> {
        val notes = mind.think(Ask("caderno", Prompts.NOTE, noteRequest(days), Schemas.NOTE, Effort.Low))
        val asked = days.map { it.date }.toSet()
        return notes.optJSONArray("dias")?.objects().orEmpty().mapNotNull { day ->
            dateOf(day.text("data"))?.takeIf { it in asked }?.let { it to Note.from(day) }
        }.toMap()
    }

    private data class Draft(
        val range: IntRange,
        val missing: String,
        val question: String,
        val old: Pair<LocalDate, String>?,
    )

    private fun draft(json: JSONObject, today: DayText, past: List<DayText>): Draft? {
        val range = json.text("trecho")?.let { findQuote(today.text, it) }?.let { today.text.trimmed(it) } ?: return null
        val question = json.text("pergunta")?.asQuestion() ?: return null
        val old = json.optJSONObject("antigo")?.let { checkOld(it, past) ?: return null }
        return Draft(range, json.text("falta").orEmpty().tame(), question, old)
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
        private const val MOST_MARKS = 3
        private const val MOST_OLD_DAYS = 4
        private const val LONGEST_MARK = 70
        private const val NOTEBOOK_LOOK = 160_000

        /** A mark stays in one paragraph and is a few words, not a whole sentence. */
        private fun String.trimmed(range: IntRange): IntRange? {
            val line = indexOf('\n', range.first).let { if (it < 0) length else it }
            var end = minOf(range.last + 1, line)
            if (end - range.first > LONGEST_MARK) {
                end = lastIndexOf(' ', range.first + LONGEST_MARK).takeIf { it > range.first } ?: (range.first + LONGEST_MARK)
            }
            return (range.first until end).takeIf { !it.isEmpty() }
        }

        /** Null for something that is not one short question to show on a page. */
        private fun String.asQuestion(): String? {
            val text = trim().trim('"', '“', '”', '*').replace(Regex("\\s+"), " ").replace(Regex(" ?— ?"), ", ")
            return text.takeIf { it.length in 6..320 && it.count { c -> c == '?' } <= 2 }
        }

        internal fun readRequest(today: DayText, past: List<DayText>) = buildString {
            old(past)
            day("hoje", today)
            if (today.answers.isNotEmpty()) append(answered(today))
            append("Hoje é ").append(today.date.said()).append(".")
        }

        private fun judgeRequest(today: DayText, past: List<DayText>, drafts: List<Draft>) = buildString {
            // Only the older days that a question leans on, whole, so that each claim can be checked.
            old(past.filter { day -> drafts.any { it.old?.first == day.date } })
            day("hoje", today)
            if (today.answers.isNotEmpty()) append(answered(today))
            append("<candidatas>\n")
            drafts.forEachIndexed { i, draft ->
                append(i + 1).append(". marca em: \"").append(today.text.substring(draft.range)).append("\"\n")
                append("   o que falta: ").append(draft.missing).append('\n')
                append("   pergunta: ").append(draft.question).append('\n')
                draft.old?.let { append("   dia antigo: ").append(it.first).append(", \"").append(it.second).append("\"\n") }
            }
            append("</candidatas>\n\nHoje é ").append(today.date.said()).append(".")
        }

        private fun deeperRequest(today: DayText, mark: Mark, past: List<DayText>) = buildString {
            old(past)
            day("hoje", today)
            val others = today.answers.filter { it !in mark.turns }
            if (others.isNotEmpty()) append(answered(today.copy(answers = others)))
            append("<este_ponto marca=\"").append(mark.quote.tame()).append("\">\n")
            mark.turns.forEachIndexed { i, turn ->
                append("pergunta ").append(i + 1).append(": ").append(turn.question).append('\n')
                append("ela respondeu: ").append(turn.answer.trim().tame()).append('\n')
            }
            append("</este_ponto>\n\nHoje é ").append(today.date.said()).append(". ")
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

        private fun noteRequest(days: List<DayText>) = buildString {
            for (day in days) {
                day(day.date.toString(), day)
                if (day.answers.isNotEmpty()) append(answered(day))
            }
            append("Dias pra anotar: ").append(days.joinToString { it.date.toString() }).append(".")
        }

        private fun StringBuilder.old(past: List<DayText>) {
            if (past.isEmpty()) return
            append("<antigos>\n")
            for (day in past.sortedBy { it.date }) {
                day(day.date.toString(), day)
                if (day.answers.isNotEmpty()) append(answered(day))
            }
            append("</antigos>\n\n")
        }

        private fun StringBuilder.day(name: String, day: DayText) {
            append("<dia qual=\"").append(name).append("\" data=\"").append(day.date).append("\" semana=\"")
                .append(day.date.weekday.lowercase()).append("\">\n")
            append(day.text.trim().tame()).append("\n</dia>\n\n")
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
    private val texts get() = list(text)
    private fun list(of: JSONObject) = type("array").put("items", of)
    private fun orNull(of: JSONObject) = JSONObject().put("anyOf", JSONArray().put(of).put(type("null")))
    private fun thing(vararg fields: Pair<String, JSONObject>) = type("object")
        .put("properties", JSONObject().apply { fields.forEach { (name, of) -> put(name, of) } })
        .put("required", JSONArray(fields.map { it.first }))
        .put("additionalProperties", false)

    private val old get() = orNull(thing("data" to text, "trecho" to text))

    val READ = thing(
        "leitura" to text,
        "risco" to type("boolean"),
        "candidatas" to list(thing("trecho" to text, "falta" to text, "pergunta" to text, "antigo" to old)),
    )
    val JUDGE = thing(
        "julgamento" to texts,
        "escolhidas" to list(thing("numero" to type("integer"), "pergunta" to text)),
    )
    val DEEPER = thing("leitura" to text, "risco" to type("boolean"), "pergunta" to orNull(text), "antigo" to old)
    val CHOOSE = thing("leitura" to text, "dias" to list(thing("data" to text, "porque" to text)))
    val NOTE = thing(
        "dias" to list(
            thing(
                "data" to text, "cenas" to texts, "pessoas" to texts, "aberto" to texts,
                "vai_fazer" to texts, "mudou" to texts,
            ),
        ),
    )
}

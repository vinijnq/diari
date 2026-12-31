package com.vinijnq.diari.ai

import com.vinijnq.diari.diary.replaceWith
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.time.LocalDate
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/**
 * What the AI wrote down about one day, only to find that day again. Nothing it says is ever shown or quoted. Of the
 * [people], only the names and who they are, because those are words of the page.
 */
data class Note(
    val scenes: List<String> = emptyList(),
    val people: List<Someone> = emptyList(),
    val open: List<String> = emptyList(),
    val plans: List<String> = emptyList(),
    val changes: List<String> = emptyList(),
) {
    fun lines(): String = listOf(
        "cenas" to scenes, "pessoas" to people.map(Someone::line), "aberto" to open, "vai fazer" to plans, "mudou" to changes,
    ).filter { it.second.isNotEmpty() }.joinToString("\n") { (name, items) -> "$name: ${items.joinToString("; ")}" }

    companion object {
        fun from(json: JSONObject): Note {
            fun list(name: String) = json.optJSONArray(name)?.strings().orEmpty().map(String::tame)
            return Note(list("cenas"), people(json), list("aberto"), list("vai_fazer"), list("mudou"))
        }

        private fun people(json: JSONObject): List<Someone> = json.optJSONArray("pessoas")?.objects().orEmpty().mapNotNull { one ->
            fun words(name: String) = one.text(name)?.trim()?.ifEmpty { null }?.tame()
            val name = words("nome") ?: words("como") ?: return@mapNotNull null
            Someone(name, words("como") ?: name, words("quem"), words("houve").orEmpty())
        }
    }
}

/**
 * The AI's own notebook: one file per day, each made from the words of that day alone.
 *
 * Because no day's note knows about another, throwing a day away takes everything it left here with it, and the
 * whole notebook can be deleted and made again from the pages.
 */
class Notebook(private val folder: File) {

    /** The note of a day, even if he answered more questions since. Null when there is none. */
    fun read(date: LocalDate): Note? = load(date)?.let(Note::from)

    fun all(): Map<LocalDate, Note> =
        folder.list().orEmpty().mapNotNull(::dateOfJson).mapNotNull { date -> read(date)?.let { date to it } }.toMap()

    /** False when the note is missing or was made from other [words] than the ones there are now. */
    fun isCurrent(date: LocalDate, words: String): Boolean = load(date)?.text("feitoDe") == words.fingerprint()

    private fun load(date: LocalDate): JSONObject? {
        val file = fileOf(date)
        if (!file.exists()) return null
        return try {
            JSONObject(file.readText()).takeIf { it.optInt("diari") == VERSION }
        } catch (_: JSONException) {
            null
        }
    }

    @Throws(IOException::class)
    fun write(date: LocalDate, words: String, note: Note) = fileOf(date).replaceWith(
        JSONObject()
            .put("diari", VERSION)
            .put("feitoDe", words.fingerprint())
            .put("cenas", JSONArray(note.scenes))
            .put("pessoas", JSONArray(note.people.map {
                JSONObject().put("nome", it.name).put("como", it.called).put("quem", it.who ?: JSONObject.NULL).put("houve", it.event)
            }))
            .put("aberto", JSONArray(note.open))
            .put("vai_fazer", JSONArray(note.plans))
            .put("mudou", JSONArray(note.changes))
            .toString(2),
    )

    fun delete(date: LocalDate) {
        folder.listFiles().orEmpty().filter { it.name.startsWith("$date.json") }.forEach(File::delete)
    }

    private fun fileOf(date: LocalDate) = File(folder, "$date.json")

    private fun String.fingerprint(): String =
        MessageDigest.getInstance("SHA-256").digest(toByteArray()).joinToString("") { "%02x".format(it) }

    private companion object {
        /** Goes up when the notes are asked for in another way, and then all of them are made again. */
        const val VERSION = 2
    }
}

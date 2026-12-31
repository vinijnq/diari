package com.vinijnq.diari.ai

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.vinijnq.diari.diary.replaceWith
import java.io.File
import java.io.IOException
import java.text.Normalizer
import java.time.LocalDate
import org.json.JSONException
import org.json.JSONObject

/**
 * Someone in one day. [called] are the words of that day for this person, and [who] the ones that tell who it is, both
 * as they are on the page. [name] is the one used in every day, and [event] is only for the AI to find the day again.
 */
data class Someone(val name: String, val called: String = name, val who: String? = null, val event: String = "") {
    fun line(): String = name + (who?.let { " ($it)" } ?: "") + if (event.isEmpty()) "" else ": $event"
}

/** What he fixed by hand about the person with one name. Null is what he did not touch. */
data class Fix(val name: String? = null, val who: String? = null, val hidden: Boolean = false)

/** Someone in the whole diary. [keys] are the names that are the same person, and [called] how in each day. */
data class Person(
    val name: String,
    val who: String?,
    val keys: Set<String>,
    val called: Map<LocalDate, Set<String>>,
    val hidden: Boolean = false,
    /** He put more than one name together, so they can come apart again. */
    val isJoined: Boolean = false,
) {
    /** The other ways he calls this person. */
    val alsoCalled: List<String>
        get() = called.values.flatten().distinctBy(::nameKey).filter { nameKey(it) != nameKey(name) }
}

/** What he wrote about someone in one place of a day. */
data class Moment(val date: LocalDate, val words: String)

/** "A Ana", "ana" and "Ana" are one name. The accents stay: "vó" and "vô" are two people. */
fun nameKey(name: String): String {
    val words = Normalizer.normalize(name, Normalizer.Form.NFC).lowercase().split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() }
    return words.dropWhile { it in BEFORE_A_NAME }.ifEmpty { words }.joinToString(" ")
}

private val BEFORE_A_NAME = setOf("a", "o", "as", "os", "meu", "minha", "meus", "minhas", "um", "uma")

/** Whole words, in any case. Unlike a quote, a name can have only two letters. */
internal fun String.hasName(name: String): Boolean {
    var at = if (name.isBlank()) -1 else indexOf(name, ignoreCase = true)
    while (at >= 0) {
        if (isWhole(at, name.length)) return true
        at = indexOf(name, at + 1, ignoreCase = true)
    }
    return false
}

/** Everyone in [notes], the ones in most days first. What he fixed is worth more than what the AI understood. */
fun peopleIn(notes: Map<LocalDate, Note>, fixes: Map<String, Fix>): List<Person> = notes.toSortedMap().entries
    .flatMap { (date, note) -> note.people.map { date to it } }
    .groupBy { (_, one) -> nameKey(one.name).let { key -> fixes[key]?.name?.let(::nameKey) ?: key } }
    .filterKeys { it.isNotEmpty() }
    .map { (_, all) ->
        val keys = all.map { nameKey(it.second.name) }.toSet()
        val fixed = keys.mapNotNull(fixes::get)
        Person(
            name = fixed.firstNotNullOfOrNull { it.name } ?: all.last().second.name,
            // An empty one is his too: he took away what was there.
            who = (fixed.firstNotNullOfOrNull { it.who } ?: all.lastOrNull { it.second.who != null }?.second?.who)?.ifEmpty { null },
            keys = keys,
            called = all.groupBy({ it.first }, { it.second.called }).mapValues { it.value.toSet() },
            hidden = fixed.any { it.hidden },
            isJoined = keys.size > 1 && fixed.any { it.name != null },
        )
    }
    .sortedWith(compareByDescending<Person> { it.called.size }.thenByDescending { it.called.keys.max() })

/** The paragraphs of [day] where [person] is, in the order of the page, with the answers in their places. [woven] is that page. */
internal fun momentsIn(day: LocalDate, woven: String, person: Person, isNoted: Boolean): List<Moment> {
    // Without a note nobody knows who "ela" or "minha amiga" was that day. Only a real name can be trusted.
    val names = person.called[day]
        ?: if (isNoted) return emptyList() else (person.alsoCalled + person.name).filter { it.first().isUpperCase() }
    return woven.lines().map(String::trim).filter { line -> names.any(line::hasName) }.map { Moment(day, it) }
}

/** What he fixed about people, by hand. It is the only thing about them that cannot be made again from the pages. */
class Fixes(private val file: File) {
    var all: Map<String, Fix> by mutableStateOf(read())
        private set

    /** False when it could not be saved, and then nothing changed. Someone else's [name] makes the two one person. */
    fun fix(person: Person, name: String, who: String): Boolean {
        val called = name.trim().ifEmpty { person.name }
        return change { all ->
            all + person.keys.associateWith { key ->
                val before = all[key] ?: Fix()
                before.copy(
                    name = if (called == person.name) before.name else called,
                    who = if (who.trim() == person.who.orEmpty()) before.who else who.trim(),
                )
            }
        }
    }

    fun hide(person: Person, hidden: Boolean): Boolean =
        change { all -> all + person.keys.associateWith { (all[it] ?: Fix()).copy(hidden = hidden) } }

    /** The names that he put together are different people again. */
    fun separate(person: Person): Boolean = change { it - person.keys }

    /** Nobody with these names is in the diary any more. */
    internal fun forget(keys: Set<String>) {
        if (all.keys.any { it in keys }) change { it - keys }
    }

    @Synchronized
    private fun change(change: (Map<String, Fix>) -> Map<String, Fix>): Boolean {
        val now = change(all).filterValues { it != Fix() }
        return try {
            file.replaceWith(encode(now))
            all = now
            true
        } catch (_: IOException) {
            false
        }
    }

    private fun read(): Map<String, Fix> {
        if (!file.exists()) return emptyMap()
        return try {
            decode(file.readText())
        } catch (_: JSONException) {
            file.renameTo(File(file.path + ".ilegivel"))
            emptyMap()
        }
    }

    private fun encode(all: Map<String, Fix>): String = JSONObject().put("diari", 1).put(
        "pessoas",
        JSONObject().apply {
            for ((key, fix) in all) put(
                key,
                JSONObject().put("nome", fix.name ?: JSONObject.NULL).put("quem", fix.who ?: JSONObject.NULL).put("fora", fix.hidden),
            )
        },
    ).toString(2)

    private fun decode(raw: String): Map<String, Fix> {
        val all = JSONObject(raw).getJSONObject("pessoas")
        return all.keys().asSequence().associate { key ->
            val fix = all.getJSONObject(key as String)
            key to Fix(fix.text("nome"), fix.text("quem"), fix.optBoolean("fora"))
        }
    }
}

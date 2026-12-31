package com.vinijnq.diari.ai

import com.vinijnq.diari.diary.replaceWith
import java.io.File
import java.io.IOException
import java.time.LocalDate
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** One file per day with its marks, questions and answers, away from the text of the day, which it never touches. */
class ReadingFiles(private val folder: File) {

    fun dates(): List<LocalDate> = folder.list().orEmpty().mapNotNull(::dateOfJson).sorted()

    /** Null when there is none. One that cannot be understood is set aside and not thrown away: it may hold answers. */
    fun read(date: LocalDate): Reading? {
        val file = fileOf(date)
        if (!file.exists()) return null
        return try {
            decode(file.readText())
        } catch (_: JSONException) {
            file.renameTo(File(folder, "$date.json.ilegivel"))
            null
        }
    }

    @Throws(IOException::class)
    fun write(date: LocalDate, reading: Reading) = fileOf(date).replaceWith(encode(reading))

    fun delete(date: LocalDate) {
        folder.listFiles().orEmpty().filter { it.name.startsWith("$date.json") }.forEach(File::delete)
    }

    private fun fileOf(date: LocalDate) = File(folder, "$date.json")

    companion object {
        fun encode(reading: Reading): String = JSONObject()
            .put("diari", 1)
            .put("lidoDe", reading.readFrom ?: JSONObject.NULL)
            .put("lidoCom", JSONArray(reading.past.map(LocalDate::toString)))
            .put("cuidado", reading.care)
            .put("marcas", JSONArray(reading.marks.map { mark ->
                JSONObject()
                    .put("id", mark.id)
                    .put("trecho", mark.quote)
                    .put("inicio", mark.start)
                    .put("terminou", mark.done)
                    .put("depoisDe", mark.seam?.after ?: JSONObject.NULL)
                    .put("entraEm", mark.seam?.at ?: JSONObject.NULL)
                    .put("perguntas", JSONArray(mark.turns.map { turn ->
                        JSONObject()
                            .put("pergunta", turn.question)
                            .put("resposta", turn.answer)
                            .put("dia", turn.from?.toString() ?: JSONObject.NULL)
                    }))
            }))
            .toString(2)

        fun decode(raw: String): Reading {
            val all = JSONObject(raw)
            return Reading(
                marks = all.getJSONArray("marcas").objects().map { mark ->
                    Mark(
                        id = mark.getString("id"),
                        quote = mark.getString("trecho"),
                        start = mark.getInt("inicio"),
                        done = mark.optBoolean("terminou"),
                        seam = mark.text("depoisDe")?.let { Seam(it, mark.optInt("entraEm")) },
                        turns = mark.getJSONArray("perguntas").objects().map {
                            Turn(it.getString("pergunta"), it.getString("resposta"), dateOf(it.text("dia")))
                        },
                    )
                },
                readFrom = all.text("lidoDe"),
                past = all.optJSONArray("lidoCom")?.strings().orEmpty().mapNotNull(::dateOf),
                care = all.optBoolean("cuidado"),
            )
        }
    }
}

internal fun JSONArray.objects(): List<JSONObject> = (0 until length()).mapNotNull(::optJSONObject)

internal fun JSONArray.strings(): List<String> =
    (0 until length()).mapNotNull { (opt(it) as? String)?.trim()?.ifEmpty { null } }

/** Null for what is missing, for a JSON null and for something that is not text. */
internal fun JSONObject.text(name: String): String? = opt(name) as? String

/** A number, also when it comes as text or in brackets. */
internal fun JSONObject.number(name: String): Int? = when (val it = opt(name)) {
    is Number -> it.toInt()
    is String -> Regex("\\d+").find(it)?.value?.toIntOrNull()
    else -> null
}

internal fun dateOf(text: String?): LocalDate? = text?.let { runCatching { LocalDate.parse(it.trim()) }.getOrNull() }

internal fun dateOfJson(name: String): LocalDate? =
    if (name.endsWith(".json")) dateOf(name.removeSuffix(".json")) else null

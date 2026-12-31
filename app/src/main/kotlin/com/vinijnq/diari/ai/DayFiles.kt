package com.vinijnq.diari.ai

import com.vinijnq.diari.diary.replaceWith
import java.io.File
import java.io.IOException
import java.time.LocalDate
import org.json.JSONException

/** One JSON file per day with something that goes with the day, away from its text, which this never touches. */
open class DayFiles<T : Any>(
    private val folder: File,
    private val encode: (T) -> String,
    private val decode: (String) -> T,
) {
    fun dates(): List<LocalDate> = folder.list().orEmpty().mapNotNull(::dateOfJson).sorted()

    /** Null when there is none. One that cannot be understood is set aside and not thrown away: part of it is his. */
    fun read(date: LocalDate): T? {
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
    fun write(date: LocalDate, value: T) = fileOf(date).replaceWith(encode(value))

    fun delete(date: LocalDate) {
        folder.listFiles().orEmpty().filter { it.name.startsWith("$date.json") }.forEach(File::delete)
    }

    private fun fileOf(date: LocalDate) = File(folder, "$date.json")
}

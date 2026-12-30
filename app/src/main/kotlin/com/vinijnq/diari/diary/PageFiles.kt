package com.vinijnq.diari.diary

import android.system.Os
import android.system.OsConstants
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeParseException

/**
 * One file per day, readable by a person: a few `name=value` lines, a blank line, then the text as written.
 *
 * A save never touches the previous version until the new one is safely on disk.
 */
class PageFiles(private val folder: File) {

    fun dates(): List<LocalDate> =
        folder.list().orEmpty().mapNotNull(::dateOf).sorted()

    /** Null when the day has no file. An unreadable header never hides the text: it comes back as part of it. */
    fun read(date: LocalDate): Page? {
        val file = fileOf(date)
        if (!file.exists()) return null
        return decode(date, file.readText())
    }

    @Throws(IOException::class)
    fun write(page: Page) {
        if (!folder.isDirectory && !folder.mkdirs() && !folder.isDirectory) throw IOException("No folder $folder")
        val target = fileOf(page.date)
        val draft = File(folder, target.name + DRAFT)
        FileOutputStream(draft).use {
            it.write(encode(page).toByteArray())
            it.flush()
            it.fd.sync()
        }
        if (!draft.renameTo(target)) throw IOException("Could not replace $target")
        syncFolder()
    }

    /** Takes the day off the disk, with whatever a save cut in half left of it. */
    @Throws(IOException::class)
    fun delete(date: LocalDate) {
        val target = fileOf(date)
        for (file in listOf(File(folder, target.name + DRAFT), target)) {
            if (!file.delete() && file.exists()) throw IOException("Could not delete $file")
        }
        syncFolder()
    }

    /** Makes the rename itself survive a power cut. Best effort: the text is already on disk. */
    private fun syncFolder() {
        runCatching {
            val fd = Os.open(folder.path, OsConstants.O_RDONLY, 0)
            try {
                Os.fsync(fd)
            } finally {
                Os.close(fd)
            }
        }
    }

    private fun fileOf(date: LocalDate) = File(folder, "$date$EXTENSION")

    private fun dateOf(name: String): LocalDate? {
        if (!name.endsWith(EXTENSION)) return null
        return try {
            LocalDate.parse(name.removeSuffix(EXTENSION))
        } catch (_: DateTimeParseException) {
            null
        }
    }

    companion object {
        private const val EXTENSION = ".txt"
        private const val DRAFT = ".novo"
        private const val FIRST_LINE = "diari 1"

        fun encode(page: Page): String = buildString {
            append(FIRST_LINE).append('\n')
            append("terminado=").append(page.finished).append('\n')
            page.editedAt?.let { append("editado=").append(it.toEpochMilli()).append('\n') }
            append("pausas=").append(page.pauses.joinToString(",")).append('\n')
            append('\n')
            append(page.text)
        }

        fun decode(date: LocalDate, raw: String): Page {
            val end = raw.indexOf("\n\n")
            if (!raw.startsWith("$FIRST_LINE\n") || end < 0) return Page(date, raw)
            val fields = raw.substring(0, end).lines().drop(1)
                .associate { it.substringBefore('=') to it.substringAfter('=', "") }
            val text = raw.substring(end + 2)
            return Page(
                date = date,
                text = text,
                pauses = fields["pausas"].orEmpty().split(',')
                    .mapNotNull { it.toIntOrNull() }
                    .filter { it in 1..text.length },
                finished = fields["terminado"] == "true",
                editedAt = fields["editado"]?.toLongOrNull()?.let(Instant::ofEpochMilli),
            )
        }
    }
}

package com.vinijnq.diari.diary

import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File
import java.io.IOException
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit

/**
 * The whole diary, kept for as long as the process lives. Used from the main thread.
 *
 * Every change is handed to a writer thread right away. While one save runs, only the newest version waits,
 * so fast typing never queues up and what is on disk is at most one save behind what is on the screen.
 */
class Diary(
    folder: File,
    private val clock: Clock = Clock.systemUTC(),
    private val zone: () -> ZoneId = ZoneId::systemDefault,
    private val writer: ScheduledExecutorService = Executors.newSingleThreadScheduledExecutor { task ->
        Thread(task, "diari-salvar")
    },
) {
    private val files = PageFiles(folder)

    /** The newest version of each day that is not on disk yet. By day, so a new day never pushes out an old one. */
    private val waiting = ConcurrentHashMap<LocalDate, Page>()

    /** Only touched on the writer thread. */
    private var retryPlanned = false

    /** Days with something written, oldest first, without the open one. */
    var pastDays: List<LocalDate> by mutableStateOf(emptyList())
        private set

    var open: Page by mutableStateOf(Page(DiaryClock.dayOf(clock.instant(), zone())))
        private set

    // The page around the text only depends on these, so a key does not wake it up.
    val openDate: LocalDate by derivedStateOf { open.date }
    val isFinished: Boolean by derivedStateOf { open.finished }
    val isBlank: Boolean by derivedStateOf { open.text.isBlank() }

    /** True while the newest text could not be saved. The writer keeps trying. */
    var saveFailed: Boolean by mutableStateOf(false)
        private set

    init {
        val lastDate = files.dates().lastOrNull()
        val last = lastDate?.let(files::read)
        openDay(DiaryClock.openDay(clock.instant(), zone(), lastDate, last?.editedAt))
    }

    fun read(date: LocalDate): Page? =
        if (date == open.date) open else waiting[date] ?: files.read(date)

    /** Moves on to the new day when the open one is over. The day left behind can only be read from here on. */
    fun refresh() {
        val day = DiaryClock.openDay(clock.instant(), zone(), open.date, open.editedAt)
        if (day != open.date) {
            flush()
            openDay(day)
        }
    }

    /** True when this is the first thing written after a long pause. */
    fun isAfterPause(): Boolean = DiaryClock.isPause(open.editedAt, clock.instant())

    fun write(date: LocalDate, text: String, pauses: List<Int>) {
        if (date != open.date || (text == open.text && pauses == open.pauses)) return
        // Opening the space of a pause is not writing: the clock of the last key stays.
        val editedAt = if (text == open.text) open.editedAt else now()
        save(open.copy(text = text, pauses = pauses, editedAt = editedAt))
    }

    fun finish(finished: Boolean) {
        if (finished != open.finished) save(open.copy(finished = finished))
    }

    /**
     * Erases a whole day, for good. The open one goes back to blank and can be written on again.
     *
     * False when it could not be erased, and then the day is still there.
     */
    fun delete(date: LocalDate): Boolean {
        val pending = waiting.remove(date)
        // On the writer thread, so it comes after a save of this day that is already running.
        val gone = runCatching { writer.submit { files.delete(date) }.get(3, TimeUnit.SECONDS) }.isSuccess
        if (!gone) {
            if (pending != null) {
                waiting.putIfAbsent(date, pending)
                writer.execute(::writeWaiting)
            }
            return false
        }
        if (date == open.date) open = Page(date) else pastDays = pastDays - date
        return true
    }

    /** Waits until everything is on disk. For when the app leaves the screen. */
    fun flush() {
        runCatching { writer.submit(::writeWaiting).get(3, TimeUnit.SECONDS) }
    }

    private fun save(page: Page) {
        open = page
        waiting[page.date] = page
        writer.execute(::writeWaiting)
    }

    private fun writeWaiting() {
        for ((date, page) in waiting) {
            try {
                files.write(page)
                // Only if nothing newer arrived while this one was being written.
                waiting.remove(date, page)
            } catch (_: IOException) {
                if (!saveFailed) saveFailed = true
                if (!retryPlanned) {
                    retryPlanned = true
                    writer.schedule({ retryPlanned = false; writeWaiting() }, 2, TimeUnit.SECONDS)
                }
                return
            }
        }
        if (saveFailed) saveFailed = false
    }

    private fun openDay(date: LocalDate) {
        open = waiting[date] ?: files.read(date) ?: Page(date)
        pastDays = files.dates().filter { it != date && (waiting[it] ?: files.read(it))?.text?.isNotBlank() == true }
    }

    private fun now(): Instant = Instant.ofEpochMilli(clock.millis())
}

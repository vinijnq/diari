package com.vinijnq.diari.diary

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.IOException
import java.time.LocalDate
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit

/** Saves the newest version of something of each day on [writer], and keeps trying while it cannot. */
class Saver<T : Any>(
    private val writer: ScheduledExecutorService,
    private val write: (LocalDate, T) -> Unit,
) {
    private val waiting = ConcurrentHashMap<LocalDate, T>()

    /** Only touched on the writer thread. */
    private var retryPlanned = false

    var failed: Boolean by mutableStateOf(false)
        private set

    /** What is not on disk yet. */
    operator fun get(date: LocalDate): T? = waiting[date]

    fun save(date: LocalDate, value: T) {
        waiting[date] = value
        writer.execute(::writeWaiting)
    }

    /** Lets go of [date] and then runs [delete], after any save that already began. */
    fun drop(date: LocalDate, delete: () -> Unit) {
        waiting.remove(date)
        writer.execute(delete)
    }

    /** Waits until everything is on disk. For when the app leaves the screen. */
    fun flush() {
        runCatching { writer.submit(::writeWaiting).get(3, TimeUnit.SECONDS) }
    }

    private fun writeWaiting() {
        for ((date, value) in waiting) {
            try {
                write(date, value)
                // Only if nothing newer arrived while this one was being written.
                waiting.remove(date, value)
            } catch (_: IOException) {
                if (!failed) failed = true
                if (!retryPlanned) {
                    retryPlanned = true
                    writer.schedule({ retryPlanned = false; writeWaiting() }, 2, TimeUnit.SECONDS)
                }
                return
            }
        }
        if (failed) failed = false
    }
}

package com.vinijnq.diari.ai

import androidx.compose.runtime.getValue
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.vinijnq.diari.diary.Diary
import com.vinijnq.diari.diary.Saver
import java.io.File
import java.time.LocalDate
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The marks, questions and answers of every day, and when the AI is asked for more. Used from the main thread.
 *
 * Something is only sent in two moments: when he finishes the day, and when he asks to go deeper.
 */
class Questions(
    folder: File,
    private val diary: Diary,
    mind: Mind,
    private val scope: CoroutineScope,
    private val writer: ScheduledExecutorService = Executors.newSingleThreadScheduledExecutor { Thread(it, "diari-perguntas") },
) {
    private val files = ReadingFiles(File(folder, "perguntas"))
    private val notebook = Notebook(File(folder, "caderno"))
    private val saver = Saver(writer, files::write)
    private val reader = Reader(mind)

    /** What starts in one day and ends in another. Looked for after the day was read, and only if it is not a day of danger. */
    val pins = Pins(File(folder, "pins"), diary, reader, scope, writer)

    private val readings = ConcurrentHashMap<LocalDate, MutableState<Reading>>()

    private var job: Job? = null
    private var notes: Job? = null

    /** What the AI is doing: reading the page, or looking for the next question of one mark. */
    sealed interface Busy {
        data object WithTheDay : Busy
        data class With(val mark: String) : Busy
    }

    var busy: Busy? by mutableStateOf(null)
        private set

    /** What went wrong the last time, and where. */
    var trouble: Pair<Busy, Trouble.Kind>? by mutableStateOf(null)
        private set

    val saveFailed: Boolean get() = saver.failed || pins.saveFailed

    fun of(date: LocalDate): Reading = stateOf(date).value

    private fun stateOf(date: LocalDate) =
        readings.getOrPut(date) { mutableStateOf(saver[date] ?: files.read(date) ?: Reading()) }

    /** The day was just finished, or the app came back to a finished day that was never read. */
    fun read() {
        val page = diary.open
        if (!page.finished || page.text.isBlank() || busy == Busy.WithTheDay) return
        val before = of(page.date)
        if (before.readFrom != null && page.text.isAboutTheSameAs(before.readFrom)) return
        ask(Busy.WithTheDay) {
            val today = dayOf(page.date) ?: return@ask
            val past = pastFor(today)
            val read = reader.read(today, past)
            val now = of(page.date)
            // What he answered stays. The rest of the old marks give their place to the new ones.
            val answered = now.marks.filter(Mark::isAnswered)
            val taken = Reading(answered).placesIn(page.text)
            val fresh = Reading(read.marks).placesIn(page.text).filter { new ->
                taken.none { it.seam == new.seam || it.range.first <= new.range.last && new.range.first <= it.range.last }
            }.map { it.mark }
            keep(page.date, now.copy(
                marks = answered + fresh,
                readFrom = page.text.letters(),
                past = past.map { it.date },
                care = read.care,
            ))
            updateNotebook(page.date)
            if (!read.care) pins.look()
        }
    }

    /** What was left to do when the app was closed or the network was gone. A day that was not read as it is now waits for that. */
    private fun lookForPins() {
        val page = diary.open
        val reading = of(page.date)
        if (busy == Busy.WithTheDay || reading.care || reading.readFrom?.let(page.text::isAboutTheSameAs) != true) return
        pins.look()
    }

    /** Throws away what was asked about the open day and what he answered, for good, and reads it again as it is. */
    fun startOver() {
        val date = diary.open.date
        if (!diary.open.finished) return
        stop()
        notes?.cancel()
        keep(date, Reading())
        // The note was also made from the answers. The new reading makes another one.
        writer.execute { notebook.delete(date) }
        read()
    }

    /** Coming back to the app tries again what the network stopped. What needs him, like a new key, waits for him. */
    fun resume() {
        val now = trouble?.second
        if (now == null || now in setOf(Trouble.Kind.Offline, Trouble.Kind.Busy, Trouble.Kind.NotSetUp)) read()
        lookForPins()
    }

    /** He is writing again: whatever is being thought is about a page that will change. */
    fun stop() {
        job?.cancel()
        pins.stop()
        busy = null
        trouble = null
    }

    fun answer(date: LocalDate, mark: String, turn: Int, text: String) {
        val reading = of(date)
        if (date != diary.open.date || reading.marks.find { it.id == mark }?.turns?.getOrNull(turn)?.answer == text) return
        keep(date, reading.change(mark) { old ->
            old.copy(turns = old.turns.mapIndexed { i, it -> if (i == turn) it.copy(answer = text) else it }, done = false)
        })
    }

    /** Asks for one more question under [mark]. */
    fun goDeeper(mark: String) {
        val date = diary.open.date
        val on = of(date).marks.find { it.id == mark } ?: return
        if (on.done || on.turns.last().answer.isBlank() || busy != null) return
        ask(Busy.With(mark)) {
            val today = dayOf(date) ?: return@ask
            // Only the older days that this spot already talks about.
            val past = withContext(Dispatchers.IO) { on.turns.mapNotNull { it.from }.distinct().mapNotNull(::dayOnDisk) }
            val next = reader.deeper(today, of(date), on, past)
            val now = of(date)
            keep(date, now.copy(care = now.care || next.care).change(mark) {
                if (next.turn == null) it.copy(done = true) else it.copy(turns = it.turns + next.turn)
            })
        }
    }

    /** Puts the marks where their words are now, after he wrote more. */
    fun settle(date: LocalDate, text: String) {
        val reading = of(date)
        val marks = reading.placesIn(text).map { it.settledIn(text) }
        if (marks != reading.marks) keep(date, reading.copy(marks = marks))
    }

    /**
     * Forgets everything about a day that is being deleted: its questions, its note, its pins, and what other days quote of it.
     *
     * Any thinking stops first, so nothing about that day can be written after this.
     */
    fun forget(date: LocalDate) {
        val wasReading = busy == Busy.WithTheDay
        stop()
        notes?.cancel()
        stateOf(date).value = Reading()
        saver.drop(date) {
            files.delete(date)
            notebook.delete(date)
        }
        pins.forget(date)
        for (other in files.dates()) {
            if (other == date) continue
            val reading = of(other)
            if (date !in reading.past && reading.marks.none { mark -> mark.turns.any { it.from == date } }) continue
            keep(other, reading.without(date))
        }
        if (wasReading && date != diary.open.date) read()
        lookForPins()
    }

    fun flush() {
        saver.flush()
        pins.flush()
    }

    private fun keep(date: LocalDate, reading: Reading) {
        stateOf(date).value = reading
        saver.save(date, reading)
    }

    private fun ask(about: Busy, work: suspend () -> Unit) {
        job?.cancel()
        // This reading catches the notebook up again when it ends.
        if (about == Busy.WithTheDay) notes?.cancel()
        busy = about
        trouble = null
        lateinit var mine: Job
        mine = scope.launch(start = CoroutineStart.LAZY) {
            try {
                work()
            } catch (e: Trouble) {
                trouble = about to e.kind
            } finally {
                if (job === mine) busy = null
            }
        }
        job = mine
        mine.start()
    }

    /** With few days, all of them. Later, the ones that the notebook says have something to do with today. */
    private suspend fun pastFor(today: DayText): List<DayText> {
        val all = pastDays(today.date)
        if (all.sumOf { it.size } <= ALL_OF_IT) return all
        val missing = withContext(Dispatchers.IO) { all.filter { notebook.read(it.date) == null } }
        makeNotes(missing)
        val written = withContext(Dispatchers.IO) {
            all.mapNotNull { day -> notebook.read(day.date)?.let { day.date to it } }.toMap()
        }
        val chosen = reader.choose(today, written)
        return all.filter { it.date in chosen }
    }

    /** Catches the notebook up with every day that is new or got more answers. Nobody waits for it. */
    private fun updateNotebook(upTo: LocalDate) {
        notes = scope.launch {
            try {
                val days = pastDays(upTo) + listOfNotNull(dayOf(upTo))
                makeNotes(withContext(Dispatchers.IO) { days.filter { !notebook.isCurrent(it.date, it.words) } })
            } catch (_: Trouble) {
                // Next time. Without a note, the day is noted before anything is chosen.
            }
        }
    }

    private suspend fun makeNotes(days: List<DayText>) {
        for (part in days.inPartsOf(NOTES_AT_ONCE) { it.size }) {
            val made = reader.note(part)
            // On the thread that also deletes, so a day thrown away in the meantime cannot get its note back.
            val saved = writer.submit {
                for (day in part) made[day.date]?.let { runCatching { notebook.write(day.date, day.words, it) } }
            }
            withContext(Dispatchers.IO) { saved.get() }
        }
    }

    private suspend fun pastDays(before: LocalDate): List<DayText> {
        val dates = diary.pastDays.filter { it < before }
        return withContext(Dispatchers.IO) { dates.mapNotNull(::dayOnDisk) }
    }

    private suspend fun dayOf(date: LocalDate): DayText? = withContext(Dispatchers.IO) { dayOnDisk(date) }

    private fun dayOnDisk(date: LocalDate): DayText? {
        val text = diary.read(date)?.text?.takeIf(String::isNotBlank) ?: return null
        return DayText(date, text, of(date).marks.flatMap { it.turns }.filter { it.answer.isNotBlank() })
    }

    companion object {
        /** Up to this many letters, some weeks of days, everything is read whole every night. */
        const val ALL_OF_IT = 40_000
        private const val NOTES_AT_ONCE = 20_000
    }
}

private fun Reading.change(mark: String, change: (Mark) -> Mark) =
    copy(marks = marks.map { if (it.id == mark) change(it) else it })

/** Questions that lean on [date] lose their words. What he answered to them is his and stays. */
private fun Reading.without(date: LocalDate): Reading = copy(
    past = past - date,
    marks = marks.mapNotNull { mark ->
        val turns = mark.turns.mapNotNull {
            when {
                it.from != date -> it
                it.answer.isBlank() -> null
                else -> it.copy(question = "", from = null)
            }
        }
        if (turns.isEmpty()) null else mark.copy(turns = turns)
    },
)

package com.vinijnq.diari.ai

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.vinijnq.diari.diary.Diary
import com.vinijnq.diari.diary.Saver
import java.io.File
import java.time.LocalDate
import java.util.concurrent.ScheduledExecutorService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** What he made of something the AI offered. */
enum class Choice(val word: String) {
    Waiting("esperando"), Yes("sim"), No("nao");

    companion object {
        fun of(word: String?): Choice = entries.find { it.word == word } ?: Waiting
    }
}

/** Something that he wrote on [date] that is going to happen, in his own words, and on which day if he said it. */
data class Pin(
    val id: String,
    val date: LocalDate,
    val quote: String,
    val due: LocalDate? = null,
    val choice: Choice = Choice.Waiting,
)

/** The words that tell how the pin with the id [pin] turned out. Empty when he ended it himself. */
data class Ending(val pin: String, val quote: String, val choice: Choice = Choice.Waiting)

/** An open pin as the AI sees it: with [around], the words around it, because "sair com ela" alone could be anyone. */
data class OpenPin(val pin: Pin, val around: String)

/**
 * What starts and what ends in one day.
 *
 * An ending stays with the day that tells it and not with the pin. So a deleted day takes what it started with it, and
 * what it ended is open again, without anyone having to look for it.
 */
data class DayPins(
    val pins: List<Pin> = emptyList(),
    val endings: List<Ending> = emptyList(),
    /** The text it was made from, reduced to its letters. Null while nobody looked. */
    val readFrom: String? = null,
)

/**
 * The pins of the whole diary. The AI only offers: nothing starts or ends before he says so. Used from the main thread.
 */
class Pins(
    folder: File,
    private val diary: Diary,
    private val reader: Reader,
    private val scope: CoroutineScope,
    writer: ScheduledExecutorService,
) {
    private val files = PinFiles(folder)
    private val saver = Saver(writer, files::write)
    private var days: Map<LocalDate, DayPins> by mutableStateOf(
        files.dates().mapNotNull { date -> files.read(date)?.let { date to it } }.toMap(),
    )
    private var job: Job? = null

    val saveFailed: Boolean get() = saver.failed

    private fun of(date: LocalDate) = days[date] ?: DayPins()

    /** Every pin that he wanted and that did not end yet: first the ones with a day, by that day. */
    val open: List<Pin>
        get() = days.values.flatMap { it.pins }.filter { it.choice == Choice.Yes && endOf(it) == null }
            .sortedWith(compareBy(nullsLast<LocalDate>(), Pin::due).thenBy { it.date })

    /** What starts on [date], also what he did not answer yet. */
    fun startingOn(date: LocalDate): List<Pin> = of(date).pins.filter { it.choice != Choice.No }

    /** What [date] ends, with the pin it is about. An offer goes away when the pin ended in another place. */
    fun endingOn(date: LocalDate): List<Pair<Pin, Ending>> = of(date).endings.mapNotNull { ending ->
        val pin = find(ending.pin)?.takeIf { it.choice == Choice.Yes } ?: return@mapNotNull null
        val stands = ending.choice == Choice.Yes || ending.choice == Choice.Waiting && endOf(pin) == null
        if (stands) pin to ending else null
    }

    fun find(id: String): Pin? = days.values.firstNotNullOfOrNull { day -> day.pins.find { it.id == id } }

    /** The day where [pin] ended and what he wrote there. Null while it is open. */
    fun endOf(pin: Pin): Pair<LocalDate, Ending>? = days.entries
        .flatMap { (date, day) -> day.endings.filter { it.pin == pin.id && it.choice == Choice.Yes }.map { date to it } }
        .minByOrNull { it.first }

    /** His answer to a pin that was offered, or, later, that he does not want it any more. */
    fun choose(pin: Pin, choice: Choice) = change(pin.date) { day ->
        day.copy(pins = day.pins.map { if (it.id == pin.id) it.copy(choice = choice) else it })
    }

    /** His answer to an ending that was offered on [date]. */
    fun choose(date: LocalDate, ending: Ending, choice: Choice) = change(date) { day ->
        day.copy(endings = day.endings.map { if (it == ending) it.copy(choice = choice) else it })
    }

    /** Ends [pin] today without any words, for what he never wrote about. */
    fun end(pin: Pin) {
        if (endOf(pin) == null) change(diary.openDate) { it.copy(endings = it.endings + Ending(pin.id, "", Choice.Yes)) }
    }

    fun reopen(pin: Pin) {
        for ((date, day) in days) {
            if (day.endings.none { it.pin == pin.id && it.choice == Choice.Yes }) continue
            change(date) {
                it.copy(endings = it.endings.mapNotNull { ending ->
                    if (ending.pin != pin.id) ending else ending.copy(choice = Choice.No).takeIf { ending.quote.isNotEmpty() }
                })
            }
        }
    }

    /** Looks for what starts and ends in the open day. Nobody waits for it: what it finds shows up when it is there. */
    internal fun look() {
        val page = diary.open
        if (!page.finished || page.text.isBlank() || job?.isActive == true) return
        if (of(page.date).readFrom?.let(page.text::isAboutTheSameAs) == true) return
        job = scope.launch {
            val found = try {
                val before = open.filter { it.date < page.date }
                val around = withContext(Dispatchers.IO) { before.map { OpenPin(it, around(it)) } }
                val refused = days.filterKeys { it > page.date.minusDays(REFUSED_FOR) }.values
                    .flatMap { it.pins }.filter { it.choice == Choice.No }.map { it.quote }
                reader.pins(DayText(page.date, page.text), around, refused)
            } catch (e: Trouble) {
                // The network comes back, and then it is tried again. A model that cannot do it is not asked all night.
                if (e.kind != Trouble.Kind.Confused && e.kind != Trouble.Kind.Refused) return@launch
                Reader.Pinned(emptyList(), emptyList())
            }
            change(page.date) { day ->
                // What he already answered stays, and is not offered a second time.
                val pins = day.pins.filter { it.choice != Choice.Waiting }
                val endings = day.endings.filter { it.choice != Choice.Waiting }
                DayPins(
                    pins = pins + found.starts.filter { new -> pins.none { it.quote.isIn(new.quote) } },
                    endings = endings + found.ends.filter { new -> endings.none { it.pin == new.pin && it.quote.isIn(new.quote) } },
                    readFrom = page.text.letters(),
                )
            }
        }
    }

    internal fun stop() {
        job?.cancel()
    }

    internal fun forget(date: LocalDate) {
        days = days - date
        saver.drop(date) { files.delete(date) }
    }

    internal fun flush() = saver.flush()

    /** The paragraph [pin] came from, or the part of it that is near. */
    private fun around(pin: Pin): String {
        val text = diary.read(pin.date)?.text ?: return pin.quote
        val words = findQuote(text, pin.quote) ?: return pin.quote
        val from = if (words.first == 0) 0 else text.lastIndexOf('\n', words.first - 1) + 1
        val to = text.indexOf('\n', words.last + 1).let { if (it < 0) text.length else it }
        return text.substring(maxOf(from, words.first - NEAR), minOf(to, words.last + 1 + NEAR)).trim()
    }

    private fun change(date: LocalDate, change: (DayPins) -> DayPins) {
        val now = change(of(date))
        days = days + (date to now)
        saver.save(date, now)
    }

    private companion object {
        /** In days. After that he may be told again of the same thing. */
        const val REFUSED_FOR = 30L
        const val NEAR = 300

        /** The same place of the page, even if the model cut a little more or a little less of it this time. */
        fun String.isIn(other: String): Boolean = letters().let { it.isNotEmpty() && (it in other.letters() || other.letters() in it) }
    }
}

/** What starts and ends in each day. */
class PinFiles(folder: File) : DayFiles<DayPins>(folder, ::encode, ::decode) {
    companion object {
        fun encode(day: DayPins): String = JSONObject()
            .put("diari", 1)
            .put("lidoDe", day.readFrom ?: JSONObject.NULL)
            .put("comeca", JSONArray(day.pins.map { pin ->
                JSONObject()
                    .put("id", pin.id)
                    .put("dia", pin.date.toString())
                    .put("trecho", pin.quote)
                    .put("quando", pin.due?.toString() ?: JSONObject.NULL)
                    .put("escolha", pin.choice.word)
            }))
            .put("termina", JSONArray(day.endings.map { ending ->
                JSONObject().put("pin", ending.pin).put("trecho", ending.quote).put("escolha", ending.choice.word)
            }))
            .toString(2)

        fun decode(raw: String): DayPins {
            val all = JSONObject(raw)
            return DayPins(
                pins = all.getJSONArray("comeca").objects().mapNotNull { pin ->
                    Pin(
                        id = pin.getString("id"),
                        date = dateOf(pin.text("dia")) ?: return@mapNotNull null,
                        quote = pin.getString("trecho"),
                        due = dateOf(pin.text("quando")),
                        choice = Choice.of(pin.text("escolha")),
                    )
                },
                endings = all.getJSONArray("termina").objects().map {
                    Ending(it.getString("pin"), it.getString("trecho"), Choice.of(it.text("escolha")))
                },
                readFrom = all.text("lidoDe"),
            )
        }
    }
}

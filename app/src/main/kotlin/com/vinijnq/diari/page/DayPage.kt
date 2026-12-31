package com.vinijnq.diari.page

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.vinijnq.diari.ai.Pin
import com.vinijnq.diari.ai.Questions
import com.vinijnq.diari.ai.placesIn
import com.vinijnq.diari.diary.Diary
import com.vinijnq.diari.diary.Page
import com.vinijnq.diari.ui.DiariTheme
import com.vinijnq.diari.ui.Rhythm
import com.vinijnq.diari.ui.rememberCuts
import com.vinijnq.diari.ui.rememberStyle
import java.time.LocalDate
import kotlinx.coroutines.launch

/** The day that is still open. [writing] decides whether the keyboard is up or the page rests. */
@Composable
fun OpenDayPage(
    diary: Diary,
    questions: Questions,
    writing: WritingState,
    scroll: ScrollState,
    onSettings: () -> Unit,
    onPin: (Pin) -> Unit,
    header: @Composable () -> Unit,
    onFinish: () -> Unit,
    passage: IntRange? = null,
) {
    val date = diary.openDate
    // Read without watching it, or every key would compose the page again.
    val first = remember(date) { Snapshot.withoutReadObservation { diary.open } }
    val finished = diary.isFinished
    val spots by rememberSpots(questions, date, finished) { diary.open.text }
    var open by rememberSaveable(date) { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    var lowestMark by remember(date) { mutableFloatStateOf(Float.MAX_VALUE) }
    // The header above the text is about this tall, so this only has to be roughly right.
    val marksAreAbove by remember(date) { derivedStateOf { scroll.value > lowestMark + 200 } }

    fun startWriting(offset: Int?) {
        if (open != null) {
            open = null
            return
        }
        questions.stop()
        diary.finish(false)
        writing.write(offset)
    }
    BackHandler(open != null) { open = null }

    PageFrame(
        end = when {
            finished -> PageEnd.Closed
            diary.isBlank -> PageEnd.Empty
            else -> PageEnd.Open
        },
        onFinish = onFinish,
        onTapBelow = { startWriting(diary.open.text.length) },
        scroll = scroll,
        header = header,
        below = {
            if (finished) {
                Murmur(
                    questions = questions,
                    date = date,
                    unanswered = if (marksAreAbove) spots.count { true !in it.answered } else 0,
                    onShowMarks = { scope.launch { scroll.animateScrollTo((lowestMark - 200).toInt().coerceAtLeast(0)) } },
                    onSettings = onSettings,
                    onCloseMarks = { open = null },
                    onPin = onPin,
                )
            } else if (diary.isBlank) {
                UntoldPins(questions.pins.untoldOn(date).filter { !questions.of(it.date).care }, date, onPin)
            }
        },
    ) { pulled ->
        Column {
            if (diary.saveFailed || questions.saveFailed) SaveWarning()
            MarkedWriting(
                state = writing,
                spots = spots,
                shown = finished,
                open = open,
                onLowestMark = { lowestMark = it },
                text = {
                    Writing(
                        state = writing,
                        initialText = first.text,
                        initialPauses = first.pauses,
                        onWrite = { text, pauses -> diary.write(first.date, text, pauses) },
                        onRestingTap = ::startWriting,
                        caretAlpha = { 1f - 4f * pulled() },
                        isAfterPause = diary::isAfterPause,
                        onMarkTap = { id -> open = id.takeIf { it != open } },
                    )
                },
                thread = { spot, motion ->
                    QuestionThread(
                        spot = spot,
                        motion = motion,
                        open = open == spot.id && finished,
                        answer = { turn -> questions.answerOf(date, spot.id, turn) },
                        write = { turn, text -> questions.answer(date, spot.id, turn, text) },
                        onToggle = { open = if (open == spot.id) null else spot.id },
                        foot = { Deeper(questions, spot, onSettings) },
                    )
                },
                onToggle = { id -> open = id.takeIf { it != open } },
            )
            ShowPassage(writing, passage)
        }
    }
    LaunchedEffect(Unit) { writing.openPauseAfter(diary) }
}

/** The marks of a day where they are on the page now. Only something other than the words of an answer changes it. */
@Composable
private fun rememberSpots(questions: Questions, date: LocalDate, shown: Boolean, text: () -> String): State<List<Spot>> {
    // While he writes the marks fade out where they were.
    val last = remember(date) { arrayOf(emptyList<Spot>()) }
    return remember(date, shown) {
        val page = Snapshot.withoutReadObservation(text)
        if (shown) derivedStateOf { questions.of(date).placesIn(page).map { Spot(it, page) }.also { last[0] = it } } else mutableStateOf(last[0])
    }
}

private fun Questions.answerOf(date: LocalDate, mark: String, turn: Int): String = Snapshot.withoutReadObservation {
    of(date).marks.find { it.id == mark }?.turns?.getOrNull(turn)?.answer.orEmpty()
}

/** Closes the open day, if it has anything in it, and has it read. */
fun finishDay(diary: Diary, questions: Questions, writing: WritingState) {
    if (diary.isFinished || diary.isBlank) return
    diary.finish(true)
    writing.rest()
    questions.settle(diary.openDate, diary.open.text)
    questions.read()
}

/** If the paragraph waiting at the end was left there long ago, what comes next is another moment. */
fun WritingState.openPauseAfter(diary: Diary) {
    if (diary.isAfterPause()) openPauseAtEnd()
}

/** A day that is over. It can be read, with what was asked and answered, and its pins still lead to their other end. */
@Composable
fun PastDayPage(
    page: Page,
    today: LocalDate,
    questions: Questions,
    scroll: ScrollState,
    onPin: (Pin) -> Unit,
    header: @Composable () -> Unit,
    passage: IntRange? = null,
) {
    val still = remember { WritingState() }
    val spots = remember(page) { Snapshot.withoutReadObservation { questions.of(page.date) }.placesIn(page.text).map { Spot(it, page.text) } }
    var open by rememberSaveable(page.date) { mutableStateOf<String?>(null) }
    PageFrame(
        end = PageEnd.Closed,
        onFinish = {},
        onTapBelow = { open = null },
        scroll = scroll,
        header = header,
        below = { if (!questions.of(page.date).care) PinLines(questions.pins, page.date, today, onPin) },
    ) {
        MarkedWriting(
            state = still,
            spots = spots,
            shown = true,
            open = open,
            text = {
                Writing(
                    state = still,
                    initialText = page.text,
                    initialPauses = page.pauses,
                    onWrite = { _, _ -> },
                    onRestingTap = { open = null },
                    onMarkTap = { id -> open = id.takeIf { it != open } },
                )
            },
            thread = { spot, motion ->
                QuestionThread(
                    spot = spot,
                    motion = motion,
                    open = open == spot.id,
                    answer = { turn -> questions.answerOf(page.date, spot.id, turn) },
                    write = null,
                    onToggle = { open = if (open == spot.id) null else spot.id },
                    foot = {},
                )
            },
            onToggle = { id -> open = id.takeIf { it != open } },
        )
        ShowPassage(still, passage)
    }
}

@Composable
private fun SaveWarning() {
    BasicText(
        "Não salvei. Deixa o app aberto e confere o espaço.",
        Modifier.padding(start = Rhythm.margin, end = Rhythm.margin, bottom = 20.dp),
        style = rememberStyle(rememberCuts().weekday).copy(color = DiariTheme.colors.danger),
    )
}

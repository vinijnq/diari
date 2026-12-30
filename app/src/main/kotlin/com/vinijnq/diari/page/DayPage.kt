package com.vinijnq.diari.page

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.vinijnq.diari.diary.Diary
import com.vinijnq.diari.diary.Page
import com.vinijnq.diari.ui.DiariTheme
import com.vinijnq.diari.ui.Rhythm
import com.vinijnq.diari.ui.rememberCuts
import com.vinijnq.diari.ui.rememberStyle

/** The day that is still open. [writing] decides whether the keyboard is up or the page rests. */
@Composable
fun OpenDayPage(
    diary: Diary,
    writing: WritingState,
    scroll: ScrollState,
    header: @Composable () -> Unit,
    passage: IntRange? = null,
) {
    // Read without watching it, or every key would compose the page again.
    val first = remember(diary.openDate) { Snapshot.withoutReadObservation { diary.open } }

    fun startWriting(offset: Int?) {
        diary.finish(false)
        writing.write(offset)
    }

    PageFrame(
        end = when {
            diary.isFinished -> PageEnd.Closed
            diary.isBlank -> PageEnd.Empty
            else -> PageEnd.Open
        },
        onFinish = {
            diary.finish(true)
            writing.rest()
        },
        onTapBelow = { startWriting(diary.open.text.length) },
        scroll = scroll,
        header = header,
    ) { pulled ->
        Column {
            if (diary.saveFailed) SaveWarning()
            Writing(
                state = writing,
                initialText = first.text,
                initialPauses = first.pauses,
                onWrite = { text, pauses -> diary.write(first.date, text, pauses) },
                onRestingTap = ::startWriting,
                caretAlpha = { 1f - 4f * pulled() },
                isAfterPause = diary::isAfterPause,
            )
            ShowPassage(writing, passage)
        }
    }
    LaunchedEffect(Unit) { writing.openPauseAfter(diary) }
}

/** If the paragraph waiting at the end was left there long ago, what comes next is another moment. */
fun WritingState.openPauseAfter(diary: Diary) {
    if (diary.isAfterPause()) openPauseAtEnd()
}

/** A day that is over. It can be read and nothing else. */
@Composable
fun PastDayPage(page: Page, scroll: ScrollState, header: @Composable () -> Unit, passage: IntRange? = null) {
    val still = remember { WritingState() }
    PageFrame(
        end = PageEnd.Closed,
        onFinish = {},
        onTapBelow = {},
        scroll = scroll,
        header = header,
    ) {
        Writing(
            state = still,
            initialText = page.text,
            initialPauses = page.pauses,
            onWrite = { _, _ -> },
            onRestingTap = {},
        )
        ShowPassage(still, passage)
    }
}

@Composable
private fun SaveWarning() {
    BasicText(
        "Não consegui salvar o que tu acabou de escrever. Deixa o app aberto e vê se o celular tá sem espaço.",
        Modifier.padding(start = Rhythm.margin, end = Rhythm.margin, bottom = 20.dp),
        style = rememberStyle(rememberCuts().weekday).copy(color = DiariTheme.colors.text),
    )
}

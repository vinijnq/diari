package com.vinijnq.diari.page

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.viewinterop.AndroidView
import com.vinijnq.diari.ui.DiariTheme
import com.vinijnq.diari.ui.Rhythm
import com.vinijnq.diari.ui.rememberCuts

/** Holds on to the text of a page, so the page can ask it to write or to rest. */
@Stable
class WritingState {
    internal var view: WritingView? = null

    /** Not a state on purpose: typing must not wake up the page around the text. */
    internal var caretLine: CaretLine? = null

    var isWriting by mutableStateOf(false)
        private set

    fun write(offset: Int? = null) {
        isWriting = true
        view?.write(offset)
    }

    fun rest() {
        isWriting = false
        view?.rest()
    }

    internal fun appendDictation(text: String): Boolean = view?.appendDictation(text) == true

    fun openPauseAtEnd() {
        view?.openPauseAtEnd()
    }
}

/**
 * Text that is written on when [state] is writing, and only read when it rests.
 *
 * [initialText] is read once: from then on the text on the screen is the one that counts.
 */
@Composable
fun Writing(
    state: WritingState,
    initialText: String,
    initialPauses: List<Int>,
    onWrite: (text: String, pauses: List<Int>) -> Unit,
    onRestingTap: (offset: Int) -> Unit,
    modifier: Modifier = Modifier,
    margin: Dp = Rhythm.margin,
    caretAlpha: () -> Float = { 1f },
    isAfterPause: () -> Boolean = { false },
    hasRoom: Boolean = true,
    onMarkTap: (id: String) -> Unit = {},
) {
    val colors = DiariTheme.colors
    val cuts = rememberCuts()
    val follow = LocalFollow.current
    val currentAlpha by rememberUpdatedState(caretAlpha)
    Box(
        modifier
            .fillMaxWidth()
            .onPlaced { follow?.place(state, it) },
        // When the page asks for more height than the text has, the view itself has to be that tall.
        propagateMinConstraints = true,
    ) {
        AndroidView(
            factory = { context ->
                WritingView(context).also { view ->
                    val side = (margin.value * context.resources.displayMetrics.density).toInt()
                    view.setPadding(side, 0, side, 0)
                    view.fill(initialText, initialPauses)
                    view.onCaretLine = {
                        state.caretLine = it
                        if (state.isWriting) follow?.lineChanged(state)
                    }
                    state.view = view
                    if (state.isWriting) view.write() else view.rest()
                }
            },
            modifier = Modifier.fillMaxWidth(),
            onRelease = { if (state.view === it) state.view = null },
            update = { view ->
                view.onWrite = onWrite
                view.onRestingTap = onRestingTap
                view.onMarkTap = onMarkTap
                view.isAfterPause = isAfterPause
                view.hasRoom = hasRoom
                view.look(cuts.body, colors.text.toArgb(), colors.selection.toArgb(), Rhythm.line.value)
            },
        )
    }
    LaunchedEffect(state) {
        snapshotFlow { currentAlpha() }.collect { state.view?.caretAlpha = it }
    }
    LaunchedEffect(state.isWriting) {
        if (state.isWriting) follow?.lineChanged(state)
    }
}

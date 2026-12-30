package com.vinijnq.diari.page

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.vinijnq.diari.ui.DiariTheme
import com.vinijnq.diari.ui.Rhythm
import com.vinijnq.diari.ui.rememberCuts
import kotlin.math.abs
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Holds on to the text of a page, so the page can ask it to write or to rest. */
@Stable
class WritingState {
    internal var view: WritingView? = null
    internal var wantsToWrite by mutableStateOf(false)

    var caret: CaretSpot? by mutableStateOf(null)
        internal set

    val isWriting: Boolean get() = wantsToWrite

    fun write(offset: Int? = null) {
        wantsToWrite = true
        view?.write(offset)
    }

    fun rest() {
        wantsToWrite = false
        view?.rest()
    }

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
) {
    val colors = DiariTheme.colors
    val cuts = rememberCuts()
    val follow = LocalFollow.current
    Box(
        modifier
            .fillMaxWidth()
            .onPlaced { follow?.place(state, it) },
    ) {
        AndroidView(
            factory = { context ->
                WritingView(context).also { view ->
                    val side = (margin.value * context.resources.displayMetrics.density).toInt()
                    view.setPadding(side, 0, side, 0)
                    view.fill(initialText, initialPauses)
                    view.onCaret = { state.caret = it }
                    state.view = view
                    if (state.wantsToWrite) view.write() else view.rest()
                }
            },
            modifier = Modifier.fillMaxWidth(),
            onRelease = { if (state.view === it) state.view = null },
            update = { view ->
                view.onWrite = onWrite
                view.onRestingTap = onRestingTap
                view.isAfterPause = isAfterPause
                view.look(cuts.body, colors.text.toArgb(), colors.selection.toArgb(), Rhythm.line.value)
            },
        )
        if (state.isWriting) Caret(state, caretAlpha, Modifier.matchParentSize())
    }
    LaunchedEffect(state.caret, state.isWriting) {
        if (state.isWriting) follow?.caretMoved(state)
    }
}

/**
 * Slides along the line instead of hopping from letter to letter, and breathes when nothing is typed.
 * To another line it does not fly across the text: it goes out here and comes up there.
 */
@Composable
private fun Caret(state: WritingState, alpha: () -> Float, modifier: Modifier) {
    val color = DiariTheme.colors.text
    val place = remember { Animatable(Offset.Zero, Offset.VectorConverter) }
    val arrival = remember { Animatable(0f) }
    val breath = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()
    val spot = state.caret

    LaunchedEffect(spot) {
        if (spot == null) return@LaunchedEffect
        val target = Offset(spot.x, spot.top)
        val sameLine = abs(place.targetValue.y - spot.top) < (spot.bottom - spot.top) / 2
        if (sameLine && arrival.targetValue == 1f) {
            scope.launch { place.animateTo(target, spring(Spring.DampingRatioNoBouncy, 2600f)) }
        } else {
            scope.launch { place.snapTo(target) }
            scope.launch {
                arrival.snapTo(0f)
                arrival.animateTo(1f, tween(110))
            }
        }
        breath.snapTo(1f)
        while (true) {
            delay(560)
            breath.animateTo(0f, tween(170))
            delay(330)
            breath.animateTo(1f, tween(130))
        }
    }

    Box(
        modifier.drawWithContent {
            if (spot == null) return@drawWithContent
            val width = 2.dp.toPx()
            drawRoundRect(
                color = color,
                topLeft = Offset(place.value.x - width / 2, place.value.y),
                size = Size(width, spot.bottom - spot.top),
                cornerRadius = CornerRadius(width / 2),
                alpha = (arrival.value * breath.value * alpha()).coerceIn(0f, 1f),
            )
        },
    )
}

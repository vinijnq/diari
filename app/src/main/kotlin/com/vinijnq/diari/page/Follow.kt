package com.vinijnq.diari.page

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.LayoutCoordinates
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Keeps the line being written clear of the keyboard, and moves nothing while it already is. */
class Follow(
    private val scroll: ScrollState,
    private val scope: CoroutineScope,
    private val above: Float,
    private val below: Float,
) {
    /** Height of what can be seen, without the keyboard. */
    var window by mutableIntStateOf(0)

    var content: LayoutCoordinates? = null
    private val places = HashMap<WritingState, LayoutCoordinates>()
    private var writing: WritingState? = null
    private var move: Job? = null

    fun place(state: WritingState, at: LayoutCoordinates) {
        places[state] = at
    }

    fun caretMoved(state: WritingState) {
        writing = state
        val target = target() ?: return
        move?.cancel()
        move = scope.launch {
            try {
                scroll.animateScrollTo(target, spring(Spring.DampingRatioNoBouncy, 500f))
            } catch (_: CancellationException) {
                // A finger took over the scroll.
            }
        }
    }

    /** The keyboard moves on its own clock, so the page goes with it frame by frame. */
    suspend fun windowChanged() {
        if (writing?.isWriting != true) return
        val target = target() ?: return
        move?.cancel()
        scroll.scrollTo(target)
    }

    private fun target(): Int? {
        val caret = writing?.caret ?: return null
        val at = places[writing]?.takeIf { it.isAttached } ?: return null
        val page = content?.takeIf { it.isAttached } ?: return null
        val origin = page.localPositionOf(at, Offset.Zero).y
        val lowest = origin + caret.top - above
        val highest = origin + caret.bottom + below - window
        val now = scroll.value.toFloat()
        val target = when {
            now < highest -> highest
            now > lowest -> lowest
            else -> return null
        }
        return target.roundToInt().coerceAtLeast(0)
    }
}

val LocalFollow = compositionLocalOf<Follow?> { null }

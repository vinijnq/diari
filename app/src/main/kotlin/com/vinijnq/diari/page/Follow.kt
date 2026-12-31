package com.vinijnq.diari.page

import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.LayoutCoordinates
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.floor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Keeps the line being written clear of the keyboard, and moves nothing while it already is. */
class Follow(
    private val scroll: ScrollState,
    private val scope: CoroutineScope,
    private val above: () -> Float,
    private val below: () -> Float,
) {
    /** Height of what can be seen, without the keyboard. */
    var window = 0
        private set

    var content: LayoutCoordinates? = null
    private val places = HashMap<WritingState, LayoutCoordinates>()
    private var writing: WritingState? = null
    private var move: Job? = null
    private var aim = 0

    fun place(state: WritingState, at: LayoutCoordinates) {
        places[state] = at
    }

    /**
     * The caret went to another line. If that line is covered, the page moves once, in one go. Another line
     * while it still moves only changes where it is going, so it never stops and starts again.
     */
    fun lineChanged(state: WritingState) {
        writing = state
        aim = target() ?: return
        if (move?.isActive == true) return
        move = scope.launch {
            val still = coroutineContext[MotionDurationScale]?.scaleFactor == 0f
            scroll.scroll {
                var at = scroll.value.toFloat()
                var speed = 0f
                var last = withFrameNanos { it }
                while (!still && (abs(aim - at) > 0.5f || abs(speed) > 10f)) {
                    val now = withFrameNanos { it }
                    val time = (now - last) / 1e9f
                    last = now
                    // A spring that never overshoots, solved for the time that really went by.
                    val push = speed + PULL * (at - aim)
                    val fade = exp(-PULL * time)
                    val next = aim + (at - aim + push * time) * fade
                    speed = (speed - PULL * push * time) * fade
                    scrollBy(next - at)
                    at = next
                }
                scrollBy(aim - scroll.value.toFloat())
            }
        }
    }

    /** Puts a line of [state] in the upper part of the page at once. False while it has no place yet. */
    fun show(state: WritingState, top: Float): Boolean {
        val at = places[state]?.takeIf { it.isAttached } ?: return false
        val page = content?.takeIf { it.isAttached } ?: return false
        if (window == 0) return false
        val target = page.localPositionOf(at, Offset.Zero).y + top - window * 0.3f
        scroll.dispatchRawDelta(target - scroll.value)
        return true
    }

    /** The keyboard moves on its own clock, so the page goes with it in the same frame. */
    fun windowChanged(height: Int) {
        if (height == window) return
        window = height
        if (writing?.isWriting != true) return
        val target = target() ?: return
        move?.cancel()
        scroll.dispatchRawDelta((target - scroll.value).toFloat())
    }

    private fun target(): Int? {
        val caret = writing?.caretLine ?: return null
        val at = places[writing]?.takeIf { it.isAttached } ?: return null
        val page = content?.takeIf { it.isAttached } ?: return null
        val origin = page.localPositionOf(at, Offset.Zero).y
        val lowest = origin + caret.top - above()
        val highest = origin + caret.bottom + below() - window
        val now = scroll.value.toFloat()
        val target = when {
            now < highest -> ceil(highest)
            now > lowest -> floor(lowest)
            else -> return null
        }
        return target.toInt().coerceAtLeast(0)
    }

    private companion object {
        const val PULL = 20f
    }
}

val LocalFollow = compositionLocalOf<Follow?> { null }

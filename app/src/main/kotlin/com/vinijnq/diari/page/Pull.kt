package com.vinijnq.diari.page

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.unit.Velocity
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.sign
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** How the page gives way. It starts moving exactly with the finger and gets heavier from there. */
class Rubber(
    /** How far the finger goes to draw the whole line, in pixels. */
    val reach: Float,
) {
    private val top = reach / BEND

    /** From how far the finger went to how far the page moved. */
    fun give(finger: Float): Float = sign(finger) * top * (1 - exp(-BEND * abs(finger) / reach))

    /** And back, to pick the page up in the middle of an animation without a jump. */
    fun finger(page: Float): Float {
        val part = (abs(page) / top).coerceAtMost(0.995f)
        return sign(page) * -ln(1 - part) * reach / BEND
    }

    private companion object {
        const val BEND = 1.7f
    }
}

/**
 * Pulling the page up past the end of the text, which finishes the day.
 *
 * It only takes what the scroll leaves over, so it never fights it, and any touch catches it in midair.
 */
@Stable
class PullState(
    private val rubber: Rubber,
    private val scope: CoroutineScope,
    private val view: View,
    private val canStart: (y: Float) -> Boolean,
    private val onFinish: () -> Unit,
) : NestedScrollConnection {

    /** How far the page is from its place. Up is positive. */
    var page by mutableFloatStateOf(0f)
        private set

    /** True while this pull draws the line. A pull that is only the end of a scroll does not. */
    var drawing by mutableStateOf(false)
        private set

    /** How much of the line is drawn. 1 is all of it. */
    val drawn: Float get() = if (drawing && page > 0) (rubber.finger(page) / rubber.reach).coerceIn(0f, 1f) else 0f

    private var finger = 0f
    private var held = false
    private var full = false
    private var back: Job? = null

    suspend fun PointerInputScope.watchTouches() = awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        catch(down.position.y)
        do {
            val event = awaitPointerEvent(PointerEventPass.Final)
        } while (event.changes.any { it.pressed })
        held = false
        // A touch that never became a drag has no fling to send the page back.
        if (page != 0f && back?.isActive != true) release(0f)
    }

    private fun catch(y: Float) {
        back?.cancel()
        held = true
        finger = rubber.finger(page)
        if (page <= 0f) drawing = canStart(y)
        full = drawn >= 1f
    }

    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        if (source != NestedScrollSource.UserInput || finger == 0f || !held) return Offset.Zero
        val towards = -available.y
        if (sign(towards) == sign(finger)) return Offset.Zero
        val taken = if (abs(towards) > abs(finger)) -finger else towards
        moveBy(taken)
        return Offset(0f, -taken)
    }

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        if (source != NestedScrollSource.UserInput || available.y == 0f || !held) return Offset.Zero
        moveBy(-available.y)
        return Offset(0f, available.y)
    }

    override suspend fun onPreFling(available: Velocity): Velocity {
        if (page == 0f) return Velocity.Zero
        release(-available.y)
        return Velocity(0f, available.y)
    }

    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
        // The scroll ran into the end with speed left: the page gives a little and settles.
        if (abs(available.y) > 200f && page == 0f && !held) {
            drawing = false
            settle(-available.y * 0.3f)
        }
        return available
    }

    private fun moveBy(delta: Float) {
        finger += delta
        page = rubber.give(finger)
        val nowFull = drawing && finger >= rubber.reach
        if (nowFull != full) {
            full = nowFull
            view.performHapticFeedback(if (full) FULL else NOT_FULL)
        }
    }

    private fun release(velocity: Float) {
        val finishes = drawing && full
        if (finishes) {
            onFinish()
            drawing = false
        }
        full = false
        settle(velocity)
    }

    private fun settle(velocity: Float) {
        back?.cancel()
        back = scope.launch {
            animate(
                initialValue = page,
                targetValue = 0f,
                initialVelocity = velocity.coerceIn(-MAX_SPEED, MAX_SPEED),
                animationSpec = spring(0.86f, Spring.StiffnessMediumLow, 0.5f),
            ) { value, _ -> page = value }
            page = 0f
            finger = 0f
            drawing = false
        }
    }

    private companion object {
        const val MAX_SPEED = 4000f

        val FULL =
            if (Build.VERSION.SDK_INT >= 34) HapticFeedbackConstants.GESTURE_THRESHOLD_ACTIVATE
            else HapticFeedbackConstants.CONTEXT_CLICK
        val NOT_FULL =
            if (Build.VERSION.SDK_INT >= 34) HapticFeedbackConstants.GESTURE_THRESHOLD_DEACTIVATE
            else HapticFeedbackConstants.CLOCK_TICK
    }
}

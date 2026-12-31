package com.vinijnq.diari.page

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import com.vinijnq.diari.ai.Place
import com.vinijnq.diari.ai.breakAfter
import com.vinijnq.diari.ui.DiariTheme
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

/**
 * A mark as the page needs to know it. It has no words of an answer in it on purpose: they change with every key, and
 * a key must not wake up the page around it.
 */
data class Spot(
    val id: String,
    val from: Int,
    val to: Int,
    /** The end of the sentence that the answers come after, and the space there that has to become a new line, if any. */
    val seam: Int,
    val breaksAt: Int?,
    val questions: List<String>,
    val answered: List<Boolean>,
    val done: Boolean,
) {
    constructor(place: Place, text: String) : this(
        id = place.mark.id,
        from = place.range.first,
        to = place.range.last + 1,
        seam = place.seam,
        breaksAt = breakAfter(text, place.seam),
        questions = place.mark.turns.map { it.question },
        answered = place.mark.turns.map { it.answer.isNotBlank() },
        done = place.mark.done,
    )
}

/** How far each part of a mark has come, from 0 to 1. */
@Stable
class SpotMotion(marked: Boolean, answered: Boolean) {
    /** The dotted line. */
    val dots = Animatable(if (marked) 1f else 0f)

    /** The highlight and the questions. */
    val open = Animatable(0f)

    /** The answers, which stay on the page after the questions go away. */
    val answers = Animatable(if (answered) 1f else 0f)

    /** Something stands between the lines of the page, or is on its way out. */
    val parts by derivedStateOf { open.value > 0f || answers.value > 0f }
}

/**
 * The text of a day with its marks. What was asked comes up after a sentence that ended, the rest of the page steps
 * aside, and once the question is gone the answer is one more paragraph there.
 *
 * While he writes on the day itself ([shown] is false) the page is only his text again: marks and answers step back.
 */
@Composable
fun MarkedWriting(
    state: WritingState,
    spots: List<Spot>,
    shown: Boolean,
    open: String?,
    modifier: Modifier = Modifier,
    onLowestMark: (y: Float) -> Unit = {},
    text: @Composable () -> Unit,
    thread: @Composable (Spot, SpotMotion) -> Unit,
    onToggle: (String) -> Unit,
) {
    val colors = DiariTheme.colors
    val motions = remember { HashMap<String, SpotMotion>() }
    // A page that opens with marks on it already has them in place. Only the ones that come later arrive.
    val arriving = remember { booleanArrayOf(false) }
    val moving = spots.map { spot ->
        spot to motions.getOrPut(spot.id) {
            val there = shown && !arriving[0]
            SpotMotion(marked = there, answered = there && spot.answered.any { it })
        }
    }
    val breaks = moving.mapNotNull { (spot, motion) ->
        val keeps = shown && (spot.id == open || spot.answered.any { it })
        spot.breaksAt?.takeIf { keeps || motion.parts }
    }.toSet()
    // Before the page is measured, so the lines are never seen parted in the middle of one.
    SideEffect {
        arriving[0] = true
        state.view?.breakAt(breaks)
    }

    spots.forEachIndexed { index, spot ->
        key(spot.id) {
            val motion = motions.getValue(spot.id)
            val opens = shown && spot.id == open
            val keeps = shown && (opens || spot.answered.any { it })
            LaunchedEffect(shown) {
                if (shown) {
                    delay(140L * index)
                    motion.dots.animateTo(1f, tween(620, easing = FastOutSlowInEasing))
                } else {
                    motion.dots.animateTo(0f, tween(160))
                }
            }
            LaunchedEffect(opens) { motion.open.animateTo(if (opens) 1f else 0f, OPENING) }
            LaunchedEffect(keeps) { motion.answers.animateTo(if (keeps) 1f else 0f, OPENING) }
        }
    }

    Layout(
        modifier = modifier.semantics {
            if (shown) {
                customActions = spots.map { spot ->
                    CustomAccessibilityAction("Ver a pergunta: ${spot.questions.last()}") { onToggle(spot.id); true }
                }
            }
        },
        content = {
            text()
            moving.forEach { (spot, motion) -> key(spot.id) { thread(spot, motion) } }
        },
    ) { children, constraints ->
        val loose = constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity)
        val threads = children.drop(1).map { it.measure(loose) }
        val gaps = threads.map { it.height.toFloat() }
        val total = gaps.sum()
        val page = children.first()
        // The page as it is, and only when something is open the same page with the room that takes.
        val view = state.view
        val body = if (total < 0.5f || view == null) {
            page.measure(constraints)
        } else {
            val natural = view.heightOfText(constraints.maxWidth)
            page.measure(Constraints.fixed(constraints.maxWidth, natural + total.roundToInt()))
        }
        val looks = moving.mapIndexed { i, (spot, motion) ->
            MarkLook(
                spot.id, spot.from, spot.to, spot.seam, motion.dots.value, motion.open.value.coerceIn(0f, 1f), gaps[i],
                settled = (0.25f + maxOf(motion.open.value, motion.answers.value)).coerceIn(0f, 1f),
            )
        }
        view?.mark(looks, colors.ai.toArgb(), colors.aiWash.toArgb())
        layout(body.width, body.height) {
            body.place(0, 0)
            var before = 0f
            threads.forEachIndexed { i, thread ->
                val cut = view?.cutOf(looks[i]) ?: 0f
                if (thread.height > 0) thread.place(0, (cut + before).roundToInt())
                before += gaps[i]
            }
        }
    }

    if (shown && spots.isNotEmpty()) {
        LaunchedEffect(spots) {
            // After the page has been laid out with them.
            snapshotFlow { moving.last().second.dots.value }.collect {
                val view = state.view ?: return@collect
                val last = moving.last().first
                onLowestMark(view.cutOf(MarkLook(last.id, last.from, last.to, last.seam)))
            }
        }
    }
}

internal val OPENING = spring<Float>(Spring.DampingRatioNoBouncy, 260f)

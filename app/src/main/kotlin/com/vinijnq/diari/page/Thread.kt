package com.vinijnq.diari.page

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vinijnq.diari.ui.DiariTheme
import com.vinijnq.diari.ui.Rhythm
import com.vinijnq.diari.ui.rememberCuts
import com.vinijnq.diari.ui.rememberStyle
import com.vinijnq.diari.ui.tappable
import kotlin.math.roundToInt

/**
 * What a mark opens: each question with its answer under it, and at the end a way to go deeper.
 *
 * Closed, only the answers are left, and they are paragraphs of the page like any other. [write] is null on a day that is over.
 */
@Composable
fun QuestionThread(
    spot: Spot,
    motion: SpotMotion,
    open: Boolean,
    answer: (turn: Int) -> String,
    write: ((turn: Int, text: String) -> Unit)?,
    onToggle: () -> Unit,
    foot: @Composable () -> Unit,
) {
    val colors = DiariTheme.colors
    val cuts = rememberCuts()
    val writings = remember { mutableStateListOf<WritingState>() }
    while (writings.size < spot.questions.size) writings += WritingState()

    LaunchedEffect(open, spot.questions.size) {
        if (write == null) return@LaunchedEffect
        val last = writings.lastIndex
        writings.forEachIndexed { i, writing -> if (!open || i != last) writing.rest() }
        if (open) writings[last].write(answer(last).length)
    }

    Layout(
        content = {
            spot.questions.forEachIndexed { i, question ->
                key(i) {
                    val writing = writings[i]
                    Row(
                        Modifier
                            .graphicsLayer {
                                alpha = ((motion.open.value - 0.35f) / 0.65f).coerceIn(0f, 1f)
                                translationY = -10.dp.toPx() * (1f - motion.open.value)
                            }
                            .then(if (open) Modifier.tappable("Guardar a pergunta", onToggle) else Modifier)
                            .semantics(mergeDescendants = true) {}
                            .fillMaxWidth()
                            .padding(horizontal = Rhythm.margin),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        if (question.isNotEmpty()) {
                            Canvas(Modifier.padding(top = 2.dp).size(22.dp).clearAndSetSemantics {}) {
                                val u = size.width / 22f
                                val pen = Stroke(width = 1.25f * u, cap = StrokeCap.Round)
                                drawCircle(colors.ai, radius = 9.6f * u, style = pen)
                                drawPath(
                                    Path().apply {
                                        moveTo(8.0f * u, 8.2f * u)
                                        cubicTo(8.0f * u, 4.8f * u, 14.5f * u, 4.8f * u, 14.5f * u, 8.3f * u)
                                        cubicTo(14.5f * u, 10.7f * u, 11.1f * u, 10.5f * u, 11.1f * u, 13.2f * u)
                                    },
                                    colors.ai, style = pen,
                                )
                                drawCircle(colors.ai, 0.85f * u, Offset(11.1f * u, 16.3f * u))
                            }
                        }
                        BasicText(
                            question,
                            Modifier.weight(1f),
                            style = rememberStyle(cuts.question, Rhythm.questionLine).copy(
                                color = colors.text,
                                fontStyle = FontStyle.Italic,
                            ),
                        )
                    }
                    Writing(
                        state = writing,
                        initialText = remember { answer(i) },
                        initialPauses = emptyList(),
                        onWrite = { text, _ -> write?.invoke(i, text) },
                        onRestingTap = { at ->
                            if (open && write != null) {
                                writings.forEach { if (it !== writing) it.rest() }
                                writing.write(at)
                            } else {
                                onToggle()
                            }
                        },
                        modifier = Modifier.graphicsLayer { alpha = motion.answers.value.coerceIn(0f, 1f) },
                        hasRoom = writing.isWriting,
                    )
                }
            }
            Box(
                Modifier
                    .graphicsLayer { alpha = ((motion.open.value - 0.5f) * 2f).coerceIn(0f, 1f) }
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .padding(horizontal = Rhythm.margin),
                contentAlignment = Alignment.CenterStart,
            ) { if (open) foot() }
        },
    ) { children, constraints ->
        val loose = constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity)
        val asked = motion.open.value.coerceAtLeast(0f)
        val kept = motion.answers.value.coerceAtLeast(0f)
        if (asked == 0f && kept == 0f) return@Layout layout(constraints.maxWidth, 0) {}

        val paragraph = Rhythm.PARAGRAPH.sp.toPx()
        val room = Rhythm.room.sp.toPx()
        val boxes = children.map { it.measure(loose) }
        // Each thing, where it goes, and everything together growing and shrinking with the motion.
        var y = 0f
        val at = FloatArray(boxes.size)
        for (i in spot.questions.indices) {
            val question = boxes[2 * i]
            val answer = boxes[2 * i + 1]
            // An answer that is empty takes no place once its question is gone.
            val stays = if (spot.answered[i]) kept else asked
            y += paragraph * stays
            at[2 * i] = y
            // A question that lost its words has no height either.
            val height = if (spot.questions[i].isEmpty()) 0f else question.height + 8.dp.toPx()
            y += height * asked
            at[2 * i + 1] = y
            val words = answer.height - if (writings[i].isWriting) room else 0f
            y += words.coerceAtLeast(0f) * stays
        }
        at[boxes.lastIndex] = y
        y += boxes.last().height * asked
        layout(constraints.maxWidth, y.roundToInt()) {
            boxes.forEachIndexed { i, box ->
                val turn = i / 2
                val isAnswer = i % 2 == 1 && i < boxes.lastIndex
                val seen = if (isAnswer) spot.answered[turn] || asked > 0f else asked > 0f
                if (seen) box.place(0, at[i].roundToInt())
            }
        }
    }
}

package com.vinijnq.diari.example

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vinijnq.diari.page.Writing
import com.vinijnq.diari.page.WritingState
import com.vinijnq.diari.ui.DiariTheme
import com.vinijnq.diari.ui.Rhythm
import com.vinijnq.diari.ui.rememberCuts
import com.vinijnq.diari.ui.rememberStyle
import com.vinijnq.diari.ui.tappable
import kotlin.math.roundToInt

enum class Space { None, Paragraph, Pause }

/** A paragraph with one marked stretch, the question behind it and what was answered. */
@Stable
class Passage(val text: String, marked: String, val question: String, val space: Space) {
    val mark: IntRange = text.indexOf(marked).let { it until it + marked.length }

    /** How much of the dotted line is there. */
    val dots = Animatable(0f)

    var open by mutableStateOf(false)
        private set
    var answer by mutableStateOf("")

    val writing = WritingState()

    fun openUp() {
        open = true
        writing.write(answer.length)
    }

    /** The question goes away and the answer stays, as one more stretch of the page. */
    fun close() {
        if (!open) return
        open = false
        writing.rest()
    }
}

/**
 * The lines below the marked one step aside and the question comes up between them.
 *
 * The paragraph is one text cut in two when it is drawn, so no word changes place while it opens.
 */
@Composable
fun MarkedParagraph(passage: Passage, onTapMark: () -> Unit) {
    val colors = DiariTheme.colors
    val cuts = rememberCuts()
    val body = rememberStyle(cuts.body, Rhythm.line).copy(color = colors.text)
    val measurer = rememberTextMeasurer()
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    var gap by remember { mutableStateOf(0f) }

    val asked = remember { Animatable(0f) }
    val answered = remember { Animatable(0f) }
    val hasAnswer = passage.answer.isNotBlank()
    LaunchedEffect(passage.open) { asked.animateTo(if (passage.open) 1f else 0f, OPENING) }
    LaunchedEffect(passage.open || hasAnswer) {
        answered.animateTo(if (passage.open || hasAnswer) 1f else 0f, OPENING)
    }

    Layout(
        content = {
            BasicText(
                passage.question,
                Modifier
                    .graphicsLayer {
                        alpha = ((asked.value - 0.35f) / 0.65f).coerceIn(0f, 1f)
                        translationY = -10.dp.toPx() * (1f - asked.value)
                    }
                    .padding(horizontal = Rhythm.margin)
                    .then(if (passage.open) Modifier.tappable("Guardar a pergunta", onTapMark) else Modifier),
                style = rememberStyle(cuts.question, Rhythm.questionLine).copy(color = colors.ai),
            )
            Writing(
                state = passage.writing,
                initialText = passage.answer,
                initialPauses = emptyList(),
                onWrite = { text, _ -> passage.answer = text },
                onRestingTap = { onTapMark() },
                modifier = Modifier.graphicsLayer { alpha = answered.value },
            )
        },
        modifier = Modifier
            .semantics {
                text = AnnotatedString(passage.text)
                if (passage.dots.targetValue > 0f) onClick("Ver a pergunta") { onTapMark(); true }
            }
            .pointerInput(passage) {
                detectTapGestures { at ->
                    val text = layout ?: return@detectTapGestures
                    val reach = 12.dp.toPx()
                    val origin = Offset(Rhythm.margin.toPx(), spaceAbove(passage.space).toPx())
                    val hit = passage.dots.targetValue > 0f && text.boxes(passage.mark).any {
                        it.translate(origin).inflate(reach).contains(at)
                    }
                    if (hit) onTapMark() else passage.close()
                }
            }
            .drawBehind {
                val text = layout ?: return@drawBehind
                val top = spaceAbove(passage.space).toPx()
                val cut = text.getLineBottom(text.getLineForOffset(passage.mark.last))
                val open = asked.value
                translate(Rhythm.margin.toPx(), top) {
                    for (box in text.boxes(passage.mark)) {
                        if (open > 0f) {
                            drawRoundRect(
                                colors.aiWash,
                                Offset(box.left - 4.dp.toPx(), box.top),
                                Size(box.width + 8.dp.toPx(), box.height),
                                CornerRadius(5.dp.toPx()),
                                alpha = open.coerceIn(0f, 1f),
                            )
                        }
                        dots(box, passage.dots.value, 1f - open, colors.ai)
                    }
                    clipRect(left = -size.width, right = size.width * 2, top = -top, bottom = cut) { drawText(text) }
                    clipRect(left = -size.width, right = size.width * 2, top = cut + gap, bottom = size.height + gap) {
                        translate(top = gap) { drawText(text) }
                    }
                }
            },
    ) { (question, answer), constraints ->
        val side = Rhythm.margin.roundToPx()
        val text = measurer.measure(
            passage.text, body,
            constraints = Constraints(maxWidth = constraints.maxWidth - 2 * side),
        )
        layout = text
        val loose = constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity)
        val questionBox = question.measure(loose)
        val answerBox = answer.measure(loose)

        val above = 14.dp.toPx()
        val between = 8.dp.toPx()
        val below = 14.dp.toPx()
        val forQuestion = asked.value * (questionBox.height + between)
        val forAnswer = answered.value * (above + answerBox.height + below)
        gap = (forQuestion + forAnswer).coerceAtLeast(0f)

        val top = spaceAbove(passage.space).toPx()
        val cut = top + text.getLineBottom(text.getLineForOffset(passage.mark.last))
        layout(constraints.maxWidth, (top + text.size.height + gap).roundToInt()) {
            if (asked.value > 0f) questionBox.place(0, (cut + above * answered.value).roundToInt())
            if (answered.value > 0f) answerBox.place(0, (cut + above * answered.value + forQuestion).roundToInt())
        }
    }
}

private val OPENING = spring<Float>(Spring.DampingRatioNoBouncy, 260f)

private fun androidx.compose.ui.unit.Density.spaceAbove(space: Space) = when (space) {
    Space.None -> 0.dp
    Space.Paragraph -> Rhythm.PARAGRAPH.sp.toDp()
    Space.Pause -> (Rhythm.PARAGRAPH + Rhythm.PAUSE).sp.toDp()
}

/** One box per line the stretch goes through. */
private fun TextLayoutResult.boxes(range: IntRange): List<Rect> =
    (getLineForOffset(range.first)..getLineForOffset(range.last)).map { line ->
        val from = maxOf(range.first, getLineStart(line))
        val to = minOf(range.last + 1, getLineEnd(line, visibleEnd = true))
        val letters = layoutInput.style.fontSize.value * layoutInput.density.fontScale * layoutInput.density.density
        val base = getLineBaseline(line)
        Rect(
            getHorizontalPosition(from, true),
            base - letters * 0.98f,
            getHorizontalPosition(to, true),
            base + letters * 0.42f,
        )
    }

private fun androidx.compose.ui.graphics.drawscope.DrawScope.dots(
    box: Rect, part: Float, alpha: Float, color: androidx.compose.ui.graphics.Color,
) {
    if (part <= 0f || alpha <= 0f) return
    val radius = 0.85.dp.toPx()
    val step = 4.3.dp.toPx()
    // Whole steps only, so the row ends on a dot and not on a gap.
    val count = (box.width / step).toInt()
    val gap = (box.width - 2 * radius) / count
    for (i in 0..count) {
        val come = (part * (count + 4) - i) / 4f
        if (come <= 0f) break
        val size = come.coerceAtMost(1f)
        drawCircle(color, radius * size, Offset(box.left + radius + i * gap, box.bottom - 1.dp.toPx()), alpha = alpha.coerceIn(0f, 1f) * size)
    }
}

package com.vinijnq.diari.page

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF

/**
 * How a marked stretch looks at this moment.
 *
 * [dots] is how much of the dotted line is there, [open] how much of the highlight, and [gap] how many pixels the
 * lines under it have stepped aside. They part at [seam], the end of a sentence, and what was on the same line after it
 * comes in with [settled]. A stretch with no letters is only a place where an answer goes.
 */
data class MarkLook(
    val id: String,
    val from: Int,
    val to: Int,
    val seam: Int,
    val dots: Float = 0f,
    val open: Float = 0f,
    val gap: Float = 0f,
    val settled: Float = 1f,
)

/** Draws the marks of a page and parts its lines, in the same pass as the letters. */
internal class Marks(private val view: WritingView) {
    private var looks: List<MarkLook> = emptyList()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var color = 0
    private var wash = 0
    private val density = view.resources.displayMetrics.density

    fun set(looks: List<MarkLook>, color: Int, wash: Int) {
        if (looks == this.looks && color == this.color && wash == this.wash) return
        this.looks = looks
        this.color = color
        this.wash = wash
        view.invalidate()
    }

    fun cutOf(mark: MarkLook): Float {
        val layout = view.layout ?: return 0f
        val last = (mark.seam - 1).coerceIn(0, layout.text.length)
        return view.totalPaddingTop + layout.getLineBottom(layout.getLineForOffset(last)).toFloat()
    }

    /** How far down the line at [y] was moved. [y] is where it would be if nothing had moved. */
    fun shiftOf(y: Float): Float = looks.filter { it.gap > 0f && cutOf(it) <= y }.sumOf { it.gap.toDouble() }.toFloat()

    /** The same for a point on the screen. Inside a gap it is as if the finger was on the line above it. */
    fun shiftSeenAt(y: Float): Float {
        var shift = 0f
        for ((cut, gap) in cuts()) {
            if (y < cut + shift) break
            shift += minOf(gap, y - cut - shift + 1f)
        }
        return shift
    }

    /** Where the page parts, from top to bottom, and by how much. */
    private fun cuts(): List<Pair<Float, Float>> = looks.filter { it.gap > 0f }
        .groupBy(::cutOf)
        .map { (cut, there) -> cut to there.sumOf { it.gap.toDouble() }.toFloat() }
        .sortedBy { it.first }

    inline fun inParts(canvas: Canvas, draw: () -> Unit) {
        val cuts = cuts()
        if (cuts.isEmpty()) return draw()
        // The rest of a paragraph that was just parted has all its words in other places.
        val settling = looks.filter { it.gap > 0f && it.settled < 1f }.mapNotNull { look ->
            view.endOfBrokenParagraph(look.seam)?.let { Triple(cutOf(look), it, look.settled) }
        }
        var top = -view.height.toFloat()
        var shift = 0f
        for (i in 0..cuts.size) {
            val bottom = cuts.getOrNull(i)?.first ?: view.height.toFloat()
            canvas.save()
            canvas.clipRect(0f, top + shift, view.width.toFloat(), bottom + shift)
            canvas.translate(0f, shift)
            val new = settling.find { it.first == top }
            if (new == null) {
                draw()
            } else {
                val end = minOf(new.second, bottom)
                canvas.saveLayerAlpha(0f, top, view.width.toFloat(), end, (new.third * 255).toInt())
                draw()
                canvas.restore()
                canvas.clipRect(0f, end, view.width.toFloat(), bottom)
                draw()
            }
            canvas.restore()
            top = bottom
            shift += cuts.getOrNull(i)?.second ?: 0f
        }
    }

    /** Goes under the letters of every part, and each box moves with its own line. */
    fun draw(canvas: Canvas) {
        for (look in looks) {
            if (look.dots <= 0f && look.open <= 0f) continue
            for (box in view.boxes(look.from, look.to)) {
                box.offset(0f, shiftOf(box.centerY()))
                highlight(canvas, box, look.open.coerceIn(0f, 1f))
                dots(canvas, box, look.dots, 1f - look.open.coerceIn(0f, 1f))
            }
        }
    }

    fun at(x: Float, y: Float): MarkLook? {
        val reach = 12 * density
        return looks.filter { it.dots > 0f || it.open > 0f }.firstOrNull { look ->
            view.boxes(look.from, look.to).any {
                x >= it.left - reach && x <= it.right + reach && y >= it.top - reach && y <= it.bottom + reach
            }
        }
    }

    private fun highlight(canvas: Canvas, box: RectF, part: Float) {
        if (part <= 0f) return
        paint.color = wash
        paint.alpha = (part * 255).toInt()
        val side = 4 * density
        canvas.drawRoundRect(box.left - side, box.top, box.right + side, box.bottom, 5 * density, 5 * density, paint)
    }

    private fun dots(canvas: Canvas, box: RectF, part: Float, alpha: Float) {
        if (part <= 0f || alpha <= 0f) return
        paint.color = color
        val radius = 0.85f * density
        // Whole steps only, so the row ends on a dot and not on a gap.
        val count = (box.width() / (4.3f * density)).toInt().coerceAtLeast(1)
        val step = (box.width() - 2 * radius) / count
        for (i in 0..count) {
            val size = ((part * (count + 4) - i) / 4f).coerceAtMost(1f)
            if (size <= 0f) break
            paint.alpha = (alpha * size * 255).toInt()
            canvas.drawCircle(box.left + radius + i * step, box.bottom - density, radius * size, paint)
        }
    }
}

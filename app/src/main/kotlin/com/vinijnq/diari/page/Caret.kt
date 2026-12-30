package com.vinijnq.diari.page

import android.animation.ValueAnimator
import android.graphics.Canvas
import android.graphics.Paint
import android.os.SystemClock
import android.view.View

/**
 * The caret. While someone types it is simply where the text ends, solid, with nothing to wait for.
 *
 * Only a move of its own, like a tap further along the line, is shown as a short slide. When nothing happens
 * for a while it breathes.
 */
internal class Caret(private val view: View) {
    var color: Int = 0

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val width = 2 * view.resources.displayMetrics.density

    private var typed = true
    private var x = Float.NaN
    private var top = Float.NaN
    private var slideFrom = 0f
    private var slideStart = NEVER
    private var lastMove = NEVER

    /** Where it was last drawn. */
    var shownX = Float.NaN
        private set

    /** The next place is part of the text changing, not a move. */
    fun typed() {
        typed = true
    }

    fun draw(canvas: Canvas, toX: Float, toTop: Float, toBottom: Float, alpha: Float) {
        val now = SystemClock.uptimeMillis()
        if (toX != x || toTop != top || typed) {
            // Held down keys and the space bar used as a trackpad move it many times a second: no slide there.
            val alone = now - lastMove > SLIDE * 2
            val slides = !typed && alone && toTop == top && ValueAnimator.areAnimatorsEnabled()
            slideFrom = shownX
            slideStart = if (slides) now else NEVER
            x = toX
            top = toTop
            lastMove = now
            typed = false
        }

        val slide = if (slideStart == NEVER) 1f else ((now - slideStart).toFloat() / SLIDE).coerceIn(0f, 1f)
        shownX = if (slide == 1f) x else slideFrom + (x - slideFrom) * easeOut(slide)

        val visible = breath(now - lastMove) * alpha.coerceIn(0f, 1f)
        if (visible > 0f) {
            paint.color = color
            paint.alpha = (visible * 255).toInt()
            canvas.drawRoundRect(shownX - width / 2, toTop, shownX + width / 2, toBottom, width / 2, width / 2, paint)
        }
        if (slide < 1f) view.postInvalidateOnAnimation()
    }

    /** Solid for a while, then out and in. Also asks for the next drawing, and only when something will change. */
    private fun breath(still: Long): Float {
        if (still < SOLID) {
            view.postInvalidateDelayed(SOLID - still)
            return 1f
        }
        val at = (still - SOLID) % (OUT + GONE + IN + SOLID)
        if (!ValueAnimator.areAnimatorsEnabled()) {
            val gone = at < OUT + GONE + IN
            view.postInvalidateDelayed(if (gone) OUT + GONE + IN - at else OUT + GONE + IN + SOLID - at)
            return if (gone) 0f else 1f
        }
        return when {
            at < OUT -> {
                view.postInvalidateOnAnimation()
                1f - at.toFloat() / OUT
            }
            at < OUT + GONE -> {
                view.postInvalidateDelayed(OUT + GONE - at)
                0f
            }
            at < OUT + GONE + IN -> {
                view.postInvalidateOnAnimation()
                (at - OUT - GONE).toFloat() / IN
            }
            else -> {
                view.postInvalidateDelayed(OUT + GONE + IN + SOLID - at)
                1f
            }
        }
    }

    private fun easeOut(part: Float) = 1f - (1f - part) * (1f - part) * (1f - part)

    private companion object {
        const val NEVER = Long.MIN_VALUE / 2
        const val SLIDE = 90L
        const val SOLID = 560L
        const val OUT = 170L
        const val GONE = 330L
        const val IN = 130L
    }
}

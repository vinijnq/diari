package com.vinijnq.diari.ui.glass

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.vinijnq.diari.ui.DiariTheme

enum class DiariGlassGlyph {
    Back, Search, Settings, Close, Microphone, Check, ChevronLeft, ChevronRight, Calendar, List, Lock, Redo, Stop, Pin, People, Shuffle,
}

/**
 * Quiet, consistent line icons for the floating controls without Material. Decorative only:
 * the enclosing clickable supplies the accessible label, role, and 48 dp hit area.
 */
@Composable
fun DiariGlassIcon(
    glyph: DiariGlassGlyph,
    modifier: Modifier = Modifier,
    color: Color = DiariTheme.colors.text,
) {
    Canvas(modifier.size(24.dp)) {
        val factor = size.minDimension / 24f
        withTransform({
            translate((size.width - 24f * factor) / 2f, (size.height - 24f * factor) / 2f)
            scale(factor, factor, pivot = Offset.Zero)
        }) {
            drawGlyph(glyph, color, layoutDirection)
        }
    }
}

private val ink = Stroke(width = 1.7f, cap = StrokeCap.Round, join = StrokeJoin.Round)

private fun DrawScope.drawGlyph(glyph: DiariGlassGlyph, color: Color, direction: LayoutDirection) {
    fun line(x1: Float, y1: Float, x2: Float, y2: Float) =
        drawLine(color, Offset(x1, y1), Offset(x2, y2), strokeWidth = ink.width, cap = StrokeCap.Round)
    fun path(vararg points: Float) = drawPath(
        Path().apply {
            moveTo(points[0], points[1])
            for (i in 2 until points.size step 2) lineTo(points[i], points[i + 1])
        },
        color,
        style = ink,
    )
    when (glyph) {
        DiariGlassGlyph.Back -> {
            val from = if (direction == LayoutDirection.Ltr) 5f else 19f
            val to = 24f - from
            val bend = if (direction == LayoutDirection.Ltr) 11f else 13f
            path(bend, 6f, from, 12f, bend, 18f)
            line(from, 12f, to, 12f)
        }
        DiariGlassGlyph.Search -> {
            drawCircle(color, radius = 5.9f, center = Offset(10.5f, 10.5f), style = ink)
            line(14.9f, 14.9f, 19.7f, 19.7f)
        }
        // Two sliders: a gear this small only looks like a flower.
        DiariGlassGlyph.Settings -> {
            line(4f, 8f, 11.6f, 8f)
            line(18f, 8f, 20f, 8f)
            drawCircle(color, radius = 2.9f, center = Offset(14.8f, 8f), style = ink)
            line(4f, 16f, 6f, 16f)
            line(12.4f, 16f, 20f, 16f)
            drawCircle(color, radius = 2.9f, center = Offset(9.2f, 16f), style = ink)
        }
        DiariGlassGlyph.Close -> {
            line(6.5f, 6.5f, 17.5f, 17.5f)
            line(6.5f, 17.5f, 17.5f, 6.5f)
        }
        DiariGlassGlyph.Microphone -> {
            drawRoundRect(
                color, topLeft = Offset(8.8f, 3.2f), size = Size(6.4f, 12.6f),
                cornerRadius = CornerRadius(3.2f), style = ink,
            )
            drawPath(
                Path().apply {
                    moveTo(5.9f, 11.3f)
                    lineTo(5.9f, 12.6f)
                    cubicTo(5.9f, 16.5f, 8.5f, 18.3f, 12f, 18.3f)
                    cubicTo(15.5f, 18.3f, 18.1f, 16.5f, 18.1f, 12.6f)
                    lineTo(18.1f, 11.3f)
                }, color, style = ink,
            )
            line(12f, 18.3f, 12f, 21.2f)
            line(9.4f, 21.2f, 14.6f, 21.2f)
        }
        DiariGlassGlyph.Check -> path(5.5f, 12.7f, 9.9f, 17f, 18.5f, 7.3f)
        DiariGlassGlyph.ChevronLeft -> path(14.8f, 5.8f, 8.6f, 12f, 14.8f, 18.2f)
        DiariGlassGlyph.ChevronRight -> path(9.2f, 5.8f, 15.4f, 12f, 9.2f, 18.2f)
        DiariGlassGlyph.Calendar -> {
            drawRoundRect(
                color, topLeft = Offset(4.2f, 5.5f), size = Size(15.6f, 14.6f),
                cornerRadius = CornerRadius(2.4f), style = ink,
            )
            line(8.3f, 3.8f, 8.3f, 7.1f)
            line(15.7f, 3.8f, 15.7f, 7.1f)
            line(4.5f, 9.3f, 19.5f, 9.3f)
            drawCircle(color, 1.1f, Offset(12f, 14.7f))
        }
        DiariGlassGlyph.List -> for (y in listOf(6.6f, 12f, 17.4f)) {
            drawCircle(color, 1.1f, Offset(5.2f, y))
            line(9.2f, y, 19.6f, y)
        }
        DiariGlassGlyph.Lock -> {
            drawRoundRect(
                color, topLeft = Offset(5.6f, 10.6f), size = Size(12.8f, 9.2f),
                cornerRadius = CornerRadius(2.6f), style = ink,
            )
            drawPath(
                Path().apply {
                    moveTo(8.4f, 10.6f)
                    lineTo(8.4f, 8f)
                    cubicTo(8.4f, 3.2f, 15.6f, 3.2f, 15.6f, 8f)
                    lineTo(15.6f, 10.6f)
                }, color, style = ink,
            )
        }
        DiariGlassGlyph.Redo -> {
            drawArc(
                color, startAngle = -20f, sweepAngle = -290f, useCenter = false,
                topLeft = Offset(5.2f, 5.2f), size = Size(13.6f, 13.6f), style = ink,
            )
            path(19.2f, 5.4f, 18.5f, 9.9f, 14f, 9.3f)
        }
        DiariGlassGlyph.Pin -> {
            line(8f, 4f, 16f, 4f)
            path(9.6f, 4f, 9.6f, 9.6f, 6.6f, 14f, 17.4f, 14f, 14.4f, 9.6f, 14.4f, 4f)
            line(12f, 14f, 12f, 20.4f)
        }
        DiariGlassGlyph.People -> {
            fun shoulders(from: Float, to: Float, top: Float) = drawPath(
                Path().apply {
                    moveTo(from, 19f)
                    cubicTo(from, top, to, top, to, 19f)
                },
                color, style = ink,
            )
            drawCircle(color, radius = 3.3f, center = Offset(9f, 8f), style = ink)
            shoulders(3.2f, 14.8f, 11.6f)
            drawArc(
                color, startAngle = -100f, sweepAngle = 200f, useCenter = false,
                topLeft = Offset(12.6f, 5.2f), size = Size(5.6f, 5.6f), style = ink,
            )
            path(17.6f, 14.2f, 19.8f, 15.8f, 20.8f, 19f)
        }
        DiariGlassGlyph.Shuffle -> {
            path(4f, 7.5f, 7.6f, 7.5f, 15.4f, 16.5f, 20f, 16.5f)
            path(4f, 16.5f, 7.6f, 16.5f, 9.6f, 14.2f)
            path(13.4f, 9.8f, 15.4f, 7.5f, 20f, 7.5f)
            path(17.4f, 4.9f, 20f, 7.5f, 17.4f, 10.1f)
            path(17.4f, 13.9f, 20f, 16.5f, 17.4f, 19.1f)
        }
        DiariGlassGlyph.Stop -> drawRoundRect(
            color, topLeft = Offset(6.2f, 6.2f), size = Size(11.6f, 11.6f),
            cornerRadius = CornerRadius(2f),
        )
    }
}

package com.vinijnq.diari.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp

/** On or off. Only drawn: the whole line it sits on is what gets tapped. */
@Composable
fun Toggle(on: Boolean, modifier: Modifier = Modifier) {
    val colors = DiariTheme.colors
    val at by animateFloatAsState(if (on) 1f else 0f, spring(dampingRatio = 0.8f, stiffness = 700f))
    Spacer(
        modifier.size(42.dp, 24.dp).drawBehind {
            val line = 1.5.dp.toPx()
            val round = CornerRadius(size.height / 2)
            val part = at.coerceIn(0f, 1f)
            drawRoundRect(colors.text, alpha = part, cornerRadius = round)
            drawRoundRect(
                color = lerp(colors.hairline, colors.text, part),
                topLeft = Offset(line / 2, line / 2),
                size = Size(size.width - line, size.height - line),
                cornerRadius = round,
                style = Stroke(line),
            )
            val far = size.height / 2
            drawCircle(
                color = lerp(colors.hairline, colors.background, part),
                radius = 7.dp.toPx(),
                center = Offset(far + (size.width - 2 * far) * at, far),
            )
        },
    )
}

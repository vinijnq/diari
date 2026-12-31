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
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import kotlin.math.abs

/** On or off. Only drawn: the whole line it sits on is what gets tapped. */
@Composable
fun Toggle(on: Boolean, modifier: Modifier = Modifier) {
    val colors = DiariTheme.colors
    val at by animateFloatAsState(if (on) 1f else 0f, spring(dampingRatio = 0.75f, stiffness = 600f), label = "toggle")
    Spacer(
        modifier.size(54.dp, 32.dp).drawBehind {
            val part = at.coerceIn(0f, 1f)
            drawRoundRect(lerp(colors.hairline.copy(alpha = 0.55f), colors.text, part), cornerRadius = CornerRadius(size.height / 2))
            // The knob stretches a little on its way, like a drop.
            val far = 3.dp.toPx()
            val tall = size.height - 2 * far
            val wide = tall + 5.dp.toPx() * (1f - abs(2 * part - 1f))
            drawRoundRect(
                color = if (colors.dark) lerp(colors.text, colors.background, part) else colors.background,
                topLeft = Offset(far + (size.width - 2 * far - wide) * at, far),
                size = Size(wide, tall),
                cornerRadius = CornerRadius(tall / 2),
            )
        },
    )
}

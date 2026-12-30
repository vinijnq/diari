package com.vinijnq.diari.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role

/** Something to tap: it fades a little under the finger, with no ripple. */
@Composable
fun Modifier.tappable(label: String, onTap: () -> Unit): Modifier = tappable(label, null, null, onTap)

/** The same, for what also does something when held. */
@Composable
fun Modifier.tappable(label: String, holdLabel: String?, onHold: (() -> Unit)?, onTap: () -> Unit): Modifier {
    val touches = remember { MutableInteractionSource() }
    val pressed by touches.collectIsPressedAsState()
    val alpha by animateFloatAsState(if (pressed) 0.45f else 1f, spring(stiffness = if (pressed) 4000f else 600f))
    return graphicsLayer { this.alpha = alpha }
        .combinedClickable(
            touches,
            indication = null,
            onClickLabel = label,
            role = Role.Button,
            onLongClickLabel = holdLabel,
            onLongClick = onHold,
            onClick = onTap,
        )
}

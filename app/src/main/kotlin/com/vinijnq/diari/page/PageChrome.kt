package com.vinijnq.diari.page

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.vinijnq.diari.ui.glass.DiariGlassBackdrop
import com.vinijnq.diari.ui.glass.DiariGlassGlyph
import com.vinijnq.diari.ui.glass.GlassBar
import com.vinijnq.diari.ui.glass.GlassButton
import com.vinijnq.diari.ui.glass.GlassRhythm

/** What the bar covers of the page above the keyboard or the gestures of the phone. */
internal val PageBarRoom = GlassRhythm.control + GlassRhythm.lift + 14.dp

/**
 * What can be done on a page. There is one bar for all the days: it stays still while they pass under it. At the left
 * is the way to the other days, and at the right only what makes sense on the day that is there now.
 */
@Composable
internal fun BoxScope.PageBar(
    backdrop: DiariGlassBackdrop,
    onDays: () -> Unit,
    onDictate: (() -> Unit)?,
    onFinish: (() -> Unit)?,
    onToday: (() -> Unit)?,
    onAnother: (() -> Unit)? = null,
) = GlassBar {
    // Letters this big leave no room for words next to the icons.
    val words = LocalDensity.current.fontScale <= 1.3f
    GlassButton(backdrop, DiariGlassGlyph.List, "Ver os dias", onDays)
    Spacer(Modifier.weight(1f))
    Coming(onDictate) { GlassButton(backdrop, DiariGlassGlyph.Microphone, "Ditar no celular", it) }
    Coming(onFinish) {
        GlassButton(backdrop, DiariGlassGlyph.Check, "Terminar o dia", it, word = "Terminar".takeIf { words })
    }
    Coming(onAnother) {
        GlassButton(backdrop, DiariGlassGlyph.Shuffle, "Outro dia", it, word = "Outro".takeIf { words })
    }
    Coming(onToday) {
        GlassButton(backdrop, DiariGlassGlyph.ChevronRight, "Voltar para hoje", it, word = "Hoje".takeIf { words })
    }
}

/** Shows [content] while there is something to do, and keeps the last thing it did while it goes away. */
@Composable
private fun Coming(action: (() -> Unit)?, content: @Composable (() -> Unit) -> Unit) {
    AnimatedVisibility(
        visible = action != null,
        enter = fadeIn(spring(stiffness = 500f)) + scaleIn(spring(0.75f, 500f), initialScale = 0.7f) +
            expandHorizontally(spring(1f, 500f), Alignment.End, clip = false),
        exit = fadeOut(spring(stiffness = 1200f)) + scaleOut(spring(stiffness = 1200f), targetScale = 0.8f) +
            shrinkHorizontally(spring(1f, 500f), Alignment.End, clip = false),
    ) { content { action?.invoke() } }
}

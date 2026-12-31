package com.vinijnq.diari.ui.glass

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vinijnq.diari.ui.DiariTheme
import com.vinijnq.diari.ui.Rhythm
import com.vinijnq.diari.ui.rememberCuts
import com.vinijnq.diari.ui.rememberStyle

/**
 * A screen that is not a page of the diary: what there is to read goes under everything, from edge to edge, and the
 * controls float in the corners. The way back is always at the top left, and [bottom] is always near the thumb.
 *
 * [body] gets the room it has to leave free at both ends. With [sampled] false the glass is solid and sees nothing.
 */
@Composable
internal fun GlassScene(
    onBack: (() -> Unit)?,
    sampled: Boolean = true,
    actions: @Composable (DiariGlassBackdrop) -> Unit = {},
    bottom: (@Composable RowScope.(DiariGlassBackdrop) -> Unit)? = null,
    body: @Composable (PaddingValues) -> Unit,
) {
    val colors = DiariTheme.colors
    val backdrop = rememberDiariGlassBackdrop(sampled)
    val status = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val under = WindowInsets.ime.union(WindowInsets.navigationBars).asPaddingValues().calculateBottomPadding()
    val top = status + 8.dp + GlassRhythm.control
    val bar = if (bottom == null) 0.dp else GlassRhythm.control + GlassRhythm.lift
    Box(Modifier.fillMaxSize().background(colors.background)) {
        Box(
            Modifier.fillMaxSize().diariGlassSource(backdrop).background(colors.background),
            contentAlignment = Alignment.TopCenter,
        ) {
            body(PaddingValues(top = top + 12.dp, bottom = under + bar + 28.dp))
            Dissolve(top + 16.dp, fromTop = true)
            Dissolve(under + bar + 24.dp, fromTop = false)
        }
        Row(
            Modifier.align(Alignment.TopCenter).widthIn(max = Rhythm.column).fillMaxWidth()
                .padding(start = GlassRhythm.side, end = GlassRhythm.side, top = status + 8.dp),
        ) {
            if (onBack != null) GlassButton(backdrop, DiariGlassGlyph.Back, "Voltar", onBack)
            Spacer(Modifier.weight(1f))
            Row(horizontalArrangement = Arrangement.spacedBy(GlassRhythm.gap)) { actions(backdrop) }
        }
        if (bottom != null) GlassBar { bottom(backdrop) }
    }
}

/** The bar at the bottom of any screen. It rides on the keyboard, and it is not a surface: only what is on it is. */
@Composable
internal fun BoxScope.GlassBar(content: @Composable RowScope.() -> Unit) = Row(
    Modifier
        .align(Alignment.BottomCenter)
        .windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars).only(WindowInsetsSides.Bottom))
        .widthIn(max = Rhythm.column)
        .fillMaxWidth()
        .padding(start = GlassRhythm.side, end = GlassRhythm.side, bottom = GlassRhythm.lift),
    horizontalArrangement = Arrangement.spacedBy(GlassRhythm.gap),
    verticalAlignment = Alignment.CenterVertically,
    content = content,
)

/** What scrolls goes out into the paper before it reaches the edge, and never runs into the clock or cuts under glass. */
@Composable
internal fun BoxScope.Dissolve(height: Dp, fromTop: Boolean) {
    val paper = DiariTheme.colors.background
    Spacer(
        Modifier
            .align(if (fromTop) Alignment.TopCenter else Alignment.BottomCenter)
            .fillMaxWidth()
            .height(height)
            .drawBehind {
                val steps = arrayOf(
                    // Gone past the glass, but still there behind it: with nothing to see through, glass is only a white pill.
                    0f to paper, 0.32f to paper.copy(alpha = 0.97f), 0.6f to paper.copy(alpha = 0.4f), 1f to paper.copy(alpha = 0f),
                )
                drawRect(
                    Brush.verticalGradient(
                        *steps,
                        startY = if (fromTop) 0f else size.height,
                        endY = if (fromTop) size.height else 0f,
                    ),
                )
            },
    )
}

/** The name of a screen. It belongs to the paper and scrolls away with it. */
@Composable
internal fun SceneTitle(text: String, modifier: Modifier = Modifier) = BasicText(
    text,
    modifier.semantics { heading() },
    style = rememberStyle(rememberCuts().title, 42.sp).copy(color = DiariTheme.colors.text),
)

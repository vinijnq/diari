package com.vinijnq.diari.ui.glass

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vinijnq.diari.ui.DiariTheme
import com.vinijnq.diari.ui.Field
import com.vinijnq.diari.ui.rememberCuts
import com.vinijnq.diari.ui.rememberStyle
import com.vinijnq.diari.ui.tappable

/** Measures of everything that floats, so that every screen has it in the same places. */
object GlassRhythm {
    /** A control, and the bar it stands in. */
    val control = 52.dp

    /** From the side of the screen to the glass, and between one piece of it and the next. */
    val side = 16.dp
    val gap = 10.dp

    /** From the glass to the keyboard, or to where the phone's own gestures begin. */
    val lift = 10.dp
}

/** One thing to do, floating: a circle with its icon, or a capsule when it has a [word] too. */
@Composable
internal fun GlassButton(
    backdrop: DiariGlassBackdrop?,
    glyph: DiariGlassGlyph?,
    label: String,
    onTap: () -> Unit,
    modifier: Modifier = Modifier,
    word: String? = null,
) {
    val touches = remember { MutableInteractionSource() }
    Row(
        modifier
            .diariGlass(backdrop, CircleShape, interactionSource = touches)
            .semantics { contentDescription = label }
            .clickable(touches, indication = null, role = Role.Button, onClickLabel = label, onClick = onTap)
            .widthIn(min = GlassRhythm.control)
            .heightIn(min = GlassRhythm.control)
            .padding(horizontal = if (word == null) 0.dp else 20.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (glyph != null) DiariGlassIcon(glyph)
        if (word != null) BasicText(
            word,
            Modifier.clearAndSetSemantics {},
            style = rememberStyle(rememberCuts().weekday, 22.sp).copy(color = DiariTheme.colors.text),
            maxLines = 1,
        )
    }
}

/** Where to type what to look for. It lives at the bottom, next to the thumb and to the keyboard. */
@Composable
internal fun GlassSearch(
    state: TextFieldState,
    backdrop: DiariGlassBackdrop?,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier.diariGlass(backdrop, CircleShape).heightIn(min = GlassRhythm.control).padding(start = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DiariGlassIcon(DiariGlassGlyph.Search, color = DiariTheme.colors.soft)
        Field(
            state, "Procurar", rememberStyle(rememberCuts().listLine, 26.sp),
            Modifier.weight(1f).padding(horizontal = 12.dp, vertical = 12.dp),
        )
        if (state.text.isNotEmpty()) IconTap(DiariGlassGlyph.Close, "Limpar busca", onTap = { state.clearText() })
    }
}

/** An icon with nothing around it, for what already stands on a pane or on the page. */
@Composable
internal fun IconTap(glyph: DiariGlassGlyph, label: String, modifier: Modifier = Modifier, onTap: () -> Unit) {
    Row(
        modifier.semantics { contentDescription = label }.tappable(label, onTap)
            .widthIn(min = 48.dp).heightIn(min = 48.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) { DiariGlassIcon(glyph) }
}

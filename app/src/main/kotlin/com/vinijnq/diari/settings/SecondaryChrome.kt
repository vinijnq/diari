package com.vinijnq.diari.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vinijnq.diari.ui.DiariTheme
import com.vinijnq.diari.ui.Field
import com.vinijnq.diari.ui.Rhythm
import com.vinijnq.diari.ui.glass.DiariGlassBackdrop
import com.vinijnq.diari.ui.glass.DiariGlassGlyph
import com.vinijnq.diari.ui.glass.DiariGlassIcon
import com.vinijnq.diari.ui.glass.diariGlass
import com.vinijnq.diari.ui.glass.diariGlassSource
import com.vinijnq.diari.ui.glass.rememberDiariGlassBackdrop
import com.vinijnq.diari.ui.rememberCuts
import com.vinijnq.diari.ui.rememberStyle
import com.vinijnq.diari.ui.tappable

/** Only the scrolling body is sampled. The dock and all editable search controls are siblings above it.
 * The secure-key page passes sampleBody=false; no text field or key is ever captured by its header. */
@Composable
internal fun SecondaryScene(
    headerEstimate: Dp,
    sampleBody: Boolean = true,
    header: @Composable (DiariGlassBackdrop?) -> Unit,
    body: @Composable (Dp) -> Unit,
) {
    val backdrop = rememberDiariGlassBackdrop(enabled = sampleBody)
    val source = if (sampleBody) backdrop else null
    val status = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val density = LocalDensity.current
    var headerHeight by remember { mutableIntStateOf(0) }
    val top = if (headerHeight == 0) status + headerEstimate else with(density) { headerHeight.toDp() }
    Box(Modifier.fillMaxSize().background(DiariTheme.colors.background).imePadding(), contentAlignment = Alignment.TopCenter) {
        Box(
            Modifier.fillMaxSize().then(if (source != null) Modifier.diariGlassSource(source) else Modifier),
            contentAlignment = Alignment.TopCenter,
        ) { body(top) }
        Column(
            Modifier.onSizeChanged { headerHeight = it.height }
                .widthIn(max = Rhythm.column).fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = status + 10.dp, bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) { header(source) }
    }
}

@Composable
internal fun SecondaryBar(
    title: String,
    backdrop: DiariGlassBackdrop?,
    onBack: (() -> Unit)?,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val colors = DiariTheme.colors
    val cuts = rememberCuts()
    Row(
        Modifier.fillMaxWidth().diariGlass(backdrop, RoundedCornerShape(30.dp))
            .heightIn(min = 52.dp).padding(horizontal = 6.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) SecondaryIcon(DiariGlassGlyph.Back, "Voltar", onBack)
        BasicText(
            title, Modifier.weight(1f).padding(horizontal = 12.dp, vertical = 8.dp).semantics { heading() },
            style = rememberStyle(cuts.weekday.copy(size = 19, optical = 19, weight = cuts.day.weight), 26.sp).copy(color = colors.glassContent),
            overflow = TextOverflow.Ellipsis,
        )
        actions()
    }
}

@Composable
internal fun SecondaryIcon(glyph: DiariGlassGlyph, label: String, onClick: () -> Unit) {
    Box(
        Modifier.size(48.dp).semantics { contentDescription = label }.tappable(label, onClick),
        contentAlignment = Alignment.Center,
    ) { DiariGlassIcon(glyph) }
}

@Composable
internal fun SecondarySearch(
    state: TextFieldState,
    backdrop: DiariGlassBackdrop?,
    fieldModifier: Modifier = Modifier,
) {
    Row(
        Modifier.fillMaxWidth().diariGlass(backdrop, RoundedCornerShape(28.dp))
            .heightIn(min = 50.dp).padding(start = 16.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DiariGlassIcon(DiariGlassGlyph.Search, Modifier.size(20.dp), color = DiariTheme.colors.glassContent)
        Field(
            state, "Procurar", rememberStyle(rememberCuts().listLine.copy(size = 18, optical = 18), 26.sp),
            Modifier.weight(1f).then(fieldModifier).padding(horizontal = 10.dp, vertical = 12.dp),
            hintColor = DiariTheme.colors.glassContent,
        )
        if (state.text.isNotEmpty()) SecondaryIcon(DiariGlassGlyph.Close, "Limpar busca") { state.clearText() }
    }
}

@Composable
internal fun SecondaryRule(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().heightIn(min = 1.dp).background(DiariTheme.colors.hairline.copy(alpha = 0.48f)))
}

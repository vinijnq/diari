package com.vinijnq.diari.ui.glass

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vinijnq.diari.ui.DiariTheme
import com.vinijnq.diari.ui.rememberCuts
import com.vinijnq.diari.ui.rememberStyle
import kotlin.math.roundToInt

@Stable
internal class SheetHost {
    var open by mutableStateOf<OpenSheet?>(null)
}

@Stable
internal class OpenSheet(val name: String) {
    var content by mutableStateOf<@Composable ColumnScope.() -> Unit>({})
    var onDismiss by mutableStateOf({})
    var dismissOutside by mutableStateOf(true)
}

private val LocalSheetHost = staticCompositionLocalOf<SheetHost?> { null }

/**
 * A question or a task that has to be dealt with before anything else. It comes up from the bottom of the
 * [SheetStage] it is in, and goes back down by itself when it leaves the composition.
 *
 * It is drawn in the same window as the page, which is why its glass is real: a dialog could not see behind itself.
 */
@Composable
internal fun GlassSheet(
    name: String,
    onDismiss: () -> Unit,
    dismissOutside: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    val host = checkNotNull(LocalSheetHost.current) { "A sheet needs a SheetStage around it" }
    val sheet = remember { OpenSheet(name) }
    sheet.content = content
    sheet.onDismiss = onDismiss
    sheet.dismissOutside = dismissOutside
    DisposableEffect(host, sheet) {
        host.open = sheet
        onDispose { if (host.open === sheet) host.open = null }
    }
}

/** Everything a sheet can cover. */
@Composable
internal fun SheetStage(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val host = remember { SheetHost() }
    val backdrop = rememberDiariGlassBackdrop()
    // Stays a moment longer than the sheet that was asked for, on its way down.
    var shown by remember { mutableStateOf<OpenSheet?>(null) }
    val up = remember { Animatable(0f) }
    LaunchedEffect(host.open) {
        val next = host.open
        if (next != null) {
            shown = next
            up.animateTo(1f, spring(dampingRatio = 0.84f, stiffness = 340f))
        } else if (shown != null) {
            up.animateTo(0f, spring(dampingRatio = 1f, stiffness = 700f))
            shown = null
        }
    }
    Box(modifier.fillMaxSize()) {
        // Only looked at while there is a sheet to look through.
        Box(Modifier.fillMaxSize().then(if (shown != null) Modifier.diariGlassSource(backdrop) else Modifier)) {
            CompositionLocalProvider(LocalSheetHost provides host, content = content)
        }
        shown?.let { sheet -> key(sheet) { Raised(sheet, backdrop, leaving = host.open !== sheet) { up.value } } }
    }
}

@Composable
private fun Raised(sheet: OpenSheet, backdrop: DiariGlassBackdrop, leaving: Boolean, up: () -> Float) {
    val dark = DiariTheme.colors.dark
    var height by remember { mutableStateOf(0) }
    BackHandler(enabled = !leaving) { sheet.onDismiss() }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        // Covers the whole page, for the finger and for the screen reader too.
        Spacer(
            Modifier.fillMaxSize()
                .graphicsLayer { alpha = up().coerceIn(0f, 1f) }
                .background(Color.Black.copy(alpha = if (dark) 0.5f else 0.18f))
                .clickable(
                    remember { MutableInteractionSource() }, indication = null,
                    onClickLabel = if (sheet.dismissOutside) "Fechar" else null,
                ) { if (sheet.dismissOutside && !leaving) sheet.onDismiss() },
        )
        Column(
            Modifier
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars))
                .padding(start = 10.dp, end = 10.dp, top = 24.dp, bottom = 10.dp)
                .widthIn(max = 480.dp)
                .fillMaxWidth()
                .onSizeChanged { height = it.height }
                // Before it was measured there is nowhere to come from yet.
                .graphicsLayer { alpha = if (height == 0) 0f else 1f }
                .offset { IntOffset(0, ((1f - up()) * (height + 80.dp.toPx())).roundToInt()) }
                .diariGlass(backdrop, RoundedCornerShape(34.dp), Pane.Panel)
                .semantics { paneTitle = sheet.name; isTraversalGroup = true }
                .pointerInput(leaving) {
                    // Only by being here it keeps touches from the page behind. Going down it takes no more orders either.
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            if (leaving) event.changes.forEach { it.consume() }
                        }
                    }
                }
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            content = sheet.content,
        )
    }
}

/** What a sheet is about, and below it, if needed, what it means. */
@Composable
internal fun SheetWords(title: String, about: String? = null) {
    val colors = DiariTheme.colors
    val cuts = rememberCuts()
    Column(Modifier.padding(horizontal = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        BasicText(
            title, Modifier.semantics { heading() },
            style = rememberStyle(cuts.day.copy(size = 23, optical = 23), 29.sp).copy(color = colors.text),
        )
        if (about != null) BasicText(about, style = rememberStyle(cuts.month, 22.sp).copy(color = colors.soft))
    }
}

package com.vinijnq.diari.page

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.systemGestures
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vinijnq.diari.ui.DiariTheme
import com.vinijnq.diari.ui.glass.diariGlassSource
import com.vinijnq.diari.ui.glass.rememberDiariGlassBackdrop
import com.vinijnq.diari.ui.Rhythm
import com.vinijnq.diari.ui.rememberCuts
import com.vinijnq.diari.ui.rememberStyle
import kotlin.math.roundToInt

/** What the end of a page can do. */
enum class PageEnd {
    /** Nothing written yet, so there is nothing to finish. */
    Empty,

    /** Pulling the page up draws the line and finishes the day. */
    Open,

    /** The day is finished: the line stays as a short mark. */
    Closed,
}

/**
 * A page: scrolls, gives way at both ends, follows the caret and ends with a line.
 *
 * [header] and [content] move together, and [content] gets how far the pull is, from 0 to 1. [below] goes under the
 * mark that closes the day.
 */
@Composable
fun PageFrame(
    end: PageEnd,
    onFinish: () -> Unit,
    onTapBelow: () -> Unit,
    modifier: Modifier = Modifier,
    scroll: ScrollState,
    header: @Composable () -> Unit,
    below: @Composable () -> Unit = {},
    actions: PageActions? = null,
    content: @Composable (pulled: () -> Float) -> Unit,
) {
    val colors = DiariTheme.colors
    val density = LocalDensity.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val statusBar = WindowInsets.statusBars.getTop(density)
    val gestureZone = WindowInsets.systemGestures.getBottom(density)
    val ime = WindowInsets.ime.getBottom(density)
    val statusGap = with(density) { statusBar.toDp() }
    val navigationGap = with(density) { WindowInsets.navigationBars.getBottom(density).toDp() }
    val hasChrome = actions != null
    val topSpace = if (hasChrome) statusGap + PageGlassTopGap + PageGlassTop else 0.dp
    val bottomSpace = if (hasChrome) PageGlassBottom + PageGlassBottomGap + 10.dp else 0.dp
    val backdrop = rememberDiariGlassBackdrop(enabled = actions?.glassEnabled == true)

    // Reserve real room for the floating controls, including while the keyboard animates.
    val follow = remember(density, hasChrome) {
        with(density) {
            Follow(
                scroll,
                scope,
                above = maxOf(96.dp, topSpace + 12.dp).toPx(),
                below = maxOf(64.dp, bottomSpace + navigationGap + 8.dp).toPx(),
            )
        }
    }
    val currentEnd by rememberUpdatedState(end)
    val currentFinish by rememberUpdatedState(onFinish)
    val currentZone by rememberUpdatedState(if (ime > 0) 0 else gestureZone)
    val pull = remember(density, follow) {
        with(density) {
            val tail = TAIL.toPx()
            PullState(
                rubber = Rubber(reach = 150.dp.toPx()),
                scope = scope,
                view = view,
                canStart = { y ->
                    currentEnd == PageEnd.Open &&
                        scroll.maxValue - scroll.value <= tail &&
                        y < follow.window - currentZone
                },
                onFinish = { currentFinish() },
            )
        }
    }

    Box(
        modifier
            .fillMaxSize()
            .background(colors.background)
            .semantics {
                if (end == PageEnd.Open) {
                    customActions = listOf(CustomAccessibilityAction("Terminar o dia") { onFinish(); true })
                }
            },
    ) {
        Box(Modifier.fillMaxSize().imePadding()) {
            // Only the paper is the backdrop. The glass bars below are siblings, never captured
            // into themselves or duplicated in the accessibility tree.
            Box(
                Modifier
                    .fillMaxSize()
                    .then(if (hasChrome) Modifier.diariGlassSource(backdrop) else Modifier)
                    .background(colors.background)
                    .onSizeChanged { follow.windowChanged(it.height) }
                    .pointerInput(pull) { with(pull) { watchTouches() } }
                    .nestedScroll(pull),
                contentAlignment = Alignment.TopCenter,
            ) {
                Column(
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(scroll, overscrollEffect = null)
                        .onPlaced { follow.content = it }
                        .pointerInput(Unit) { detectTapGestures { onTapBelow() } }
                        .graphicsLayer { translationY = -pull.page },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Spacer(Modifier.height(topSpace))
                    Column(
                        Modifier
                            .widthIn(max = Rhythm.column)
                            .fillMaxWidth()
                            // The lines close up a hair under the pull, like paper that gives before it moves.
                            .graphicsLayer {
                                scaleY = 1f - 0.014f * pull.drawn
                                transformOrigin = TransformOrigin(0.5f, 0f)
                            },
                    ) {
                        header()
                        CompositionLocalProvider(LocalFollow provides follow) {
                            content { pull.drawn }
                        }
                    }
                    EndLine(end, { pull.drawn }, Modifier.widthIn(max = Rhythm.column).fillMaxWidth(), below)
                    Spacer(Modifier.height((if (ime > 0) 0.dp else navigationGap) + bottomSpace))
                }
                // Keep the platform's status icons readable as pages slide behind them.
                Box(Modifier.align(Alignment.TopCenter)) { Fade(statusGap + 6.dp, colors.background) }
            }
            if (actions != null) {
                PageTopBar(
                    backdrop, actions,
                    Modifier.align(Alignment.TopCenter)
                        .widthIn(max = Rhythm.column)
                        .fillMaxWidth()
                        .padding(start = PageGlassInset, end = PageGlassInset, top = statusGap + PageGlassTopGap),
                )
                PageBottomBar(
                    backdrop, actions, end, onFinish,
                    Modifier.align(Alignment.BottomCenter)
                        .widthIn(max = Rhythm.column)
                        .fillMaxWidth()
                        .padding(
                            start = PageGlassInset, end = PageGlassInset,
                            bottom = (if (ime > 0) 0.dp else navigationGap) + PageGlassBottomGap,
                        ),
                )
            }
        }
    }
}

/** From the last line of the text to the end of the page. Also how close to the end a finger has to start to pull it. */
private val TAIL = 132.dp

/**
 * The line that closes a day, as at the end of a chapter. It follows the finger, and once the day is
 * finished it draws in and stays as a short mark.
 */
@Composable
private fun EndLine(end: PageEnd, drawn: () -> Float, modifier: Modifier, below: @Composable () -> Unit) {
    val colors = DiariTheme.colors
    val measurer = rememberTextMeasurer()
    val hint = rememberStyle(rememberCuts().hint)
    // 0 no line of its own, 1 the short mark. Above 1 it still comes in from the whole width.
    val mark = remember { Animatable(if (end == PageEnd.Closed) 1f else 0f) }
    var width by remember { mutableIntStateOf(0) }

    LaunchedEffect(end) {
        when {
            end == PageEnd.Closed && mark.targetValue == 0f -> {
                mark.snapTo(2f)
                mark.animateTo(1f, spring(Spring.DampingRatioNoBouncy, 120f))
            }
            end != PageEnd.Closed && mark.targetValue != 0f ->
                mark.animateTo(0f, spring(Spring.DampingRatioNoBouncy, 500f))
        }
    }

    Box(
        modifier
            .heightIn(min = TAIL - with(LocalDensity.current) { Rhythm.room.sp.toDp() })
            .onSizeChanged { width = it.width }
            .drawBehind {
                val left = Rhythm.margin.toPx()
                val whole = width - 2 * left
                val short = 28.dp.toPx()
                // The text leaves room under its last line, and this belongs right under the words.
                val y = 34.dp.toPx() - Rhythm.room.sp.toPx()
                val thick = 1.5.dp.toPx()
                val pulled = drawn()
                // The day was closed just now and the line is still where the finger left it.
                val own = if (end == PageEnd.Closed && mark.targetValue == 0f) 2f else mark.value
                val length = when {
                    pulled > 0f -> whole * pulled
                    own > 1f -> short + (whole - short) * (own - 1f)
                    else -> short * own
                }
                if (length <= 0f) return@drawBehind
                drawRoundRect(
                    color = if (pulled > 0f) colors.text else lerp(colors.hairline, colors.text, (own - 1f).coerceIn(0f, 1f)),
                    topLeft = Offset(left, y),
                    size = Size(length, thick),
                    cornerRadius = CornerRadius(thick / 2),
                )
                val ready = ((pulled - 0.9f) / 0.1f).coerceIn(0f, 1f)
                if (ready > 0f) {
                    drawText(
                        textMeasurer = measurer,
                        text = "Solta pra terminar",
                        topLeft = Offset(left, y + 14.dp.toPx() + (1 - ready) * 4.dp.toPx()),
                        style = hint.copy(color = colors.soft.copy(alpha = ready)),
                    )
                }
            },
    ) {
        below()
    }
}

/** Text goes out softly under the clock and the battery instead of running into them. */
@Composable
private fun Fade(height: Dp, color: Color) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(height)
            .drawBehind {
                drawRect(Brush.verticalGradient(0f to color, 0.62f to color.copy(alpha = 0.92f), 1f to color.copy(alpha = 0f)))
            },
    )
}

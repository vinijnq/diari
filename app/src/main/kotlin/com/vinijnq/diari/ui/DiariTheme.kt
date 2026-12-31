package com.vinijnq.diari.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** Colors of our own UI kit. [ai] and [aiWash] belong to the AI alone: nothing else in the app is green. */
@Immutable
data class DiariColors(
    val background: Color,
    val text: Color,
    val soft: Color,
    val hairline: Color,
    val selection: Color,
    val ai: Color,
    val aiWash: Color,
    val dark: Boolean,
) {
    /** Opaque base when a safe backdrop is unavailable. Paper and the AI's green stay unchanged. */
    val glassSurface: Color get() = if (dark) Color(0xFF232325) else Color(0xFFF6F5F2)
    val glassContent: Color get() = text
    val glassOutline: Color get() = if (dark) Color(0xFF49494D) else Color(0xFFD4D2CF)
}

private val LightColors = DiariColors(
    background = Color(0xFFFCFCFB),
    text = Color(0xFF18181A),
    soft = Color(0xFF75757A),
    hairline = Color(0xFFB9B9BC),
    selection = Color(0x2418181A),
    ai = Color(0xFF1C603C),
    aiWash = Color(0xFFDEECE0),
    dark = false,
)

private val DarkColors = DiariColors(
    background = Color(0xFF121213),
    text = Color(0xFFE6E5E1),
    soft = Color(0xFF96959A),
    hairline = Color(0xFF5A5A5E),
    selection = Color(0x33E6E5E1),
    ai = Color(0xFF8CCBA3),
    aiWash = Color(0xFF1E3528),
    dark = true,
)

private val LocalDiariColors = staticCompositionLocalOf { LightColors }

@Composable
fun DiariTheme(
    dark: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colors = if (dark) DarkColors else LightColors
    CompositionLocalProvider(
        LocalDiariColors provides colors,
        LocalTextSelectionColors provides TextSelectionColors(colors.text, colors.selection),
        content = content,
    )
}

object DiariTheme {
    val colors: DiariColors
        @Composable @ReadOnlyComposable
        get() = LocalDiariColors.current
}

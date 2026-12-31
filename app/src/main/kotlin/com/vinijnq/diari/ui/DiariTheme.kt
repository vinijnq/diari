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

/** Colors of our own UI kit. [ai] and [aiWash] belong to the AI alone: nothing else is green. */
@Immutable
data class DiariColors(
    val background: Color,
    /** A sheet of paper lying on the page: groups in the settings, chips, fields. */
    val surface: Color,
    val text: Color,
    val soft: Color,
    val hairline: Color,
    val selection: Color,
    /** What cannot be undone, and the light of a running microphone. */
    val danger: Color,
    val ai: Color,
    val aiWash: Color,
    /** What the glass is made of where nothing may be sampled behind it. */
    val glass: Color,
    val dark: Boolean,
)

private val LightColors = DiariColors(
    background = Color(0xFFFCFCFB),
    surface = Color(0xFFF2F2F0),
    text = Color(0xFF18181A),
    soft = Color(0xFF6C6C71),
    hairline = Color(0xFFB9B9BC),
    selection = Color(0x2418181A),
    danger = Color(0xFFB3261E),
    ai = Color(0xFF1C603C),
    aiWash = Color(0xFFDEECE0),
    glass = Color(0xFFFFFFFF),
    dark = false,
)

private val DarkColors = DiariColors(
    background = Color(0xFF121213),
    surface = Color(0xFF1D1D1F),
    text = Color(0xFFE6E5E1),
    soft = Color(0xFF9C9BA0),
    hairline = Color(0xFF5A5A5E),
    selection = Color(0x33E6E5E1),
    danger = Color(0xFFFF9A8F),
    ai = Color(0xFF8CCBA3),
    aiWash = Color(0xFF1E3528),
    glass = Color(0xFF2C2C2F),
    dark = true,
)

internal fun diariColors(dark: Boolean): DiariColors = if (dark) DarkColors else LightColors

private val LocalDiariColors = staticCompositionLocalOf { LightColors }

@Composable
fun DiariTheme(
    dark: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colors = diariColors(dark)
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

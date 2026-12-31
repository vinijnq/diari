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

/** Colors of our own UI kit. [ai] and [aiWash] belong to the AI alone: nothing else uses the amber accent. */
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
    /** Opaque base when a safe backdrop is unavailable. The pane stays in the paper and ink palette. */
    val glassSurface: Color get() = if (dark) Color(0xFF2D2621) else Color(0xFFF7EDDF)
    val glassContent: Color get() = text
    val glassOutline: Color get() = if (dark) Color(0xFF59483A) else Color(0xFFC8B69F)
}

private val LightColors = DiariColors(
    background = Color(0xFFF5EBDD),
    text = Color(0xFF302219),
    soft = Color(0xFF6D5746),
    hairline = Color(0xFFB9A894),
    selection = Color(0x24302219),
    ai = Color(0xFF875316),
    aiWash = Color(0xFFEAD6BB),
    dark = false,
)

private val DarkColors = DiariColors(
    background = Color(0xFF211C19),
    text = Color(0xFFF1E6D8),
    soft = Color(0xFFB8A89B),
    hairline = Color(0xFF68574A),
    selection = Color(0x33F1E6D8),
    ai = Color(0xFFE6AC62),
    aiWash = Color(0xFF4C3522),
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

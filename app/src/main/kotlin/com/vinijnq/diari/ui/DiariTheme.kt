package com.vinijnq.diari.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** Colors of our own UI kit. Black and white are placeholders until the look is decided. */
@Immutable
data class DiariColors(
    val background: Color,
    val text: Color,
)

private val LightColors = DiariColors(background = Color.White, text = Color.Black)
private val DarkColors = DiariColors(background = Color.Black, text = Color.White)

private val LocalDiariColors = staticCompositionLocalOf { LightColors }

@Composable
fun DiariTheme(
    dark: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(
        LocalDiariColors provides if (dark) DarkColors else LightColors,
        content = content,
    )
}

object DiariTheme {
    val colors: DiariColors
        @Composable @ReadOnlyComposable
        get() = LocalDiariColors.current
}

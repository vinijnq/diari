package com.vinijnq.diari.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.BasicSecureTextField
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType

/** One line to type on, with nothing around it. [hint] waits there until the first letter. */
@Composable
fun Field(
    state: TextFieldState,
    hint: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
    hintColor: Color = Color.Unspecified,
    /** Words of his own and not something to look for. */
    writes: Boolean = false,
) {
    val colors = DiariTheme.colors
    BasicTextField(
        state = state,
        modifier = modifier.semantics { contentDescription = hint },
        textStyle = style.copy(color = colors.text),
        lineLimits = TextFieldLineLimits.SingleLine,
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.None,
            autoCorrectEnabled = writes,
            imeAction = if (writes) ImeAction.Done else ImeAction.Search,
        ),
        cursorBrush = SolidColor(colors.text),
        decorator = { inner -> Hinted(state, hint, style, inner, hintColor) },
    )
}

/** The same for a secret: never drawn, so no screenshot can have it, and the keyboard does not learn it. */
@Composable
fun SecretField(state: TextFieldState, hint: String, style: TextStyle, onDone: () -> Unit, modifier: Modifier = Modifier) {
    val colors = DiariTheme.colors
    BasicSecureTextField(
        state = state,
        modifier = modifier.semantics { contentDescription = hint },
        textStyle = style.copy(color = colors.text),
        keyboardOptions = KeyboardOptions(
            autoCorrectEnabled = false,
            keyboardType = KeyboardType.Password,
            imeAction = ImeAction.Done,
        ),
        onKeyboardAction = { onDone() },
        cursorBrush = SolidColor(colors.text),
        decorator = { inner -> Hinted(state, hint, style, inner) },
    )
}

@Composable
private fun Hinted(
    state: TextFieldState,
    hint: String,
    style: TextStyle,
    inner: @Composable () -> Unit,
    hintColor: Color = Color.Unspecified,
) {
    Box(Modifier.fillMaxWidth()) {
        if (state.text.isEmpty()) {
            BasicText(
                hint,
                style = style.copy(color = if (hintColor.isSpecified) hintColor else DiariTheme.colors.soft),
                maxLines = 1,
            )
        }
        inner()
    }
}

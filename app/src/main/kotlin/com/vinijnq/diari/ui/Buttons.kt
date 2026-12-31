package com.vinijnq.diari.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

enum class Tone {
    /** What this is all for. At most one at a time. */
    Ink,

    /** The other way out. */
    Quiet,

    /** Erases something for good. */
    Danger,

    /** Asks the AI for something. */
    Ai,
}

/** A big button, for sheets and for the one thing a screen is waiting for. */
@Composable
fun BigButton(text: String, modifier: Modifier = Modifier, tone: Tone = Tone.Ink, onTap: () -> Unit) =
    Capsule(text, modifier.heightIn(min = 52.dp), tone, onTap, side = 20)

/** Big buttons side by side, each with its part of the width, or one under the other when the letters are big. */
@Composable
fun Choices(content: @Composable (part: (Float) -> Modifier) -> Unit) {
    if (LocalDensity.current.fontScale > 1.3f) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { content { Modifier.fillMaxWidth() } }
    } else {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { content { Modifier.weight(it) } }
    }
}

/** A small one, for what can be done to the words next to it. The touch reaches past what is drawn. */
@Composable
fun Chip(text: String, modifier: Modifier = Modifier, tone: Tone = Tone.Quiet, onTap: () -> Unit) {
    Row(
        modifier.tappable(text, onTap).heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) { Face(text, Modifier.heightIn(min = 36.dp), tone, side = 14, small = true) }
}

@Composable
private fun Capsule(text: String, modifier: Modifier, tone: Tone, onTap: () -> Unit, side: Int) =
    Face(text, modifier.tappable(text, onTap), tone, side, small = false)

@Composable
private fun Face(text: String, modifier: Modifier, tone: Tone, side: Int, small: Boolean) {
    val colors = DiariTheme.colors
    val cuts = rememberCuts()
    val fill = when (tone) {
        Tone.Ink -> colors.text
        Tone.Quiet -> colors.text.copy(alpha = 0.08f)
        Tone.Danger -> if (colors.dark) Color(0xFFC2362B) else colors.danger
        Tone.Ai -> colors.aiWash
    }
    val word: Color = when (tone) {
        Tone.Ink -> colors.background
        Tone.Danger -> Color(0xFFFCFCFB)
        Tone.Quiet -> colors.text
        Tone.Ai -> colors.ai
    }
    Row(
        modifier.background(fill, CircleShape).padding(horizontal = side.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(
            text,
            style = rememberStyle(if (small) cuts.weekday.copy(size = 15, optical = 15) else cuts.weekday, 21.sp)
                .copy(color = word, textAlign = TextAlign.Center),
        )
    }
}

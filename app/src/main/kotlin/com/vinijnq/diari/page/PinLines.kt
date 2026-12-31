package com.vinijnq.diari.page

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vinijnq.diari.ai.Choice
import com.vinijnq.diari.ai.Pin
import com.vinijnq.diari.ai.Pins
import com.vinijnq.diari.ui.BigButton
import com.vinijnq.diari.ui.Chip
import com.vinijnq.diari.ui.Choices
import com.vinijnq.diari.ui.DiariTheme
import com.vinijnq.diari.ui.Rhythm
import com.vinijnq.diari.ui.Tone
import com.vinijnq.diari.ui.glass.DiariGlassGlyph
import com.vinijnq.diari.ui.glass.DiariGlassIcon
import com.vinijnq.diari.ui.glass.GlassSheet
import com.vinijnq.diari.ui.glass.SheetWords
import com.vinijnq.diari.ui.onDayFrom
import com.vinijnq.diari.ui.rememberCuts
import com.vinijnq.diari.ui.rememberStyle
import com.vinijnq.diari.ui.tappable
import com.vinijnq.diari.ui.weekdayFrom
import java.time.LocalDate

/**
 * Under the end of a day: what starts in it and what it ends. What was only offered asks, and what he wanted stays as
 * a line that leads to the other end. All the words in it are his.
 */
@Composable
fun PinLines(pins: Pins, date: LocalDate, today: LocalDate, onPin: (Pin) -> Unit) {
    val ends = pins.endingOn(date)
    val starts = pins.startingOn(date)
    Column(
        Modifier.fillMaxWidth().animateContentSize(spring(stiffness = 500f)).padding(horizontal = Rhythm.margin)
            .semantics { liveRegion = LiveRegionMode.Polite },
    ) {
        for ((pin, ending) in ends) key(pin.id) {
            if (ending.choice == Choice.Waiting) {
                PinRow(DiariGlassGlyph.Pin, DiariTheme.colors.ai) {
                    Quote(pin.quote)
                    About("Tu escreveu ${pin.date.onDayFrom(today)}. ${if (date == today) "Hoje" else "E aqui"}:")
                    Quote(ending.quote)
                    Answers("Concluir", "Ainda não") { yes -> pins.choose(date, ending, if (yes) Choice.Yes else Choice.No) }
                }
            } else {
                PinRow(DiariGlassGlyph.Check, onTap = { onPin(pin) }) {
                    Quote(pin.quote, soft = true)
                    About("Concluído aqui. Começou ${pin.date.onDayFrom(today)}.")
                }
            }
        }
        for (pin in starts) key(pin.id) {
            if (pin.choice == Choice.Waiting) {
                PinRow(DiariGlassGlyph.Pin, DiariTheme.colors.ai) {
                    Quote(pin.quote)
                    pin.due?.let { About(it.dueFrom(today)) }
                    Answers("Criar pin", "Não") { yes -> pins.choose(pin, if (yes) Choice.Yes else Choice.No) }
                }
            } else {
                val end = pins.endOf(pin)
                PinRow(if (end == null) DiariGlassGlyph.Pin else DiariGlassGlyph.Check, onTap = { onPin(pin) }) {
                    Quote(pin.quote, soft = true)
                    About(if (end != null) "Concluído ${end.first.onDayFrom(today)}." else pin.due?.dueFrom(today) ?: "Em aberto.")
                }
            }
        }
    }
}

/** On a page still blank: what was going to happen, did not get told, and may be where today begins. */
@Composable
fun UntoldPins(pins: List<Pin>, today: LocalDate, onPin: (Pin) -> Unit) = Column(Modifier.padding(horizontal = Rhythm.margin)) {
    for (pin in pins) key(pin.id) {
        PinRow(DiariGlassGlyph.Pin, DiariTheme.colors.ai, onTap = { onPin(pin) }) {
            Quote(pin.quote, soft = true)
            About("${pin.due?.dueFrom(today).orEmpty()} Como foi?")
        }
    }
}

/** A pin that is still open, for the list of days. [lead] is the column of the day numbers. */
@Composable
fun OpenPinLine(pin: Pin, today: LocalDate, modifier: Modifier, lead: Dp, onTap: () -> Unit) =
    PinRow(DiariGlassGlyph.Pin, modifier = modifier, lead = lead, onTap = onTap) {
        Quote(pin.quote)
        About(pin.due?.dueFrom(today) ?: "Desde ${pin.date.onDayFrom(today).removePrefix("no ").removePrefix("em ")}.")
    }

/** Both ends of one pin and what can be done to it. [onShow] opens a day where these words are. */
@Composable
fun PinSheet(pins: Pins, pin: Pin, today: LocalDate, onDismiss: () -> Unit, onShow: (LocalDate, String) -> Unit) {
    val end = pins.endOf(pin)
    GlassSheet("Pin", onDismiss) {
        val began = "Tu escreveu ${pin.date.onDayFrom(today)}."
        SheetWords(
            "“${pin.quote}”",
            when {
                end == null -> listOfNotNull(began, pin.due?.dueFrom(today)).joinToString(" ")
                end.second.quote.isEmpty() -> "$began Concluído ${end.first.onDayFrom(today)}."
                else -> "$began Concluído ${end.first.onDayFrom(today)}: “${end.second.quote}”"
            },
        )
        Choices { part ->
            BigButton(if (end == null) "Ver o dia" else "Ver o começo", part(1f), Tone.Quiet) { onShow(pin.date, pin.quote) }
            if (end == null) {
                BigButton("Concluir", part(1f)) { pins.end(pin); onDismiss() }
            } else if (end.second.quote.isNotEmpty()) {
                BigButton("Ver o fim", part(1f)) { onShow(end.first, end.second.quote) }
            }
        }
        FlowRow(Modifier.padding(horizontal = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (end != null) Chip("Reabrir") { pins.reopen(pin); onDismiss() }
            Chip("Tirar o pin") { pins.choose(pin, Choice.No); onDismiss() }
        }
    }
}

private fun LocalDate.dueFrom(today: LocalDate): String = when {
    this == today -> "É hoje."
    this == today.plusDays(1) -> "É amanhã."
    this == today.minusDays(1) -> "Era ontem."
    this > today -> "É ${weekdayFrom(today)}."
    else -> "Era ${weekdayFrom(today)}."
}

@Composable
private fun PinRow(
    glyph: DiariGlassGlyph,
    color: Color = DiariTheme.colors.soft,
    modifier: Modifier = Modifier,
    lead: Dp = 30.dp,
    onTap: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) = Row(
    modifier.then(if (onTap != null) Modifier.tappable("Abrir o pin", onTap) else Modifier)
        .fillMaxWidth().heightIn(min = 48.dp).padding(vertical = 10.dp),
) {
    Box(Modifier.width(lead).padding(top = 1.dp)) { DiariGlassIcon(glyph, Modifier.size(20.dp), color) }
    Column(Modifier.weight(1f), content = content)
}

@Composable
private fun Quote(words: String, soft: Boolean = false) = BasicText(
    "“$words”",
    style = rememberStyle(rememberCuts().question, Rhythm.questionLine)
        .copy(color = if (soft) DiariTheme.colors.soft else DiariTheme.colors.text),
    maxLines = 3,
    overflow = TextOverflow.Ellipsis,
)

@Composable
private fun About(words: String) = BasicText(
    words,
    Modifier.padding(vertical = 2.dp),
    style = rememberStyle(rememberCuts().month, 22.sp).copy(color = DiariTheme.colors.soft),
)

@Composable
private fun Answers(yes: String, no: String, onChoose: (Boolean) -> Unit) =
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Chip(yes, tone = Tone.Ai) { onChoose(true) }
        Chip(no) { onChoose(false) }
    }

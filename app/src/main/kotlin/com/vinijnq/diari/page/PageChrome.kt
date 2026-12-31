package com.vinijnq.diari.page

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.vinijnq.diari.ui.DiariTheme
import com.vinijnq.diari.ui.glass.DiariGlassBackdrop
import com.vinijnq.diari.ui.glass.DiariGlassGlyph
import com.vinijnq.diari.ui.glass.DiariGlassIcon
import com.vinijnq.diari.ui.glass.diariGlass
import com.vinijnq.diari.ui.monthName
import com.vinijnq.diari.ui.rememberCuts
import com.vinijnq.diari.ui.rememberStyle
import com.vinijnq.diari.voice.DictateButton
import java.time.LocalDate

/** Navigation and optional dictation for a particular page, not a second owner of diary state. */
data class PageActions(
    val date: LocalDate,
    val onDays: () -> Unit,
    val onCalendar: () -> Unit,
    val onSearch: () -> Unit,
    val onSettings: () -> Unit,
    val onToday: (() -> Unit)? = null,
    val onDictate: (() -> Unit)? = null,
    val glassEnabled: Boolean = true,
)

internal val PageGlassTop = 52.dp
internal val PageGlassBottom = 60.dp
internal val PageGlassInset = 16.dp
internal val PageGlassTopGap = 12.dp
internal val PageGlassBottomGap = 12.dp

/** The title recedes into the glass while the editorial date remains part of the paper. */
@Composable
internal fun PageTopBar(
    backdrop: DiariGlassBackdrop,
    actions: PageActions,
    modifier: Modifier = Modifier,
) {
    val colors = DiariTheme.colors
    val cuts = rememberCuts()
    val presses = remember { MutableInteractionSource() }
    // This is a wordmark; keep it fitting within the chrome at high font scale.
    val brandSize = (24 / LocalDensity.current.fontScale.coerceAtLeast(1f)).toInt().coerceAtLeast(12)
    val brandStyle = rememberStyle(cuts.day.copy(size = brandSize, optical = 24)).copy(
        color = colors.glassContent, fontStyle = FontStyle.Italic,
    )
    Row(
        modifier
            .fillMaxWidth()
            .height(PageGlassTop)
            .diariGlass(backdrop, interactionSource = presses)
            .padding(start = 16.dp, end = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.height(48.dp)
                .then(
                    if (actions.onToday == null) Modifier
                    else Modifier.chromeClick("Voltar para hoje", presses, actions.onToday)
                        .semantics { contentDescription = "Voltar para hoje" },
                )
                .padding(start = 4.dp, end = 12.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            BasicText("diari", style = brandStyle, maxLines = 1)
        }
        Spacer(Modifier.weight(1f))
        PageIcon(DiariGlassGlyph.More, "Ajustes", presses, actions.onSettings)
    }
}

@Composable
internal fun PageBottomBar(
    backdrop: DiariGlassBackdrop,
    actions: PageActions,
    end: PageEnd,
    onFinish: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = DiariTheme.colors
    val cuts = rememberCuts()
    val presses = remember { MutableInteractionSource() }
    val dateLabel = "${actions.date.dayOfMonth} de ${actions.date.monthName.take(3)}."
    val dateStyle = rememberStyle(cuts.weekday.copy(size = 14, optical = 14)).copy(color = colors.glassContent)
    val dateSize = rememberTextMeasurer().measure(AnnotatedString(dateLabel), style = dateStyle, maxLines = 1, softWrap = false).size
    val density = LocalDensity.current
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .height(PageGlassBottom)
            .diariGlass(backdrop, interactionSource = presses)
            .padding(horizontal = 5.dp),
        contentAlignment = Alignment.Center,
    ) {
        // Reserve three 48 dp actions, hairlines, and the calendar cell's padding/icons.
        // Use the measured label at the actual font scale: never draw a misleading chopped date.
        val showDate = with(density) {
            dateSize.width.toDp() + (3 * 48 + 3 + 12 + 20 + 6 + 4 + 13 + 4).dp <= maxWidth &&
                dateSize.height.toDp() <= 44.dp
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(
                if (showDate) Modifier else Modifier.weight(1f),
                contentAlignment = Alignment.Center,
            ) {
                if (actions.onDictate != null) {
                    // The capsule is the sole glass surface; this button is transparent inside it.
                    DictateButton(onTap = actions.onDictate, interactionSource = presses)
                } else {
                    PageIcon(DiariGlassGlyph.Microphone, "Ditado disponível no dia aberto", presses, null)
                }
            }
            PageRule()
            Row(
                Modifier.weight(1f)
                    .height(48.dp)
                    .chromeClick("Abrir calendário", presses, actions.onCalendar)
                    .semantics {
                        contentDescription = "Abrir calendário"
                        // TalkBack reads the complete date even when the capsule shows only the icon.
                        stateDescription = "${actions.date.dayOfMonth} de ${actions.date.monthName} de ${actions.date.year}"
                    }
                    .padding(horizontal = 6.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                DiariGlassIcon(DiariGlassGlyph.Calendar, Modifier.size(if (showDate) 20.dp else 24.dp))
                if (showDate) {
                    Spacer(Modifier.width(6.dp))
                    BasicText(
                        dateLabel,
                        style = dateStyle,
                        maxLines = 1,
                        overflow = TextOverflow.Clip,
                        softWrap = false,
                    )
                    Spacer(Modifier.width(4.dp))
                    DiariGlassIcon(DiariGlassGlyph.ChevronRight, Modifier.size(13.dp).rotate(90f))
                }
            }
            PageRule()
            Box(if (showDate) Modifier else Modifier.weight(1f), contentAlignment = Alignment.Center) {
                PageIcon(DiariGlassGlyph.Search, "Procurar no diário", presses, actions.onSearch)
            }
            PageRule()
            Box(if (showDate) Modifier else Modifier.weight(1f), contentAlignment = Alignment.Center) {
                PageIcon(
                    glyph = DiariGlassGlyph.Check,
                    label = when (end) {
                        PageEnd.Open -> "Terminar o dia"
                        PageEnd.Empty -> "Escreva algo para terminar o dia"
                        PageEnd.Closed -> "Dia encerrado"
                    },
                    presses = presses,
                    onTap = onFinish.takeIf { end == PageEnd.Open },
                    settled = end == PageEnd.Closed,
                )
            }
        }
    }
}

@Composable
private fun PageRule() {
    val ink = DiariTheme.colors.glassContent.copy(alpha = 0.23f)
    Canvas(Modifier.width(1.dp).height(26.dp)) { drawLine(ink, start = androidx.compose.ui.geometry.Offset(size.width / 2, 0f), end = androidx.compose.ui.geometry.Offset(size.width / 2, size.height), strokeWidth = 1.dp.toPx()) }
}

@Composable
private fun PageIcon(
    glyph: DiariGlassGlyph,
    label: String,
    presses: MutableInteractionSource,
    onTap: (() -> Unit)?,
    settled: Boolean = false,
) {
    val colors = DiariTheme.colors
    val ink = when {
        settled -> colors.glassContent.copy(alpha = 0.88f)
        onTap == null -> colors.glassContent.copy(alpha = 0.40f)
        else -> colors.glassContent
    }
    Box(
        Modifier.size(48.dp)
            .semantics { contentDescription = label }
            .then(if (onTap == null) Modifier else Modifier.chromeClick(label, presses, onTap)),
        contentAlignment = Alignment.Center,
    ) {
        if (glyph == DiariGlassGlyph.Check) {
            Box(Modifier.size(23.dp).border(1.4.dp, ink, CircleShape), contentAlignment = Alignment.Center) {
                DiariGlassIcon(glyph, Modifier.size(17.dp), color = ink)
            }
        } else {
            DiariGlassIcon(
                glyph,
                Modifier.size(24.dp).then(if (glyph == DiariGlassGlyph.More) Modifier.rotate(90f) else Modifier),
                color = ink,
            )
        }
    }
}

private fun Modifier.chromeClick(
    label: String,
    presses: MutableInteractionSource,
    onTap: () -> Unit,
) = clickable(
    interactionSource = presses, indication = null, role = Role.Button, onClickLabel = label, onClick = onTap,
)

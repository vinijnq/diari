package com.vinijnq.diari.page

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.spring
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.vinijnq.diari.ui.DiariTheme
import com.vinijnq.diari.ui.glass.DiariGlassBackdrop
import com.vinijnq.diari.ui.glass.DiariGlassGlyph
import com.vinijnq.diari.ui.glass.DiariGlassIcon
import com.vinijnq.diari.ui.glass.diariGlass
import com.vinijnq.diari.ui.monthName
import com.vinijnq.diari.voice.DictateButton
import java.time.LocalDate

/** Navigation and optional dictation for a page, not another owner of diary state. */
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

internal val PageGlassBottom = 58.dp
internal val PageGlassInset = 16.dp
internal val PageGlassBottomGap = 14.dp

/**
 * One floating lens, only for things that can be done on this page. The paper already carries
 * its date, so the calendar is an icon rather than a second date. No idle/disabled buttons.
 */
@Composable
internal fun PageBottomBar(
    backdrop: DiariGlassBackdrop,
    actions: PageActions,
    end: PageEnd,
    onFinish: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val presses = remember { MutableInteractionSource() }
    val hasFirstAction = actions.onToday != null || actions.onDictate != null
    val canFinish = end == PageEnd.Open
    val count = 3 + (if (hasFirstAction) 1 else 0) + (if (canFinish) 1 else 0)

    Row(
        modifier
            .animateContentSize(
                animationSpec = spring(dampingRatio = 0.85f, stiffness = 480f),
                alignment = Alignment.Center,
            )
            .width((count * 52 + 16).dp)
            .height(PageGlassBottom)
            .diariGlass(backdrop, interactionSource = presses)
            .padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (actions.onToday != null) {
            PageIcon(DiariGlassGlyph.Back, "Voltar para hoje", presses, actions.onToday)
        } else if (actions.onDictate != null) {
            // The capsule is the sole glass surface.
            DictateButton(onTap = actions.onDictate, interactionSource = presses)
        }
        PageIcon(
            DiariGlassGlyph.Calendar, "Abrir calendário", presses, actions.onCalendar,
            description = "${actions.date.dayOfMonth} de ${actions.date.monthName} de ${actions.date.year}",
        )
        PageIcon(DiariGlassGlyph.Search, "Procurar no diário", presses, actions.onSearch)
        PageIcon(DiariGlassGlyph.Settings, "Ajustes", presses, actions.onSettings)
        if (canFinish) PageIcon(DiariGlassGlyph.Check, "Terminar o dia", presses, onFinish)
    }
}

@Composable
private fun PageIcon(
    glyph: DiariGlassGlyph,
    label: String,
    presses: MutableInteractionSource,
    onTap: () -> Unit,
    description: String? = null,
) {
    val ink = DiariTheme.colors.glassContent
    Box(
        Modifier.size(48.dp)
            .semantics {
                contentDescription = label
                if (description != null) stateDescription = description
            }
            .clickable(interactionSource = presses, indication = null, role = Role.Button, onClickLabel = label, onClick = onTap),
        contentAlignment = Alignment.Center,
    ) {
        if (glyph == DiariGlassGlyph.Check) {
            Box(Modifier.size(23.dp).border(1.4.dp, ink, CircleShape), contentAlignment = Alignment.Center) {
                DiariGlassIcon(glyph, Modifier.size(17.dp), color = ink)
            }
        } else DiariGlassIcon(glyph, Modifier.size(24.dp), color = ink)
    }
}

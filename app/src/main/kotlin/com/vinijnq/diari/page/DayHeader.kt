package com.vinijnq.diari.page

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vinijnq.diari.ui.DiariTheme
import com.vinijnq.diari.ui.Rhythm
import com.vinijnq.diari.ui.monthSeenFrom
import com.vinijnq.diari.ui.rememberCuts
import com.vinijnq.diari.ui.rememberStyle
import com.vinijnq.diari.ui.tappable
import com.vinijnq.diari.ui.weekday
import com.vinijnq.diari.voice.DictateButton
import java.time.LocalDate

/** One editorial title, with the weekday under it. The numeric date still travels to the list. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DayHeader(
    date: LocalDate,
    today: LocalDate,
    onOpenDays: () -> Unit,
    modifier: Modifier = Modifier,
    numberModifier: Modifier = Modifier,
    weekdayModifier: Modifier = Modifier,
    onDictate: (() -> Unit)? = null,
    inChrome: Boolean = false,
) {
    val colors = DiariTheme.colors
    val cuts = rememberCuts()
    val title = rememberStyle(cuts.day.copy(size = 38, optical = 38), 45.sp).copy(color = colors.text)
    val weekday = when (date.dayOfWeek.value) {
        6, 7 -> date.weekday.lowercase()
        else -> date.weekday.lowercase() + "-feira"
    }
    // On the lock screen the same date sits at the very same point, even without glass controls.
    val chromeSpace = if (inChrome) 0.dp else WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + PageGlassTopGap + PageGlassTop
    Row(
        modifier.fillMaxWidth().padding(
            start = Rhythm.margin, end = Rhythm.margin, top = chromeSpace + 24.dp, bottom = 36.dp,
        ),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            Modifier
                .weight(1f, fill = false)
                .tappable("Ver os dias", onOpenDays)
                .semantics(mergeDescendants = true) { heading() },
        ) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BasicText(date.dayOfMonth.toString(), numberModifier, style = title)
                BasicText("de", style = title)
                BasicText(date.monthSeenFrom(today), style = title)
            }
            BasicText(
                weekday,
                weekdayModifier.padding(top = 4.dp),
                style = rememberStyle(cuts.body.copy(size = 18, optical = 18), 24.sp).copy(
                    color = colors.soft,
                    fontStyle = FontStyle.Italic,
                ),
            )
        }
        if (onDictate != null) DictateButton(onTap = onDictate)
    }
}

/** Space around what opens a page, the same on all of them. */
@Composable
fun Modifier.pageTop(): Modifier {
    val statusBar = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    return padding(top = statusBar + 28.dp, start = Rhythm.margin, end = Rhythm.margin, bottom = 28.dp)
}

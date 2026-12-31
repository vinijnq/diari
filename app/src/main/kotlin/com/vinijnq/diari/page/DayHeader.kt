package com.vinijnq.diari.page

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.LastBaseline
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

/** The day, big, with the weekday and the month sitting on the same line. */
@Composable
fun DayHeader(
    date: LocalDate,
    today: LocalDate,
    onOpenDays: () -> Unit,
    modifier: Modifier = Modifier,
    numberModifier: Modifier = Modifier,
    weekdayModifier: Modifier = Modifier,
    onDictate: (() -> Unit)? = null,
) {
    val colors = DiariTheme.colors
    val cuts = rememberCuts()
    Row(
        modifier.fillMaxWidth().pageTop(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier
                .weight(1f, fill = false)
                .tappable("Ver os dias", onOpenDays)
                .semantics(mergeDescendants = true) { heading() }
                // The 1 and the 2 start a little inside their own box. This lines them up with the text.
                .absoluteOffset(x = (-2).dp),
        ) {
            BasicText(
                date.dayOfMonth.toString(),
                numberModifier.alignBy(LastBaseline),
                style = rememberStyle(cuts.day).copy(color = colors.text),
            )
            Column(
                Modifier
                    .padding(start = 12.dp)
                    .alignBy(LastBaseline),
            ) {
                BasicText(
                    date.weekday,
                    weekdayModifier,
                    style = rememberStyle(cuts.weekday, 21.sp).copy(color = colors.text),
                )
                BasicText(
                    date.monthSeenFrom(today),
                    style = rememberStyle(cuts.month, 21.sp).copy(color = colors.soft),
                )
            }
        }
        if (onDictate != null) DictateButton(onDictate)
    }
}

/** Space around what opens a page, the same on all of them. */
@Composable
fun Modifier.pageTop(): Modifier {
    val statusBar = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    return padding(top = statusBar + 28.dp, start = Rhythm.margin, end = Rhythm.margin, bottom = 28.dp)
}

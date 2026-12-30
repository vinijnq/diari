package com.vinijnq.diari.days

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.LastBaseline
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vinijnq.diari.Travel
import com.vinijnq.diari.diary.Page
import com.vinijnq.diari.ui.DiariTheme
import com.vinijnq.diari.ui.Rhythm
import com.vinijnq.diari.ui.monthSeenFrom
import com.vinijnq.diari.ui.rememberCuts
import com.vinijnq.diari.ui.rememberStyle
import com.vinijnq.diari.ui.tappable
import com.vinijnq.diari.ui.weekday
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** All the days that have something written, newest first, each with how it begins. */
@Composable
fun DaysScreen(
    days: List<LocalDate>,
    today: LocalDate,
    read: (LocalDate) -> Page?,
    list: LazyListState,
    travel: Travel,
    traveling: LocalDate,
    onDay: (LocalDate) -> Unit,
    onExample: (() -> Unit)?,
    onSettings: () -> Unit,
) {
    val colors = DiariTheme.colors
    val cuts = rememberCuts()
    val months = remember(days) { days.sortedDescending().groupBy { YearMonth.from(it) } }
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    LazyColumn(
        Modifier.fillMaxSize(),
        list,
        contentPadding = PaddingValues(top = top + 28.dp, bottom = bottom + 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        item(key = "ajustes") {
            BasicText(
                "Ajustes",
                Modifier.column().tappable("Abrir", onSettings).padding(vertical = 12.dp),
                style = rememberStyle(cuts.month).copy(color = colors.soft),
            )
        }
        months.forEach { (month, monthDays) ->
            item(key = month.toString()) {
                BasicText(
                    month.atDay(1).monthSeenFrom(today),
                    Modifier.column().padding(top = 20.dp, bottom = 10.dp).semantics { heading() },
                    style = rememberStyle(cuts.month).copy(color = colors.soft),
                )
            }
            monthDays.forEach { date ->
                item(key = date.toEpochDay()) {
                    DayLine(date, read, travel, date == traveling, Modifier.column().tappable("Abrir") { onDay(date) })
                }
            }
        }
        if (onExample != null) item(key = "exemplo") {
            BasicText(
                "Página de exemplo das perguntas",
                Modifier.column().padding(top = 36.dp).tappable("Abrir", onExample).padding(vertical = 12.dp),
                style = rememberStyle(cuts.month).copy(color = colors.ai),
            )
        }
    }
}

private fun Modifier.column() = widthIn(max = Rhythm.column).fillMaxWidth().padding(horizontal = Rhythm.margin)

@Composable
private fun DayLine(date: LocalDate, read: (LocalDate) -> Page?, travel: Travel, travels: Boolean, modifier: Modifier) {
    val colors = DiariTheme.colors
    val cuts = rememberCuts()
    val beginning by produceState("", date) {
        value = withContext(Dispatchers.IO) { read(date)?.text.orEmpty().lineSequence().firstOrNull { it.isNotBlank() }.orEmpty() }
    }
    Row(modifier.padding(vertical = 11.dp)) {
        Box(Modifier.widthIn(min = 46.dp).alignBy(LastBaseline)) {
            BasicText(
                date.dayOfMonth.toString(),
                travel.number(date, travels),
                style = rememberStyle(cuts.listDay).copy(color = colors.text),
            )
        }
        Column(Modifier.weight(1f).alignBy(LastBaseline)) {
            BasicText(
                date.weekday,
                travel.weekday(date, travels),
                style = rememberStyle(cuts.weekday, 21.sp).copy(color = colors.text),
            )
            BasicText(
                beginning,
                style = rememberStyle(cuts.month, 22.sp).copy(color = colors.soft),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

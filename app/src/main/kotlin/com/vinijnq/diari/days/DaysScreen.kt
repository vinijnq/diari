package com.vinijnq.diari.days

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.LastBaseline
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vinijnq.diari.Travel
import com.vinijnq.diari.diary.Page
import com.vinijnq.diari.settings.Act
import com.vinijnq.diari.settings.Explained
import com.vinijnq.diari.ui.DiariTheme
import com.vinijnq.diari.ui.Field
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

/** All the days that have something written, newest first, each with how it begins. Typing looks inside them. */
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
    search: TextFieldState,
    onPassage: (LocalDate, IntRange) -> Unit,
    onDelete: (LocalDate) -> Boolean,
    onSettings: () -> Unit,
) {
    val colors = DiariTheme.colors
    val cuts = rememberCuts()
    val months = remember(days) { days.sortedDescending().groupBy { YearMonth.from(it) } }
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val typed = search.text.toString()
    val searching = typed.trim().length >= Shelf.MIN
    val results = rememberLazyListState()
    // The day that is asking whether it really should go.
    var leaving by remember { mutableStateOf<LocalDate?>(null) }
    var deletions by remember { mutableIntStateOf(0) }

    val shelf by produceState<Shelf?>(null, searching, deletions) {
        if (searching) value = withContext(Dispatchers.IO) { Shelf(days.map { it to read(it)?.text.orEmpty() }) }
    }
    val found = remember(shelf, typed) { shelf?.find(typed) }
    LaunchedEffect(typed) { results.scrollToItem(0) }
    BackHandler(typed.isNotEmpty()) { search.clearText() }
    BackHandler(leaving != null) { leaving = null }

    Column(Modifier.fillMaxSize().padding(top = top + 20.dp).imePadding(), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.column().padding(bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Field(search, "Procurar", rememberStyle(cuts.listLine, 26.sp), Modifier.weight(1f).padding(vertical = 10.dp))
            BasicText(
                "Ajustes",
                Modifier.padding(start = 20.dp).tappable("Abrir", onSettings).padding(vertical = 12.dp),
                style = rememberStyle(cuts.month).copy(color = colors.soft),
            )
        }
        Box(Modifier.fillMaxSize()) {
            // Both lists keep their place: clearing the search goes back to where the days were.
            if (searching) LazyColumn(
                Modifier.fillMaxSize(),
                results,
                contentPadding = PaddingValues(top = 14.dp, bottom = bottom + 40.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (found?.isEmpty() == true) item(key = "nada") {
                    BasicText(
                        "Nada com isso nos teus dias.",
                        Modifier.column(),
                        style = rememberStyle(cuts.month, 22.sp).copy(color = colors.soft),
                    )
                }
                items(found.orEmpty(), key = { it.date.toEpochDay() }) { day ->
                    FoundDay(day, today, Modifier.column(), onDay, onPassage)
                }
            } else LazyColumn(
                Modifier.fillMaxSize(),
                list,
                contentPadding = PaddingValues(bottom = bottom + 40.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                months.forEach { (month, monthDays) ->
                    item(key = month.toString()) {
                        BasicText(
                            month.atDay(1).monthSeenFrom(today),
                            Modifier.animateItem().column().padding(top = 14.dp, bottom = 10.dp).semantics { heading() },
                            style = rememberStyle(cuts.month).copy(color = colors.soft),
                        )
                    }
                    monthDays.forEach { date ->
                        item(key = date.toEpochDay()) {
                            DayLine(
                                date, read, travel, date == traveling, Modifier.animateItem().column(),
                                version = deletions,
                                leaving = date == leaving,
                                onLeaving = { leaving = if (it) date else null },
                                onDelete = { onDelete(date).also { gone -> if (gone) { leaving = null; deletions++ } } },
                                onTap = { onDay(date) },
                            )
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
            // The days go out softly under the search instead of being cut by it.
            Spacer(
                Modifier.fillMaxWidth().height(14.dp).drawBehind {
                    drawRect(Brush.verticalGradient(listOf(colors.background, colors.background.copy(alpha = 0f))))
                },
            )
        }
    }
}

private fun Modifier.column() = widthIn(max = Rhythm.column).fillMaxWidth().padding(horizontal = Rhythm.margin)

@Composable
private fun DayLine(
    date: LocalDate,
    read: (LocalDate) -> Page?,
    travel: Travel,
    travels: Boolean,
    modifier: Modifier,
    version: Int,
    leaving: Boolean,
    onLeaving: (Boolean) -> Unit,
    onDelete: () -> Boolean,
    onTap: () -> Unit,
) {
    val colors = DiariTheme.colors
    val cuts = rememberCuts()
    val beginning by produceState("", date, version) {
        value = withContext(Dispatchers.IO) { read(date)?.text.orEmpty().lineSequence().firstOrNull { it.isNotBlank() }.orEmpty() }
    }
    Column(modifier) {
        DateRow(
            date,
            Modifier.tappable(
                label = "Abrir",
                holdLabel = "Apagar este dia",
                onHold = if (beginning.isEmpty()) null else ({ onLeaving(true) }),
            ) { if (leaving) onLeaving(false) else onTap() }.padding(vertical = 11.dp),
            travel.number(date, travels),
            travel.weekday(date, travels),
        ) {
            BasicText(
                beginning,
                style = rememberStyle(cuts.month, 22.sp).copy(color = colors.soft),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        AnimatedVisibility(
            leaving,
            enter = fadeIn(spring(stiffness = 400f)) + expandVertically(spring(dampingRatio = 0.9f, stiffness = 500f)),
            exit = fadeOut(spring(stiffness = 1500f)) + shrinkVertically(spring(stiffness = 700f)),
        ) {
            var failed by remember { mutableStateOf(false) }
            Column(Modifier.padding(start = 46.dp, bottom = 6.dp)) {
                Explained(
                    if (failed) "Não consegui apagar. Tenta de novo."
                    else "Apagar o dia ${date.dayOfMonth} inteiro? Não tem como voltar atrás.",
                )
                Row(horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                    Act("Apagar") { failed = !onDelete() }
                    Act("Deixar") { onLeaving(false) }
                }
            }
        }
    }
}

/** The number in its own column, and the weekday over whatever is said about the day. */
@Composable
private fun DateRow(
    date: LocalDate,
    modifier: Modifier,
    number: Modifier = Modifier,
    weekday: Modifier = Modifier,
    month: String? = null,
    below: @Composable () -> Unit,
) {
    val colors = DiariTheme.colors
    val cuts = rememberCuts()
    Row(modifier) {
        Box(Modifier.widthIn(min = 46.dp).alignBy(LastBaseline)) {
            BasicText(
                date.dayOfMonth.toString(),
                number,
                style = rememberStyle(cuts.listDay).copy(color = colors.text),
            )
        }
        Column(Modifier.weight(1f).alignBy(if (month == null) LastBaseline else FirstBaseline)) {
            Row {
                BasicText(date.weekday, weekday, style = rememberStyle(cuts.weekday, 21.sp).copy(color = colors.text))
                if (month != null) BasicText(
                    month,
                    Modifier.padding(start = 8.dp).alignByBaseline(),
                    style = rememberStyle(cuts.month, 21.sp).copy(color = colors.soft),
                )
            }
            below()
        }
    }
}

/** A day with the passages where the words are. Each one opens the page right there. */
@Composable
private fun FoundDay(
    day: Found,
    today: LocalDate,
    modifier: Modifier,
    onDay: (LocalDate) -> Unit,
    onPassage: (LocalDate, IntRange) -> Unit,
) {
    val colors = DiariTheme.colors
    val cuts = rememberCuts()
    val style = rememberStyle(cuts.month, 22.sp).copy(color = colors.soft)
    val strong = rememberStyle(cuts.month.copy(weight = cuts.weekday.weight))
    DateRow(day.date, modifier.padding(bottom = 16.dp), month = day.date.monthSeenFrom(today)) {
        day.passages.forEach { passage ->
            BasicText(
                buildAnnotatedString {
                    append(passage.piece)
                    val mark = SpanStyle(colors.text, fontWeight = strong.fontWeight, fontFamily = strong.fontFamily)
                    passage.inPiece.forEach { addStyle(mark, it.first, it.last + 1) }
                },
                Modifier.fillMaxWidth().tappable("Abrir nesse trecho") { onPassage(day.date, passage.words) }.padding(vertical = 5.dp),
                style = style,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (day.more > 0) BasicText(
            if (day.more == 1) "e em mais um trecho" else "e em mais ${day.more} trechos",
            Modifier.tappable("Abrir o dia") { onDay(day.date) }.padding(vertical = 5.dp),
            style = style,
        )
    }
}

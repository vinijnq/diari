package com.vinijnq.diari.days

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import com.vinijnq.diari.settings.SecondaryScene
import com.vinijnq.diari.settings.SecondaryBar
import com.vinijnq.diari.settings.SecondaryIcon
import com.vinijnq.diari.settings.SecondarySearch
import com.vinijnq.diari.settings.SecondaryRule
import com.vinijnq.diari.ui.glass.DiariGlassGlyph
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
    search: TextFieldState,
    onPassage: (LocalDate, IntRange) -> Unit,
    onDelete: (LocalDate) -> Boolean,
    onSettings: () -> Unit,
    onBack: (() -> Unit)? = null,
    focusSearch: Boolean = false,
    initialCalendar: Boolean = false,
) {
    val colors = DiariTheme.colors
    val cuts = rememberCuts()
    val months = remember(days) { days.sortedDescending().groupBy { YearMonth.from(it) } }
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val typed = search.text.toString()
    val searching = typed.trim().length >= Shelf.MIN
    val results = rememberLazyListState()
    val fieldFocus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    var calendar by rememberSaveable(initialCalendar) { mutableStateOf(initialCalendar) }
    LaunchedEffect(focusSearch) {
        if (focusSearch) {
            calendar = false
            fieldFocus.requestFocus()
            withFrameNanos { }
            keyboard?.show()
        }
    }
    // The day that is asking whether it really should go.
    var leaving by remember { mutableStateOf<LocalDate?>(null) }
    var deletions by remember { mutableIntStateOf(0) }

    val shelf by produceState<Shelf?>(null, searching, deletions, days) {
        value = null
        if (searching) value = withContext(Dispatchers.IO) { Shelf(days.map { it to read(it)?.text.orEmpty() }) }
    }
    val found = remember(shelf, typed) { shelf?.find(typed) }
    LaunchedEffect(typed) { results.scrollToItem(0) }
    BackHandler(calendar && typed.isEmpty()) { calendar = false }
    BackHandler(typed.isNotEmpty()) { search.clearText() }
    BackHandler(leaving != null) { leaving = null }

    SecondaryScene(
        headerEstimate = 150.dp,
        header = { backdrop ->
            SecondaryBar(if (calendar && !searching) "Calendário" else "Diário", backdrop, onBack) {
                SecondaryIcon(DiariGlassGlyph.Calendar, if (calendar) "Ver lista de dias" else "Ver calendário") {
                    search.clearText()
                    keyboard?.hide()
                    calendar = !calendar
                    leaving = null
                }
                SecondaryIcon(DiariGlassGlyph.Settings, "Ajustes", onSettings)
            }
            SecondarySearch(search, backdrop, Modifier.focusRequester(fieldFocus))
        },
    ) { top ->
        // Each list keeps its own position: clearing a query returns to the journal index.
        if (searching) LazyColumn(
            Modifier.fillMaxSize(),
            results,
            contentPadding = PaddingValues(top = top + 8.dp, bottom = bottom + 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            item(key = "resultado") {
                val label = when {
                    found == null -> "Procurando…"
                    found?.isEmpty() == true -> "Nenhum resultado"
                    found?.size == 1 -> "1 dia encontrado"
                    else -> "${found?.size} dias encontrados"
                }
                BasicText(
                    label, Modifier.column().padding(bottom = 14.dp).semantics { heading() },
                    style = rememberStyle(cuts.weekday, 23.sp).copy(color = colors.text),
                )
            }
            if (found?.isEmpty() == true) item(key = "nada") {
                Explained("Nada com isso nos teus dias.", Modifier.column())
            }
            items(found.orEmpty(), key = { it.date.toEpochDay() }) { day ->
                FoundDay(day, today, Modifier.column(), onDay, onPassage)
                SecondaryRule(Modifier.column())
            }
        } else if (calendar) {
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(top = top + 8.dp, bottom = bottom + 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                item {
                    CalendarBrowser(days, today, traveling, onDay)
                }
            }
        } else LazyColumn(
            Modifier.fillMaxSize(),
            list,
            contentPadding = PaddingValues(top = top + 4.dp, bottom = bottom + 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            months.forEach { (month, monthDays) ->
                item(key = month.toString()) {
                    BasicText(
                        month.atDay(1).monthSeenFrom(today).replaceFirstChar { it.uppercaseChar() },
                        Modifier.animateItem().column().padding(top = 16.dp, bottom = 12.dp).semantics { heading() },
                        style = rememberStyle(cuts.weekday.copy(size = 17, optical = 17), 24.sp).copy(color = colors.soft),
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
                        SecondaryRule(Modifier.column())
                    }
                }
            }
        }
    }
}

private fun Modifier.column() = widthIn(max = Rhythm.column).fillMaxWidth().padding(horizontal = Rhythm.margin)

@OptIn(ExperimentalLayoutApi::class)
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
            ) { if (leaving) onLeaving(false) else onTap() }.heightIn(min = 64.dp).padding(vertical = 12.dp),
            travel.number(date, travels),
            travel.weekday(date, travels),
        ) {
            BasicText(
                beginning,
                style = rememberStyle(cuts.month, 22.sp).copy(color = colors.soft),
                maxLines = 2,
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
                FlowRow(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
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
            Column {
                BasicText(date.weekday, weekday, style = rememberStyle(cuts.weekday, 21.sp).copy(color = colors.text))
                if (month != null) BasicText(
                    month,
                    Modifier,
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
                Modifier.fillMaxWidth().tappable("Abrir nesse trecho") { onPassage(day.date, passage.words) }.heightIn(min = 48.dp).padding(vertical = 8.dp),
                style = style,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (day.more > 0) BasicText(
            if (day.more == 1) "e em mais um trecho" else "e em mais ${day.more} trechos",
            Modifier.tappable("Abrir o dia") { onDay(day.date) }.heightIn(min = 48.dp).padding(vertical = 8.dp),
            style = style,
        )
    }
}

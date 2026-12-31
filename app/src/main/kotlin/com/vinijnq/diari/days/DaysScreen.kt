package com.vinijnq.diari.days

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vinijnq.diari.Travel
import com.vinijnq.diari.ai.Pin
import com.vinijnq.diari.diary.Page
import com.vinijnq.diari.page.OpenPinLine
import com.vinijnq.diari.settings.Explained
import com.vinijnq.diari.ui.BigButton
import com.vinijnq.diari.ui.Choices
import com.vinijnq.diari.ui.DiariTheme
import com.vinijnq.diari.ui.Rhythm
import com.vinijnq.diari.ui.Tone
import com.vinijnq.diari.ui.glass.DiariGlassGlyph
import com.vinijnq.diari.ui.glass.GlassButton
import com.vinijnq.diari.ui.glass.GlassScene
import com.vinijnq.diari.ui.glass.GlassSearch
import com.vinijnq.diari.ui.glass.GlassSheet
import com.vinijnq.diari.ui.glass.SceneTitle
import com.vinijnq.diari.ui.glass.SheetWords
import com.vinijnq.diari.ui.monthName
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
    travel: Travel?,
    traveling: LocalDate,
    onDay: (LocalDate) -> Unit,
    search: TextFieldState,
    onPassage: (LocalDate, IntRange) -> Unit,
    onDelete: (LocalDate) -> Boolean,
    onSettings: () -> Unit,
    onBack: () -> Unit,
    calendar: Boolean,
    onCalendar: (Boolean) -> Unit,
    pins: List<Pin> = emptyList(),
    onPin: (Pin) -> Unit = {},
    onPeople: () -> Unit = {},
    onReread: () -> Unit = {},
) {
    val months = remember(days) { days.sortedDescending().groupBy { YearMonth.from(it) } }
    val typed = search.text.toString()
    val searching = typed.trim().length >= Shelf.MIN
    val results = rememberLazyListState()
    val month = rememberLazyListState()
    val focus = LocalFocusManager.current
    // The month on the calendar. It starts on the day he comes from.
    var turned by rememberSaveable { mutableStateOf(YearMonth.from(traveling).toString()) }
    // The day that is asking whether it really should go.
    var leaving by remember { mutableStateOf<LocalDate?>(null) }
    var deletions by remember { mutableIntStateOf(0) }

    val shelf by produceState<Shelf?>(null, searching, deletions, days) {
        value = null
        if (searching) value = withContext(Dispatchers.IO) { Shelf(days.map { it to read(it)?.text.orEmpty() }) }
    }
    val found = remember(shelf, typed) { shelf?.find(typed) }
    LaunchedEffect(typed) { results.scrollToItem(0) }
    BackHandler(typed.isNotEmpty()) { search.clearText() }

    val line = @Composable { date: LocalDate, modifier: Modifier ->
        DayLine(
            date, today, read, travel, date == traveling, modifier,
            version = deletions,
            onErase = { leaving = date },
            onTap = { onDay(date) },
        )
    }

    GlassScene(
        onBack = onBack,
        actions = {
            GlassButton(it, DiariGlassGlyph.Shuffle, "Reler um dia", onReread)
            GlassButton(it, DiariGlassGlyph.People, "Pessoas", onPeople)
            GlassButton(it, DiariGlassGlyph.Settings, "Ajustes", onSettings)
        },
        bottom = {
            GlassSearch(search, it, Modifier.weight(1f))
            GlassButton(
                it,
                if (calendar) DiariGlassGlyph.List else DiariGlassGlyph.Calendar,
                if (calendar) "Ver a lista" else "Ver o calendário",
                onTap = { search.clearText(); focus.clearFocus(); onCalendar(!calendar) },
            )
        },
    ) { room ->
        // Each one keeps its own place: clearing the search goes back to where the days were.
        when {
            searching -> Days(results, room) {
                item(key = "titulo") { SceneTitle("Busca", Modifier.column().padding(bottom = 18.dp)) }
                if (found == null) item(key = "buscando") { Explained("Buscando…", Modifier.column()) }
                if (found?.isEmpty() == true) item(key = "nada") { Explained("Nada com isso nos teus dias.", Modifier.column()) }
                items(found.orEmpty(), key = { it.date.toEpochDay() }) { day ->
                    FoundDay(day, today, Modifier.column(), onDay, onPassage)
                }
            }
            calendar -> Days(month, room) {
                val first = YearMonth.from(days.minOrNull() ?: today)
                val shown = YearMonth.parse(turned).coerceIn(first, YearMonth.from(today))
                item(key = "calendario") {
                    CalendarMonth(shown, first, days, today, traveling, onTurn = { turned = it.toString() }, onDay)
                }
                val written = months[shown].orEmpty()
                if (written.isEmpty()) item(key = "nada") { Explained("Nenhum dia escrito nesse mês.", Modifier.column()) }
                items(written, key = { it.toEpochDay() }) { line(it, Modifier.column()) }
            }
            else -> Days(list, room) {
                item(key = "titulo") { SceneTitle("Diário", Modifier.column()) }
                if (pins.isNotEmpty()) item(key = "pins") { Heading("Em aberto", Modifier.animateItem()) }
                items(pins, key = { it.id }) { pin ->
                    OpenPinLine(pin, today, Modifier.animateItem().column(), lead = NUMBER) { onPin(pin) }
                }
                months.forEach { (month, monthDays) ->
                    item(key = month.toString()) {
                        Heading(month.atDay(1).monthSeenFrom(today).replaceFirstChar { it.uppercaseChar() }, Modifier.animateItem())
                    }
                    items(monthDays, key = { it.toEpochDay() }) { line(it, Modifier.animateItem().column()) }
                }
            }
        }
    }

    leaving?.let { date -> EraseSheet(date, onDismiss = { leaving = null }) { onDelete(date).also { if (it) { leaving = null; deletions++ } } } }
}

@Composable
private fun Heading(words: String, modifier: Modifier) = BasicText(
    words,
    modifier.column().padding(top = 26.dp, bottom = 6.dp).semantics { heading() },
    style = rememberStyle(rememberCuts().month, 22.sp).copy(color = DiariTheme.colors.soft),
)

/** How wide the column of the day numbers is. */
private val NUMBER = 50.dp

@Composable
internal fun Days(state: LazyListState, room: PaddingValues, content: LazyListScope.() -> Unit) = LazyColumn(
    Modifier.fillMaxSize(), state,
    contentPadding = room,
    horizontalAlignment = Alignment.CenterHorizontally,
    content = content,
)

/** Asks before a day goes, because it does not come back. */
@Composable
private fun EraseSheet(date: LocalDate, onDismiss: () -> Unit, onErase: () -> Boolean) {
    var failed by remember { mutableStateOf(false) }
    GlassSheet("Apagar um dia", onDismiss) {
        SheetWords(
            "Apagar ${date.dayOfMonth} de ${date.monthName}?",
            if (failed) "Não consegui apagar. Tenta de novo." else "O texto, as perguntas, as respostas e os pins não voltam.",
        )
        Choices { part ->
            BigButton("Deixar", part(1f), Tone.Quiet, onDismiss)
            BigButton("Apagar", part(1f), Tone.Danger) { failed = !onErase() }
        }
    }
}

internal fun Modifier.column() = widthIn(max = Rhythm.column).fillMaxWidth().padding(horizontal = Rhythm.margin)

@Composable
private fun DayLine(
    date: LocalDate,
    today: LocalDate,
    read: (LocalDate) -> Page?,
    travel: Travel?,
    travels: Boolean,
    modifier: Modifier,
    version: Int,
    onErase: () -> Unit,
    onTap: () -> Unit,
) {
    val colors = DiariTheme.colors
    // Null until it was read, so a day never says for a moment that it is blank.
    val beginning by produceState<String?>(null, date, version) {
        value = withContext(Dispatchers.IO) { read(date)?.text.orEmpty().lineSequence().firstOrNull { it.isNotBlank() }.orEmpty() }
    }
    DateRow(
        date,
        modifier.tappable(
            label = "Abrir",
            holdLabel = "Apagar este dia",
            onHold = onErase.takeUnless { beginning.isNullOrEmpty() },
            onTap = onTap,
        ).padding(vertical = 12.dp),
        travel?.number(date, travels) ?: Modifier,
        travel?.weekday(date, travels) ?: Modifier,
    ) {
        BasicText(
            if (beginning == "" && date == today) "Ainda em branco" else beginning.orEmpty(),
            style = rememberStyle(rememberCuts().month, 22.sp).copy(color = colors.soft),
            minLines = 1,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** The number in its own column, on the line of the weekday, and under the weekday whatever is said about the day. */
@Composable
internal fun DateRow(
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
        Box(Modifier.widthIn(min = NUMBER).alignBy(FirstBaseline)) {
            BasicText(date.dayOfMonth.toString(), number, style = rememberStyle(cuts.listDay).copy(color = colors.text))
        }
        Column(Modifier.weight(1f).alignBy(FirstBaseline)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                BasicText(date.weekday, weekday, style = rememberStyle(cuts.weekday, 21.sp).copy(color = colors.text))
                if (month != null) BasicText(month, style = rememberStyle(cuts.month, 21.sp).copy(color = colors.soft))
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
    DateRow(day.date, modifier.padding(vertical = 12.dp), month = day.date.monthSeenFrom(today)) {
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

package com.vinijnq.diari.days

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vinijnq.diari.settings.Explained
import com.vinijnq.diari.settings.SecondaryIcon
import com.vinijnq.diari.settings.SecondaryRule
import com.vinijnq.diari.ui.DiariTheme
import com.vinijnq.diari.ui.Rhythm
import com.vinijnq.diari.ui.glass.DiariGlassGlyph
import com.vinijnq.diari.ui.glass.DiariGlassIcon
import com.vinijnq.diari.ui.monthName
import com.vinijnq.diari.ui.rememberCuts
import com.vinijnq.diari.ui.rememberStyle
import com.vinijnq.diari.ui.tappable
import com.vinijnq.diari.ui.weekday
import java.time.LocalDate
import java.time.YearMonth

/** Calendar is another way to open the same days; empty dates never create new diary entries. */
@Composable
internal fun CalendarBrowser(
    days: List<LocalDate>,
    today: LocalDate,
    traveling: LocalDate,
    onDay: (LocalDate) -> Unit,
) {
    val colors = DiariTheme.colors
    val cuts = rememberCuts()
    val available = remember(days) { days.toSet() }
    val first = YearMonth.from(days.minOrNull() ?: today)
    val last = YearMonth.from(today)
    var shown by rememberSaveable { mutableStateOf(YearMonth.from(traveling).toString()) }
    val month = YearMonth.parse(shown).coerceIn(first, last)
    val entries = days.filter { YearMonth.from(it) == month }.sorted()
    Column(
        Modifier.widthIn(max = Rhythm.column).fillMaxWidth().padding(horizontal = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            MonthArrow(DiariGlassGlyph.ChevronLeft, "Mês anterior", month > first) {
                shown = month.minusMonths(1).toString()
            }
            BasicText(
                "${month.atDay(1).monthName.replaceFirstChar { it.uppercaseChar() }} ${month.year}",
                Modifier.weight(1f).padding(horizontal = 6.dp).semantics { heading() },
                style = rememberStyle(cuts.day.copy(size = 25, optical = 25), 33.sp).copy(color = colors.text),
            )
            MonthArrow(DiariGlassGlyph.ChevronRight, "Próximo mês", month < last) {
                shown = month.plusMonths(1).toString()
            }
        }
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            // Keep every day a 48dp target. A narrow viewport or large font gets a full-width list instead.
            if (maxWidth < 336.dp || LocalDensity.current.fontScale > 1.3f) {
                Column(Modifier.fillMaxWidth()) {
                    entries.forEach { date ->
                        BasicText(
                            "${date.dayOfMonth} · ${date.weekday}" + if (date == today) " · Hoje" else "",
                            Modifier.fillMaxWidth().semantics { selected = date == traveling; contentDescription = date.description(today) }
                                .tappable("Abrir o dia") { onDay(date) }.heightIn(min = 48.dp).padding(12.dp),
                            style = rememberStyle(cuts.body, 25.sp).copy(color = colors.text),
                        )
                        SecondaryRule()
                    }
                }
            } else {
                Column {
                    Row(Modifier.fillMaxWidth()) {
                        listOf("S", "T", "Q", "Q", "S", "S", "D").forEach { initial ->
                            Box(Modifier.weight(1f).height(36.dp), contentAlignment = Alignment.Center) {
                                BasicText(initial, style = rememberStyle(cuts.hint).copy(color = colors.soft))
                            }
                        }
                    }
                    val pad = month.atDay(1).dayOfWeek.value - 1
                    val weeks = (0 until pad + month.lengthOfMonth()).chunked(7)
                    weeks.forEach { week ->
                        Row(Modifier.fillMaxWidth()) {
                            for (column in 0..6) {
                                val index = week.getOrNull(column)
                                val day = index?.minus(pad)?.plus(1)?.takeIf { it >= 1 && it <= month.lengthOfMonth() }
                                if (day == null) Spacer(Modifier.weight(1f).height(48.dp))
                                else {
                                    val date = month.atDay(day)
                                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                                        CalendarDate(date, date in available, date == traveling, today, onDay)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        Explained(
            if (entries.isEmpty()) "Não há dias do diário neste mês."
            else if (entries.size == 1) "1 dia disponível para abrir."
            else "${entries.size} dias disponíveis para abrir.",
            Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        )
    }
}

private fun LocalDate.description(today: LocalDate) =
    "${dayOfMonth} de ${monthName} de ${year}, ${weekday}" + if (this == today) ", hoje" else ""

@Composable
private fun CalendarDate(date: LocalDate, hasEntry: Boolean, chosen: Boolean, today: LocalDate, onDay: (LocalDate) -> Unit) {
    val colors = DiariTheme.colors
    val cuts = rememberCuts()
    val shape = RoundedCornerShape(20.dp)
    val interaction = if (hasEntry) Modifier.semantics {
        contentDescription = date.description(today)
        selected = chosen
    }.tappable("Abrir o dia") { onDay(date) } else Modifier
    Box(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).then(interaction).padding(2.dp)
            .background(if (chosen && hasEntry) colors.selection else androidx.compose.ui.graphics.Color.Transparent, shape),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            BasicText(
                date.dayOfMonth.toString(),
                style = rememberStyle(
                    cuts.body.copy(size = 17, weight = if (hasEntry) cuts.weekday.weight else cuts.body.weight), 22.sp,
                ).copy(color = if (hasEntry) colors.text else colors.soft),
            )
            Box(Modifier.size(4.dp).background(
                if (hasEntry) colors.text else androidx.compose.ui.graphics.Color.Transparent, RoundedCornerShape(2.dp),
            ))
        }
    }
}

@Composable
private fun MonthArrow(glyph: DiariGlassGlyph, label: String, enabled: Boolean, onTap: () -> Unit) {
    if (enabled) SecondaryIcon(glyph, label, onTap)
    else Box(
        Modifier.size(48.dp).semantics { contentDescription = label; disabled() },
        contentAlignment = Alignment.Center,
    ) { DiariGlassIcon(glyph, color = DiariTheme.colors.soft.copy(alpha = 0.45f)) }
}

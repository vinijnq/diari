package com.vinijnq.diari.days

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.vinijnq.diari.ui.DiariTheme
import com.vinijnq.diari.ui.Rhythm
import com.vinijnq.diari.ui.glass.DiariGlassGlyph
import com.vinijnq.diari.ui.glass.DiariGlassIcon
import com.vinijnq.diari.ui.glass.IconTap
import com.vinijnq.diari.ui.glass.SceneTitle
import com.vinijnq.diari.ui.monthName
import com.vinijnq.diari.ui.rememberCuts
import com.vinijnq.diari.ui.rememberStyle
import com.vinijnq.diari.ui.tappable
import com.vinijnq.diari.ui.weekday
import java.time.LocalDate
import java.time.YearMonth

/**
 * One month at a glance. A day that was written has its own paper under the number, and only those can be opened.
 * The days themselves come below it in the list, so where the grid does not fit nothing is lost.
 */
@Composable
internal fun CalendarMonth(
    month: YearMonth,
    first: YearMonth,
    days: List<LocalDate>,
    today: LocalDate,
    traveling: LocalDate,
    onTurn: (YearMonth) -> Unit,
    onDay: (LocalDate) -> Unit,
) = Column(Modifier.widthIn(max = Rhythm.column).fillMaxWidth()) {
    val written = remember(days) { days.toSet() }
    Row(
        Modifier.fillMaxWidth().padding(start = Rhythm.margin, end = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SceneTitle(
            "${month.atDay(1).monthName.replaceFirstChar { it.uppercaseChar() }} ${month.year}",
            Modifier.weight(1f),
        )
        Turn(DiariGlassGlyph.ChevronLeft, "Mês anterior", month > first) { onTurn(month.minusMonths(1)) }
        Turn(DiariGlassGlyph.ChevronRight, "Próximo mês", month < YearMonth.from(today)) { onTurn(month.plusMonths(1)) }
    }
    BoxWithConstraints(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 18.dp, bottom = 14.dp)) {
        // Every day has to be big enough for a finger and for the letters he chose.
        if (maxWidth >= 336.dp && LocalDensity.current.fontScale <= 1.3f) Grid(month, written, today, traveling, onDay)
    }
}

@Composable
private fun Grid(month: YearMonth, written: Set<LocalDate>, today: LocalDate, traveling: LocalDate, onDay: (LocalDate) -> Unit) {
    val colors = DiariTheme.colors
    val cuts = rememberCuts()
    Column {
        Row(Modifier.fillMaxWidth().clearAndSetSemantics {}) {
            listOf("S", "T", "Q", "Q", "S", "S", "D").forEach {
                Box(Modifier.weight(1f).height(30.dp), contentAlignment = Alignment.TopCenter) {
                    BasicText(it, style = rememberStyle(cuts.hint).copy(color = colors.soft))
                }
            }
        }
        val pad = month.atDay(1).dayOfWeek.value - 1
        (0 until pad + month.lengthOfMonth()).chunked(7).forEach { week ->
            Row(Modifier.fillMaxWidth()) {
                for (column in 0..6) Box(Modifier.weight(1f).height(48.dp), contentAlignment = Alignment.Center) {
                    val day = week.getOrNull(column)?.minus(pad)?.plus(1)?.takeIf { it >= 1 }
                    if (day != null) {
                        val date = month.atDay(day)
                        CalendarDay(date, date in written, date == traveling, date == today, date > today) { onDay(date) }
                    }
                }
            }
        }
    }
}

@Composable
private fun CalendarDay(date: LocalDate, written: Boolean, chosen: Boolean, isToday: Boolean, ahead: Boolean, onTap: () -> Unit) {
    val colors = DiariTheme.colors
    val cuts = rememberCuts()
    val touch = if (written) Modifier.semantics {
        contentDescription = "${date.dayOfMonth} de ${date.monthName} de ${date.year}, ${date.weekday}" + if (isToday) ", hoje" else ""
        selected = chosen
    }.tappable("Abrir o dia", onTap) else Modifier
    Box(Modifier.size(48.dp).then(touch), contentAlignment = Alignment.Center) {
        Box(
            Modifier.size(40.dp)
                .background(
                    when {
                        chosen && written -> colors.text
                        written -> colors.text.copy(alpha = 0.08f)
                        else -> colors.background
                    }, CircleShape,
                )
                .then(if (isToday && !chosen) Modifier.border(1.5.dp, colors.text, CircleShape) else Modifier),
            contentAlignment = Alignment.Center,
        ) {
            BasicText(
                date.dayOfMonth.toString(),
                style = rememberStyle(cuts.weekday.copy(size = 16, weight = if (written) cuts.weekday.weight else cuts.body.weight)).copy(
                    color = when {
                        chosen && written -> colors.background
                        written -> colors.text
                        ahead -> colors.hairline
                        else -> colors.soft
                    },
                ),
            )
        }
    }
}

@Composable
private fun Turn(glyph: DiariGlassGlyph, label: String, enabled: Boolean, onTap: () -> Unit) {
    if (enabled) IconTap(glyph, label, onTap = onTap)
    else Box(
        Modifier.size(48.dp).semantics { contentDescription = label; disabled() },
        contentAlignment = Alignment.Center,
    ) { DiariGlassIcon(glyph, color = DiariTheme.colors.hairline) }
}

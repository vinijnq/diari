package com.vinijnq.diari.days

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vinijnq.diari.ui.DiariTheme
import com.vinijnq.diari.ui.glass.GlassSheet
import com.vinijnq.diari.ui.glass.SheetWords
import com.vinijnq.diari.ui.monthSeenFrom
import com.vinijnq.diari.ui.rememberCuts
import com.vinijnq.diari.ui.rememberStyle
import com.vinijnq.diari.ui.tappable
import java.time.LocalDate

/** Chooses what to read again. What has no day in it stays there, and says so. */
@Composable
internal fun RereadSheet(days: List<LocalDate>, today: LocalDate, onDismiss: () -> Unit, onChoose: (Reread) -> Unit) =
    GlassSheet("Reler um dia", onDismiss) {
        SheetWords("Reler um dia")
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = 6.dp)) {
            for (which in Reread.entries) {
                val there = which.daysIn(days, today)
                Line(
                    which.title,
                    when {
                        there.isEmpty() -> "nada escrito"
                        which.exact -> there.single().let { "${it.dayOfMonth} de ${it.monthSeenFrom(today)}" }
                        there.size == 1 -> "1 dia"
                        else -> "um de ${there.size} dias"
                    },
                    onTap = if (there.isEmpty()) null else ({ onChoose(which) }),
                )
            }
        }
    }

@Composable
private fun Line(title: String, about: String, onTap: (() -> Unit)?) {
    val colors = DiariTheme.colors
    val cuts = rememberCuts()
    Row(
        Modifier.fillMaxWidth().then(if (onTap != null) Modifier.tappable("Abrir", onTap) else Modifier)
            .heightIn(min = 48.dp).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(
            title, Modifier.weight(1f).padding(end = 12.dp),
            style = rememberStyle(cuts.listLine, 24.sp).copy(color = if (onTap == null) colors.soft else colors.text),
        )
        BasicText(about, style = rememberStyle(cuts.month, 22.sp).copy(color = colors.soft))
    }
}

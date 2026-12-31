package com.vinijnq.diari.settings

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vinijnq.diari.ui.Chip
import com.vinijnq.diari.ui.DiariTheme
import com.vinijnq.diari.ui.Rhythm
import com.vinijnq.diari.ui.glass.DiariGlassGlyph
import com.vinijnq.diari.ui.glass.DiariGlassIcon
import com.vinijnq.diari.ui.glass.GlassScene
import com.vinijnq.diari.ui.glass.GlassSearch
import com.vinijnq.diari.ui.glass.SceneTitle
import com.vinijnq.diari.ui.monthName
import com.vinijnq.diari.ui.rememberCuts
import com.vinijnq.diari.ui.rememberStyle
import com.vinijnq.diari.ui.tappable

private enum class Order(val title: String, val description: String, val sort: (List<Model>) -> List<Model>) {
    Popular("Usados", "Mais usados", { it }),
    Smart("Inteligência", "Mais inteligentes", { all -> all.filter { it.intelligence != null }.sortedByDescending { it.intelligence } }),
    Cheap("Preço", "Mais baratos", { all -> all.sortedBy { (it.reads ?: Double.MAX_VALUE) + (it.writes ?: Double.MAX_VALUE) } }),
}

/** Every model that can answer in writing, to look for one by name and pick it. */
@Composable
fun ModelsScreen(settings: Settings, onBack: (() -> Unit)? = null, onChosen: () -> Unit) {
    val search = rememberTextFieldState()
    val list = rememberLazyListState()
    var order by rememberSaveable { mutableStateOf(Order.Popular) }
    // Null while the answer is on its way.
    var fresh by remember { mutableStateOf<Boolean?>(null) }
    var attempt by remember { mutableIntStateOf(0) }
    LaunchedEffect(attempt) {
        fresh = null
        fresh = settings.loadModels()
    }

    val models = settings.models
    val words = search.text.toString().lowercase().split(' ').filter { it.isNotEmpty() }
    val shown = remember(models, words, order) { order.sort(models.orEmpty()).filter { it.matches(words) } }
    LaunchedEffect(words, order) { list.scrollToItem(0) }

    GlassScene(onBack, bottom = { GlassSearch(search, it, Modifier.weight(1f)) }) { room ->
        LazyColumn(
            Modifier.widthIn(max = Rhythm.column).fillMaxSize(),
            list,
            contentPadding = PaddingValues(
                start = Rhythm.margin, end = Rhythm.margin,
                top = room.calculateTopPadding(), bottom = room.calculateBottomPadding(),
            ),
        ) {
            item(key = "titulo") { SceneTitle("Modelo") }
            item(key = "ordem") { Orders(order, Modifier.padding(top = 18.dp, bottom = 12.dp)) { order = it } }
            if (models == null) item(key = "espera") {
                if (fresh == null) Explained("Buscando…")
                else TryAgain("Não consegui buscar os modelos.") { attempt++ }
            } else {
                if (fresh == false) item(key = "velha") {
                    TryAgain("Lista guardada. Os preços podem ter mudado.") { attempt++ }
                }
                if (shown.isNotEmpty()) item(key = "legenda") {
                    BasicText(
                        "Dólares por 1M de tokens, entrada e saída. A nota é da Artificial Analysis.",
                        Modifier.padding(bottom = 6.dp),
                        style = rememberStyle(rememberCuts().hint, 20.sp).copy(color = DiariTheme.colors.soft),
                    )
                }
                if (shown.isEmpty()) item(key = "nada") { Explained("Nenhum modelo com esse nome.") }
                items(shown, key = { it.id }) { model ->
                    ModelLine(model, model.id == settings.model) {
                        settings.choose(model)
                        onChosen()
                    }
                }
            }
        }
    }
}

/** The three orders side by side in one trough, with the chosen one raised out of it. */
@Composable
private fun Orders(order: Order, modifier: Modifier, onOrder: (Order) -> Unit) {
    val colors = DiariTheme.colors
    val cuts = rememberCuts()
    // Letters this big need a line for each.
    val stacked = LocalDensity.current.fontScale > 1.3f
    val cells = @Composable { cell: Modifier ->
        Order.entries.forEach { one ->
            val chosen = one == order
            val lift by animateFloatAsState(if (chosen) 1f else 0f, spring(stiffness = 700f), label = "order")
            Box(
                cell.semantics { selected = chosen; contentDescription = one.description }
                    .tappable("Ordenar") { onOrder(one) }.heightIn(min = 48.dp).padding(vertical = 4.dp)
                    .background((if (colors.dark) colors.hairline else colors.background).copy(alpha = lift), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                BasicText(
                    one.title,
                    Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
                    style = rememberStyle(cuts.weekday.copy(size = 15, optical = 15)).copy(color = if (chosen) colors.text else colors.soft),
                )
            }
        }
    }
    val trough = modifier.fillMaxWidth().background(colors.surface, RoundedCornerShape(26.dp)).padding(horizontal = 4.dp)
    if (stacked) Column(trough) { cells(Modifier.fillMaxWidth()) } else Row(trough) { cells(Modifier.weight(1f)) }
}

@Composable
private fun TryAgain(why: String, onTap: () -> Unit) {
    Column(Modifier.padding(bottom = 12.dp)) {
        Explained(why)
        Chip("Tentar de novo", onTap = onTap)
    }
}

@Composable
private fun ModelLine(model: Model, chosen: Boolean, onTap: () -> Unit) {
    val colors = DiariTheme.colors
    val cuts = rememberCuts()
    val facts = listOfNotNull(
        model.maker,
        model.intelligence?.let { "nota ${Math.round(it)}" },
        model.context?.let { "lê ${tokens(it)}" },
    ).joinToString(", ")
    val spokenFacts = listOfNotNull(
        model.maker,
        model.intelligence?.let { "Inteligência Artificial Analysis: ${Math.round(it)}" },
        model.context?.let { "Contexto: ${tokens(it)}" },
    ).joinToString(". ")
    val compactPrice = when {
        model.isFree -> "Grátis"
        model.reads == null || model.writes == null -> "Preço variável"
        else -> "${dollars(model.reads)} / ${dollars(model.writes).removePrefix("US$ ")}"
    }
    val price = @Composable { at: Modifier ->
        BasicText(
            compactPrice,
            at.semantics { contentDescription = model.priceLine + " por milhão de tokens" },
            style = rememberStyle(cuts.month, 24.sp).copy(color = colors.text),
        )
    }
    val beside = LocalDensity.current.fontScale <= 1.3f
    Column(
        Modifier.fillMaxWidth().semantics { selected = chosen }.tappable("Escolher", onTap)
            .heightIn(min = 64.dp).padding(vertical = 11.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            BasicText(
                model.name,
                Modifier.weight(1f).alignByBaseline(),
                style = rememberStyle(cuts.listLine.copy(weight = if (chosen) cuts.weekday.weight else cuts.listLine.weight), 24.sp)
                    .copy(color = colors.text),
            )
            if (beside) price(Modifier.alignByBaseline())
            if (chosen) DiariGlassIcon(DiariGlassGlyph.Check, Modifier.size(22.dp), color = colors.text)
        }
        if (!beside) price(Modifier)
        BasicText(
            facts, Modifier.semantics { contentDescription = spokenFacts },
            style = rememberStyle(cuts.month, 21.sp).copy(color = colors.soft),
        )
        model.leaves?.let { Explained("Sai do ar: ${it.dayOfMonth} de ${it.monthName}") }
    }
}

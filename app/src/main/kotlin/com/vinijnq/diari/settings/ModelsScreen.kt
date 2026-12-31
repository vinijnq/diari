package com.vinijnq.diari.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vinijnq.diari.ui.DiariTheme
import com.vinijnq.diari.ui.Rhythm
import com.vinijnq.diari.ui.monthName
import com.vinijnq.diari.ui.rememberCuts
import com.vinijnq.diari.ui.rememberStyle
import com.vinijnq.diari.ui.tappable
import com.vinijnq.diari.ui.glass.DiariGlassIcon
import com.vinijnq.diari.ui.glass.DiariGlassGlyph

private enum class Order(val title: String, val description: String, val sort: (List<Model>) -> List<Model>) {
    Popular("Usados", "Mais usados", { it }),
    Smart("Inteligência", "Mais inteligentes", { all -> all.filter { it.intelligence != null }.sortedByDescending { it.intelligence } }),
    Cheap("Preço", "Mais baratos", { all -> all.sortedBy { (it.reads ?: Double.MAX_VALUE) + (it.writes ?: Double.MAX_VALUE) } }),
}

/** Every model that can answer in writing, to look for one by name and pick it. */
@OptIn(ExperimentalLayoutApi::class)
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

    SecondaryScene(
        headerEstimate = 150.dp,
        header = { backdrop ->
            SecondaryBar("Modelo", backdrop, onBack)
            SecondarySearch(search, backdrop)
        },
    ) { top ->
        LazyColumn(
            Modifier.widthIn(max = Rhythm.column).fillMaxSize(),
            list,
            contentPadding = PaddingValues(
                start = Rhythm.margin,
                end = Rhythm.margin,
                top = top,
                bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 32.dp,
            ),
        ) {
            item(key = "ordem") {
                FlowRow(
                    Modifier.fillMaxWidth().padding(bottom = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) { Order.entries.forEach { OrderName(it, it == order) { order = it } } }
            }
            if (models == null) item(key = "espera") {
                if (fresh == null) Explained("Buscando…")
                else TryAgain("Não consegui buscar os modelos.") { attempt++ }
            } else {
                if (fresh == false) item(key = "velha") {
                    TryAgain("Lista em cache. Preços podem ter mudado.") { attempt++ }
                }
                if (shown.isNotEmpty()) item(key = "legenda") {
                    BasicText(
                        "US$/1M tokens · entrada/saída · nota AA",
                        Modifier.padding(vertical = 4.dp).semantics {
                            contentDescription = "Preços em dólares por milhão de tokens de entrada e saída. AA é a nota da Artificial Analysis."
                        },
                        style = rememberStyle(rememberCuts().hint.copy(size = 12, optical = 12), 18.sp).copy(color = DiariTheme.colors.soft),
                    )
                }
                if (shown.isEmpty()) item(key = "nada") { Explained("Sem resultados") }
                items(shown, key = { it.id }) { model ->
                    ModelLine(model, model.id == settings.model) {
                        settings.choose(model)
                        onChosen()
                    }
                    SecondaryRule()
                }
            }
        }
    }
}

@Composable
private fun OrderName(order: Order, chosen: Boolean, onTap: () -> Unit) {
    val colors = DiariTheme.colors
    val cuts = rememberCuts()
    BasicText(
        order.title,
        Modifier.semantics { selected = chosen; contentDescription = order.description }.tappable("Ordenar", onTap)
            .background(if (chosen) colors.selection else androidx.compose.ui.graphics.Color.Transparent, RoundedCornerShape(24.dp))
            .heightIn(min = 48.dp).padding(horizontal = 12.dp, vertical = 10.dp),
        style = rememberStyle(cuts.hint.copy(weight = if (chosen) cuts.weekday.weight else cuts.hint.weight))
            .copy(color = if (chosen) colors.text else colors.soft),
    )
}

@Composable
private fun TryAgain(why: String, onTap: () -> Unit) {
    Column(Modifier.padding(bottom = 12.dp)) {
        Explained(why)
        Act("Tentar de novo", onTap = onTap)
    }
}

@Composable
private fun ModelLine(model: Model, chosen: Boolean, onTap: () -> Unit) {
    val colors = DiariTheme.colors
    val cuts = rememberCuts()
    val facts = listOfNotNull(
        model.maker,
        model.intelligence?.let { "AA ${Math.round(it)}" },
        model.context?.let { "Contexto ${tokens(it)}" },
    ).joinToString(" · ")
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
    Column(
        Modifier.fillMaxWidth().semantics { selected = chosen }.tappable("Escolher", onTap)
            .heightIn(min = 64.dp).padding(vertical = 10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            BasicText(
                model.name,
                Modifier.weight(1f),
                style = rememberStyle(cuts.listLine.copy(weight = if (chosen) cuts.weekday.weight else cuts.listLine.weight), 24.sp)
                    .copy(color = colors.text),
            )
            if (chosen) DiariGlassIcon(DiariGlassGlyph.Check, Modifier.size(22.dp), color = colors.text)
        }
        BasicText(
            compactPrice,
            Modifier.semantics { contentDescription = model.priceLine + " por milhão de tokens" },
            style = rememberStyle(cuts.hint, 21.sp).copy(color = colors.text),
        )
        BasicText(
            facts, Modifier.semantics { contentDescription = spokenFacts },
            style = rememberStyle(cuts.hint, 20.sp).copy(color = colors.soft),
        )
        model.leaves?.let { Explained("Sai do ar: ${it.dayOfMonth} de ${it.monthName}") }
    }
}

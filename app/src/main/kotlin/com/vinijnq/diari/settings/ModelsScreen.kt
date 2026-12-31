package com.vinijnq.diari.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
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
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vinijnq.diari.page.pageTop
import com.vinijnq.diari.ui.DiariTheme
import com.vinijnq.diari.ui.Field
import com.vinijnq.diari.ui.Rhythm
import com.vinijnq.diari.ui.monthName
import com.vinijnq.diari.ui.rememberCuts
import com.vinijnq.diari.ui.rememberStyle
import com.vinijnq.diari.ui.tappable

private enum class Order(val title: String, val sort: (List<Model>) -> List<Model>) {
    Popular("Mais usados", { it }),
    Smart("Mais inteligentes", { all -> all.filter { it.intelligence != null }.sortedByDescending { it.intelligence } }),
    Cheap("Mais baratos", { all -> all.sortedBy { (it.reads ?: Double.MAX_VALUE) + (it.writes ?: Double.MAX_VALUE) } }),
}

/** Every model that can answer in writing, to look for one by name and pick it. */
@Composable
fun ModelsScreen(settings: Settings, onChosen: () -> Unit) {
    val cuts = rememberCuts()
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

    Box(Modifier.fillMaxSize().imePadding(), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = Rhythm.column).fillMaxSize()) {
            Column(Modifier.pageTop()) {
                BigTitle("Modelo")
                Field(search, "Procurar", rememberStyle(cuts.body, 28.sp), Modifier.padding(top = 18.dp).fillMaxWidth())
                Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                    Order.entries.forEach { OrderName(it, it == order) { order = it } }
                }
            }
            LazyColumn(
                Modifier.fillMaxSize(),
                list,
                contentPadding = PaddingValues(
                    start = Rhythm.margin,
                    end = Rhythm.margin,
                    bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 40.dp,
                ),
            ) {
                if (models == null) item(key = "espera") {
                    if (fresh == null) Explained("Buscando a lista…")
                    else TryAgain("Não consegui buscar a lista. Vê se tu tá com internet.") { attempt++ }
                } else {
                    if (fresh == false) item(key = "velha") {
                        TryAgain("Essa lista é da última vez que tu abriu. Os preços podem ter mudado.") { attempt++ }
                    }
                    else if (words.isEmpty()) item(key = "legenda") {
                        Explained(
                            "Preço por milhão de tokens, os pedaços de palavra que o modelo conta. A inteligência é a nota da Artificial Analysis.",
                            Modifier.padding(bottom = 14.dp),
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
}

@Composable
private fun OrderName(order: Order, chosen: Boolean, onTap: () -> Unit) {
    val colors = DiariTheme.colors
    val cuts = rememberCuts()
    BasicText(
        order.title,
        Modifier.semantics { selected = chosen }.tappable("Ordenar", onTap).padding(vertical = 12.dp),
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
        model.intelligence?.let { "inteligência ${Math.round(it)}" },
        model.context?.let { "lê até ${tokens(it)}" },
    ).joinToString(", ")
    Column(Modifier.fillMaxWidth().semantics { selected = chosen }.tappable("Escolher", onTap).padding(vertical = 11.dp)) {
        Row {
            BasicText(
                model.name,
                Modifier.weight(1f),
                style = rememberStyle(cuts.listLine.copy(weight = if (chosen) cuts.weekday.weight else cuts.listLine.weight), 24.sp)
                    .copy(color = colors.text),
            )
            if (chosen) Explained("em uso", Modifier.padding(start = 12.dp, top = 2.dp))
        }
        BasicText(model.priceLine, style = rememberStyle(cuts.month, 22.sp).copy(color = colors.text))
        Explained(facts)
        model.leaves?.let { Explained("Sai do ar em ${it.dayOfMonth} de ${it.monthName}") }
    }
}

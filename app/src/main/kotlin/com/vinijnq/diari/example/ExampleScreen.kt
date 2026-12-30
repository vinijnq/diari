package com.vinijnq.diari.example

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vinijnq.diari.page.PageEnd
import com.vinijnq.diari.page.PageFrame
import com.vinijnq.diari.page.pageTop
import com.vinijnq.diari.ui.DiariTheme
import com.vinijnq.diari.ui.rememberCuts
import com.vinijnq.diari.ui.rememberStyle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * How the marks and the questions will look and move. The AI does not exist yet, so the text is made up, the
 * questions are fixed, and nothing here is saved or mixed with the real days.
 */
@Composable
fun ExampleScreen() {
    val passages = remember { examplePassages() }
    var finished by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    PageFrame(
        end = if (finished) PageEnd.Closed else PageEnd.Open,
        onFinish = { finished = true },
        onTapBelow = { passages.forEach { it.close() } },
        scroll = rememberScrollState(),
        header = { ExampleHeader() },
    ) {
        Column {
            passages.forEach { passage ->
                MarkedParagraph(
                    passage = passage,
                    onTapMark = {
                        val opens = !passage.open
                        passages.forEach { it.close() }
                        if (opens) passage.openUp()
                    },
                )
            }
        }
    }

    LaunchedEffect(finished) {
        if (!finished) return@LaunchedEffect
        delay(280)
        passages.forEach { passage ->
            scope.launch { passage.dots.animateTo(1f, tween(620, easing = FastOutSlowInEasing)) }
            delay(140)
        }
    }
}

@Composable
private fun ExampleHeader() {
    val colors = DiariTheme.colors
    val cuts = rememberCuts()
    Box(Modifier.pageTop()) {
        Column {
            BasicText(
                "Exemplo",
                Modifier.semantics { heading() },
                style = rememberStyle(cuts.day.copy(size = 44, optical = 44)).copy(color = colors.text),
            )
            BasicText(
                "Texto inventado e perguntas fixas, só pra ver como vai ficar. Nada daqui vai pro teu diário. " +
                    "Puxa a página pra cima no fim do texto.",
                Modifier.padding(top = 10.dp),
                style = rememberStyle(cuts.month, 21.sp).copy(color = colors.soft),
            )
        }
    }
}

private fun examplePassages() = listOf(
    Passage(
        text = "Acordei com o barulho da chuva e fiquei uns minutos só ouvindo.",
        marked = "barulho da chuva",
        question = "O que te fez levantar no fim?",
        space = Space.None,
    ),
    Passage(
        text = "De tarde fui comprar pão e voltei pelo caminho mais longo, sem pressa nenhuma.",
        marked = "caminho mais longo",
        question = "O que tem nesse caminho que o outro não tem?",
        space = Space.Pause,
    ),
    Passage(
        text = "Minha vó ligou de noite. A gente riu de uma história que eu já conhecia.",
        marked = "uma história",
        question = "Em que parte da história vocês riram?",
        space = Space.Paragraph,
    ),
)


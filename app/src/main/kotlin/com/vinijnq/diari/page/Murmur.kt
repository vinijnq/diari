package com.vinijnq.diari.page

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vinijnq.diari.ai.Questions
import com.vinijnq.diari.ai.Trouble
import com.vinijnq.diari.ui.DiariTheme
import com.vinijnq.diari.ui.Rhythm
import com.vinijnq.diari.ui.rememberCuts
import com.vinijnq.diari.ui.rememberStyle
import com.vinijnq.diari.ui.tappable
import java.time.LocalDate
import kotlin.math.PI
import kotlin.math.cos

private enum class Says { Nothing, Thinking, Trouble, NoQuestion, Above, Care }

/** The only place where the AI shows up outside of its marks: a line under the end of the day, when there is a reason. */
@Composable
fun Murmur(
    questions: Questions,
    date: LocalDate,
    unanswered: Int,
    onShowMarks: () -> Unit,
    onSettings: () -> Unit,
    onCloseMarks: () -> Unit,
) = Column {
    val reading = questions.of(date)
    val trouble = questions.trouble?.takeIf { it.first == Questions.Busy.WithTheDay }?.second
    val says = when {
        reading.care -> Says.Care
        questions.busy == Questions.Busy.WithTheDay -> Says.Thinking
        trouble != null -> Says.Trouble
        reading.readFrom != null && reading.marks.isEmpty() -> Says.NoQuestion
        unanswered > 0 -> Says.Above
        else -> Says.Nothing
    }
    AnimatedContent(
        says,
        Modifier.fillMaxWidth().padding(horizontal = Rhythm.margin).semantics { liveRegion = LiveRegionMode.Polite },
        transitionSpec = { fadeIn(tween(400, 120)) togetherWith fadeOut(tween(200)) },
        label = "murmur",
    ) { now ->
        when (now) {
            Says.Nothing -> Unit
            Says.Thinking -> ThinkingDots("Lendo o dia", Modifier.padding(vertical = 18.dp))
            Says.Trouble -> TroubleLine(trouble ?: return@AnimatedContent, questions::read, onSettings)
            Says.NoQuestion -> Quiet("Li. Hoje eu não tenho pergunta.")
            Says.Above -> Quiet(
                if (unanswered == 1) "Tem uma marca lá em cima" else "Tem marcas lá em cima",
                Modifier.tappable("Ver as marcas", onShowMarks),
            )
            Says.Care -> Care()
        }
    }
    if (reading.readFrom != null && !reading.care && questions.busy != Questions.Busy.WithTheDay) {
        StartOver(onAsk = onCloseMarks, onStartOver = questions::startOver)
    }
}

/** Asks first, because the answers are his and do not come back. */
@Composable
private fun StartOver(onAsk: () -> Unit, onStartOver: () -> Unit) {
    var asking by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(horizontal = Rhythm.margin)) {
        if (!asking) {
            Quiet("Refazer as perguntas", Modifier.tappable("Refazer as perguntas") { onAsk(); asking = true })
        } else {
            Quiet("Apaga as perguntas e as tuas respostas desse dia?")
            Row(horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                Quiet("Apagar e refazer", Modifier.tappable("Apagar e refazer", onStartOver), DiariTheme.colors.text)
                Quiet("Deixar", Modifier.tappable("Deixar como está") { asking = false })
            }
        }
    }
}

/** At the end of an open question: the way to the next one, or why there is none. */
@Composable
fun Deeper(questions: Questions, spot: Spot, onSettings: () -> Unit) {
    val here = Questions.Busy.With(spot.id)
    val trouble = questions.trouble?.takeIf { it.first == here }?.second
    when {
        questions.busy == here -> ThinkingDots("Pensando na próxima pergunta")
        trouble != null -> TroubleLine(trouble, { questions.goDeeper(spot.id) }, onSettings)
        spot.done -> Quiet("Aqui eu não tenho mais o que perguntar.")
        spot.answered.last() && questions.busy == null -> BasicText(
            "Mais fundo",
            Modifier.tappable("Mais uma pergunta") { questions.goDeeper(spot.id) }.touchHeight(),
            style = rememberStyle(rememberCuts().question).copy(color = DiariTheme.colors.ai),
        )
    }
}

/** Tall enough for a finger, with the words in the middle. */
private fun Modifier.touchHeight() = heightIn(min = 48.dp).wrapContentHeight()

@Composable
private fun Quiet(text: String, modifier: Modifier = Modifier, color: Color = DiariTheme.colors.soft) {
    BasicText(
        text,
        modifier.touchHeight(),
        style = rememberStyle(rememberCuts().month, 22.sp).copy(color = color),
    )
}

@Composable
private fun TroubleLine(trouble: Trouble.Kind, onAgain: () -> Unit, onSettings: () -> Unit) {
    val (text, inSettings) = when (trouble) {
        Trouble.Kind.NotSetUp -> "Pra eu ler o teu dia, falta a chave do OpenRouter e o modelo." to true
        Trouble.Kind.Offline -> "Não consegui falar com o modelo. Toca pra tentar de novo." to false
        Trouble.Kind.BadKey -> "O OpenRouter não aceitou a tua chave. Toca pra trocar." to true
        Trouble.Kind.NoCredit -> "Acabou o crédito no OpenRouter. Toca pra tentar de novo." to false
        Trouble.Kind.Refused -> "O modelo se recusou a ler. Toca pra escolher outro." to true
        Trouble.Kind.Busy -> "O modelo não tá respondendo agora. Toca pra tentar de novo." to false
        Trouble.Kind.NoPrivateHome ->
            "Não achei quem rode esse modelo sem guardar o que tu escreve. Toca pra escolher outro." to true
        Trouble.Kind.Confused -> "Esse modelo não deu conta. Toca pra escolher um mais forte." to true
    }
    Quiet(text, Modifier.tappable(if (inSettings) "Abrir a config" else "Tentar de novo", if (inSettings) onSettings else onAgain))
}

/** The same dots as the marks, coming and going while there is something to wait for. */
@Composable
private fun ThinkingDots(label: String, modifier: Modifier = Modifier) {
    val color = DiariTheme.colors.ai
    val time by rememberInfiniteTransition(label = "dots").animateFloat(
        0f, 1f, infiniteRepeatable(tween(2200, easing = LinearEasing)), label = "wave",
    )
    Canvas(modifier.height(12.dp).semantics { contentDescription = label }) {
        val radius = 0.95.dp.toPx()
        val step = (28.dp.toPx() - 2 * radius) / (DOTS - 1)
        for (i in 0 until DOTS) {
            val wave = (1 - cos(2 * PI * (time - i / (DOTS * 1.6))).toFloat()) / 2
            drawCircle(color, radius * (0.7f + 0.5f * wave), Offset(radius + i * step, center.y), alpha = 0.2f + 0.8f * wave)
        }
    }
}

private const val DOTS = 7

/**
 * Shown when a day has signs that he may be in danger, in place of any question. These words are written here and not
 * by a model, so that they are always the same and always right.
 */
@Composable
private fun Care() {
    val context = LocalContext.current
    val style = rememberStyle(rememberCuts().body, 28.sp).copy(color = DiariTheme.colors.text)
    val link = rememberStyle(rememberCuts().weekday, 24.sp).copy(color = DiariTheme.colors.text)
    fun open(action: String, address: String) = try {
        context.startActivity(Intent(action, Uri.parse(address)))
    } catch (_: ActivityNotFoundException) {
        // The number and the address are on the page either way.
    }
    Column(Modifier.padding(top = 12.dp)) {
        BasicText(
            "Pelo que tu escreveu, fiquei com medo de tu estar pensando em te machucar ou em não viver mais. Posso " +
                "ter lido errado, mas prefiro falar.\n\n" +
                "Não fica sem ninguém agora. Chama uma pessoa em quem tu confia e conta isso pra ela, e deixa longe de " +
                "ti o que tu poderia usar pra te machucar. No 188, o CVV conversa contigo de graça, a qualquer hora. " +
                "Se o perigo for agora, liga pro 192.",
            style = style,
        )
        BasicText(
            "Ligar pro CVV, 188",
            Modifier.padding(top = 8.dp).tappable("Ligar") { open(Intent.ACTION_DIAL, "tel:188") }.touchHeight(),
            style = link,
        )
        BasicText(
            "Conversar por chat, cvv.org.br/chat",
            Modifier.tappable("Abrir o chat") { open(Intent.ACTION_VIEW, "https://cvv.org.br/chat") }.touchHeight(),
            style = link,
        )
    }
}

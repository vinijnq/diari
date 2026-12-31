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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import com.vinijnq.diari.ai.Pin
import com.vinijnq.diari.ai.Questions
import com.vinijnq.diari.ai.Trouble
import com.vinijnq.diari.ui.BigButton
import com.vinijnq.diari.ui.Chip
import com.vinijnq.diari.ui.Choices
import com.vinijnq.diari.ui.DiariTheme
import com.vinijnq.diari.ui.Rhythm
import com.vinijnq.diari.ui.Tone
import com.vinijnq.diari.ui.glass.GlassSheet
import com.vinijnq.diari.ui.glass.SheetWords
import com.vinijnq.diari.ui.rememberCuts
import com.vinijnq.diari.ui.rememberStyle
import java.time.LocalDate
import kotlin.math.PI
import kotlin.math.cos

private enum class Says { Nothing, Thinking, Trouble, Above, Care }

/** The only place where the AI shows up outside of its marks: a line under the end of the day, when there is a reason. */
@Composable
fun Murmur(
    questions: Questions,
    date: LocalDate,
    unanswered: Int,
    onShowMarks: () -> Unit,
    onSettings: () -> Unit,
    onCloseMarks: () -> Unit,
    onPin: (Pin) -> Unit,
) = Column {
    val reading = questions.of(date)
    val trouble = questions.trouble?.takeIf { it.first == Questions.Busy.WithTheDay }?.second
    val says = when {
        reading.care -> Says.Care
        questions.busy == Questions.Busy.WithTheDay -> Says.Thinking
        trouble != null -> Says.Trouble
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
            Says.Above -> Chip(
                if (unanswered == 1) "1 pergunta lá em cima" else "$unanswered perguntas lá em cima",
                tone = Tone.Ai, onTap = onShowMarks,
            )
            Says.Care -> Care()
        }
    }
    if (!reading.care) PinLines(questions.pins, date, today = date, onPin)
    if (reading.readFrom != null && !reading.care && questions.busy != Questions.Busy.WithTheDay) {
        StartOver(onAsk = onCloseMarks, onStartOver = questions::startOver)
    }
}

/** Asks first, because the answers are his and do not come back. */
@Composable
private fun StartOver(onAsk: () -> Unit, onStartOver: () -> Unit) {
    var asking by remember { mutableStateOf(false) }
    Chip("Refazer as perguntas", Modifier.padding(horizontal = Rhythm.margin)) { onAsk(); asking = true }
    if (asking) GlassSheet("Refazer as perguntas", onDismiss = { asking = false }) {
        SheetWords("Refazer as perguntas?", "As perguntas e as tuas respostas desse dia são apagadas. O texto fica como está.")
        Choices { part ->
            BigButton("Deixar", part(1f), Tone.Quiet) { asking = false }
            BigButton("Apagar e refazer", part(1.6f), Tone.Danger) { asking = false; onStartOver() }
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
        spot.done -> Unit
        spot.answered.last() && questions.busy == null -> Chip("Mais fundo", tone = Tone.Ai) { questions.goDeeper(spot.id) }
    }
}

/** What went wrong, in few words, and the one thing to do about it. */
@Composable
private fun TroubleLine(trouble: Trouble.Kind, onAgain: () -> Unit, onSettings: () -> Unit) {
    val (why, act, inSettings) = when (trouble) {
        Trouble.Kind.NotSetUp -> Triple(null, "Configurar IA", true)
        Trouble.Kind.Offline -> Triple("Sem conexão.", "Tentar de novo", false)
        Trouble.Kind.BadKey -> Triple("O OpenRouter não aceitou a chave.", "Trocar a chave", true)
        Trouble.Kind.NoCredit -> Triple("Acabou o crédito no OpenRouter.", "Tentar de novo", false)
        Trouble.Kind.Refused -> Triple("O modelo se recusou a ler.", "Trocar o modelo", true)
        Trouble.Kind.Busy -> Triple("O modelo não tá respondendo.", "Tentar de novo", false)
        Trouble.Kind.NoPrivateHome -> Triple("Ninguém roda esse modelo sem guardar o que tu escreve.", "Trocar o modelo", true)
        Trouble.Kind.Confused -> Triple("Esse modelo não deu conta.", "Trocar o modelo", true)
    }
    Column {
        if (why != null) BasicText(why, style = rememberStyle(rememberCuts().month, 22.sp).copy(color = DiariTheme.colors.soft))
        Chip(act, onTap = if (inSettings) onSettings else onAgain)
    }
}

/** The same dots as the marks, coming and going while there is something to wait for. */
@Composable
internal fun ThinkingDots(label: String, modifier: Modifier = Modifier, color: Color = DiariTheme.colors.ai) {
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
    fun open(action: String, address: String) = try {
        context.startActivity(Intent(action, Uri.parse(address)))
    } catch (_: ActivityNotFoundException) {
        // The number and the address are on the page either way.
    }
    Column(Modifier.padding(top = 12.dp)) {
        BasicText(
            "Pelo que tu escreveu, fiquei com medo de tu estar pensando em te machucar ou em não viver mais. Posso " +
                "ter lido errado, mas prefiro falar.",
            style = style,
        )
        // Before the rest of the words, so it is on the screen without looking for it.
        BigButton("Ligar pro CVV, 188", Modifier.padding(top = 18.dp).fillMaxWidth()) { open(Intent.ACTION_DIAL, "tel:188") }
        BigButton("Conversar por chat, cvv.org.br/chat", Modifier.padding(top = 10.dp, bottom = 18.dp).fillMaxWidth(), Tone.Quiet) {
            open(Intent.ACTION_VIEW, "https://cvv.org.br/chat")
        }
        BasicText(
            "Não fica sem ninguém agora. Chama uma pessoa em quem tu confia e conta isso pra ela, e deixa longe de " +
                "ti o que tu poderia usar pra te machucar. No 188, o CVV conversa contigo de graça, a qualquer hora. " +
                "Se o perigo for agora, liga pro 192.",
            style = style,
        )
    }
}

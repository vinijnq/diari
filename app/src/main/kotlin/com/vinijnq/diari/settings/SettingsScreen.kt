package com.vinijnq.diari.settings

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vinijnq.diari.ui.DiariTheme
import com.vinijnq.diari.ui.Rhythm
import com.vinijnq.diari.ui.SecretField
import com.vinijnq.diari.ui.rememberCuts
import com.vinijnq.diari.ui.rememberStyle
import com.vinijnq.diari.ui.tappable
import com.vinijnq.diari.ui.glass.DiariGlassIcon
import com.vinijnq.diari.ui.glass.DiariGlassGlyph
import kotlinx.coroutines.launch

/** A page like the others, with the few things there are to choose. [more] goes under the part about the AI. */
@Composable
fun SettingsScreen(
    settings: Settings,
    onModels: () -> Unit,
    onBack: (() -> Unit)? = null,
    more: @Composable () -> Unit = {},
) {
    LaunchedEffect(settings) { settings.checkAgain() }
    SecondaryScene(
        headerEstimate = 88.dp, sampleBody = false,
        header = { SecondaryBar("Ajustes", it, onBack) },
    ) { top ->
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = top),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                Modifier.widthIn(max = Rhythm.column).fillMaxWidth().padding(horizontal = Rhythm.margin),
                verticalArrangement = Arrangement.spacedBy(22.dp),
            ) {
                BigTitle("Do teu jeito", Modifier.padding(top = 8.dp))
                Explained("A escrita é tua. Escolhe como o Diari te acompanha.")
                SectionTitle("Inteligência artificial")
                ModelChoice(settings, onModels)
                SecondaryRule()
                KeyChoice(settings)
                SectionTitle("Privacidade")
                more()
            }
            Spacer(Modifier.height(48.dp).navigationBarsPadding())
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    BasicText(
        text,
        Modifier.fillMaxWidth().padding(top = 8.dp).semantics { heading() },
        style = rememberStyle(rememberCuts().weekday.copy(size = 16, optical = 16), 22.sp).copy(color = DiariTheme.colors.soft),
    )
}

@Composable
internal fun BigTitle(text: String, modifier: Modifier = Modifier) {
    BasicText(
        text,
        modifier.semantics { heading() },
        style = rememberStyle(rememberCuts().day.copy(size = 36, optical = 36)).copy(color = DiariTheme.colors.text),
    )
}

/** The name of a choice, what is chosen, and what it means. */
@Composable
fun Label(text: String, modifier: Modifier = Modifier) {
    BasicText(text, modifier, style = rememberStyle(rememberCuts().weekday, 24.sp).copy(color = DiariTheme.colors.text))
}

@Composable
fun Explained(text: String, modifier: Modifier = Modifier) {
    BasicText(text, modifier, style = rememberStyle(rememberCuts().month, 21.sp).copy(color = DiariTheme.colors.soft))
}

@Composable
private fun ModelChoice(settings: Settings, onModels: () -> Unit) {
    val colors = DiariTheme.colors
    val value = rememberStyle(rememberCuts().body.copy(size = 20, optical = 20), 28.sp)
    Row(
        Modifier.fillMaxWidth().tappable("Escolher o modelo", onModels).heightIn(min = 56.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Label("Modelo")
            BasicText(
                settings.modelName ?: "Escolher",
                Modifier.padding(top = 4.dp),
                style = value.copy(color = if (settings.modelName == null) colors.soft else colors.text),
            )
        }
        DiariGlassIcon(DiariGlassGlyph.ChevronRight, Modifier.size(20.dp), color = colors.soft)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun KeyChoice(settings: Settings) {
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    // Not saved with the state of the app: a key half typed is written nowhere.
    val field = remember { TextFieldState() }
    val place = remember { FocusRequester() }
    val value = rememberStyle(rememberCuts().body, 28.sp)
    var changing by remember { mutableStateOf(false) }
    var asking by remember { mutableStateOf(false) }
    // What went wrong with a key that was not kept.
    var refused by remember { mutableStateOf<KeyCheck?>(null) }
    val typing = settings.apiKey == null || changing

    fun save() {
        if (asking || field.text.isBlank()) return
        val typed = field.text.toString()
        asking = true
        refused = null
        scope.launch {
            val answer = settings.saveKey(typed)
            asking = false
            if (answer == settings.check && settings.apiKey != null) {
                field.clearText()
                focus.clearFocus()
                changing = false
            } else {
                refused = answer
            }
        }
    }

    Column {
        Label("Chave do OpenRouter")
        AnimatedContent(
            targetState = typing,
            transitionSpec = { fadeIn(spring(stiffness = 500f)) togetherWith fadeOut(spring(stiffness = 1500f)) using SizeTransform(clip = false) },
            label = "key",
        ) { open ->
            Column(Modifier.fillMaxWidth()) {
                if (open) {
                    SecretField(
                        field, "Cola a chave aqui", value, ::save,
                        Modifier.padding(top = 10.dp).fillMaxWidth()
                            .background(DiariTheme.colors.selection, RoundedCornerShape(16.dp))
                            .heightIn(min = 48.dp).padding(horizontal = 12.dp, vertical = 10.dp).focusRequester(place),
                    )
                    if (changing) LaunchedEffect(Unit) { place.requestFocus() }
                } else {
                    BasicText(
                        settings.keyHint.orEmpty(),
                        Modifier.padding(top = 2.dp),
                        style = value.copy(color = DiariTheme.colors.text),
                    )
                }
            }
        }
        val status = when {
            asking -> "Perguntando pro OpenRouter…"
            typing && refused != null -> refused?.words
            typing -> null
            else -> settings.check?.words
        }
        Fading(status) { Explained(it, Modifier.padding(top = 6.dp).semantics { liveRegion = LiveRegionMode.Polite }) }

        val acts = buildList {
            if (typing && field.text.isNotBlank() && !asking) add("Guardar" to ::save)
            if (changing && !asking) add("Deixar a que tava" to { field.clearText(); focus.clearFocus(); refused = null; changing = false })
            if (!typing) {
                add("Trocar" to { changing = true })
                add("Remover" to { settings.removeKey() })
            }
        }
        Fading(acts.ifEmpty { null }, key = { it.map { act -> act.first } }) { shown ->
            FlowRow(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                shown.forEach { (name, act) -> Act(name) { act() } }
            }
        }
        Explained(
            "A chave fica trancada neste celular. Ao terminar o dia ou pedir Mais fundo, o texto do diário vai pelo OpenRouter pro " +
                (settings.modelName ?: "modelo que tu escolher") + ". A leitura pode incluir dias anteriores inteiros. Sem chave, o texto fica no celular.",
            Modifier.padding(top = 14.dp),
        )
    }
}

/** Something to do, written out. The touch reaches further than the word. */
@Composable
fun Act(name: String, modifier: Modifier = Modifier, onTap: () -> Unit) {
    Label(name, modifier.tappable(name, onTap).heightIn(min = 48.dp).padding(vertical = 12.dp))
}

/** Shows [value] while there is one, and makes and closes room for it softly. */
@Composable
fun <T : Any> Fading(value: T?, key: (T) -> Any = { it }, content: @Composable (T) -> Unit) {
    AnimatedContent(
        targetState = value,
        transitionSpec = { fadeIn(spring(stiffness = 500f)) togetherWith fadeOut(spring(stiffness = 1500f)) using SizeTransform(clip = false) },
        contentKey = { it?.let(key) },
        label = "fading",
    ) { shown ->
        if (shown != null) content(shown) else Spacer(Modifier.fillMaxWidth())
    }
}

private val KeyCheck.words: String
    get() = when (this) {
        is KeyCheck.Works ->
            if (left == null) "Chave certa. O saldo da conta tu vê no OpenRouter." else "Chave certa. Ela ainda pode gastar ${dollars(left)}."
        KeyCheck.FreeOnly -> "Chave certa, mas a conta tá sem crédito. Só modelo grátis vai responder."
        KeyCheck.Spent -> "Chave certa, mas o crédito dela acabou. Ela não vai responder até tu aumentar o limite no OpenRouter."
        KeyCheck.Wrong -> "O OpenRouter não aceitou essa chave. Vê se ela veio inteira."
        KeyCheck.Management -> "Essa chave só gerencia outras chaves, não conversa com modelo. Cria uma comum no OpenRouter."
        KeyCheck.NotKept -> "A chave tá certa, mas o celular não conseguiu guardar. Tenta de novo."
        KeyCheck.NoAnswer -> "Guardei, mas não consegui conferir agora. Confiro de novo quando tu abrir esta tela."
    }

package com.vinijnq.diari.settings

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vinijnq.diari.ui.Chip
import com.vinijnq.diari.ui.DiariTheme
import com.vinijnq.diari.ui.Rhythm
import com.vinijnq.diari.ui.SecretField
import com.vinijnq.diari.ui.Tone
import com.vinijnq.diari.ui.glass.DiariGlassGlyph
import com.vinijnq.diari.ui.glass.DiariGlassIcon
import com.vinijnq.diari.ui.glass.GlassScene
import com.vinijnq.diari.ui.glass.SceneTitle
import com.vinijnq.diari.ui.rememberCuts
import com.vinijnq.diari.ui.rememberStyle
import com.vinijnq.diari.ui.tappable
import kotlinx.coroutines.launch

/** The few things there are to choose, each kind on its own sheet of paper. [more] goes under the part about the AI. */
@Composable
fun SettingsScreen(
    settings: Settings,
    onModels: () -> Unit,
    onBack: (() -> Unit)? = null,
    more: @Composable () -> Unit = {},
) {
    LaunchedEffect(settings) { settings.checkAgain() }
    // A key is typed here, so the glass of this screen does not look at it.
    GlassScene(onBack, sampled = false) { room ->
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(room),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                Modifier.widthIn(max = Rhythm.column).fillMaxWidth().padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                SceneTitle("Ajustes", Modifier.padding(start = Rhythm.margin - 16.dp, bottom = 6.dp))
                Paper {
                    ModelChoice(settings, onModels)
                    KeyChoice(settings)
                }
                Explained(
                    "Ao terminar o dia ou pedir Mais fundo, o texto vai pro modelo pelo OpenRouter, e podem ir " +
                        "dias anteriores inteiros. Sem chave, nada sai do celular.",
                    Modifier.padding(horizontal = Rhythm.margin - 16.dp).padding(bottom = 14.dp),
                )
                more()
            }
        }
    }
}

/** What belongs together, on a sheet of paper lying on the page. */
@Composable
fun Paper(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) = Column(
    modifier.fillMaxWidth().background(DiariTheme.colors.surface, RoundedCornerShape(26.dp))
        .padding(horizontal = 18.dp, vertical = 8.dp),
    content = content,
)

/** The name of a choice, what is chosen, and what it means. */
@Composable
fun Label(text: String, modifier: Modifier = Modifier) {
    BasicText(text, modifier, style = rememberStyle(rememberCuts().weekday, 24.sp).copy(color = DiariTheme.colors.text))
}

@Composable
fun Explained(text: String, modifier: Modifier = Modifier) {
    BasicText(text, modifier, style = rememberStyle(rememberCuts().month, 22.sp).copy(color = DiariTheme.colors.soft))
}

@Composable
private fun ModelChoice(settings: Settings, onModels: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().tappable("Escolher o modelo", onModels).heightIn(min = 64.dp).padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Label("Modelo")
            Explained(settings.modelName ?: "Escolher")
        }
        DiariGlassIcon(DiariGlassGlyph.ChevronRight, Modifier.size(20.dp), color = DiariTheme.colors.soft)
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
    val colors = DiariTheme.colors
    val value = rememberStyle(rememberCuts().listLine, 25.sp)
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

    Column(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 10.dp)) {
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
                        Modifier.padding(top = 10.dp, bottom = 6.dp).fillMaxWidth()
                            .background(colors.background, RoundedCornerShape(16.dp))
                            .heightIn(min = 52.dp).padding(horizontal = 16.dp, vertical = 13.dp).focusRequester(place),
                    )
                    if (changing) LaunchedEffect(Unit) { place.requestFocus() }
                } else {
                    Explained(settings.keyHint.orEmpty())
                }
            }
        }
        val status = when {
            asking -> "Verificando…"
            typing && refused != null -> refused?.words
            typing -> null
            else -> settings.check?.words
        }
        Fading(status) { Explained(it, Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }

        val acts = buildList {
            if (typing && field.text.isNotBlank() && !asking) add(Triple("Guardar", Tone.Ink, ::save))
            if (changing && !asking) add(
                Triple("Deixar a que tava", Tone.Quiet) { field.clearText(); focus.clearFocus(); refused = null; changing = false },
            )
            if (!typing) {
                add(Triple("Trocar", Tone.Quiet) { changing = true })
                add(Triple("Remover", Tone.Quiet) { settings.removeKey() })
            }
        }
        Fading(acts.ifEmpty { null }, key = { it.map { act -> act.first } }) { shown ->
            FlowRow(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                shown.forEach { (name, tone, act) -> Chip(name, tone = tone) { act() } }
            }
        }
    }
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
            if (left == null) "Chave válida" else "Limite disponível: ${dollars(left)}"
        KeyCheck.FreeOnly -> "Sem crédito. Só modelos grátis."
        KeyCheck.Spent -> "Limite esgotado. Aumenta no OpenRouter."
        KeyCheck.Wrong -> "O OpenRouter não aceitou a chave."
        KeyCheck.Management -> "Usa uma chave de API, não de gerenciamento."
        KeyCheck.NotKept -> "Não consegui guardar. Tenta de novo."
        KeyCheck.NoAnswer -> "Guardada. Verificação pendente."
    }

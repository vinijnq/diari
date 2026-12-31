package com.vinijnq.diari.settings

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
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
                Modifier.widthIn(max = Rhythm.column).fillMaxWidth().padding(horizontal = Rhythm.margin, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ModelChoice(settings, onModels)
                SecondaryRule()
                KeyChoice(settings)
                SecondaryRule()
                more()
            }
            Spacer(Modifier.height(48.dp).navigationBarsPadding())
        }
    }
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
    val value = rememberStyle(rememberCuts().body, 24.sp).copy(color = colors.soft)
    BoxWithConstraints(
        Modifier.fillMaxWidth().tappable("Escolher o modelo", onModels).heightIn(min = 56.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        val stacked = LocalDensity.current.fontScale > 1.3f || maxWidth < 260.dp
        Row(
            Modifier.fillMaxWidth().padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (stacked) {
                Column(Modifier.weight(1f)) {
                    Label("Modelo")
                    BasicText(settings.modelName ?: "Escolher", style = value)
                }
            } else {
                Label("Modelo", Modifier.weight(0.4f))
                BasicText(
                    settings.modelName ?: "Escolher", Modifier.weight(0.6f),
                    style = value.copy(textAlign = TextAlign.End),
                )
            }
            DiariGlassIcon(DiariGlassGlyph.ChevronRight, Modifier.size(20.dp), color = colors.text)
        }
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
    val value = rememberStyle(rememberCuts().body, 25.sp)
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

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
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
                        Modifier.fillMaxWidth()
                            .background(DiariTheme.colors.selection, RoundedCornerShape(16.dp))
                            .heightIn(min = 48.dp).padding(horizontal = 12.dp, vertical = 10.dp).focusRequester(place),
                    )
                    if (changing) LaunchedEffect(Unit) { place.requestFocus() }
                } else {
                    BasicText(
                        settings.keyHint.orEmpty(),
                        Modifier,
                        style = value.copy(color = DiariTheme.colors.text),
                    )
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
            if (typing && field.text.isNotBlank() && !asking) add("Guardar" to ::save)
            if (changing && !asking) add("Deixar a que tava" to { field.clearText(); focus.clearFocus(); refused = null; changing = false })
            if (!typing) {
                add("Trocar" to { changing = true })
                add("Remover" to { settings.removeKey() })
            }
        }
        Fading(acts.ifEmpty { null }, key = { it.map { act -> act.first } }) { shown ->
            FlowRow(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                shown.forEach { (name, act) -> Act(name) { act() } }
            }
        }
        BasicText(
            "Chave protegida no celular. Ao terminar o dia ou pedir Mais fundo, o texto, inclusive dias anteriores inteiros, pode ir ao modelo pelo OpenRouter. Sem chave, fica local.",
            style = rememberStyle(rememberCuts().hint, 20.sp).copy(color = DiariTheme.colors.soft),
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
            if (left == null) "Chave válida" else "Limite disponível: ${dollars(left)}"
        KeyCheck.FreeOnly -> "Sem crédito. Só modelos grátis."
        KeyCheck.Spent -> "Limite esgotado. Aumenta no OpenRouter."
        KeyCheck.Wrong -> "O OpenRouter não aceitou a chave."
        KeyCheck.Management -> "Usa uma chave de API, não de gerenciamento."
        KeyCheck.NotKept -> "Não consegui guardar. Tenta de novo."
        KeyCheck.NoAnswer -> "Guardada. Verificação pendente."
    }

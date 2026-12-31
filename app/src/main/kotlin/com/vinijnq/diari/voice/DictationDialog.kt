package com.vinijnq.diari.voice

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.vinijnq.diari.settings.Explained
import com.vinijnq.diari.ui.DiariTheme
import com.vinijnq.diari.ui.glass.DiariGlassBackdrop
import com.vinijnq.diari.ui.glass.DiariGlassGlyph
import com.vinijnq.diari.ui.glass.DiariGlassIcon
import com.vinijnq.diari.ui.glass.diariGlass
import com.vinijnq.diari.ui.rememberCuts
import com.vinijnq.diari.ui.rememberStyle
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** One 48dp control that can live inside the page's grouped glass capsule without a nested surface. */
@Composable
internal fun DictateButton(
    onTap: () -> Unit,
    backdrop: DiariGlassBackdrop? = null,
    surface: Boolean = false,
    interactionSource: MutableInteractionSource? = null,
) {
    val ownTouches = remember { MutableInteractionSource() }
    val touches = interactionSource ?: ownTouches
    val pressed by touches.collectIsPressedAsState()
    val alpha by animateFloatAsState(if (pressed && interactionSource == null) 0.62f else 1f)
    val shell = if (surface) {
        Modifier.diariGlass(backdrop, interactionSource = touches)
    } else Modifier
    Box(
        Modifier.size(48.dp)
            .then(shell)
            .semantics { contentDescription = "Ditar no celular" }
            .clickable(
                interactionSource = touches,
                indication = null,
                onClickLabel = "Abrir o ditado",
                role = Role.Button,
                onClick = onTap,
            ),
        contentAlignment = Alignment.Center,
    ) {
        DiariGlassIcon(DiariGlassGlyph.Microphone, Modifier.graphicsLayer { this.alpha = alpha })
    }
}

private enum class Phase { Start, Asking, Download, Record, Decode, Draft }

@Composable
internal fun DictationDialog(engine: DictationEngine, onDismiss: () -> Unit, onInsert: (String) -> Boolean) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val dismiss by rememberUpdatedState(onDismiss)
    var phase by remember { mutableStateOf(Phase.Start) }
    var askingFrom by remember { mutableStateOf(Phase.Start) }
    var inserting by remember { mutableStateOf(false) }
    var ready by remember { mutableStateOf(engine.modelReady) }
    var value by remember { mutableIntStateOf(0) }
    var failure by remember { mutableStateOf<String?>(null) }
    var draft by remember { mutableStateOf("") }
    var stop by remember { mutableStateOf<RecordingStop?>(null) }
    var work by remember { mutableStateOf<Job?>(null) }

    fun cancel() {
        stop?.stop()
        work?.cancel()
        dismiss()
    }

    fun download() {
        if (phase != Phase.Start) return
        phase = Phase.Download
        value = 0
        failure = null
        work = scope.launch {
            try {
                engine.prepare { percent -> withContext(Dispatchers.Main.immediate) { value = percent } }
                ready = engine.modelReady
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                failure = "Não consegui baixar o modelo. Confere a conexão e o espaço no celular."
            }
            phase = Phase.Start
        }
    }

    fun record() {
        if (phase != Phase.Start && phase != Phase.Asking && phase != Phase.Draft) return
        val recording = RecordingStop()
        stop = recording
        phase = Phase.Record
        value = 0
        draft = ""
        failure = null
        work = scope.launch {
            try {
                draft = engine.dictate(
                    recording,
                    onSeconds = { seconds -> withContext(Dispatchers.Main.immediate) { value = seconds } },
                    onDecoding = { withContext(Dispatchers.Main.immediate) { phase = Phase.Decode } },
                )
                if (draft.isBlank()) {
                    failure = "Não peguei nenhuma fala. Tenta gravar de novo."
                    phase = Phase.Start
                } else {
                    phase = Phase.Draft
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (problem: DictationFailure) {
                ready = engine.modelReady
                failure = problem.message
                phase = Phase.Start
            } catch (_: Exception) {
                failure = "Não consegui transcrever. Tenta gravar de novo."
                phase = Phase.Start
            } catch (_: LinkageError) {
                failure = "O motor de ditado não tá disponível neste aparelho."
                phase = Phase.Start
            } finally {
                stop = null
            }
        }
    }

    val microphone = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        if (phase == Phase.Asking) {
            if (allowed) record() else {
                phase = askingFrom
                failure = "Permite o microfone nos ajustes do Android pra ditar."
            }
        }
    }

    fun startRecording() {
        if (phase != Phase.Start && phase != Phase.Draft) return
        if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            record()
        } else {
            askingFrom = phase
            phase = Phase.Asking
            failure = null
            microphone.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    DisposableEffect(owner) {
        // Also interrupt a recording if the app is minimized, locked or recreated.
        val listener = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_STOP) cancel() }
        owner.lifecycle.addObserver(listener)
        onDispose {
            owner.lifecycle.removeObserver(listener)
            stop?.stop()
            work?.cancel()
        }
    }

    val colors = DiariTheme.colors
    val cuts = rememberCuts()
    val shape = RoundedCornerShape(30.dp)
    Dialog(
        onDismissRequest = ::cancel,
        properties = DialogProperties(
            dismissOnClickOutside = phase == Phase.Start,
            usePlatformDefaultWidth = false,
            securePolicy = SecureFlagPolicy.Inherit,
        ),
    ) {
        BoxWithConstraints(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp),
            contentAlignment = Alignment.Center,
        ) {
            // Small/landscape windows and large accessibility text get a single scroll rail.
            // No fixed footer can hide Cancel or the confirmation action there.
            val compact = maxHeight < 500.dp || LocalDensity.current.fontScale >= 1.5f
            val wholeScroll = if (compact) Modifier.verticalScroll(rememberScrollState()) else Modifier
            // A platform Dialog lives in another window, so it cannot sample the page's glass backdrop.
            // The shared glass modifier supplies its opaque, accessible fallback here.
            Column(
                Modifier.widthIn(max = 420.dp).fillMaxWidth()
                    .diariGlass(backdrop = null, shape = shape)
                    .then(wholeScroll)
                    .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                Column(
                    if (compact) Modifier else Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                ) {
                    VoiceHeading(phase == Phase.Record)

                    when (phase) {
                        Phase.Start -> if (ready) {
                            Explained("Fala do teu jeito. O texto é transcrito aqui no celular, sem correção automática.")
                        } else {
                            Explained("Baixa o modelo de português uma vez (34 MB). Depois, dá pra ditar sem internet.")
                        }
                        Phase.Asking -> PhaseText("Preciso do microfone pra gravar.")
                        Phase.Download -> DownloadMeter(value)
                        Phase.Record -> RecordingMeter(value)
                        Phase.Decode -> PhaseText("Transcrevendo no celular…")
                        Phase.Draft -> {
                            Explained("Confere o que o modelo ouviu. O texto entra no diário do jeito que foi transcrito.")
                            Column(
                                Modifier.fillMaxWidth()
                                    .background(colors.background, RoundedCornerShape(18.dp))
                                    .border(1.dp, colors.hairline.copy(alpha = 0.55f), RoundedCornerShape(18.dp))
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Overline("TRANSCRIÇÃO")
                                // Keep exactly the engine's words: the preview is never an input field or a rewriting pass.
                                val previewScroll = if (compact) Modifier else Modifier.heightIn(max = 220.dp)
                                    .verticalScroll(rememberScrollState())
                                BasicText(
                                    draft,
                                    Modifier.fillMaxWidth().then(previewScroll),
                                    style = rememberStyle(cuts.body, 27.sp).copy(color = colors.text),
                                )
                            }
                        }
                    }
                    failure?.let {
                        BasicText(
                            it,
                            Modifier.fillMaxWidth()
                                .background(colors.selection, RoundedCornerShape(14.dp))
                                .padding(14.dp)
                                .semantics { liveRegion = LiveRegionMode.Polite },
                            style = rememberStyle(cuts.month, 22.sp).copy(color = colors.text),
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    when (phase) {
                        Phase.Start -> if (ready) {
                            VoiceAction("Gravar", glyph = DiariGlassGlyph.Microphone, onTap = ::startRecording)
                        } else VoiceAction("Baixar modelo", onTap = ::download)

                        Phase.Record -> VoiceAction("Parar e transcrever", glyph = DiariGlassGlyph.Stop) {
                            stop?.stop()
                            phase = Phase.Decode
                        }

                        Phase.Draft -> {
                            VoiceAction("Adicionar ao dia", glyph = DiariGlassGlyph.Check) {
                                if (!inserting) {
                                    inserting = true
                                    if (onInsert(draft)) dismiss() else {
                                        inserting = false
                                        failure = "Não consegui adicionar. O texto do dia não mudou."
                                    }
                                }
                            }
                            VoiceAction("Gravar de novo", prominent = false, onTap = ::startRecording)
                        }
                        else -> Unit
                    }
                    VoiceAction(
                        if (phase == Phase.Start) "Fechar" else "Cancelar",
                        prominent = false,
                        onTap = ::cancel,
                    )
                }
            }
        }
    }
}

@Composable
private fun VoiceHeading(recording: Boolean) {
    val colors = DiariTheme.colors
    val cuts = rememberCuts()
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Overline("NO APARELHO")
            BasicText(
                "Ditado",
                Modifier.semantics { heading() },
                style = rememberStyle(cuts.day.copy(size = 35, optical = 35)).copy(color = colors.text),
            )
        }
        Box(
            Modifier.size(58.dp)
                .background(colors.selection, CircleShape)
                .border(1.dp, colors.hairline.copy(alpha = 0.55f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            DiariGlassIcon(
                DiariGlassGlyph.Microphone,
                modifier = Modifier.size(28.dp),
                color = if (recording) recordingInk(colors.dark) else colors.glassContent,
            )
        }
    }
}

@Composable
private fun Overline(label: String) {
    BasicText(
        label,
        style = rememberStyle(rememberCuts().hint.copy(size = 12, weight = 600)).copy(
            color = DiariTheme.colors.soft,
            letterSpacing = 1.4.sp,
        ),
    )
}

@Composable
private fun PhaseText(label: String) {
    Explained(label, Modifier.semantics { liveRegion = LiveRegionMode.Polite })
}

@Composable
private fun DownloadMeter(percent: Int) {
    val colors = DiariTheme.colors
    val cuts = rememberCuts()
    val value = percent.coerceIn(0, 100)
    val fraction by animateFloatAsState(value / 100f)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.weight(1f)) { PhaseText("Baixando o modelo…") }
            BasicText("$value%", style = rememberStyle(cuts.weekday).copy(color = colors.text))
        }
        Box(
            Modifier.fillMaxWidth().height(6.dp)
                .clip(CircleShape)
                .background(colors.hairline.copy(alpha = 0.48f))
                .semantics { progressBarRangeInfo = ProgressBarRangeInfo(value.toFloat(), 0f..100f, 0) },
        ) {
            Box(
                Modifier.fillMaxWidth(fraction).fillMaxHeight()
                    .background(colors.text, CircleShape),
            )
        }
        Explained("É uma só vez. O modelo fica neste celular.")
    }
}

@Composable
private fun RecordingMeter(seconds: Int) {
    val colors = DiariTheme.colors
    val ink = recordingInk(colors.dark)
    val cuts = rememberCuts()
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(Modifier.size(8.dp).background(ink, CircleShape))
            BasicText(
                "Gravando",
                Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                style = rememberStyle(cuts.weekday).copy(color = colors.text),
            )
        }
        val timer = String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60)
        BasicText(
            timer,
            style = rememberStyle(cuts.day.copy(size = 48, optical = 48)).copy(
                color = colors.text,
                fontFeatureSettings = "tnum",
            ),
        )
        Explained("Até $RECORDING_MINUTES minutos por vez. O áudio não é salvo.")
    }
}

private fun recordingInk(dark: Boolean) = if (dark) Color(0xFFF6A092) else Color(0xFFAD3A2C)

@Composable
private fun VoiceAction(
    name: String,
    prominent: Boolean = true,
    glyph: DiariGlassGlyph? = null,
    onTap: () -> Unit,
) {
    val colors = DiariTheme.colors
    val touches = remember { MutableInteractionSource() }
    val pressed by touches.collectIsPressedAsState()
    val alpha by animateFloatAsState(if (pressed) 0.74f else 1f)
    val shape = RoundedCornerShape(28.dp)
    val ink = if (prominent) colors.background else colors.glassContent
    val surface = if (prominent) Modifier.background(colors.text, shape) else Modifier
    Row(
        Modifier.fillMaxWidth().heightIn(min = if (prominent) 54.dp else 48.dp)
            .graphicsLayer { this.alpha = alpha }
            .clip(shape).then(surface)
            .clickable(
                interactionSource = touches,
                indication = null,
                role = Role.Button,
                onClickLabel = name,
                onClick = onTap,
            )
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (glyph != null) DiariGlassIcon(glyph, color = ink)
        BasicText(
            name,
            style = rememberStyle(rememberCuts().weekday, 22.sp).copy(color = ink, textAlign = TextAlign.Center),
        )
    }
}

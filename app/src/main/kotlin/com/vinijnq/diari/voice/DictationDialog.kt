package com.vinijnq.diari.voice

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
                failure = "Não consegui baixar o modelo. Confere a conexão e o espaço."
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
                    failure = "Não peguei nenhuma fala."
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
                failure = "Não consegui transcrever."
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
                failure = "Permite o microfone nos ajustes do Android."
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
    val shape = RoundedCornerShape(32.dp)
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
            val largeText = LocalDensity.current.fontScale >= 1.5f
            val compact = maxHeight < 500.dp || largeText
            val splitRecording = maxWidth < 300.dp || largeText
            val wholeScroll = if (compact) Modifier.verticalScroll(rememberScrollState()) else Modifier
            // A secure Dialog lives in its own window and cannot sample the page's Haze source.
            // Use the shared opaque fallback; never capture an image of private diary content.
            Column(
                Modifier.widthIn(max = 380.dp).fillMaxWidth()
                    .diariGlass(backdrop = null, shape = shape)
                    .then(wholeScroll)
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // Only first-use consent, recoverable errors and spoken text need multiline content.
                if (phase == Phase.Draft || (phase == Phase.Start && !ready) || failure != null) {
                    Column(
                        if (compact) Modifier else Modifier.weight(1f, fill = false)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (phase == Phase.Start && !ready) {
                            BasicText(
                                "Português · 34 MB",
                                Modifier.fillMaxWidth().padding(horizontal = 6.dp),
                                style = rememberStyle(cuts.weekday, 24.sp).copy(color = colors.text),
                            )
                            BasicText(
                                "Offline. O áudio não é salvo.",
                                Modifier.fillMaxWidth().padding(horizontal = 6.dp),
                                style = rememberStyle(cuts.month, 18.sp).copy(color = colors.soft),
                            )
                        }
                        if (phase == Phase.Draft) {
                            // The diary text itself: no form field, no correction or rewriting pass.
                            BasicText(
                                draft,
                                Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 6.dp),
                                style = rememberStyle(cuts.body, 27.sp).copy(color = colors.text),
                            )
                        }
                        failure?.let {
                            BasicText(
                                it,
                                Modifier.fillMaxWidth().padding(horizontal = 6.dp)
                                    .semantics { liveRegion = LiveRegionMode.Polite },
                                style = rememberStyle(cuts.month, 19.sp).copy(color = recordingInk(colors.dark)),
                            )
                        }
                    }
                }

                val closeName = if (phase == Phase.Start) "Fechar" else "Cancelar"
                when (phase) {
                    Phase.Start -> Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (ready) {
                            VoiceTextAction(
                                "Gravar", Modifier.weight(1f),
                                glyph = DiariGlassGlyph.Microphone, onTap = ::startRecording,
                            )
                        } else VoiceTextAction("Baixar modelo", Modifier.weight(1f), onTap = ::download)
                        VoiceIconAction(closeName, DiariGlassGlyph.Close, onTap = ::cancel)
                    }

                    Phase.Asking, Phase.Decode, Phase.Download -> Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        when (phase) {
                            Phase.Asking -> StateText("Permissão…", Modifier.weight(1f))
                            Phase.Decode -> StateText("Transcrevendo…", Modifier.weight(1f))
                            Phase.Download -> DownloadMeter(value, Modifier.weight(1f))
                            else -> Unit
                        }
                        VoiceIconAction(closeName, DiariGlassGlyph.Close, onTap = ::cancel)
                    }

                    Phase.Record -> {
                        val finishRecording: () -> Unit = {
                            stop?.stop()
                            phase = Phase.Decode
                        }
                        if (splitRecording) {
                            Column(
                                Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                RecordingMeter(value, Modifier.fillMaxWidth())
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    VoiceIconAction(closeName, DiariGlassGlyph.Close, onTap = ::cancel)
                                    VoiceIconAction(
                                        "Parar e transcrever", DiariGlassGlyph.Stop,
                                        prominent = true, onTap = finishRecording,
                                    )
                                }
                            }
                        } else Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RecordingMeter(value, Modifier.weight(1f))
                            VoiceIconAction(
                                "Parar e transcrever", DiariGlassGlyph.Stop,
                                prominent = true, onTap = finishRecording,
                            )
                            VoiceIconAction(closeName, DiariGlassGlyph.Close, onTap = ::cancel)
                        }
                    }

                    Phase.Draft -> Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        VoiceIconAction(closeName, DiariGlassGlyph.Close, onTap = ::cancel)
                        Spacer(Modifier.weight(1f))
                        VoiceIconAction("Gravar de novo", DiariGlassGlyph.Microphone, onTap = ::startRecording)
                        VoiceIconAction(
                            "Adicionar ao dia",
                            DiariGlassGlyph.Check,
                            prominent = true,
                        ) {
                            if (!inserting) {
                                inserting = true
                                if (onInsert(draft)) dismiss() else {
                                    inserting = false
                                    failure = "Não consegui adicionar. O texto do dia não mudou."
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StateText(label: String, modifier: Modifier = Modifier) {
    BasicText(
        label,
        modifier.padding(start = 6.dp).semantics { liveRegion = LiveRegionMode.Polite },
        style = rememberStyle(rememberCuts().weekday, 22.sp).copy(color = DiariTheme.colors.text),
    )
}

@Composable
private fun DownloadMeter(percent: Int, modifier: Modifier = Modifier) {
    val colors = DiariTheme.colors
    val cuts = rememberCuts()
    val value = percent.coerceIn(0, 100)
    val fraction by animateFloatAsState(value / 100f)
    Column(modifier.padding(start = 6.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        BasicText(
            "Baixando…",
            Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            style = rememberStyle(cuts.weekday, 18.sp).copy(color = colors.soft),
        )
        BasicText(
            "$value%",
            style = rememberStyle(cuts.day.copy(size = 30, optical = 30)).copy(
                color = colors.text, fontFeatureSettings = "tnum",
            ),
        )
        Box(
            Modifier.fillMaxWidth().height(4.dp)
                .clip(CircleShape)
                .background(colors.hairline.copy(alpha = 0.48f))
                .semantics { progressBarRangeInfo = ProgressBarRangeInfo(value.toFloat(), 0f..100f, 0) },
        ) {
            Box(
                Modifier.fillMaxWidth(fraction).fillMaxHeight()
                    .background(colors.text, CircleShape),
            )
        }
    }
}

@Composable
private fun RecordingMeter(seconds: Int, modifier: Modifier = Modifier) {
    val colors = DiariTheme.colors
    val ink = recordingInk(colors.dark)
    val timer = String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60)
    Row(
        modifier.padding(start = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            Modifier.size(8.dp).background(ink, CircleShape)
                .semantics { contentDescription = "Gravando"; liveRegion = LiveRegionMode.Polite },
        )
        BasicText(
            timer,
            style = rememberStyle(rememberCuts().day.copy(size = 31, optical = 31)).copy(
                color = colors.text,
                fontFeatureSettings = "tnum",
            ),
        )
    }
}

private fun recordingInk(dark: Boolean) = if (dark) Color(0xFFF6A092) else Color(0xFFAD3A2C)

@Composable
private fun VoiceIconAction(
    name: String,
    glyph: DiariGlassGlyph,
    prominent: Boolean = false,
    onTap: () -> Unit,
) {
    val colors = DiariTheme.colors
    val touches = remember { MutableInteractionSource() }
    val pressed by touches.collectIsPressedAsState()
    val alpha by animateFloatAsState(if (pressed) 0.72f else 1f)
    Box(
        Modifier.size(if (prominent) 56.dp else 48.dp)
            .graphicsLayer { this.alpha = alpha }
            .clip(CircleShape)
            .then(if (prominent) Modifier.background(colors.text, CircleShape) else Modifier)
            .semantics { contentDescription = name }
            .clickable(
                interactionSource = touches,
                indication = null,
                role = Role.Button,
                onClickLabel = name,
                onClick = onTap,
            ),
        contentAlignment = Alignment.Center,
    ) {
        DiariGlassIcon(
            glyph,
            modifier = Modifier.size(if (prominent) 25.dp else 22.dp),
            color = if (prominent) colors.background else colors.glassContent,
        )
    }
}

@Composable
private fun VoiceTextAction(
    name: String,
    modifier: Modifier = Modifier,
    glyph: DiariGlassGlyph? = null,
    onTap: () -> Unit,
) {
    val colors = DiariTheme.colors
    val touches = remember { MutableInteractionSource() }
    val pressed by touches.collectIsPressedAsState()
    val alpha by animateFloatAsState(if (pressed) 0.74f else 1f)
    val shape = RoundedCornerShape(28.dp)
    Row(
        modifier.heightIn(min = 56.dp)
            .graphicsLayer { this.alpha = alpha }
            .clip(shape).background(colors.text, shape)
            .clickable(
                interactionSource = touches,
                indication = null,
                role = Role.Button,
                onClickLabel = name,
                onClick = onTap,
            )
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (glyph != null) DiariGlassIcon(glyph, color = colors.background)
        BasicText(
            name,
            style = rememberStyle(rememberCuts().weekday, 22.sp).copy(
                color = colors.background,
                textAlign = TextAlign.Center,
            ),
        )
    }
}

package com.vinijnq.diari.voice

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.vinijnq.diari.page.ThinkingDots
import com.vinijnq.diari.ui.BigButton
import com.vinijnq.diari.ui.Choices
import com.vinijnq.diari.ui.DiariTheme
import com.vinijnq.diari.ui.Tone
import com.vinijnq.diari.ui.glass.GlassSheet
import com.vinijnq.diari.ui.glass.SheetWords
import com.vinijnq.diari.ui.rememberCuts
import com.vinijnq.diari.ui.rememberStyle
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class Phase { Start, Asking, Download, Record, Decode, Draft }

/** Records, transcribes on the phone, and shows the words before any of them goes to the page. */
@Composable
internal fun DictationSheet(engine: DictationEngine, onDismiss: () -> Unit, onInsert: (String) -> Boolean) {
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
    val loud = remember { mutableStateListOf<Float>() }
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
        loud.clear()
        work = scope.launch {
            try {
                draft = engine.dictate(
                    recording,
                    onSeconds = { seconds -> withContext(Dispatchers.Main.immediate) { value = seconds } },
                    onLevel = { level ->
                        withContext(Dispatchers.Main.immediate) {
                            loud += level
                            if (loud.size > BARS) loud.removeAt(0)
                        }
                    },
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


    GlassSheet("Ditado", onDismiss = ::cancel, dismissOutside = phase == Phase.Start) {
        val cuts = rememberCuts()
        // With letters this big, or no height, everything scrolls together. Otherwise only the words do.
        val density = LocalDensity.current
        val height = with(density) { LocalWindowInfo.current.containerSize.height.toDp() }
        val tight = density.fontScale >= 1.5f || height < 500.dp
        Column(
            if (tight) Modifier.verticalScroll(rememberScrollState()) else Modifier,
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            when (phase) {
                Phase.Start -> {
                    if (ready) SheetWords("Ditar", "Até $RECORDING_MINUTES minutos por vez. Nada sai do celular.")
                    else SheetWords("Ditar em português", "Baixa 34 MB uma vez. Depois funciona sem internet, e o áudio não é salvo.")
                    Problem(failure)
                    BigButton(if (ready) "Gravar" else "Baixar modelo", Modifier.fillMaxWidth()) {
                        if (ready) startRecording() else download()
                    }
                }

                Phase.Asking -> Waiting("Esperando a permissão do microfone")
                Phase.Decode -> Waiting("Transcrevendo…")

                Phase.Download -> {
                    Download(value)
                    BigButton("Cancelar", Modifier.fillMaxWidth(), Tone.Quiet, ::cancel)
                }

                Phase.Record -> {
                    Recording(value, loud)
                    Choices { part ->
                        BigButton("Cancelar", part(1f), Tone.Quiet, ::cancel)
                        BigButton("Parar", part(1f)) { stop?.stop(); phase = Phase.Decode }
                    }
                }

                Phase.Draft -> {
                    // The words as they were heard: nothing here corrects or rewrites them.
                    BasicText(
                        draft,
                        (if (tight) Modifier else Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()))
                            .padding(horizontal = 6.dp),
                        style = rememberStyle(cuts.body, 29.sp).copy(color = DiariTheme.colors.text),
                    )
                    Problem(failure)
                    BigButton("Adicionar ao dia", Modifier.fillMaxWidth()) {
                        if (!inserting) {
                            inserting = true
                            if (onInsert(draft)) dismiss() else {
                                inserting = false
                                failure = "Não consegui adicionar. O texto do dia não mudou."
                            }
                        }
                    }
                    Choices { part ->
                        BigButton("Descartar", part(1f), Tone.Quiet, ::cancel)
                        BigButton("Gravar de novo", part(1.3f), Tone.Quiet, ::startRecording)
                    }
                }
            }
        }
    }
}

private const val BARS = 44

@Composable
private fun Problem(why: String?) {
    if (why != null) BasicText(
        why,
        Modifier.padding(horizontal = 6.dp).semantics { liveRegion = LiveRegionMode.Polite },
        style = rememberStyle(rememberCuts().month, 22.sp).copy(color = DiariTheme.colors.danger),
    )
}

@Composable
private fun Waiting(what: String) = Column(
    Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 10.dp).semantics { liveRegion = LiveRegionMode.Polite },
    verticalArrangement = Arrangement.spacedBy(16.dp),
) {
    SheetWords(what)
    ThinkingDots("Um momento", Modifier.padding(horizontal = 6.dp), DiariTheme.colors.text)
}

@Composable
private fun Download(percent: Int) {
    val colors = DiariTheme.colors
    val value = percent.coerceIn(0, 100)
    val part by animateFloatAsState(value / 100f, label = "download")
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
        Box(Modifier.weight(1f)) { SheetWords("Baixando") }
        BasicText(
            "$value%", Modifier.padding(horizontal = 6.dp),
            style = rememberStyle(rememberCuts().body, 29.sp).copy(color = colors.soft, fontFeatureSettings = "tnum"),
        )
    }
    Spacer(
        Modifier.padding(horizontal = 6.dp).fillMaxWidth().height(6.dp)
            .semantics { progressBarRangeInfo = ProgressBarRangeInfo(value.toFloat(), 0f..100f, 0) }
            .drawBehind {
                val round = CornerRadius(size.height / 2)
                drawRoundRect(colors.text.copy(alpha = 0.1f), cornerRadius = round)
                drawRoundRect(colors.text, size = Size(size.width * part, size.height), cornerRadius = round)
            },
    )
}

/** The time, and under it the voice itself: each bar is a tenth of a second that was heard. */
@Composable
private fun Recording(seconds: Int, loud: List<Float>) {
    val colors = DiariTheme.colors
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Spacer(
            Modifier.size(10.dp).background(colors.danger, CircleShape)
                .semantics { contentDescription = "Gravando"; liveRegion = LiveRegionMode.Polite },
        )
        BasicText(
            String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60),
            Modifier.weight(1f),
            style = rememberStyle(rememberCuts().title, 42.sp).copy(color = colors.text, fontFeatureSettings = "tnum"),
        )
    }
    Spacer(
        Modifier.fillMaxWidth().padding(horizontal = 6.dp).height(56.dp).drawBehind {
            val step = size.width / BARS
            val wide = step * 0.5f
            for (i in 0 until BARS) {
                val level = loud.getOrNull(i - (BARS - loud.size))
                val tall = maxOf(wide, size.height * (level ?: 0f))
                drawRoundRect(
                    color = if (level == null) colors.text.copy(alpha = 0.16f) else colors.text,
                    topLeft = Offset(i * step + (step - wide) / 2, (size.height - tall) / 2),
                    size = Size(wide, tall),
                    cornerRadius = CornerRadius(wide / 2),
                )
            }
        },
    )
}

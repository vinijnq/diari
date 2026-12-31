package com.vinijnq.diari.voice

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.vinijnq.diari.settings.Act
import com.vinijnq.diari.settings.Explained
import com.vinijnq.diari.ui.DiariTheme
import com.vinijnq.diari.ui.rememberCuts
import com.vinijnq.diari.ui.rememberStyle
import com.vinijnq.diari.ui.tappable
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun DictateButton(onTap: () -> Unit) {
    val ink = DiariTheme.colors.soft
    Box(
        Modifier.size(48.dp)
            .semantics { contentDescription = "Ditar no celular" }
            .tappable("Abrir o ditado", onTap),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(22.dp)) {
            val u = size.width / 22
            val stroke = Stroke(1.55f * u, cap = StrokeCap.Round)
            drawRoundRect(
                ink, Offset(8 * u, 2 * u), Size(6 * u, 11 * u), CornerRadius(3 * u),
                style = stroke,
            )
            drawArc(
                ink, 0f, 180f, false, Offset(5 * u, 4 * u), Size(12 * u, 12 * u),
                style = stroke,
            )
            drawLine(ink, Offset(5 * u, 8 * u), Offset(5 * u, 10 * u), stroke.width, StrokeCap.Round)
            drawLine(ink, Offset(17 * u, 8 * u), Offset(17 * u, 10 * u), stroke.width, StrokeCap.Round)
            drawLine(ink, Offset(11 * u, 16 * u), Offset(11 * u, 20 * u), stroke.width, StrokeCap.Round)
            drawLine(ink, Offset(8 * u, 20 * u), Offset(14 * u, 20 * u), stroke.width, StrokeCap.Round)
        }
    }
}

private enum class Phase { Start, Asking, Download, Record, Decode, Draft }

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DictationDialog(engine: DictationEngine, onDismiss: () -> Unit, onInsert: (String) -> Boolean) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val dismiss by rememberUpdatedState(onDismiss)
    var phase by remember { mutableStateOf(Phase.Start) }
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
        if (phase != Phase.Start && phase != Phase.Asking) return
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
                phase = Phase.Start
                failure = "Permite o microfone nos ajustes do Android pra ditar."
            }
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
    val shape = RoundedCornerShape(18.dp)
    Dialog(onDismissRequest = ::cancel) {
        Column(
            Modifier.fillMaxWidth().background(colors.background, shape)
                .border(1.dp, colors.hairline, shape)
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            BasicText(
                "Ditado",
                Modifier.semantics { heading() },
                style = rememberStyle(cuts.day.copy(size = 32, optical = 32)).copy(color = colors.text),
            )
            val status = when (phase) {
                Phase.Start -> if (ready) {
                    "Fala do teu jeito. O áudio é transcrito aqui no celular, sem correção automática."
                } else {
                    "Baixa o modelo de português uma vez (34 MB). Depois, dá pra ditar sem internet."
                }
                Phase.Asking -> "Preciso do microfone pra gravar."
                Phase.Download -> "Baixando o modelo… $value%"
                Phase.Record -> "Gravando · ${String.format(Locale.ROOT, "%d:%02d", value / 60, value % 60)}"
                Phase.Decode -> "Transcrevendo no celular…"
                Phase.Draft -> "Confere o que o modelo ouviu antes de guardar no dia."
            }
            Explained(status)
            if (phase == Phase.Record) Explained("Até $RECORDING_MINUTES minutos por vez. O áudio não é salvo.")
            failure?.let { Explained(it, Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
            if (phase == Phase.Draft) {
                // Read-only preview. The editor gets exactly this text; any change is manual.
                BasicText(
                    draft,
                    Modifier.fillMaxWidth().heightIn(max = 220.dp).verticalScroll(rememberScrollState())
                        .padding(vertical = 6.dp),
                    style = rememberStyle(cuts.body, 27.sp).copy(color = colors.text),
                )
            }

            FlowRow(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                when (phase) {
                    Phase.Start -> if (ready) {
                        Act("Gravar") {
                            if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                                record()
                            } else {
                                phase = Phase.Asking
                                failure = null
                                microphone.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        }
                    } else Act("Baixar modelo", onTap = ::download)

                    Phase.Record -> Act("Parar e transcrever") { stop?.stop() }
                    Phase.Draft -> Act("Adicionar ao dia") {
                        if (onInsert(draft)) dismiss() else failure = "Não consegui adicionar. O texto do dia não mudou."
                    }
                    else -> Unit
                }
                Act(if (phase == Phase.Start) "Fechar" else "Cancelar", onTap = ::cancel)
            }
        }
    }
}

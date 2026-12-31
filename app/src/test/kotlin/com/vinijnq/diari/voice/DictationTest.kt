package com.vinijnq.diari.voice

import android.Manifest
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.compose.setContent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import com.vinijnq.diari.DiariApp
import com.vinijnq.diari.DiariApplication
import com.vinijnq.diari.MainActivity
import com.vinijnq.diari.diary.PageFiles
import com.vinijnq.diari.ui.DiariTheme
import java.io.File
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w392dp-h850dp-xxhdpi")
class DictationTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private val app get() = rule.activity.application as DiariApplication
    private val original = "Já tinha escrito aqui."
    private val spoken = "A gente fomos lá, tipo, tipo assim… e deu tudo certo."
    private val engine = FakeDictation(spoken)
    private var dark by mutableStateOf(false)
    private var largeText by mutableStateOf(false)

    @Before
    fun open() {
        shadowOf(app).grantPermissions(Manifest.permission.RECORD_AUDIO)
        rule.runOnUiThread {
            app.diary.write(app.diary.openDate, original, emptyList())
            rule.activity.setContent {
                val density = LocalDensity.current
                CompositionLocalProvider(
                    LocalDensity provides Density(density.density, if (largeText) 2f else density.fontScale),
                ) {
                    DiariTheme(dark = dark) {
                        DiariApp(app.diary, app.questions, app.settings, app::deleteDay, dictationEngine = engine)
                    }
                }
            }
        }
    }

    @Test
    fun modelIsOptInAndConfirmedTextIsSavedVerbatim() {
        rule.onNodeWithContentDescription("Ditar no celular").performClick()
        rule.onNodeWithText("Baixar modelo").assertIsDisplayed()
        rule.onNodeWithText("Português · 34 MB").assertIsDisplayed()
        rule.onNodeWithText("Offline. O áudio não é salvo.").assertIsDisplayed()
        shot("voice-modelo")
        assertEquals(0, engine.downloads)
        rule.onNodeWithText("Baixar modelo").performClick()
        rule.onNodeWithText("Gravar").performClick()
        rule.onNodeWithText("0:01").assertIsDisplayed()
        shot("voice-gravando")
        rule.onNodeWithContentDescription("Parar e transcrever").performClick()
        rule.waitUntil(5_000) { rule.onAllNodesWithText(spoken).fetchSemanticsNodes().isNotEmpty() }
        assertEquals(original, app.diary.open.text)
        rule.onNodeWithText("Ditado").assertDoesNotExist()
        rule.onNodeWithText("NO APARELHO").assertDoesNotExist()
        rule.onNodeWithText("TRANSCRIÇÃO").assertDoesNotExist()
        rule.onNodeWithText("Offline. O áudio não é salvo.").assertDoesNotExist()
        rule.onNodeWithContentDescription("Adicionar ao dia").assertIsDisplayed()
        rule.onNodeWithContentDescription("Gravar de novo").assertIsDisplayed()
        rule.onNodeWithContentDescription("Cancelar").assertIsDisplayed()
        shot("voice-previa")
        rule.onNodeWithContentDescription("Adicionar ao dia").performClick()
        rule.waitForIdle()
        app.diary.flush()
        val saved = PageFiles(File(app.filesDir, "dias")).read(app.diary.openDate)
        assertEquals("$original\n$spoken", saved?.text)
        assertEquals(1, engine.downloads)
    }

    @Test
    fun cancelDoesNotWriteTheRecording() {
        engine.modelReady = true
        rule.onNodeWithContentDescription("Ditar no celular").performClick()
        rule.onNodeWithText("Gravar").performClick()
        rule.onNodeWithContentDescription("Cancelar").performClick()
        rule.onNodeWithContentDescription("Parar e transcrever").assertDoesNotExist()
        assertEquals(original, app.diary.open.text)
    }

    @Test
    fun progressReflectsDownloadAndDarkReadyState() {
        rule.runOnUiThread { dark = true }
        val gate = CompletableDeferred<Unit>()
        engine.downloadGate = gate
        rule.onNodeWithContentDescription("Ditar no celular").performClick()
        rule.onNodeWithText("Baixar modelo").performClick()
        rule.onNodeWithText("37%").assertIsDisplayed()
        shot("voice-download-dark")
        gate.complete(Unit)
        rule.onNodeWithText("Gravar").assertIsDisplayed()
        rule.onNodeWithText("Português · 34 MB").assertDoesNotExist()
        shot("voice-pronto-dark")
        rule.onNodeWithContentDescription("Fechar").performClick()
        assertEquals(original, app.diary.open.text)
    }

    @Test
    fun silenceCanBeRetriedAndNewRecordingDoesNotAppendTheOldDraft() {
        engine.modelReady = true
        engine.response = ""
        rule.onNodeWithContentDescription("Ditar no celular").performClick()
        rule.onNodeWithText("Gravar").performClick()
        rule.onNodeWithContentDescription("Parar e transcrever").performClick()
        val noSpeech = "Não peguei nenhuma fala."
        rule.waitUntil(5_000) { rule.onAllNodesWithText(noSpeech).fetchSemanticsNodes().isNotEmpty() }

        engine.response = spoken
        rule.onNodeWithText("Gravar").performClick()
        rule.onNodeWithContentDescription("Parar e transcrever").performClick()
        rule.waitUntil(5_000) { rule.onAllNodesWithText(spoken).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithContentDescription("Gravar de novo").performClick()
        rule.onNodeWithContentDescription("Parar e transcrever").assertIsDisplayed()
        rule.onNodeWithContentDescription("Cancelar").performClick()
        assertEquals(original, app.diary.open.text)
    }

    @Test
    @Config(qualifiers = "w320dp-h420dp-xxhdpi")
    fun draftActionsAreReachableAtTwoHundredPercentFontScale() {
        engine.modelReady = true
        rule.runOnUiThread { largeText = true }
        rule.onNodeWithContentDescription("Ditar no celular").performClick()
        rule.onNodeWithText("Gravar").performScrollTo().performClick()
        rule.onNodeWithContentDescription("Parar e transcrever").performScrollTo().performClick()
        rule.waitUntil(5_000) { rule.onAllNodesWithText(spoken).fetchSemanticsNodes().isNotEmpty() }

        listOf("Adicionar ao dia", "Gravar de novo", "Cancelar").forEach { action ->
            val node = rule.onNodeWithContentDescription(action).performScrollTo().assertIsDisplayed()
            val bounds = node.fetchSemanticsNode().boundsInRoot
            val minHit = 48 * rule.activity.resources.displayMetrics.density - 1f
            assertTrue("$action: largura", bounds.width >= minHit)
            assertTrue("$action: altura", bounds.height >= minHit)
        }
        shot("voice-previa-fonte-grande")
        rule.onNodeWithContentDescription("Cancelar").performClick()
        assertEquals(original, app.diary.open.text)
    }

    @Test
    @Suppress("DEPRECATION")
    fun androidBackCancelsAnActiveRecording() {
        engine.modelReady = true
        rule.onNodeWithContentDescription("Ditar no celular").performClick()
        rule.onNodeWithText("Gravar").performClick()
        rule.runOnUiThread { checkNotNull(ShadowDialog.getLatestDialog()).onBackPressed() }
        rule.onNodeWithContentDescription("Parar e transcrever").assertDoesNotExist()
        assertEquals(original, app.diary.open.text)
    }

    @Test
    fun microphonePermissionIsRequiredBeforeRecording() {
        engine.modelReady = true
        shadowOf(app).denyPermissions(Manifest.permission.RECORD_AUDIO)
        rule.onNodeWithContentDescription("Ditar no celular").performClick()
        rule.onNodeWithText("Gravar").performClick()
        rule.waitForIdle()
        assertEquals(0, engine.recordings)
        assertEquals(original, app.diary.open.text)
    }

    @Test
    fun downloadFailureIsVisibleAndCanBeRetried() {
        engine.failDownload = true
        rule.onNodeWithContentDescription("Ditar no celular").performClick()
        rule.onNodeWithText("Baixar modelo").performClick()
        val error = "Não consegui baixar o modelo. Confere a conexão e o espaço."
        rule.waitUntil(5_000) { rule.onAllNodesWithText(error).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithText("Baixar modelo").assertIsDisplayed()
        assertEquals(0, engine.recordings)
        engine.failDownload = false
        rule.onNodeWithText("Baixar modelo").performClick()
        rule.onNodeWithText("Gravar").assertIsDisplayed()
        assertEquals(2, engine.downloads)
        assertEquals(original, app.diary.open.text)
    }

    /** A real Android dialog view from these synthetic sessions, not a design mock or diary content. */
    private fun shot(name: String) {
        val folder = System.getenv("DIARI_SHOTS") ?: return
        rule.waitForIdle()
        val image = rule.runOnUiThread<Bitmap> {
            val view = checkNotNull(ShadowDialog.getLatestDialog()?.window?.decorView)
            Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888).also { view.draw(Canvas(it)) }
        }
        File(folder).mkdirs()
        File(folder, "$name.png").outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
        image.recycle()
    }

    private class FakeDictation(text: String) : DictationEngine {
        @Volatile override var modelReady = false
        @Volatile var downloads = 0
        @Volatile var recordings = 0
        @Volatile var failDownload = false
        @Volatile var response = text
        @Volatile var downloadGate: CompletableDeferred<Unit>? = null
        override suspend fun prepare(onProgress: suspend (Int) -> Unit) {
            downloads++
            if (failDownload) error("Synthetic download failure")
            onProgress(37)
            downloadGate?.await()
            onProgress(100)
            modelReady = true
        }

        override suspend fun dictate(stop: RecordingStop, onSeconds: suspend (Int) -> Unit, onDecoding: suspend () -> Unit): String {
            recordings++
            onSeconds(1)
            withContext(Dispatchers.Default) { while (!stop.stopped) delay(10) }
            onDecoding()
            return response
        }
    }
}

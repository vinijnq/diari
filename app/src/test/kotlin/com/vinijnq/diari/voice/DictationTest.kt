package com.vinijnq.diari.voice

import android.Manifest
import androidx.activity.compose.setContent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.vinijnq.diari.DiariApp
import com.vinijnq.diari.DiariApplication
import com.vinijnq.diari.MainActivity
import com.vinijnq.diari.diary.PageFiles
import com.vinijnq.diari.ui.DiariTheme
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w392dp-h850dp-xxhdpi")
class DictationTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private val app get() = rule.activity.application as DiariApplication
    private val original = "Já tinha escrito aqui."
    private val spoken = "A gente fomos lá, tipo, tipo assim… e deu tudo certo."
    private val engine = FakeDictation(spoken)

    @Before
    fun open() {
        shadowOf(app).grantPermissions(Manifest.permission.RECORD_AUDIO)
        rule.runOnUiThread {
            app.diary.write(app.diary.openDate, original, emptyList())
            rule.activity.setContent {
                DiariTheme {
                    DiariApp(app.diary, app.questions, app.settings, app::deleteDay, dictationEngine = engine)
                }
            }
        }
    }

    @Test
    fun modelIsOptInAndConfirmedTextIsSavedVerbatim() {
        rule.onNodeWithContentDescription("Ditar no celular").performClick()
        rule.onNodeWithText("Baixar modelo").assertIsDisplayed()
        assertEquals(0, engine.downloads)
        rule.onNodeWithText("Baixar modelo").performClick()
        rule.onNodeWithText("Gravar").performClick()
        rule.onNodeWithText("Parar e transcrever").performClick()
        rule.waitUntil(5_000) { rule.onAllNodesWithText(spoken).fetchSemanticsNodes().isNotEmpty() }
        assertEquals(original, app.diary.open.text)
        rule.onNodeWithText("Adicionar ao dia").performClick()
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
        rule.onNodeWithText("Cancelar").performClick()
        rule.onNodeWithText("Ditado").assertDoesNotExist()
        assertEquals(original, app.diary.open.text)
    }

    private class FakeDictation(private val text: String) : DictationEngine {
        @Volatile override var modelReady = false
        @Volatile var downloads = 0
        override suspend fun prepare(onProgress: suspend (Int) -> Unit) {
            downloads++
            onProgress(100)
            modelReady = true
        }

        override suspend fun dictate(stop: RecordingStop, onSeconds: suspend (Int) -> Unit, onDecoding: suspend () -> Unit): String {
            withContext(Dispatchers.Default) { while (!stop.stopped) delay(10) }
            onDecoding()
            return text
        }
    }
}

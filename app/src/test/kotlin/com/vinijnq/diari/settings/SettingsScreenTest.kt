package com.vinijnq.diari.settings

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performScrollToNode
import com.vinijnq.diari.MainActivity
import com.vinijnq.diari.lock.Lock
import com.vinijnq.diari.lock.LockChoice
import com.vinijnq.diari.ui.DiariTheme
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w392dp-h850dp-xxhdpi")
class SettingsScreenTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private val network = FakeNetwork()
    private lateinit var settings: Settings
    private lateinit var lock: Lock
    private var choosing by mutableStateOf(false)

    @Before
    fun open() {
        val app = rule.activity.application
        settings = Settings(app.getSharedPreferences("teste", Context.MODE_PRIVATE), File(app.cacheDir, "m"), FakeVault(), network.openRouter)
        lock = Lock(app.getSharedPreferences("test-lock", Context.MODE_PRIVATE), phoneHasLock = { true })
        rule.runOnUiThread {
            rule.activity.setContent {
                DiariTheme {
                    Box(Modifier.background(DiariTheme.colors.background)) {
                        if (choosing) ModelsScreen(settings, onBack = { choosing = false }) { choosing = false }
                        else SettingsScreen(settings, onModels = { choosing = true }, onBack = {}) {
                            LockChoice(lock, ask = { _, confirmed -> confirmed() })
                        }
                    }
                }
            }
        }
    }

    private fun shot(name: String) {
        val folder = System.getenv("DIARI_SHOTS") ?: return
        rule.waitForIdle()
        val picture = rule.runOnUiThread<Bitmap> {
            val decor = rule.activity.window.decorView
            Bitmap.createBitmap(decor.width, decor.height, Bitmap.Config.ARGB_8888).also { decor.draw(Canvas(it)) }
        }
        File(folder, "$name.png").outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun waitFor(done: () -> Boolean) = rule.waitUntil(5_000) { done() }

    @Test
    fun `pasting a key keeps it and never shows it`() {
        shot("ajustes-vazio")
        rule.onNodeWithText("Do teu jeito").assertDoesNotExist()
        rule.onNodeWithText("dias anteriores inteiros", substring = true).assertIsDisplayed()
        rule.onNodeWithContentDescription("Cola a chave aqui").performTextInput(FakeNetwork.KEY)
        rule.onNodeWithContentDescription("Cola a chave aqui").assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Password))
        shot("ajustes-chave")
        rule.onNodeWithText("Guardar").performClick()
        waitFor { settings.apiKey != null }
        rule.onNodeWithText("•••• 3f9a").assertIsDisplayed()
        shot("ajustes-guardada")

        rule.onNodeWithText("Trocar").performClick()
        network.key = 401 to "{}"
        rule.onNodeWithContentDescription("Cola a chave aqui").performTextInput("sk-or-v1-errada")
        rule.onNodeWithText("Guardar").performClick()
        rule.waitUntil(5_000) { network.asked.last().second == "sk-or-v1-errada" }
        rule.waitForIdle()
        rule.onNodeWithText("O OpenRouter não aceitou", substring = true).assertIsDisplayed()
        shot("ajustes-recusada")
        rule.onNodeWithText("Deixar a que tava").performClick()
        rule.onNodeWithText("Remover").performClick()
        rule.waitForIdle()
        assertNull(settings.apiKey)
    }

    @Test
    fun `a model is found by name and chosen`() {
        rule.onNodeWithText("Escolher").performClick()
        waitFor { settings.models != null }
        shot("modelos")
        rule.onNodeWithText("Preço").performClick()
        shot("modelos-baratos")
        rule.onNode(hasSetTextAction()).performTextInput("garca mini")
        shot("modelos-procura")
        rule.onNodeWithText("Garça 4").assertDoesNotExist()
        rule.onNodeWithText("Garça 4 Mini").performClick()
        rule.waitForIdle()
        assertEquals("lagoa/garca-4-mini", settings.model)
        rule.onNodeWithText("Garça 4 Mini").assertIsDisplayed()
    }

    @Test
    fun `compact lock row still toggles through confirmation`() {
        rule.onNodeWithText("Bloqueio do diário").assertIsDisplayed().performClick()
        rule.runOnIdle { assertTrue(lock.isOn) }
        rule.onNodeWithText("Bloqueio do diário").performClick()
        rule.runOnIdle { assertFalse(lock.isOn) }
    }

    @Test
    fun `model search stays reachable at large type in a keyboard-sized viewport`() {
        // A constrained layout represents the space left above an IME; Robolectric is not a real keyboard.
        rule.runOnUiThread {
            rule.activity.setContent {
                val density = LocalDensity.current
                CompositionLocalProvider(LocalDensity provides Density(density.density, 2f)) {
                    DiariTheme {
                        Box(Modifier.fillMaxWidth().height(500.dp).background(DiariTheme.colors.background)) {
                            ModelsScreen(settings, onBack = {}, onChosen = {})
                        }
                    }
                }
            }
        }
        waitFor { settings.models != null }
        rule.onNodeWithContentDescription("Procurar").assertIsDisplayed().performTextInput("garca mini")
        rule.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("Garça 4 Mini"))
        rule.onNodeWithText("Garça 4 Mini").performClick()
        assertEquals("lagoa/garca-4-mini", settings.model)
    }

}

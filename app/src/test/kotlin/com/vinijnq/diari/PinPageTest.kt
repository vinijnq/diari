package com.vinijnq.diari

import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import com.vinijnq.diari.ai.Choice
import com.vinijnq.diari.ai.DayPins
import com.vinijnq.diari.ai.FakeMind
import com.vinijnq.diari.ai.Pin
import com.vinijnq.diari.ai.PinFiles
import com.vinijnq.diari.diary.DiaryClock
import com.vinijnq.diari.diary.Page
import com.vinijnq.diari.diary.PageFiles
import com.vinijnq.diari.page.WritingView
import java.io.File
import java.time.Instant
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w392dp-h850dp-xxhdpi", application = AppWithFakeMind::class)
class PinPageTest {
    private val today = DiaryClock.dayOf(Instant.now(), ZoneId.systemDefault())
    private val began = today.minusDays(2)

    /** Two days ago he wrote about today, and wanted a pin for it. */
    @get:Rule(order = 0) val before = object : ExternalResource() {
        override fun before() {
            val files = RuntimeEnvironment.getApplication().filesDir
            PageFiles(File(files, "dias")).write(
                Page(began, "Dormi mal.\nVou sair com a Ana depois de amanhã.", finished = true, editedAt = Instant.now().minusSeconds(170_000)),
            )
            val pin = Pin("ana", began, "Vou sair com a Ana depois de amanhã", due = today, choice = Choice.Yes)
            PinFiles(File(files, "pins")).write(began, DayPins(listOf(pin), readFrom = "x"))
        }
    }
    @get:Rule(order = 1) val rule = createAndroidComposeRule<MainActivity>()

    private val app get() = rule.activity.application as AppWithFakeMind

    private fun writing(of: View = rule.activity.window.decorView): WritingView? = when (of) {
        is WritingView -> of.takeIf { it.writable }
        is ViewGroup -> (0 until of.childCount).firstNotNullOfOrNull { writing(of.getChildAt(it)) }
        else -> null
    }

    private fun evening(text: String, pins: String) {
        app.mind = FakeMind("leitura_do_dia" to """{"risco":false,"perguntas":[]}""", "caderno" to """{"dias":[]}""", "pins" to pins)
        rule.runOnUiThread {
            val keyboard = checkNotNull(checkNotNull(writing()).onCreateInputConnection(EditorInfo()))
            text.forEach { keyboard.commitText("$it", 1) }
        }
        rule.onRoot().performTouchInput {
            down(Offset(centerX, height * 0.8f))
            repeat(20) { moveBy(Offset(0f, -200 * density / 20)) }
            up()
        }
        rule.waitForIdle()
    }

    private fun waitFor(words: String) {
        rule.waitUntil(5_000) { rule.onAllNodesWithText(words, substring = true).fetchSemanticsNodes().isNotEmpty() }
        rule.waitForIdle()
    }

    private fun openDays() {
        rule.onNodeWithContentDescription("Ver os dias").performClick()
        rule.waitForIdle()
    }

    @Test
    fun `the day that tells how it went offers to end the pin and leads back to where it began`() {
        evening("Saí com a Ana e foi ótimo.", """{"termina":[{"pin":1,"frase":1,"trecho":"Saí com a Ana"}],"comeca":[]}""")
        waitFor("“Saí com a Ana”")
        rule.shot("pin-oferece-concluir")
        assertEquals(1, app.questions.pins.open.size)
        rule.onNodeWithText("Concluir").performClick()
        waitFor("Concluído aqui")
        assertEquals(emptyList<Pin>(), app.questions.pins.open)
        rule.shot("pin-concluido")

        rule.onNodeWithText("Concluído aqui", substring = true).performClick()
        waitFor("Ver o fim")
        rule.shot("pin-painel")
        rule.onNodeWithText("Ver o começo").performClick()
        // The page where it began says where it ended.
        waitFor("Concluído")
        rule.shot("pin-comeco")
        openDays()
        rule.onNodeWithText("Em aberto").assertDoesNotExist()
    }

    @Test
    fun `a new plan is only a pin after he says so and then waits in the list of days`() {
        evening(
            "Amanhã tenho a entrevista.",
            """{"termina":[],"comeca":[{"frase":1,"trecho":"Amanhã tenho a entrevista","quando":"${today.plusDays(1)}"}]}""",
        )
        waitFor("É amanhã.")
        rule.shot("pin-oferece-criar")
        assertEquals(1, app.questions.pins.open.size)
        rule.onNodeWithText("Criar pin").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Criar pin").assertDoesNotExist()
        assertEquals(2, app.questions.pins.open.size)

        openDays()
        rule.onNodeWithText("Em aberto").assertExists()
        rule.shot("pin-lista")
        rule.onNodeWithText("“Amanhã tenho a entrevista”", substring = true).performClick()
        waitFor("Tirar o pin")
        rule.onNodeWithText("Concluir").performClick()
        rule.waitForIdle()
        assertEquals(listOf("ana"), app.questions.pins.open.map { it.id })
    }
}

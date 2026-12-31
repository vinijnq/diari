package com.vinijnq.diari

import android.view.View
import android.view.ViewGroup
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import com.vinijnq.diari.ai.Choice
import com.vinijnq.diari.ai.DayPins
import com.vinijnq.diari.ai.Note
import com.vinijnq.diari.ai.Notebook
import com.vinijnq.diari.ai.Pin
import com.vinijnq.diari.ai.PinFiles
import com.vinijnq.diari.ai.Someone
import com.vinijnq.diari.diary.DiaryClock
import com.vinijnq.diari.diary.Page
import com.vinijnq.diari.diary.PageFiles
import com.vinijnq.diari.page.WritingView
import java.io.File
import java.time.Instant
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Going back to what was written: one day at random, one person, and what was left without an ending. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w392dp-h850dp-xxhdpi", application = AppWithFakeMind::class)
class RereadPageTest {
    private val today = DiaryClock.dayOf(Instant.now(), ZoneId.systemDefault())
    private val weekAgo = today.minusWeeks(1)
    private val yearAgo = today.minusYears(1)

    @get:Rule(order = 0) val before = object : ExternalResource() {
        override fun before() {
            val files = RuntimeEnvironment.getApplication().filesDir
            val pages = PageFiles(File(files, "dias"))
            pages.write(Page(yearAgo, "Conheci a Ana, colega do curso.", finished = true))
            pages.write(Page(weekAgo, "A Ana me ligou. Ontem eu combinei a praia.", finished = true, editedAt = Instant.now().minusSeconds(600_000)))
            val notebook = Notebook(File(files, "caderno"))
            notebook.write(yearAgo, "x", Note(people = listOf(Someone("Ana", "a Ana", "colega do curso"))))
            notebook.write(weekAgo, "x", Note(people = listOf(Someone("Ana", "A Ana"))))
            val pin = Pin("praia", weekAgo, "eu combinei a praia", due = today.minusDays(1), choice = Choice.Yes)
            PinFiles(File(files, "pins")).write(weekAgo, DayPins(listOf(pin)))
        }
    }
    @get:Rule(order = 1) val rule = createAndroidComposeRule<MainActivity>()

    private fun pages(of: View = rule.activity.window.decorView): List<String> = when (of) {
        is WritingView -> listOf(of.text.toString())
        is ViewGroup -> (0 until of.childCount).flatMap { pages(of.getChildAt(it)) }
        else -> emptyList()
    }

    private fun tap(label: String) {
        rule.onNodeWithContentDescription(label).performClick()
        rule.waitForIdle()
    }

    private fun waitFor(words: String) {
        rule.waitUntil(5_000) { rule.onAllNodesWithText(words, substring = true).fetchSemanticsNodes().isNotEmpty() }
        rule.waitForIdle()
    }

    @Test
    fun `a blank page asks how it went and the pin can end right there`() {
        waitFor("Era ontem. Como foi?")
        rule.shot("pin-vencido")
        rule.onNodeWithText("Era ontem. Como foi?", substring = true).performClick()
        waitFor("Tirar o pin")
        rule.onNodeWithText("Concluir").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Como foi?", substring = true).assertDoesNotExist()
    }

    @Test
    fun `reads one day again and then another one`() {
        tap("Ver os dias")
        tap("Reler um dia")
        waitFor("Qualquer dia")
        rule.shot("reler-escolher")
        rule.onNodeWithText("Há uma semana").performClick()
        rule.waitForIdle()
        assertTrue(pages().any { it.startsWith("A Ana me ligou") })
        rule.onNodeWithContentDescription("Outro dia").assertDoesNotExist()

        tap("Ver os dias")
        tap("Reler um dia")
        rule.onNodeWithText("Qualquer dia").performClick()
        rule.waitForIdle()
        rule.shot("reler-pagina")
        val one = pages().single()
        tap("Outro dia")
        assertEquals("only two days, so the other one", setOf(one, pages().single()).size, 2)
        tap("Voltar para hoje")
        rule.onNodeWithContentDescription("Outro dia").assertDoesNotExist()
    }

    @Test
    fun `follows one person and fixes who it is`() {
        tap("Ver os dias")
        tap("Pessoas")
        waitFor("colega do curso")
        rule.shot("pessoas")
        rule.onNodeWithText("Ana", substring = true).performClick()
        waitFor("Conheci a Ana")
        waitFor("A Ana me ligou")
        rule.shot("pessoa")
        rule.onNodeWithText("Corrigir").performClick()
        waitFor("Quem é?")
        rule.onNodeWithContentDescription("Nome").performTextReplacement("Ana Clara")
        rule.shot("pessoa-corrigir")
        rule.onNodeWithText("Guardar").performClick()
        waitFor("Ana Clara")
        rule.onNodeWithText("Conheci a Ana", substring = true).performClick()
        rule.waitForIdle()
        assertTrue(pages().any { it.startsWith("Conheci a Ana") })
    }
}

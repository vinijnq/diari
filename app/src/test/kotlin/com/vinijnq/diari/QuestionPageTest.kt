package com.vinijnq.diari

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.lifecycle.Lifecycle
import com.vinijnq.diari.ai.FakeMind
import com.vinijnq.diari.ai.Mind
import com.vinijnq.diari.ai.Trouble
import com.vinijnq.diari.page.WritingView
import java.io.File
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

class AppWithFakeMind : DiariApplication() {
    var mind: Mind = FakeMind(
        "leitura_do_dia" to """{"risco":false,"perguntas":[
            {"frase":1,"trecho":"caminho mais longo","depois_da":1,"pergunta":"O que tinha nesse caminho que fez tu não querer chegar logo?"},
            {"frase":4,"trecho":"uma história","depois_da":4,"pergunta":"O que ela conta diferente cada vez que conta essa história?"}]}""",
        "mais_fundo" to """{"risco":false,"pergunta":"E quem mais tava passando ali?","antigo":null}""",
        "caderno" to """{"dias":[]}""",
    )

    override fun mind() = Mind { mind.think(it) }
}

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w392dp-h850dp-xxhdpi", application = AppWithFakeMind::class)
class QuestionPageTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private val app get() = rule.activity.application as AppWithFakeMind
    private val written = "Saí do curso e voltei pelo caminho mais longo, sem motivo nenhum. Tava um vento bom.\n" +
        "Minha vó ligou de noite. A gente riu de uma história que eu já conhecia."

    private fun views(of: View = rule.activity.window.decorView): List<WritingView> = when (of) {
        is WritingView -> listOf(of)
        is ViewGroup -> (0 until of.childCount).flatMap { views(of.getChildAt(it)) }
        else -> emptyList()
    }
    private val page get() = views().first { it.text.toString().startsWith("Saí") }

    /** The page parts after the sentence, and that is only on the screen. */
    private fun assertParted(parted: Boolean) {
        assertEquals(if (parted) written.replace("nenhum. Tava", "nenhum.\nTava") else written, page.text.toString())
        app.diary.flush()
        assertEquals(written, app.diary.open.text)
    }

    private fun type(text: String) = rule.runOnUiThread {
        val keyboard = checkNotNull(views().single { it.writable }.onCreateInputConnection(EditorInfo()))
        text.forEach { keyboard.commitText("$it", 1) }
    }

    /** A tap on words of the page, wherever they are on the screen now. */
    private fun tap(words: String) {
        val at = rule.runOnUiThread<Offset> {
            val from = page.text.indexOf(words)
            val box = page.boxes(from, from + words.length).first()
            val place = IntArray(2).also(page::getLocationInWindow)
            Offset(place[0] + box.centerX(), place[1] + box.centerY() + page.shiftOf(box.centerY()))
        }
        rule.onRoot().performTouchInput { click(at) }
        rule.waitForIdle()
    }

    private fun shot(name: String) {
        val folder = System.getenv("DIARI_SHOTS") ?: return
        rule.waitForIdle()
        val decor = rule.activity.window.decorView
        val picture = rule.runOnUiThread<Bitmap> {
            Bitmap.createBitmap(decor.width, decor.height, Bitmap.Config.ARGB_8888).also { decor.draw(Canvas(it)) }
        }
        File(folder, "$name.png").outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun finish() {
        rule.onRoot().performTouchInput {
            down(Offset(centerX, height * 0.8f))
            repeat(20) { moveBy(Offset(0f, -200 * density / 20)) }
            up()
        }
        rule.waitForIdle()
    }

    private fun waitFor(words: String) =
        rule.waitUntil(5_000) { rule.onAllNodesWithText(words, substring = true).fetchSemanticsNodes().isNotEmpty() }

    @Test
    fun `without the network the day is finished all the same and a tap tries again`() {
        val works = app.mind
        val wait = CompletableDeferred<Unit>()
        app.mind = Mind { wait.await(); throw Trouble(Trouble.Kind.Offline) }
        type(written)
        finish()
        rule.onNodeWithContentDescription("Lendo o dia").assertExists()
        shot("ia-lendo")
        wait.complete(Unit)
        waitFor("tentar de novo")
        shot("ia-sem-rede")
        assertTrue(app.diary.open.finished)
        app.mind = works
        rule.onNodeWithText("tentar de novo", substring = true).performClick()
        rule.waitUntil(5_000) { app.questions.of(app.diary.open.date).marks.size == 2 }
        rule.waitForIdle()
        assertEquals(written, page.text.toString())
    }

    @Test
    fun `a day with danger in it shows where help is and asks nothing`() {
        app.mind = FakeMind("leitura_do_dia" to """{"risco":true,"candidatas":[]}""")
        type(written)
        finish()
        waitFor("188")
        shot("ia-cuidado")
        assertTrue(app.questions.of(app.diary.open.date).marks.isEmpty())
    }

    @Test
    fun `answers on the page, goes deeper and comes back to the day`() {
        type(written)
        rule.waitForIdle()
        val natural = page.height
        finish()
        rule.waitUntil(5_000) { app.questions.of(app.diary.open.date).marks.size == 2 }
        shot("ia-marcas")

        tap("caminho mais longo")
        shot("ia-pergunta")
        assertParted(true)
        rule.onNodeWithText("O que tinha", substring = true).performClick()
        rule.waitForIdle()
        assertParted(false)
        tap("caminho mais longo")
        // Typing here once never let the page rest. Each wait only ends if it does.
        type("Uma rua de pedra que quase ninguém usa. ")
        rule.waitForIdle()
        type("Dá pra ouvir a lagoa de lá.")
        rule.waitForIdle()
        shot("ia-resposta")
        assertEquals("Uma rua de pedra que quase ninguém usa. Dá pra ouvir a lagoa de lá.", answers().first())

        rule.onNodeWithText("Mais fundo").performClick()
        // The reader crosses Dispatchers.IO. Compose idling alone does not establish that
        // the second question has arrived and its *new* native editor owns the keyboard.
        rule.waitUntil(5_000) { answers().size == 3 }
        waitFor("E quem mais tava passando ali?")
        rule.waitForIdle()
        assertEquals(listOf("Uma rua de pedra que quase ninguém usa. Dá pra ouvir a lagoa de lá.", "", ""), answers())
        rule.runOnUiThread {
            val writingAnswer = views().single { it.writable }
            assertTrue(writingAnswer !== page)
            assertEquals("", writingAnswer.text.toString())
        }
        shot("ia-mais-fundo")
        type("Não contei.")
        rule.waitForIdle()
        val expected = listOf("Uma rua de pedra que quase ninguém usa. Dá pra ouvir a lagoa de lá.", "Não contei.", "")
        assertEquals(expected, answers())

        // The question goes away and both answers stay.
        rule.onNodeWithText("E quem mais", substring = true).performClick()
        rule.waitForIdle()
        shot("ia-guardada")
        assertParted(true)
        // Coming back to the app on a page like this once wrote on it.
        rule.activityRule.scenario.moveToState(Lifecycle.State.STARTED).moveToState(Lifecycle.State.RESUMED)
        rule.waitForIdle()
        assertParted(true)
        assertEquals(expected, answers())
        assertFalse(views().any { it.writable })

        // Words under the answers can still be touched where they are seen.
        tap("uma história")
        shot("ia-outra")
        assertTrue(views().single { it.writable } !== page)
        type("Ela sempre muda ")
        assertEquals("Ela sempre muda ", answers().last())
        rule.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        rule.waitForIdle()

        // Back to writing: the page is only his text again, with nothing changed in it.
        tap("vento bom")
        assertTrue(page.writable)
        assertFalse(app.diary.open.finished)
        assertEquals(written, page.text.toString())
        assertEquals(natural, page.height)
        shot("ia-escrevendo")
        assertEquals(3, answers().size)
    }

    @Test
    fun `starting over erases questions and answers, keeps the page and asks again`() {
        type(written)
        finish()
        rule.waitUntil(5_000) { app.questions.of(app.diary.open.date).marks.size == 2 }
        val old = app.questions.of(app.diary.open.date).marks.map { it.id }
        tap("caminho mais longo")
        type("Uma rua de pedra.")
        rule.waitForIdle()
        shot("ia-refazer")

        rule.onNodeWithText("Refazer as perguntas").performClick()
        rule.waitForIdle()
        shot("ia-refazer-certeza")
        rule.onNodeWithText("Deixar").performClick()
        assertEquals(listOf("Uma rua de pedra.", ""), answers())

        // Without a network the day is empty of questions and says so.
        val works = app.mind
        app.mind = Mind { throw Trouble(Trouble.Kind.Offline) }
        rule.onNodeWithText("Refazer as perguntas").performClick()
        rule.onNodeWithText("Apagar e refazer").performClick()
        waitFor("tentar de novo")
        assertEquals(emptyList<String>(), answers())
        assertParted(false)

        val asked = mutableListOf<String>()
        app.mind = Mind { ask -> asked += ask.user; works.think(ask) }
        rule.onNodeWithText("tentar de novo", substring = true).performClick()
        rule.waitUntil(5_000) { answers().size == 2 }
        rule.waitForIdle()
        assertEquals(listOf("", ""), answers())
        assertTrue(app.questions.of(app.diary.open.date).marks.none { it.id in old })
        assertFalse(asked.any { "rua de pedra" in it })
        assertParted(false)
        assertTrue(app.diary.open.finished)
    }

    private fun answers() = app.questions.of(app.diary.open.date).marks.flatMap { it.turns }.map { it.answer }
}

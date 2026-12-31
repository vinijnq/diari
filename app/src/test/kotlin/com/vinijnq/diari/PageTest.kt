package com.vinijnq.diari

import android.app.KeyguardManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.vinijnq.diari.diary.Page
import com.vinijnq.diari.diary.PageFiles
import com.vinijnq.diari.page.WritingView
import com.vinijnq.diari.ui.DiariTheme
import com.vinijnq.diari.ui.monthName
import java.io.File
import java.time.Instant
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w392dp-h850dp-xxhdpi")
class PageTest {
    /** Yesterday has a page before the app opens. */
    @get:Rule(order = 0) val before = object : ExternalResource() {
        override fun before() {
            val folder = File(RuntimeEnvironment.getApplication().filesDir, "dias")
            PageFiles(folder).write(Page(YESTERDAY, "O que passou, passou.", editedAt = Instant.now().minusSeconds(80_000)))
        }
    }
    @get:Rule(order = 1) val rule = createAndroidComposeRule<MainActivity>()

    private val diary get() = (rule.activity.application as DiariApplication).diary
    private val saved get() = diary.run { flush(); PageFiles(File(rule.activity.filesDir, "dias")).read(open.date) }

    private fun views(of: View = rule.activity.window.decorView): List<WritingView> = when (of) {
        is WritingView -> listOf(of)
        is ViewGroup -> (0 until of.childCount).flatMap { views(of.getChildAt(it)) }
        else -> emptyList()
    }
    private val page get() = views().run { firstOrNull { it.writable } ?: first { it.text.toString() == diary.open.text } }

    /** The way a keyboard does it: each word grows letter by letter as a composing text and is then committed. */
    private fun type(text: String) = rule.runOnUiThread {
        val keyboard: InputConnection = checkNotNull(page.onCreateInputConnection(EditorInfo()))
        var word = ""
        for (letter in text) {
            if (letter.isLetter()) {
                word += letter
                keyboard.setComposingText(word, 1)
            } else {
                keyboard.commitText(word + letter, 1)
                word = ""
            }
        }
        if (word.isNotEmpty()) keyboard.setComposingText(word, 1)
    }

    private fun pullUp(dp: Int, letGo: Boolean = true) = rule.onRoot().performTouchInput {
        val step = dp * density / 20
        down(Offset(centerX, height * 0.8f))
        repeat(20) { moveBy(Offset(0f, -step)) }
        if (letGo) up()
    }

    private fun screen(): Bitmap = rule.runOnUiThread<Bitmap> {
        val decor = rule.activity.window.decorView
        Bitmap.createBitmap(decor.width, decor.height, Bitmap.Config.ARGB_8888).also { decor.draw(Canvas(it)) }
    }

    /** The part of the screen above the last lines, to tell whether anything there moved. */
    private fun above() = screen().run { IntArray(width * height / 2).also { getPixels(it, 0, width, 0, 0, width, height / 2) } }


    @Test
    fun `opens ready to write and saves a sentence that is not finished`() {
        assertTrue(page.writable)
        type("Hoje eu comecei, sem saber direito o que escrever.\nDepois a gente saiu pra andar e viu a lagoa inteira par")
        rule.waitForIdle()
        rule.shot("escrevendo")
        assertEquals("Hoje eu comecei, sem saber direito o que escrever.\nDepois a gente saiu pra andar e viu a lagoa inteira par", saved?.text)
    }

    @Test
    fun `at the bottom the page moves once for a new line and is still while the line fills up`() {
        type(List(40) { "Uma linha qualquer pra encher a página até embaixo." }.joinToString("\n") + "\n")
        rule.waitForIdle()
        rule.mainClock.autoAdvance = false
        fun place() = IntArray(2).also(page::getLocationInWindow)[1]
        fun frames(count: Int) = List(count) { rule.mainClock.advanceTimeByFrame(); place() }

        val before = place()
        repeat(12) { type("a"); assertEquals(before, frames(1).single()) }

        // Two breaks in a row, the second while the page still moves for the first.
        type("\n")
        val first = frames(4)
        type("b\n")
        val way = listOf(before) + first + frames(70)
        val steps = way.zipWithNext { from, to -> from - to }
        assertTrue("never back: $steps", steps.all { it >= 0 })
        assertTrue("moved: $steps", steps.sum() > 0)
        assertTrue("still in the end: $steps", steps.takeLast(8).all { it == 0 })
        val still = above()
        type("c")
        frames(3)
        assertTrue("something moved with a letter", still.contentEquals(above()))
        rule.mainClock.autoAdvance = true
    }

    @Test
    fun `the bar only has what makes sense on the day`() {
        rule.onNodeWithContentDescription("Terminar o dia").assertDoesNotExist()
        rule.onNodeWithContentDescription("Voltar para hoje").assertDoesNotExist()
        rule.onNodeWithContentDescription("Ditar no celular").assertIsDisplayed()
        rule.shot("pagina-vazia")
        type("A gente fomos lá, tipo, tipo assim.")
        rule.waitForIdle()
        rule.onNodeWithContentDescription("Terminar o dia").assertIsDisplayed().performClick()
        rule.waitForIdle()
        assertTrue(diary.open.finished)
        assertFalse(page.writable)
        assertEquals("A gente fomos lá, tipo, tipo assim.", saved?.text)
        rule.onNodeWithContentDescription("Ditar no celular").assertDoesNotExist()
        rule.onNodeWithContentDescription("Terminar o dia").assertDoesNotExist()

        rule.onNodeWithContentDescription("Ver os dias").performClick()
        rule.onNodeWithText("O que passou, passou.").performClick()
        rule.waitForIdle()
        assertTrue(views().any { it.text.toString() == "O que passou, passou." && !it.writable })
        rule.onNodeWithContentDescription("Voltar para hoje").performClick()
        rule.waitForIdle()
        assertTrue(diary.open.finished)
        assertEquals("A gente fomos lá, tipo, tipo assim.", page.text.toString())
        rule.onNodeWithContentDescription("Voltar para hoje").assertDoesNotExist()
    }

    @Test
    fun `the days turn between list and calendar and stay the way they were left`() {
        type("Hoje.")
        rule.onNodeWithContentDescription("Ver os dias").performClick()
        rule.onNodeWithText("Diário").assertIsDisplayed()
        rule.onNodeWithContentDescription("Ver o calendário").performClick()
        rule.onNodeWithText("Diário").assertDoesNotExist()
        rule.waitForIdle()
        rule.shot("calendario-tela")
        rule.onNodeWithContentDescription("Voltar").performClick()
        rule.onNodeWithContentDescription("Ver os dias").performClick()
        rule.onNodeWithContentDescription("Ver a lista").performClick()
        rule.onNodeWithText("Diário").assertIsDisplayed()
        rule.onNodeWithContentDescription("Ajustes").performClick()
        rule.onNodeWithText("Bloqueio do diário").assertIsDisplayed()
        rule.onNodeWithContentDescription("Voltar").performClick()
        rule.onNodeWithText("Diário").assertIsDisplayed()
    }

    @Test
    fun `letters under the glass are light and not letters`() {
        fun around(node: String) = rule.onNodeWithContentDescription(node).fetchSemanticsNode().boundsInRoot
        /** The darkest thing on a pane, away from its icon and its rim. */
        fun darkest(): Float {
            val picture = rule.picture()
            val pane = around("Ver os dias")
            val y = (pane.top + pane.height * 0.16f).toInt()
            return (-6..6).minOf { Color.luminance(picture.getPixel((pane.center.x + it * 4).toInt(), y)) }
        }
        type(List(60) { "Uma linha qualquer pra encher a página até embaixo do vidro." }.joinToString("\n"))
        rule.waitForIdle()
        rule.onRoot().performTouchInput {
            down(center)
            repeat(10) { moveBy(Offset(0f, 45f)) }
            up()
        }
        rule.waitForIdle()
        rule.shot("vidro-sobre-texto")
        assertTrue("dark letters on the glass: ${darkest()}", darkest() > 0.6f)
    }

    @Test
    @Config(qualifiers = "w320dp-h600dp-xxhdpi")
    fun `the bar still fits with big letters on a short screen`() {
        val app = rule.activity.application as DiariApplication
        // Compose large-text layout and the space left above an IME; Robolectric does not run a real keyboard.
        rule.runOnUiThread {
            rule.activity.setContent {
                val density = LocalDensity.current
                CompositionLocalProvider(LocalDensity provides Density(density.density, 2f)) {
                    DiariTheme {
                        Box(Modifier.fillMaxWidth().height(380.dp)) {
                            DiariApp(app.diary, app.questions, app.settings, app::deleteDay)
                        }
                    }
                }
            }
        }
        rule.waitForIdle()
        type("Ainda escrevo do meu jeito.")
        rule.waitForIdle()
        val hit = 48 * rule.activity.resources.displayMetrics.density - 1f
        for (label in listOf("Ver os dias", "Ditar no celular", "Terminar o dia")) {
            val node = rule.onNodeWithContentDescription(label).assertIsDisplayed()
            val bounds = node.fetchSemanticsNode().boundsInRoot
            assertTrue("$label deve ter pelo menos 48 dp de largura", bounds.width >= hit)
            assertTrue("$label deve ter pelo menos 48 dp de altura", bounds.height >= hit)
        }
        assertEquals("Ainda escrevo do meu jeito.", saved?.text)
        val date = diary.openDate
        rule.shot("glass-large-type")

        // Following the caret can move a long title above the viewport.
        // Scrolling back down to the beginning must always reveal the date.
        repeat(2) {
            rule.onRoot().performTouchInput {
                down(Offset(centerX, 100 * density))
                repeat(12) { moveBy(Offset(0f, 170 * density / 12)) }
                up()
            }
            rule.waitForIdle()
        }
        val heading = rule.onNodeWithText(date.dayOfMonth.toString()).assertIsDisplayed()
        val top = heading.fetchSemanticsNode().boundsInRoot.top
        assertTrue("Data alcançável no início do papel", top >= 0f && top < 90 * rule.activity.resources.displayMetrics.density)
        assertEquals("Ainda escrevo do meu jeito.", saved?.text)
        rule.shot("glass-large-type-top")
    }

    @Test
    fun `turning the phone keeps every letter`() {
        type("Metade de uma pala")
        rule.activityRule.scenario.recreate()
        rule.waitForIdle()
        assertEquals("Metade de uma pala", page.text.toString())
    }

    @Test
    fun `pulling all the way up finishes the day and a tap goes back to writing`() {
        type("Foi um dia bom.")
        pullUp(80)
        rule.waitForIdle()
        assertFalse(diary.open.finished)

        pullUp(200, letGo = false)
        rule.shot("puxando")
        rule.onRoot().performTouchInput { up() }
        rule.waitForIdle()
        rule.shot("terminado")
        assertTrue(diary.open.finished)
        assertFalse(page.writable)

        rule.onRoot().performTouchInput { click(Offset(centerX, height * 0.8f)) }
        rule.waitForIdle()
        assertFalse(diary.open.finished)
        assertTrue(page.writable)
        assertEquals("Foi um dia bom.", saved?.text)
    }

    @Test
    fun `an empty day has nothing to finish`() {
        pullUp(200)
        rule.waitForIdle()
        assertFalse(diary.open.finished)
    }

    @Test
    fun `the day before can be read and not changed`() {
        rule.onRoot().performTouchInput {
            down(Offset(width * 0.2f, centerY))
            repeat(10) { moveBy(Offset(width * 0.07f, 0f)) }
            up()
        }
        rule.waitForIdle()
        rule.shot("ontem")
        val old = views().first { it.text.toString() == "O que passou, passou." }
        rule.onRoot().performTouchInput { click(center) }
        rule.waitForIdle()
        assertFalse(old.writable)
        assertFalse(old.isFocusable)
    }

    @Test
    fun `the date opens the list and the list opens a day`() {
        type("Hoje.")
        rule.onNodeWithText(diary.open.date.dayOfMonth.toString()).performClick()
        rule.waitForIdle()
        rule.shot("lista")
        rule.onNodeWithText("O que passou, passou.").performClick()
        rule.waitForIdle()
        rule.shot("volta")
        assertTrue(views().any { it.text.toString() == "O que passou, passou." })
    }

    @Test
    fun `searching opens the day at the passage`() {
        rule.onNodeWithText(diary.open.date.dayOfMonth.toString()).performClick()
        rule.onNodeWithContentDescription("Procurar").performTextInput("passou")
        rule.waitUntil(5_000) { rule.onAllNodesWithText("O que passou, passou.").fetchSemanticsNodes().isNotEmpty() }
        rule.shot("busca")
        rule.onNodeWithText("O que passou, passou.").performClick()
        rule.mainClock.autoAdvance = false
        repeat(40) { rule.mainClock.advanceTimeByFrame() }
        val old = views().first { it.text.toString() == "O que passou, passou." }
        assertEquals(6 to 12, old.selectionStart to old.selectionEnd)
        rule.mainClock.advanceTimeBy(3_000)
        rule.mainClock.autoAdvance = true
        rule.waitForIdle()
        assertEquals(old.selectionStart, old.selectionEnd)
    }

    @Test
    fun `holding a day asks and then erases it`() {
        val note = File(rule.activity.filesDir, "caderno/$YESTERDAY.json").apply { parentFile!!.mkdirs(); writeText("{}") }
        rule.onNodeWithText(diary.open.date.dayOfMonth.toString()).performClick()
        rule.onNodeWithText("O que passou, passou.").performTouchInput { longClick() }
        rule.waitForIdle()
        rule.onNodeWithText("Apagar ${YESTERDAY.dayOfMonth} de ${YESTERDAY.monthName}?").assertIsDisplayed()
        rule.shot("apagar")
        rule.onNodeWithText("Deixar").performClick()
        rule.onNodeWithText("O que passou, passou.").assertIsDisplayed()
        assertTrue(note.exists())
        rule.onNodeWithText("O que passou, passou.").performTouchInput { longClick() }
        rule.onNodeWithText("Apagar").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("O que passou, passou.").assertDoesNotExist()
        rule.waitUntil(5_000) { !note.exists() }
        assertEquals(null, diary.read(YESTERDAY))
        rule.shot("apagado")
    }

    @Test
    fun `locked, there is only the date`() {
        val app = rule.activity.application as DiariApplication
        shadowOf(app.getSystemService(KeyguardManager::class.java)).setIsDeviceSecure(true)
        type("Segredo.")
        app.lock.turn(true)
        rule.runOnUiThread { app.lock.appLeft() }
        SystemClock.sleep(31_000)
        rule.runOnUiThread { app.lock.appReturned() }
        rule.waitForIdle()
        rule.shot("trancado")
        assertTrue(app.lock.isClosed)
        assertEquals(emptyList<WritingView>(), views())
        rule.runOnUiThread { app.lock.answered(true) }
        rule.waitForIdle()
        assertEquals("Segredo.", page.text.toString())
        rule.shot("aberto")
    }

    private companion object {
        val YESTERDAY: LocalDate = com.vinijnq.diari.diary.DiaryClock
            .dayOf(Instant.now(), java.time.ZoneId.systemDefault()).minusDays(1)
    }
}

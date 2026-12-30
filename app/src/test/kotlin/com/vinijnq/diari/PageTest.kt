package com.vinijnq.diari

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import com.vinijnq.diari.diary.Page
import com.vinijnq.diari.diary.PageFiles
import com.vinijnq.diari.page.WritingView
import java.io.File
import java.time.Instant
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Ignore
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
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

    private fun shot(name: String) {
        val folder = System.getenv("DIARI_SHOTS") ?: return
        rule.waitForIdle()
        rule.runOnUiThread {
            val decor = rule.activity.window.decorView
            val bitmap = Bitmap.createBitmap(decor.width, decor.height, Bitmap.Config.ARGB_8888)
            decor.draw(Canvas(bitmap))
            File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    @Test
    fun `opens ready to write and saves a sentence that is not finished`() {
        assertTrue(page.writable)
        type("Hoje eu comecei, sem saber direito o que escrever.\nDepois a gente saiu pra andar e viu a lagoa inteira par")
        rule.waitForIdle()
        shot("escrevendo")
        assertEquals("Hoje eu comecei, sem saber direito o que escrever.\nDepois a gente saiu pra andar e viu a lagoa inteira par", saved?.text)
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
        shot("puxando")
        rule.onRoot().performTouchInput { up() }
        rule.waitForIdle()
        shot("terminado")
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
        shot("ontem")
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
        shot("lista")
        rule.onNodeWithText("O que passou, passou.").performClick()
        rule.waitForIdle()
        shot("volta")
        assertTrue(views().any { it.text.toString() == "O que passou, passou." })
    }

    @Ignore("The page is hidden: answering a question never settles")
    @Test
    fun `the example shows its marks and opens a question`() {
        rule.onNodeWithText(diary.open.date.dayOfMonth.toString()).performClick()
        rule.onNodeWithText("Página de exemplo das perguntas").performClick()
        rule.waitForIdle()
        shot("exemplo")
        pullUp(200)
        rule.waitForIdle()
        shot("exemplo-marcas")
        rule.onNodeWithText("caminho mais longo", substring = true).performSemanticsAction(SemanticsActions.OnClick)
        rule.waitForIdle()
        shot("exemplo-pergunta")
        type("Uma rua de pedra que quase ninguém usa.")
        rule.waitForIdle()
        shot("exemplo-resposta")
        rule.onNodeWithText("caminho mais longo", substring = true).performSemanticsAction(SemanticsActions.OnClick)
        rule.waitForIdle()
        shot("exemplo-guardada")
        assertEquals(null, saved?.text)
    }

    private companion object {
        val YESTERDAY: LocalDate = com.vinijnq.diari.diary.DiaryClock
            .dayOf(Instant.now(), java.time.ZoneId.systemDefault()).minusDays(1)
    }
}

package com.vinijnq.diari.page

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View.MeasureSpec
import android.view.ViewGroup.LayoutParams
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import com.vinijnq.diari.ui.DiariCuts
import com.vinijnq.diari.ui.Rhythm
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w392dp-h850dp-xxhdpi")
class WritingViewTest {
    private lateinit var activity: Activity
    private lateinit var view: WritingView
    private lateinit var keyboard: InputConnection
    private val screen = Bitmap.createBitmap(WIDTH, 200, Bitmap.Config.ARGB_8888)

    @Before
    fun open() {
        activity = Robolectric.setupActivity(Activity::class.java)
        view = newView("", emptyList())
        activity.setContentView(view, LayoutParams(WIDTH, LayoutParams.WRAP_CONTENT))
        view.write()
        keyboard = checkNotNull(view.onCreateInputConnection(EditorInfo()))
        frame()
    }

    private fun newView(text: String, pauses: List<Int>) = WritingView(activity).apply {
        setPadding(84, 0, 84, 0)
        look(DiariCuts(false).body, 0xFF000000.toInt(), 0, Rhythm.line.value)
        fill(text, pauses)
    }

    /** What happens between a key and the screen: layout, then one single drawing. No time goes by. */
    private fun frame() {
        view.measure(MeasureSpec.makeMeasureSpec(WIDTH, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED))
        view.layout(0, 0, WIDTH, view.measuredHeight)
        view.draw(Canvas(screen))
    }

    private fun assertCaretIsAtTheText(what: String) {
        val layout = view.layout
        val text = view.text.toString()
        val line = layout.getLineForOffset(view.selectionEnd)
        val end = layout.paint.run {
            view.totalPaddingLeft + minOf(
                android.text.Layout.getDesiredWidth(text, layout.getLineStart(line), view.selectionEnd, this),
                layout.width.toFloat(),
            )
        }
        assertEquals(what, end, view.shownCaret, 0.6f)
    }

    @Test
    fun `the caret is on the last letter in every frame of a burst`() {
        view.fill(LONG, emptyList())
        frame()
        var frames = 0
        fun step(what: String, action: () -> Unit) {
            action()
            frame()
            assertCaretIsAtTheText("frame ${++frames}, $what")
        }
        var word = ""
        for (letter in "\nDigitando sem parar pra ver se o cursor fica junto das letras, até quando a linha quebra no meio e continua.\nOutra. ") {
            if (letter.isLetter()) {
                word += letter
                step("typing $word") { keyboard.setComposingText(word, 1) }
            } else {
                step("space after $word") { keyboard.commitText(word + letter, 1) }
                word = ""
            }
        }
        // The keyboard writes vc and swaps it for você when the space comes.
        step("before correcting") { keyboard.setComposingText("vc", 1) }
        step("correcting") { keyboard.commitText("você ", 1) }
        repeat(60) { step("deleting") { keyboard.deleteSurroundingText(1, 0) } }
    }

    @Test
    fun `editing leaves the page exactly as if it had been written that way`() {
        val random = Random(7)
        val pieces = listOf("a", " casa", "\n", "\n\n", " um texto maior que passa da linha, com vírgula e tudo, sem parar", "é")
        repeat(400) { round ->
            val text = view.text
            val at = random.nextInt(text.length + 1)
            view.setSelection(at)
            if (random.nextInt(3) == 0) keyboard.deleteSurroundingText(random.nextInt(12), random.nextInt(4))
            else keyboard.commitText(pieces.random(random), 1)
            frame()

            val fresh = newView(text.toString(), emptyList())
            fresh.measure(MeasureSpec.makeMeasureSpec(WIDTH, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED))
            fun lines(of: WritingView) = (0 until of.layout.lineCount).map { of.layout.getLineStart(it) to of.layout.getLineBaseline(it) }
            assertEquals("after edit $round", lines(fresh), lines(view))
        }
    }

    private companion object {
        const val WIDTH = 1176
        val LONG = List(120) { "Parágrafo $it, com texto o bastante pra passar de uma linha e a página ficar comprida." }.joinToString("\n")
    }
}

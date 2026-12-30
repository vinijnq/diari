package com.vinijnq.diari.page

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.GradientDrawable
import android.graphics.text.LineBreaker
import android.text.Editable
import android.text.InputType
import android.text.Layout
import android.text.Spannable
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.TextWatcher
import android.text.style.LineHeightSpan
import android.util.TypedValue
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewTreeObserver
import android.view.WindowInsets
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import com.vinijnq.diari.R
import com.vinijnq.diari.ui.Cut
import com.vinijnq.diari.ui.Rhythm

/** Where the caret stands, in pixels of the view. */
data class CaretSpot(val x: Float, val top: Float, val bottom: Float)

/**
 * The text of a page.
 *
 * The platform's own editor is used on purpose: it is what keyboards are tested against, it only lays out the
 * paragraph being typed, and it allows a different space above each paragraph. Its caret is invisible, since
 * the page draws one that glides, and so is its selection, drawn here to fit the line and not the gap above it.
 */
@SuppressLint("ViewConstructor", "AppCompatCustomView")
class WritingView(context: Context) : EditText(context, null, 0, 0) {

    var onWrite: (text: String, pauses: List<Int>) -> Unit = { _, _ -> }
    var onCaret: (CaretSpot) -> Unit = {}
    var onRestingTap: (offset: Int) -> Unit = {}

    /** Asked at each change, before [onWrite]: is this the first key after a long pause? */
    var isAfterPause: () -> Boolean = { false }

    /** Turns true once fields are set: the platform calls overridden methods while it is being built. */
    private var ready = false
    private var filling = false
    private var keyboardWanted = false
    private var lastSpot: CaretSpot? = null
    private var look: List<Any>? = null
    private val rhythm = LineRhythm()
    private val selectionPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val density = resources.displayMetrics.density

    private val restingTaps = GestureDetector(
        context,
        object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent) = true
            override fun onSingleTapUp(e: MotionEvent): Boolean {
                onRestingTap(getOffsetForPosition(e.x, e.y))
                return true
            }
        },
    )

    private val caretWatch = ViewTreeObserver.OnPreDrawListener { reportCaret(); true }

    /** False while the page rests: nothing can change it and a tap is only reported. */
    var writable: Boolean = true
        private set

    init {
        background = null
        isSaveEnabled = false
        defaultFocusHighlightEnabled = false
        isFocusable = true
        isFocusableInTouchMode = true
        isClickable = true
        isLongClickable = true
        gravity = Gravity.TOP or Gravity.START
        includeFontPadding = false
        importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or
            InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or InputType.TYPE_TEXT_FLAG_AUTO_CORRECT
        imeOptions = EditorInfo.IME_FLAG_NO_FULLSCREEN or EditorInfo.IME_FLAG_NO_EXTRACT_UI or
            EditorInfo.IME_ACTION_NONE
        // Only the line being typed may change: smarter breaking would move words of the lines above.
        breakStrategy = LineBreaker.BREAK_STRATEGY_SIMPLE
        hyphenationFrequency = Layout.HYPHENATION_FREQUENCY_NONE
        highlightColor = Color.TRANSPARENT
        textCursorDrawable = GradientDrawable().apply {
            setColor(Color.TRANSPARENT)
            setSize((2 * density).toInt(), 0)
        }
        typeface = resources.getFont(R.font.literata)
        addTextChangedListener(Changes())
        ready = true
    }

    /** Called at every recomposition, so it only does something when the look really changes. */
    fun look(cut: Cut, ink: Int, selection: Int, lineSp: Float) {
        val wanted = listOf(cut, ink, selection, lineSp)
        if (wanted == look) return
        look = wanted
        val metrics = resources.displayMetrics
        fun px(sp: Float) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sp, metrics)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, cut.size.toFloat())
        fontVariationSettings = cut.variation
        setTextColor(ink)
        selectionPaint.color = selection
        fun handle(id: Int) = checkNotNull(context.getDrawable(id)).mutate().apply { setTint(ink) }
        setTextSelectHandle(handle(R.drawable.handle))
        setTextSelectHandleLeft(handle(R.drawable.handle_start))
        setTextSelectHandleRight(handle(R.drawable.handle_end))
        rhythm.line = px(lineSp)
        rhythm.paragraph = px(Rhythm.PARAGRAPH)
        rhythm.pause = px(Rhythm.PAUSE)
        rhythm.ascent = -paint.fontMetrics.ascent
        rhythm.descent = paint.fontMetrics.descent
        refreshRhythm()
    }

    /** Puts a page in without telling anyone it changed. */
    fun fill(text: String, pauses: List<Int>) {
        filling = true
        val page = SpannableStringBuilder(text)
        page.setSpan(rhythm, 0, page.length, Spanned.SPAN_INCLUSIVE_INCLUSIVE)
        for (at in pauses) if (at in 1..page.length) page.markPause(at)
        setText(page, BufferType.EDITABLE)
        setSelection(length())
        filling = false
        reportCaret()
    }

    /** Back after a long pause with an empty paragraph waiting: its space opens now, not under the first key. */
    fun openPauseAtEnd() {
        val page = text
        if (page.isEmpty() || page.last() != '\n' || page.hasPause(page.length)) return
        page.markPause(page.length)
        refreshRhythm()
        onWrite(page.toString(), page.pauses())
    }

    fun rest() {
        if (!writable) return
        writable = false
        keyboardWanted = false
        val hadKeyboard = isFocused
        setSelection(selectionEnd.coerceAtLeast(0))
        if (hadKeyboard) windowInsetsController?.hide(WindowInsets.Type.ime())
        isFocusable = false
        clearFocus()
    }

    fun write(offset: Int? = null) {
        writable = true
        isFocusable = true
        isFocusableInTouchMode = true
        if (offset != null) setSelection(offset.coerceIn(0, length()))
        requestFocus()
        keyboardWanted = true
        showKeyboard()
    }

    private fun showKeyboard() {
        if (!keyboardWanted || !hasWindowFocus()) return
        post {
            if (keyboardWanted && isFocused) {
                keyboardWanted = false
                windowInsetsController?.show(WindowInsets.Type.ime())
            }
        }
    }

    override fun onWindowFocusChanged(hasWindowFocus: Boolean) {
        super.onWindowFocusChanged(hasWindowFocus)
        if (ready && hasWindowFocus) showKeyboard()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        viewTreeObserver.addOnPreDrawListener(caretWatch)
        if (keyboardWanted) {
            requestFocus()
            showKeyboard()
        }
    }

    override fun onDetachedFromWindow() {
        viewTreeObserver.removeOnPreDrawListener(caretWatch)
        super.onDetachedFromWindow()
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean =
        if (writable) super.onTouchEvent(event) else restingTaps.onTouchEvent(event)

    /** No red lines under what someone writes in their diary. The keyboard still corrects as it types. */
    override fun isSuggestionsEnabled(): Boolean = false

    /** Only words come in: pasted colors, sizes and links would not belong to the page. */
    override fun onTextContextMenuItem(id: Int): Boolean =
        super.onTextContextMenuItem(if (id == android.R.id.paste) android.R.id.pasteAsPlainText else id)

    /** The page itself keeps the caret in view. */
    override fun requestRectangleOnScreen(rectangle: android.graphics.Rect?, immediate: Boolean): Boolean = false

    override fun onSelectionChanged(selStart: Int, selEnd: Int) {
        super.onSelectionChanged(selStart, selEnd)
        if (ready && !filling) reportCaret()
    }

    override fun onDraw(canvas: Canvas) {
        drawSelection(canvas)
        super.onDraw(canvas)
    }

    private fun drawSelection(canvas: Canvas) {
        val from = minOf(selectionStart, selectionEnd)
        val to = maxOf(selectionStart, selectionEnd)
        val layout = layout ?: return
        if (from < 0 || from == to) return
        val inset = 2 * density
        for (line in layout.getLineForOffset(from)..layout.getLineForOffset(to)) {
            val left = if (from > layout.getLineStart(line)) layout.getPrimaryHorizontal(from) else layout.getLineLeft(line)
            val right = if (to < layout.getLineEnd(line)) layout.getPrimaryHorizontal(to) else layout.getLineRight(line)
            if (right <= left) continue
            val base = totalPaddingTop + baselineOf(layout, line)
            canvas.drawRoundRect(
                totalPaddingLeft + left - inset, base - rhythm.ascent - inset / 2,
                totalPaddingLeft + right + inset, base + rhythm.descent + inset / 2,
                4 * density, 4 * density, selectionPaint,
            )
        }
    }

    private fun reportCaret() {
        val layout = layout ?: return
        val offset = selectionEnd
        if (offset < 0 || offset > layout.text.length) return
        val line = layout.getLineForOffset(offset)
        val base = totalPaddingTop + baselineOf(layout, line)
        // Spaces typed past the edge hang outside the line. The caret waits at the edge.
        val x = totalPaddingLeft + layout.getPrimaryHorizontal(offset).coerceIn(0f, layout.width.toFloat())
        val spot = CaretSpot(x, base - rhythm.ascent * 0.88f, base + rhythm.descent * 0.72f)
        if (spot != lastSpot) {
            lastSpot = spot
            onCaret(spot)
        }
    }

    /**
     * The platform gives the empty last line its plain height, without asking the rhythm. Left alone, the
     * caret would hop when the first letter of a paragraph is typed, so that line is placed by hand.
     */
    private fun baselineOf(layout: Layout, line: Int): Float {
        val start = layout.getLineStart(line)
        val empty = line == layout.lineCount - 1 && start == layout.text.length
        if (!empty) return layout.getLineBaseline(line).toFloat()
        return layout.getLineTop(line) + rhythm.above(layout.text, start) + rhythm.line - rhythm.lineDescent
    }

    private fun refreshRhythm() {
        val page = text ?: return
        page.removeSpan(rhythm)
        page.setSpan(rhythm, 0, page.length, Spanned.SPAN_INCLUSIVE_INCLUSIVE)
    }

    private inner class Changes : TextWatcher {
        private var pauseAt = -1

        override fun beforeTextChanged(s: CharSequence, start: Int, count: Int, after: Int) = Unit

        override fun onTextChanged(s: CharSequence, start: Int, before: Int, count: Int) {
            pauseAt = -1
            if (filling || count <= before || start + count != s.length || !isAfterPause()) return
            val broke = s.subSequence(start, start + count).indexOf('\n')
            if (broke >= 0) pauseAt = start + broke + 1
        }

        override fun afterTextChanged(s: Editable) {
            if (filling) return
            if (pauseAt in 1..s.length) {
                s.markPause(pauseAt)
                pauseAt = -1
                refreshRhythm()
            }
            onWrite(s.toString(), s.pauses())
        }
    }
}

/** Marks a paragraph that was started after a long pause. */
private class PauseMark

private fun Spannable.markPause(at: Int) = setSpan(PauseMark(), at, at, Spanned.SPAN_MARK_MARK)

private fun Spanned.hasPause(at: Int) =
    getSpans(at, at, PauseMark::class.java).any { getSpanStart(it) == at }

private fun Spanned.pauses(): List<Int> =
    getSpans(0, length, PauseMark::class.java)
        .map(::getSpanStart)
        .filter { it > 0 && this[it - 1] == '\n' }
        .distinct()
        .sorted()

/** Same height for every line, whatever is in it, and the space that belongs above each paragraph. */
private class LineRhythm : LineHeightSpan {
    var line = 0f
    var paragraph = 0f
    var pause = 0f
    var ascent = 0f
    var descent = 0f

    /** What is left over goes half above and half below the letters. */
    val lineDescent: Float get() = Math.round(descent + (line - ascent - descent) / 2).toFloat()

    fun above(text: CharSequence, start: Int): Float = when {
        start == 0 || text[start - 1] != '\n' -> 0f
        text is Spanned && text.hasPause(start) -> paragraph + pause
        else -> paragraph
    }

    override fun chooseHeight(
        text: CharSequence, start: Int, end: Int, spanstartv: Int, lineHeight: Int, fm: Paint.FontMetricsInt,
    ) {
        fm.descent = lineDescent.toInt()
        fm.ascent = -Math.round(line - lineDescent + above(text, start))
        fm.top = fm.ascent
        fm.bottom = fm.descent
    }
}

package com.vinijnq.diari.page

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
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
import android.text.style.UpdateLayout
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

/** The line the caret is on, in pixels of the view. */
data class CaretLine(val top: Float, val bottom: Float)

/**
 * The text of a page.
 *
 * The platform's own editor is used on purpose: it is what keyboards are tested against, it only lays out the
 * paragraph being typed, and it allows a different space above each paragraph.
 *
 * Its own caret and selection are invisible. The caret is drawn here in the same pass as the letters, so while
 * typing the two always land in the same frame, and the selection is drawn to fit the line and not the gap above.
 */
@SuppressLint("ViewConstructor", "AppCompatCustomView")
class WritingView(context: Context) : EditText(context, null, 0, 0) {

    var onWrite: (text: String, pauses: List<Int>) -> Unit = { _, _ -> }

    /** Called before drawing, and only when the caret is on another line. */
    var onCaretLine: (CaretLine) -> Unit = {}
    var onRestingTap: (offset: Int) -> Unit = {}
    var onMarkTap: (id: String) -> Unit = {}

    /** Asked at each change, before [onWrite]: is this the first key after a long pause? */
    var isAfterPause: () -> Boolean = { false }

    /** Turns true once fields are set: the platform calls overridden methods while it is being built. */
    private var ready = false
    private var filling = false
    private var keyboardWanted = false
    private var caretLine: CaretLine? = null
    private var look: List<Any>? = null
    private val rhythm = Rhythms()
    private val caret = Caret(this)
    private val selectionPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val density = resources.displayMetrics.density

    private val restingTaps = GestureDetector(
        context,
        object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent) = true
            override fun onSingleTapUp(e: MotionEvent): Boolean {
                val y = e.y - shiftAt(e.y)
                val mark = marks.at(e.x, y)
                if (mark != null) onMarkTap(mark.id) else onRestingTap(getOffsetForPosition(e.x, y))
                return true
            }
        },
    )

    private val marks = Marks(this)

    /** Stretches of the page with a question behind them, and how far the lines under each one step aside. */
    fun mark(looks: List<MarkLook>, color: Int, wash: Int) = marks.set(looks, color, wash)

    /** Where the line that [mark] ends on is over, as if nothing had stepped aside. */
    fun cutOf(mark: MarkLook): Float = marks.cutOf(mark)

    /** Where the page goes to a new line only on the screen, and what is really written there. */
    private val breaks = HashMap<Int, Char>()

    /**
     * Shows a new paragraph at each of [places], which are spaces between two sentences, so an answer can stand there.
     * Only a page that rests has them. They are never in what [onWrite] gets.
     */
    fun breakAt(places: Set<Int>) {
        val wanted = if (writable) emptySet() else places.filter { it in 0 until length() }.toSet()
        if (wanted == breaks.keys) return
        filling = true
        val page = text
        for (at in breaks.keys - wanted) breaks.remove(at)?.let { page.replace(at, at + 1, it.toString()) }
        for (at in wanted - breaks.keys) if (page[at] != '\n') {
            breaks[at] = page[at]
            page.replace(at, at + 1, "\n")
        }
        rhythm.set(page, 0, page.length)
        filling = false
    }

    /** What he wrote, whatever the screen shows. */
    private fun words(): String {
        if (breaks.isEmpty()) return text.toString()
        return StringBuilder(text).apply { breaks.forEach { (at, letter) -> setCharAt(at, letter) } }.toString()
    }

    /** Where the last line of the paragraph after a break at [seam] is over. Null when there was no break. */
    internal fun endOfBrokenParagraph(seam: Int): Float? {
        val layout = layout ?: return null
        val at = breaks.keys.find { it >= seam && layout.text.substring(seam, it).isBlank() } ?: return null
        val end = layout.text.indexOf('\n', at + 1).let { if (it < 0) layout.text.length else it }
        return totalPaddingTop + layout.getLineBottom(layout.getLineForOffset(end)).toFloat()
    }

    /** How tall the text is by itself, whatever height the view was given. */
    fun heightOfText(width: Int): Int {
        if (layout?.width != width - totalPaddingLeft - totalPaddingRight) {
            measure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED))
        }
        return layout.height + paddingTop + paddingBottom
    }

    /** Compose leaves the height it once asked for here for good, and the page would never shrink back after a question. */
    override fun getSuggestedMinimumHeight(): Int = 0

    /** Space under the text for the next line. A short text that rests in the middle of a page does not need it. */
    var hasRoom: Boolean = true
        set(value) {
            if (field == value) return
            field = value
            makeRoom()
        }

    private fun makeRoom() {
        val sp = if (hasRoom) Rhythm.room else 0f
        val room = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sp, resources.displayMetrics)
        setPadding(paddingLeft, 0, paddingRight, Math.round(room))
    }

    private val caretWatch = ViewTreeObserver.OnPreDrawListener { reportCaret(); true }

    /** How visible the caret may be. It goes out while the page is pulled. */
    var caretAlpha: Float = 1f
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }

    /** How visible the selection is. A passage that was looked for is selected on a resting page and fades. */
    var selectionAlpha: Float = 1f
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }

    /** Where the caret was last drawn. */
    internal val shownCaret: Float get() = caret.shownX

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
        caret.color = ink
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
        // A new line is drawn before the page has made room for it. This room is already there.
        makeRoom()
        text?.let { rhythm.set(it, 0, it.length) }
    }

    /** Puts a page in without telling anyone it changed. */
    fun fill(text: String, pauses: List<Int>) {
        filling = true
        val page = SpannableStringBuilder(text)
        for (at in pauses) if (at in 1..page.length) page.markPause(at)
        rhythm.set(page, 0, page.length)
        breaks.clear()
        setText(page, BufferType.EDITABLE)
        setSelection(length())
        filling = false
    }

    /** Back after a long pause with an empty paragraph waiting: its space opens now, not under the first key. */
    fun openPauseAtEnd() {
        val page = text
        if (page.isEmpty() || page.last() != '\n' || page.hasPause(page.length)) return
        page.markPause(page.length)
        rhythm.set(page, page.length, page.length)
        onWrite(words(), page.pauses().filter { it - 1 !in breaks })
    }

    /** Appends what the model returned, through the same watcher and save path as typing. */
    internal fun appendDictation(transcript: String): Boolean {
        if (transcript.isBlank()) return false
        breakAt(emptySet())
        val page = text
        val separator = if (page.isEmpty() || page.last() == '\n') "" else "\n"
        page.append(separator + transcript)
        setSelection(page.length)
        return true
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
        breakAt(emptySet())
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

    /**
     * The platform scrolls the text inside its box when a new line does not fit yet, and back once it does.
     * The box always grows to fit, so that would only be a jump.
     */
    override fun scrollTo(x: Int, y: Int) = super.scrollTo(0, 0)

    /** Where the lines step aside the page is drawn in parts, each a little lower, so no word changes place in its line. */
    override fun onDraw(canvas: Canvas) {
        marks.draw(canvas)
        marks.inParts(canvas) { drawPage(canvas) }
    }

    @SuppressLint("WrongCall") // Still inside onDraw, only once for each part.
    private fun drawPage(canvas: Canvas) {
        drawSelection(canvas)
        super.onDraw(canvas)
        val layout = layout ?: return
        if (writable && isFocused && selectionStart == selectionEnd && selectionEnd in 0..layout.text.length) {
            val line = layout.getLineForOffset(selectionEnd)
            val base = totalPaddingTop + baselineOf(layout, line)
            caret.draw(canvas, caretX(layout), topOf(base), bottomOf(base), caretAlpha)
        }
    }

    private fun drawSelection(canvas: Canvas) {
        val from = minOf(selectionStart, selectionEnd)
        val to = maxOf(selectionStart, selectionEnd)
        val layout = layout ?: return
        if (from < 0 || from == to) return
        val inset = 2 * density
        val full = selectionPaint.alpha
        selectionPaint.alpha = (full * selectionAlpha).toInt()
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
        selectionPaint.alpha = full
    }

    internal fun topOfLineAt(offset: Int): Float =
        layout?.run { (totalPaddingTop + getLineTop(getLineForOffset(offset.coerceIn(0, text.length)))).toFloat() }
            ?.let { it + marks.shiftOf(it) } ?: 0f

    private fun reportCaret() {
        val layout = layout ?: return
        if (selectionEnd !in 0..layout.text.length) return
        val base = totalPaddingTop + baselineOf(layout, layout.getLineForOffset(selectionEnd))
        val shift = marks.shiftOf(base)
        val line = CaretLine(topOf(base) + shift, bottomOf(base) + shift)
        if (line != caretLine) {
            caretLine = line
            onCaretLine(line)
        }
    }

    private fun shiftAt(y: Float) = marks.shiftSeenAt(y)

    /** How far down the line at [y] is from where it would be with nothing open. */
    internal fun shiftOf(y: Float) = marks.shiftOf(y)

    /** One box per line that the letters from [from] to [to] go through. */
    internal fun boxes(from: Int, to: Int): List<RectF> {
        val layout = layout ?: return emptyList()
        if (from >= to || to > layout.text.length) return emptyList()
        return (layout.getLineForOffset(from)..layout.getLineForOffset(to - 1)).map { line ->
            val left = if (from > layout.getLineStart(line)) layout.getPrimaryHorizontal(from) else layout.getLineLeft(line)
            val right = if (to < layout.getLineEnd(line)) layout.getPrimaryHorizontal(to) else layout.getLineRight(line)
            val base = totalPaddingTop + baselineOf(layout, line)
            RectF(totalPaddingLeft + left, base - rhythm.ascent * 0.96f, totalPaddingLeft + right, base + textSize * 0.42f)
        }
    }

    /** Spaces typed past the edge hang outside the line. The caret waits at the edge. */
    private fun caretX(layout: Layout) =
        totalPaddingLeft + layout.getPrimaryHorizontal(selectionEnd).coerceIn(0f, layout.width.toFloat())

    private fun topOf(base: Float) = base - rhythm.ascent * 0.88f

    private fun bottomOf(base: Float) = base + rhythm.descent * 0.72f

    /**
     * The platform gives the empty last line its plain height, without asking the rhythm. Left alone, the
     * caret would hop when the first letter of a paragraph is typed, so that line is placed by hand.
     */
    private fun baselineOf(layout: Layout, line: Int): Float {
        val start = layout.getLineStart(line)
        val empty = line == layout.lineCount - 1 && start == layout.text.length
        if (!empty) return layout.getLineBaseline(line).toFloat()
        return (layout.getLineTop(line) + rhythm.ascentOf(layout.text, start)).toFloat()
    }

    private inner class Changes : TextWatcher {
        private var pauseAt = -1
        private var from = 0
        private var to = 0
        private var paragraphsChange = false

        override fun beforeTextChanged(s: CharSequence, start: Int, count: Int, after: Int) {
            paragraphsChange = s.hasBreak(start, start + count)
        }

        override fun onTextChanged(s: CharSequence, start: Int, before: Int, count: Int) {
            caret.typed()
            pauseAt = -1
            from = start
            to = start + count
            paragraphsChange = paragraphsChange || s.hasBreak(from, to)
            if (filling || count <= before || start + count != s.length || !isAfterPause()) return
            val broke = s.subSequence(start, start + count).indexOf('\n')
            if (broke >= 0) pauseAt = start + broke + 1
        }

        override fun afterTextChanged(s: Editable) {
            if (filling) return
            if (pauseAt in 1..s.length) {
                s.markPause(pauseAt)
                pauseAt = -1
            }
            if (paragraphsChange) rhythm.set(s, from, to)
            onWrite(words(), s.pauses())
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

private fun CharSequence.hasBreak(from: Int, to: Int): Boolean = (from until to).any { this[it] == '\n' }

/** Same height for every line, whatever is in it, and the space that belongs above each paragraph. */
private class Rhythms {
    var line = 0f
    var paragraph = 0f
    var pause = 0f
    var ascent = 0f
    var descent = 0f

    /** What is left over goes half above and half below the letters. */
    val lineDescent: Float get() = Math.round(descent + (line - ascent - descent) / 2).toFloat()

    fun ascentOf(text: CharSequence, start: Int): Int = Math.round(line - lineDescent + above(text, start))

    private fun above(text: CharSequence, start: Int): Float = when {
        start == 0 || text[start - 1] != '\n' -> 0f
        text is Spanned && text.hasPause(start) -> paragraph + pause
        else -> paragraph
    }

    /**
     * Gives each paragraph from [from] to [to] a span of its own. The platform lays out everything under a
     * span like this again at every key, so one over the whole page would make long pages slow to type on.
     */
    fun set(text: Spannable, from: Int, to: Int) {
        var first = text.startOfParagraph(from)
        var last = text.endOfParagraph(to)
        // A span that also reaches into a neighbour is replaced there too.
        for (old in text.getSpans(first, last, ParagraphRhythm::class.java)) {
            first = minOf(first, text.startOfParagraph(text.getSpanStart(old)))
            last = maxOf(last, text.endOfParagraph(text.getSpanEnd(old)))
            text.removeSpan(old)
        }
        var start = first
        do {
            val end = text.endOfParagraph(start)
            text.setSpan(ParagraphRhythm(), start, end, Spanned.SPAN_INCLUSIVE_INCLUSIVE)
            val more = end > start && (end < last || end == text.length && text.last() == '\n')
            start = end
        } while (more)
    }

    private fun CharSequence.startOfParagraph(at: Int) = lastIndexOf('\n', at - 1) + 1

    private fun CharSequence.endOfParagraph(at: Int) = indexOf('\n', at).let { if (it < 0) length else it + 1 }

    inner class ParagraphRhythm : LineHeightSpan, UpdateLayout {
        override fun chooseHeight(
            text: CharSequence, start: Int, end: Int, spanstartv: Int, lineHeight: Int, fm: Paint.FontMetricsInt,
        ) {
            fm.descent = lineDescent.toInt()
            fm.ascent = -ascentOf(text, start)
            fm.top = fm.ascent
            fm.bottom = fm.descent
        }
    }
}

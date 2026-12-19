// Copyright (c) 2026 Rıdvan. MIT License.
package com.runeboard.keyboard.ui

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Rect
import android.graphics.Shader
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.media.AudioManager
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.os.SystemClock
import android.text.TextUtils
import android.widget.ImageView
import android.widget.ScrollView
import android.widget.TextView
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.DecelerateInterpolator
import android.widget.AbsListView
import android.widget.BaseAdapter
import android.widget.FrameLayout
import android.widget.GridView
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import com.runeboard.keyboard.R
import com.runeboard.keyboard.core.*
import com.runeboard.keyboard.engine.*
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.hypot

/** What the keyboard needs from whoever owns it (the IME, or the settings preview). */
interface KeyboardHost {
    fun type(text: String)
    fun backspace()
    fun enter()
    fun chooseKeyboard()
    fun openSettings()
    fun clips(): List<String> = emptyList()
    fun clearClips() {}
    /** Text before the cursor, used to suggest and correct; "" when unknown. */
    fun textBeforeCursor(max: Int): String = ""
    /** Removes [deleteBefore] characters and commits [text] in their place. */
    fun replaceChars(deleteBefore: Int, text: String) {}
    /** Off in password fields and in the settings preview, where nothing may be learned. */
    val learningAllowed: Boolean get() = true
    /** Glide typing is off in the settings preview, where a drag should scroll instead. */
    val swipeAllowed: Boolean get() = true
    /** Inserts a bundled GIF/sticker, or copies it to the clipboard if the editor can't. */
    fun commitMedia(asset: String, mimeType: String): Boolean = false
}

@SuppressLint("ViewConstructor")
class KeyboardView(context: Context, private val host: KeyboardHost) : LinearLayout(context) {

    private companion object {
        const val CLIPBOARD = -2
        const val LAYOUT = -3
        const val GIF = -4
        const val STICKER = -5
        /** How long the menu waits after the last key before it takes the bar back. */
        const val MENU_AFTER_TYPING_MS = 1800L
    }

    private val prefs = Prefs(context)
    private val palette = Palette.of(context, prefs.theme)
    private val density = resources.displayMetrics.density
    private val shift = ShiftState()
    private val engine = TypingEngine(context, prefs)
    private var suggestionStrip: SuggestionStrip? = null
    private var toolbarRow: LinearLayout? = null
    private var showingSuggestions = false
    private var menuRunnable: Runnable? = null
    private var suggestionRequest = 0

    private var page = Page.LETTERS
    private var kind = FieldKind.TEXT
    private var enterLabel = "⏎"
    /** -1 = keyboard; otherwise the emoji tab, where categories.size is ASCII. */
    private var panelTab = -1
    private var asciiGroup = 0
    private val recentTab = EmojiData.categories.size + 1
    /** The emoji whose skin tones are on offer, if any. */
    private var toneFor: String? = null
    /** In-panel search: typed query and the host whose results are replaced live. */
    private var searchOpen = false
    private var searchQuery = ""
    private var searchResultsHost: FrameLayout? = null
    private var searchFieldView: TextView? = null
    private var searchClearButton: RuneKeyView? = null
    private var gifCategory = 0
    private var stickerCategory = 0
    private val supportedEmoji: List<String> by lazy {
        val paint = Paint()
        EmojiData.allItems.filter { paint.hasGlyph(EmojiData.withTone(it, 0)) }.distinct()
    }

    /** A letter key, its tap label, and the label on the board's shift layer. */
    private class LetterKey(val view: RuneKeyView, val base: String, val shifted: String?)

    private val letterKeys = mutableListOf<LetterKey>()
    private val locale = Locale.forLanguageTag(Languages.of(prefs.language).locale)
    private var shiftKey: RuneKeyView? = null

    // Hangul jamo are committed as a run, then recomposed whenever another jamo arrives.
    // Keeping the run lets a final consonant move into the next syllable (가나, 달가).
    private val hangulInput = StringBuilder()
    private var hangulOutput = ""

    // Glide typing: the raw finger trail for drawing, and the key letters it crossed.
    private var swipeTracking = false
    private var swipeActive = false
    private var swipeStartX = 0f
    private var swipeStartY = 0f
    private val swipePoints = ArrayList<FloatArray>()
    private val swipeLetters = ArrayList<String>()
    private var lastSwipeLetter: String? = null
    private val swipeSpots = ArrayList<Pair<RectF, String>>()
    private var swipeSpotsValid = false
    private val swipeTrail = Path()
    private val swipePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private var swipeRequest = 0

    private val face = keyTypeface(prefs.bold)

    /** One pop-up letter; [progress] runs from 0 (inside the key) to 1 (fully risen). */
    private class Popup(val key: RuneKeyView, var label: String) {
        var progress = 0f
        var animator: ValueAnimator? = null
        var leave: Runnable? = null
        val shownAt = SystemClock.uptimeMillis()
    }

    /** Several can be on screen, so a quick next key does not cut the last one off. */
    private val popups = mutableListOf<Popup>()
    private val bubble = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bubbleBox = RectF()
    private val corners = Path()

    init {
        orientation = VERTICAL
        layoutDirection = LAYOUT_DIRECTION_LTR
        isMotionEventSplittingEnabled = true
        background = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(palette.backgroundTop, palette.backgroundBottom),
        )
        val side = dp(3)
        setPadding(side, dp(6), side, dp(intArrayOf(8, 24, 40)[prefs.bottomGap.coerceIn(0, 2)]))
        setWillNotDraw(false)
        render()
        engine.preload()
    }

    private val backdrop = Backdrop.load(context, prefs.background, prefs.blur, palette.night)
    private val picture = Paint(Paint.FILTER_BITMAP_FLAG)
    private val target = RectF()

    /** The blurred picture, centre-cropped, with a tint so the letters stay readable. */
    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val image = backdrop ?: return
        val scale = maxOf(width.toFloat() / image.width, height.toFloat() / image.height)
        val w = image.width * scale
        val h = image.height * scale
        target.set((width - w) / 2, (height - h) / 2, (width + w) / 2, (height + h) / 2)
        canvas.drawBitmap(image, null, target, picture)
        canvas.drawColor(palette.backgroundTop and 0x00FFFFFF or (0x59 shl 24))
    }

    /** Rounds the two top corners of the whole keyboard. */
    override fun draw(canvas: Canvas) {
        // Rounded tile corners echo the squares of the Runeboard mark.
        val r = 22 * density
        corners.reset()
        corners.addRoundRect(
            0f, 0f, width.toFloat(), height.toFloat(),
            floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f), Path.Direction.CW,
        )
        val save = canvas.save()
        canvas.clipPath(corners)
        super.draw(canvas)
        canvas.restoreToCount(save)
    }

    /** The enlarged letters that rise above pressed keys, then the glide trail on top. */
    override fun dispatchDraw(canvas: Canvas) {
        super.dispatchDraw(canvas)
        drawSwipeTrail(canvas)
        for (popup in popups) drawPopup(canvas, popup)
    }

    private fun drawPopup(canvas: Canvas, popup: Popup) {
        val key = popup.key
        val p = popup.progress
        if (p <= 0f) return
        val line = key.parent as? View ?: return
        val centre = line.left + key.left + key.width / 2f
        val bottom = (line.top + key.top).toFloat() + 6 * density
        val w = key.width * 1.35f
        val left = (centre - w / 2).coerceIn(2 * density, maxOf(2 * density, width - w - 2 * density))
        bubbleBox.set(left, maxOf(0f, bottom - key.height), left + w, bottom)
        // Rise and grow out of the key; the same path in reverse on the way out.
        val layer = canvas.saveLayerAlpha(0f, 0f, width.toFloat(), height.toFloat(), (p * 255).toInt().coerceIn(0, 255))
        canvas.translate(0f, (1 - p) * key.height * 0.55f)
        val scale = 0.72f + 0.28f * p
        canvas.scale(scale, scale, bubbleBox.centerX(), bubbleBox.bottom)
        val radius = keyRadius(prefs.shape, bubbleBox.width(), bubbleBox.height(), density)
        // Mostly clear glass: a soft body, a bright rim and a glint near the top.
        val base = palette.backgroundTop and 0x00FFFFFF
        bubble.style = Paint.Style.FILL
        bubble.shader = LinearGradient(
            0f, bubbleBox.top, 0f, bubbleBox.bottom,
            intArrayOf(base or (0xE6 shl 24), base or (0xA6 shl 24), base or (0xCC shl 24)),
            floatArrayOf(0f, 0.6f, 1f), Shader.TileMode.CLAMP,
        )
        canvas.drawRoundRect(bubbleBox, radius, radius, bubble)
        bubble.shader = LinearGradient(
            0f, bubbleBox.top, 0f, bubbleBox.bottom,
            intArrayOf(0x40FFFFFF, 0x08FFFFFF, 0x24FFFFFF), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP,
        )
        canvas.drawRoundRect(bubbleBox, radius, radius, bubble)
        bubble.style = Paint.Style.STROKE
        bubble.strokeWidth = 1.6f * density
        bubble.shader = LinearGradient(
            bubbleBox.left, bubbleBox.top, bubbleBox.right, bubbleBox.bottom,
            intArrayOf(0x99FFFFFF.toInt(), 0x30FFFFFF, 0x66FFFFFF), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP,
        )
        canvas.drawRoundRect(bubbleBox, radius, radius, bubble)
        bubble.shader = null
        bubble.style = Paint.Style.FILL
        bubble.color = palette.text
        bubble.typeface = face
        bubble.textSize = 32 * density
        bubble.textAlign = Paint.Align.CENTER
        canvas.drawText(popup.label, bubbleBox.centerX(), bubbleBox.centerY() - (bubble.ascent() + bubble.descent()) / 2, bubble)
        canvas.restoreToCount(layer)
    }

    private fun preview(key: RuneKeyView, down: Boolean) {
        if (down) {
            popups.filter { it.key === key }.forEach(::drop)
            val popup = Popup(key, key.label)
            popups += popup
            move(popup, 1f, 70)
        } else {
            val popup = popups.lastOrNull { it.key === key && it.leave == null } ?: return
            // Even a very quick tap finishes rising before it starts to leave.
            val wait = maxOf(0L, 60 - (SystemClock.uptimeMillis() - popup.shownAt))
            popup.leave = Runnable { move(popup, 0f, 105) }.also { postDelayed(it, wait) }
        }
    }

    /** Shows the accented letter in the pop-up once a hold has produced it. */
    private fun showAlternate(key: RuneKeyView, text: String) {
        // Make sure a pop-up exists, is fully shown and is not on its way out.
        var popup = popups.lastOrNull { it.key === key }
        if (popup == null) {
            popup = Popup(key, text)
            popups += popup
        }
        popup.leave?.let(::removeCallbacks)
        popup.leave = null
        popup.animator?.cancel()
        popup.label = text
        popup.progress = 1f
        invalidate()
    }

    private fun move(popup: Popup, target: Float, millis: Long) {
        popup.animator?.cancel()
        popup.animator = ValueAnimator.ofFloat(popup.progress, target).apply {
            duration = millis
            interpolator = if (target > 0f) DecelerateInterpolator(1.6f) else AccelerateDecelerateInterpolator()
            addUpdateListener {
                popup.progress = it.animatedValue as Float
                if (target == 0f && it.animatedFraction >= 1f) popups.remove(popup)
                invalidate()
            }
            start()
        }
    }

    private fun drop(popup: Popup) {
        popup.leave?.let(::removeCallbacks)
        popup.animator?.cancel()
        popups.remove(popup)
        invalidate()
    }

    /**
     * Glide typing is available only in ordinary text fields. Password, email and URI
     * fields never use dictionary or learned personal words.
     */
    private fun swipeReady() =
        prefs.swipe && host.swipeAllowed && page == Page.LETTERS && panelTab == -1 &&
            kind == FieldKind.TEXT && Languages.of(prefs.language).glide

    private fun buildSwipeSpots() {
        swipeSpots.clear()
        for (entry in letterKeys) {
            val box = Rect(0, 0, entry.view.width, entry.view.height)
            offsetDescendantRectToMyCoords(entry.view, box)
            swipeSpots += RectF(box) to entry.base
        }
        swipeSpotsValid = true
    }

    /** The base letter under a point, ignoring the special keys around the letter rows. */
    private fun letterAt(x: Float, y: Float): String? {
        if (!swipeSpotsValid) buildSwipeSpots()
        for ((box, label) in swipeSpots) if (box.contains(x, y)) return label
        return null
    }

    private fun beginSwipe(x: Float, y: Float) {
        swipePoints.clear()
        swipeLetters.clear()
        lastSwipeLetter = null
        addSwipePoint(x, y)
    }

    private fun cancelSwipe() {
        swipeTracking = false
        swipeActive = false
        swipePoints.clear()
        swipeLetters.clear()
        lastSwipeLetter = null
        invalidate()
    }

    /**
     * Trail points for drawing, plus a dense walk along each segment so a fast glide does
     * not jump over a narrow key and lose one of the word's letters.
     */
    private fun addSwipePoint(x: Float, y: Float) {
        val last = swipePoints.lastOrNull()
        if (last == null) {
            swipePoints += floatArrayOf(x, y)
            trackLetter(x, y)
            return
        }
        val dx = x - last[0]
        val dy = y - last[1]
        val distance = hypot(dx, dy)
        if (distance < 1f) return
        swipePoints += floatArrayOf(x, y)
        val step = (6 * density).coerceAtLeast(1f)
        val steps = ceil(distance / step).toInt().coerceIn(1, 64)
        for (i in 1..steps) {
            val t = i.toFloat() / steps
            trackLetter(last[0] + dx * t, last[1] + dy * t)
        }
    }

    private fun trackLetter(x: Float, y: Float) {
        val label = letterAt(x, y) ?: return
        // Staying inside one key, or trembling across its edge, is not a new letter.
        if (label == lastSwipeLetter) return
        swipeLetters += label.lowercase(locale)
        lastSwipeLetter = label
    }

    private fun buildSwipePath() {
        swipeTrail.reset()
        val points = swipePoints
        if (points.size < 2) return
        swipeTrail.moveTo(points[0][0], points[0][1])
        if (points.size == 2) {
            swipeTrail.lineTo(points[1][0], points[1][1])
            return
        }
        for (i in 1 until points.size - 1) {
            val x = points[i][0]
            val y = points[i][1]
            val nextX = (x + points[i + 1][0]) / 2f
            val nextY = (y + points[i + 1][1]) / 2f
            swipeTrail.quadTo(x, y, nextX, nextY)
        }
        swipeTrail.lineTo(points.last()[0], points.last()[1])
    }

    private fun drawSwipeTrail(canvas: Canvas) {
        if (swipePoints.size < 2) return
        buildSwipePath()
        val accent = palette.accent and 0x00FFFFFF
        swipePaint.color = accent or (0x4D shl 24)
        swipePaint.strokeWidth = 9 * density
        canvas.drawPath(swipeTrail, swipePaint)
        swipePaint.color = accent or (0xE6 shl 24)
        swipePaint.strokeWidth = 3.5f * density
        canvas.drawPath(swipeTrail, swipePaint)
        val end = swipePoints.last()
        swipePaint.style = Paint.Style.FILL
        canvas.drawCircle(end[0], end[1], 4.5f * density, swipePaint)
        swipePaint.style = Paint.Style.STROKE
    }

    /** Text input: Hangul and the Japanese sound marks get a small composing step. */
    private fun typeCharacter(key: Key) {
        val language = Languages.of(prefs.language)
        val shifted = shift.isUpper && key.shifted != null
        val label = if (shifted) key.shifted!! else key.label
        when {
            language.script == Script.HANGUL && label.length == 1 && Hangul.isJamo(label[0]) ->
                typeHangul(label[0])
            language.script == Script.KANA && (label == "゛" || label == "゜") ->
                typeKanaMark(label)
            else -> {
                finishHangul()
                val letter = label.isNotEmpty() && label.all { it.isLetter() }
                val text = if (!shifted && letter && shift.isUpper) label.uppercase(locale) else label
                host.type(text)
                if (shift.isUpper) { shift.consume(); refreshShift() }
                post { refreshSuggestions(true) }
            }
        }
    }

    private fun typeHangul(jamo: Char) {
        hangulInput.append(jamo)
        val output = Hangul.compose(hangulInput)
        if (output != hangulOutput) {
            host.replaceChars(hangulOutput.length, output)
            hangulOutput = output
        }
        if (shift.isUpper) {
            shift.consume()
            refreshShift()
        }
        post { refreshSuggestions(true) }
    }

    /** Ends the current Hangul run without deleting what is already on screen. */
    private fun finishHangul() {
        hangulInput.clear()
        hangulOutput = ""
    }

    /** か + ゛ -> が, は + ゜ -> ぱ, and the katakana equivalents. */
    private fun typeKanaMark(mark: String) {
        finishHangul()
        val before = host.textBeforeCursor(2)
        val previous = before.lastOrNull()
        val combined = previous?.let { Kana.combine(it, mark[0]) }
        if (combined != null) host.replaceChars(1, combined.toString()) else host.type(mark)
        shift.consume()
        refreshShift()
        post { refreshSuggestions(true) }
    }

    private fun insertSwipeWord(word: String) {
        finishHangul()
        val sample = when (shift.value) {
            Shift.LOCKED -> "AB"
            Shift.ONCE -> "A"
            else -> ""
        }
        val cased = applyCase(sample, word, locale)
        val before = host.textBeforeCursor(96)
        val previous = WordContext.previousWord(before)
        host.type("$cased ")
        if (host.learningAllowed && kind == FieldKind.TEXT) engine.learn(cased, previous)
        shift.consume()
        refreshShift()
        if (prefs.sound) playKeySound(context, AudioManager.FX_KEYPRESS_SPACEBAR)
        post { refreshSuggestions(true) }
    }

    private fun finishSwipe() {
        // Keys are appended in the order the finger crosses them. A glide from the first
        // letter of an RTL word to the last already crosses the word in reading order,
        // even though the mirrored rows place the first letter on the right.
        val pattern = swipeLetters.joinToString("")
        cancelSwipe()
        if (pattern.isEmpty()) return
        // A drag that never left its first key is still a tap on that letter.
        if (pattern.length == 1) {
            typeCharacter(Key(Code.TEXT, pattern))
            return
        }
        if (!swipeReady()) return
        val id = ++swipeRequest
        engine.swipe(pattern) { words ->
            if (id != swipeRequest || !swipeReady()) return@swipe
            words.firstOrNull()?.let(::insertSwipeWord)
        }
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        if (!swipeReady()) {
            if (swipeTracking) cancelSwipe()
            return false
        }
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                swipeSpotsValid = false
                if (ev.pointerCount != 1 || letterAt(ev.x, ev.y) == null) {
                    cancelSwipe()
                    return false
                }
                swipeTracking = true
                swipeActive = false
                swipeStartX = ev.x
                swipeStartY = ev.y
                // Starting a new glide drops any word lookup still in flight.
                swipeRequest++
                beginSwipe(ev.x, ev.y)
                return false
            }
            MotionEvent.ACTION_MOVE -> {
                if (!swipeTracking) return false
                if (!swipeActive) {
                    val dx = ev.x - swipeStartX
                    val dy = ev.y - swipeStartY
                    val slop = ViewConfiguration.get(context).scaledTouchSlop * 1.2f
                    if (dx * dx + dy * dy > slop * slop) {
                        swipeActive = true
                        addSwipePoint(ev.x, ev.y)
                        invalidate()
                        return true
                    }
                }
                return swipeActive
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                // A plain tap is left to the key, which types it on lift.
                if (!swipeActive) cancelSwipe()
                return swipeActive
            }
        }
        return swipeActive
    }

    override fun onTouchEvent(ev: MotionEvent): Boolean {
        if (!swipeActive) return super.onTouchEvent(ev)
        when (ev.actionMasked) {
            MotionEvent.ACTION_MOVE -> {
                addSwipePoint(ev.x, ev.y)
                invalidate()
            }
            MotionEvent.ACTION_UP -> {
                addSwipePoint(ev.x, ev.y)
                finishSwipe()
            }
            MotionEvent.ACTION_CANCEL -> cancelSwipe()
            MotionEvent.ACTION_POINTER_DOWN -> cancelSwipe()
        }
        return true
    }

    /** Resets to the right page for a newly focused field. */
    fun configure(kind: FieldKind, enterLabel: String) {
        this.kind = kind
        this.enterLabel = enterLabel
        page = if (kind == FieldKind.NUMBER) Page.NUMPAD else Page.LETTERS
        panelTab = -1
        toneFor = null
        searchOpen = false
        searchQuery = ""
        shift.reset()
        finishHangul()
        render()
    }

    fun autoShift(capitalise: Boolean) {
        // A board with a shift layer but no letter case (Devanagari, Thai, Hangul, kana)
        // must not start a field on that layer: shift there is a manual extra-letters key.
        shift.auto(capitalise && Languages.of(prefs.language).caseSensitive)
        refreshShift()
    }

    private fun dp(v: Int) = (v * density).toInt()

    private fun keyboardLayout() = prefs.layoutFor(prefs.language)

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        swipeSpotsValid = false
    }

    private fun rowHeight(): Int {
        val landscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        val base = if (landscape) intArrayOf(36, 40, 44) else intArrayOf(49, 55, 61)
        return dp(base[prefs.size.coerceIn(0, 2)])
    }

    private fun numberRowHeight() = if (prefs.numberRow) rowHeight() * 4 / 5 else 0

    private fun barHeight() =
        dp(if (resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE) 32 else 40)

    /** Height below the toolbar; every page and panel uses the same, so nothing jumps. */
    private fun bodyHeight() =
        rowHeight() * Layouts.letterRowCount(keyboardLayout()) + numberRowHeight()

    private fun render() {
        swipeRequest++
        cancelSwipe()
        swipeSpotsValid = false
        popups.toList().forEach(::drop)
        removeAllViews()
        letterKeys.clear()
        shiftKey = null
        suggestionStrip = null
        toolbarRow = null
        searchResultsHost = null
        searchFieldView = null
        searchClearButton = null
        renderSmartBar()
        when {
            panelTab == CLIPBOARD -> if (searchOpen) renderClipboardSearch() else renderClipboard()
            panelTab == LAYOUT -> renderLayoutPanel()
            panelTab == GIF -> renderMediaPanel(isGif = true)
            panelTab == STICKER -> renderMediaPanel(isGif = false)
            panelTab >= 0 -> renderPanel()
            else -> renderKeys()
        }
        if (suggestionStrip != null) post { refreshSuggestions() }
    }

    /** One bar above the keys: suggestions while typing, menu buttons when resting. */
    private fun renderSmartBar() {
        val bar = FrameLayout(context)
        val params = LayoutParams(LayoutParams.MATCH_PARENT, barHeight())
        params.setMargins(dp(2), 0, dp(2), dp(3))
        addView(bar, params)
        bar.background = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(palette.specialTop, palette.specialBottom),
        ).apply {
            cornerRadius = dp(intArrayOf(18, 12, 8)[prefs.shape.coerceIn(0, 2)]).toFloat()
            setStroke(dp(1), palette.border)
        }
        bar.clipToOutline = true
        val menu = buildToolbar()
        toolbarRow = menu
        bar.addView(menu, FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        if (prefs.suggestions && kind == FieldKind.TEXT && panelTab == -1) {
            val strip = SuggestionStrip(context, palette, face)
            strip.onPick = ::pickSuggestion
            suggestionStrip = strip
            bar.addView(strip, FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
            showMenuLayer(animated = false)
        }
    }

    /** A soft crossfade, never a hard swap: the bar keeps its size and shape either way. */
    private fun showMenuLayer(animated: Boolean) {
        menuRunnable?.let(::removeCallbacks)
        menuRunnable = null
        val strip = suggestionStrip ?: return
        val menu = toolbarRow ?: return
        showingSuggestions = false
        menu.animate().cancel()
        strip.animate().cancel()
        menu.visibility = VISIBLE
        if (animated) {
            menu.animate().alpha(1f).setDuration(200).setInterpolator(DecelerateInterpolator()).start()
            strip.animate().alpha(0f).setDuration(200).setInterpolator(AccelerateDecelerateInterpolator())
                .withEndAction { if (!showingSuggestions) strip.visibility = INVISIBLE }.start()
        } else {
            menu.alpha = 1f
            strip.alpha = 0f
            strip.visibility = INVISIBLE
        }
    }

    private fun showSuggestionLayer() {
        val strip = suggestionStrip ?: return
        val menu = toolbarRow ?: return
        menuRunnable?.let(::removeCallbacks)
        menuRunnable = Runnable { showMenuLayer(true) }.also { postDelayed(it, MENU_AFTER_TYPING_MS) }
        if (showingSuggestions) return
        showingSuggestions = true
        menu.animate().cancel()
        strip.animate().cancel()
        strip.visibility = VISIBLE
        menu.visibility = VISIBLE
        strip.animate().alpha(1f).setDuration(160).setInterpolator(DecelerateInterpolator()).start()
        menu.animate().alpha(0f).setDuration(160).setInterpolator(AccelerateDecelerateInterpolator())
            .withEndAction { if (showingSuggestions) menu.visibility = INVISIBLE }.start()
    }

    /** Re-reads the text around the cursor and asks the engine for new words. */
    fun refreshSuggestions(typing: Boolean = false) {
        val strip = suggestionStrip ?: return
        if (!prefs.suggestions || kind != FieldKind.TEXT) {
            strip.setItems(emptyList())
            return
        }
        if (typing) showSuggestionLayer()
        val before = host.textBeforeCursor(96)
        val typed = WordContext.currentWord(before)
        val previous = WordContext.previousWord(before)
        val id = ++suggestionRequest
        engine.suggest(typed, previous) { words ->
            if (id != suggestionRequest || suggestionStrip !== strip) return@suggest
            strip.setItems(words)
        }
    }

    private fun pickSuggestion(word: String) {
        finishHangul()
        val before = host.textBeforeCursor(96)
        val typed = WordContext.currentWord(before)
        val previous = WordContext.previousWord(before)
        // With nothing typed, Shift still decides the capitalisation of the inserted word.
        val sample = typed.ifEmpty {
            when (shift.value) {
                Shift.LOCKED -> "AB"
                Shift.ONCE -> "A"
                else -> ""
            }
        }
        val cased = applyCase(sample, word, locale)
        host.replaceChars(typed.length, "$cased ")
        if (host.learningAllowed && kind == FieldKind.TEXT) engine.learn(cased, previous)
        shift.consume()
        refreshShift()
        if (prefs.sound) playKeySound(context, AudioManager.FX_KEYPRESS_STANDARD)
        post { refreshSuggestions(true) }
    }

    /** Space also corrects the current word and turns two presses into a period. */
    private fun onSpace() {
        finishHangul()
        val before = host.textBeforeCursor(96)
        if (kind != FieldKind.PASSWORD) {
            val deletes = when {
                SmartEdit.doubleSpacePeriod(before) -> 2
                SmartEdit.singleSpacePeriod(before) -> 1
                else -> 0
            }
            if (deletes > 0) {
                // The space that ended the word is replaced, so this press adds the period.
                host.replaceChars(deletes, ". ")
                shift.auto(Languages.of(prefs.language).caseSensitive)
                refreshShift()
                post { refreshSuggestions(true) }
                return
            }
        }
        val typed = WordContext.currentWord(before)
        val previous = WordContext.previousWord(before)
        if (typed.isNotEmpty()) {
            val corrected = if (host.learningAllowed && kind == FieldKind.TEXT) engine.correctNow(typed) else null
            if (corrected != null) {
                val cased = applyCase(typed, corrected, locale)
                host.replaceChars(typed.length, "$cased ")
                if (host.learningAllowed && kind == FieldKind.TEXT) engine.learn(cased, previous)
                post { refreshSuggestions(true) }
                return
            }
            host.type(" ")
            if (host.learningAllowed && kind == FieldKind.TEXT) engine.learn(typed, previous)
        } else {
            host.type(" ")
        }
        post { refreshSuggestions(true) }
    }

    override fun onDetachedFromWindow() {
        suggestionRequest++
        swipeRequest++
        cancelSwipe()
        finishHangul()
        menuRunnable?.let(::removeCallbacks)
        engine.close()
        super.onDetachedFromWindow()
    }

    private fun row(height: Int) = LinearLayout(context).also {
        it.orientation = HORIZONTAL
        it.isMotionEventSplittingEnabled = true
        addView(it, LayoutParams(LayoutParams.MATCH_PARENT, height))
    }

    private fun pill(label: String, onPress: () -> Unit) = RuneKeyView(context, palette, prefs.haptics).also {
        it.label = label
        it.contentDescription = label
        it.onPress = onPress
        it.typeface = face
        it.shape = prefs.shape
        it.clear = prefs.clearKeys
        if (prefs.sound) it.sound = AudioManager.FX_KEYPRESS_STANDARD
    }

    private fun LinearLayout.place(view: View, weight: Float) =
        addView(view, LayoutParams(0, LayoutParams.MATCH_PARENT, weight))

    private fun buildToolbar(): LinearLayout {
        val bar = LinearLayout(context)
        bar.orientation = HORIZONTAL
        bar.isMotionEventSplittingEnabled = true
        fun item(name: String, icon: Int, selected: Boolean, action: () -> Unit) {
            val button = pill("", action)
            button.icon = icon
            button.flat = true
            button.underlined = selected
            button.contentDescription = name
            bar.place(button, 1f)
        }
        val ascii = EmojiData.categories.size
        item(context.getString(R.string.number_pad), R.drawable.ic_grid, panelTab == -1 && page == Page.NUMPAD) {
            panelTab = -1
            show(if (page == Page.NUMPAD) Page.LETTERS else Page.NUMPAD)
        }
        val inEmoji = panelTab in 0 until ascii || panelTab == recentTab
        item(context.getString(R.string.emoji), R.drawable.ic_emoji, inEmoji) {
            openPanel(if (inEmoji) -1 else firstEmojiTab())
        }
        item(context.getString(R.string.gif), R.drawable.ic_gif, panelTab == GIF) {
            openPanel(if (panelTab == GIF) -1 else GIF)
        }
        item(context.getString(R.string.stickers), R.drawable.ic_sticker, panelTab == STICKER) {
            openPanel(if (panelTab == STICKER) -1 else STICKER)
        }
        item(context.getString(R.string.ascii_emoticons), R.drawable.ic_ascii, panelTab == ascii) {
            openPanel(if (panelTab == ascii) -1 else ascii)
        }
        item(context.getString(R.string.clipboard), R.drawable.ic_clipboard, panelTab == CLIPBOARD) {
            openPanel(if (panelTab == CLIPBOARD) -1 else CLIPBOARD)
        }
        item(context.getString(R.string.keyboard_layout), R.drawable.ic_layout, panelTab == LAYOUT) {
            openPanel(if (panelTab == LAYOUT) -1 else LAYOUT)
        }
        item(context.getString(R.string.keyboard_settings), R.drawable.ic_settings, false) { host.openSettings() }
        return bar
    }

    private fun renderKeys() {
        val rows = Layouts.rows(
            page, kind, prefs.numberRow, keyboardLayout(), Languages.of(prefs.language),
        )
        val numbersOnTop = page == Page.LETTERS && prefs.numberRow
        rows.forEachIndexed { index, keys ->
            val height = if (numbersOnTop && index == 0) numberRowHeight() else rowHeight()
            val line = row(height)
            for (key in keys) {
                if (key.code == Code.GAP) line.place(View(context), key.weight) else line.place(keyView(key), key.weight)
            }
        }
        refreshShift()
    }

    private fun keyView(key: Key): RuneKeyView {
        val shown = when {
            key.code == Code.ENTER -> enterLabel
            shift.isUpper && key.shifted != null -> key.shifted!!
            else -> key.label
        }
        val view = pill(shown) {}
        view.special = key.code != Code.TEXT && key.code != Code.SPACE
        if (key.code != Code.TEXT) view.textSizeSp = 17f
        if (key.code == Code.SPACE) {
            view.textSizeSp = 14f
            view.label = Languages.of(prefs.language).native
        }
        view.icon = when (key.code) {
            Code.BACKSPACE -> R.drawable.ic_backspace
            Code.EMOJI -> R.drawable.ic_emoji
            Code.ENTER -> if (enterLabel == "⏎") R.drawable.ic_enter else 0
            else -> 0
        }
        view.contentDescription = when (key.code) {
            Code.SHIFT -> context.getString(R.string.shift)
            Code.BACKSPACE -> context.getString(R.string.backspace)
            Code.ENTER -> context.getString(R.string.enter)
            Code.EMOJI -> context.getString(R.string.emoji_hold)
            Code.SPACE -> context.getString(R.string.space)
            else -> shown
        }
        view.onPress = when (key.code) {
            Code.TEXT -> ({ typeCharacter(key) })
            Code.SPACE -> ({ onSpace() })
            Code.SHIFT -> ({ shift.tap(SystemClock.uptimeMillis()); refreshShift() })
            Code.BACKSPACE -> ({
                if (hangulInput.isNotEmpty()) {
                    hangulInput.deleteCharAt(hangulInput.length - 1)
                    val output = Hangul.compose(hangulInput)
                    host.replaceChars(hangulOutput.length, output)
                    hangulOutput = output
                } else {
                    host.backspace()
                }
                post { refreshSuggestions(true) }
            })
            Code.ENTER -> ({
                finishHangul()
                val before = host.textBeforeCursor(96)
                val typed = WordContext.currentWord(before)
                if (host.learningAllowed && kind == FieldKind.TEXT && typed.isNotEmpty()) {
                    engine.learn(typed, WordContext.previousWord(before))
                }
                host.enter()
                post { refreshSuggestions(true) }
            })
            Code.EMOJI -> ({ openPanel(firstEmojiTab()) })
            Code.TO_LETTERS -> ({ show(Page.LETTERS) })
            Code.TO_NUMBERS -> ({ show(Page.NUMBERS) })
            Code.TO_SYMBOLS -> ({ show(Page.SYMBOLS) })
            Code.GAP -> ({})
        }
        view.repeats = key.code == Code.BACKSPACE
        if (page == Page.LETTERS && key.label.isNotEmpty() && key.label.all { it.isDigit() }) view.textSizeSp = 22f
        if (key.code == Code.TEXT && kind != FieldKind.PASSWORD) view.onPreview = { down -> preview(view, down) }
        if (key.code == Code.ENTER && enterLabel != "⏎") view.textSizeSp = 13f
        if (prefs.sound) view.sound = when (key.code) {
            Code.BACKSPACE -> AudioManager.FX_KEYPRESS_DELETE
            Code.SPACE -> AudioManager.FX_KEYPRESS_SPACEBAR
            Code.ENTER -> AudioManager.FX_KEYPRESS_RETURN
            else -> AudioManager.FX_KEYPRESS_STANDARD
        }
        if (key.code == Code.EMOJI) view.onHold = { host.chooseKeyboard() }
        if (key.code == Code.SHIFT) shiftKey = view
        if (key.code == Code.ENTER && enterLabel != "⏎") view.accented = true
        val alternate = if (page == Page.LETTERS) Languages.of(prefs.language).hold[key.label] else null
        if (alternate != null) view.onHold = {
            finishHangul()
            val typed = if (shift.isUpper) alternate.uppercase(locale) else alternate
            showAlternate(view, typed)
            host.type(typed)
            shift.consume()
            refreshShift()
        }
        val letterKey = page == Page.LETTERS && key.code == Code.TEXT &&
            key.label.isNotEmpty() && key.label.all { it.isLetter() }
        if (letterKey) letterKeys += LetterKey(view, key.label, key.shifted)
        // Keys with a hold action must wait for the lift to tell a tap from a hold.
        // Letter keys also wait while glide typing is on, so a swipe can take over.
        view.immediate = view.onHold == null && when (key.code) {
            Code.SPACE, Code.BACKSPACE, Code.SHIFT -> true
            Code.TEXT -> !(letterKey && swipeReady())
            else -> false
        }
        return view
    }

    private fun refreshShift() {
        for (entry in letterKeys) {
            val label = when {
                shift.isUpper && entry.shifted != null -> entry.shifted
                shift.isUpper -> entry.base.uppercase(locale)
                else -> entry.base
            }
            entry.view.label = label
            entry.view.contentDescription = label
        }
        shiftKey?.let {
            it.icon = if (shift.value == Shift.LOCKED) R.drawable.ic_caps else R.drawable.ic_shift
            it.accented = shift.value != Shift.OFF
            it.contentDescription = when (shift.value) {
                Shift.OFF -> context.getString(R.string.shift_off)
                Shift.ONCE -> context.getString(R.string.shift_on)
                Shift.LOCKED -> context.getString(R.string.caps_lock)
            }
        }
    }

    /** The new emoticon list slides in from the side of the category that was chosen. */
    private fun slideInGrid(direction: Int) {
        for (i in 0 until childCount) {
            val view = getChildAt(i)
            if (view !is GridView) continue
            view.alpha = 0f
            view.translationX = direction * 36 * density
            view.animate().alpha(1f).translationX(0f).setDuration(220)
                .setInterpolator(DecelerateInterpolator(1.6f)).start()
        }
    }

    /** Fades in everything below the toolbar. */
    private fun fadeInBody() {
        for (i in 1 until childCount) getChildAt(i).apply {
            alpha = 0f
            animate().alpha(1f).setDuration(160).start()
        }
    }

    private fun show(next: Page) {
        page = next
        // Rebuild after the current touch event has finished with the old keys.
        post { render(); fadeInBody() }
    }

    private fun openPanel(tab: Int) {
        panelTab = tab
        toneFor = null
        searchOpen = false
        searchQuery = ""
        post { render(); fadeInBody() }
    }

    private fun tabHeight() = rowHeight() * 4 / 5

    private fun isEmojiPanel() = panelTab in 0 until EmojiData.categories.size || panelTab == recentTab

    private fun searchHintRes(): Int = when (panelTab) {
        GIF -> R.string.search_gifs
        STICKER -> R.string.search_stickers
        CLIPBOARD -> R.string.search_clipboard
        else -> R.string.search_emoji
    }

    /** Row height of the compact keyboard: leaves room for live results inside bodyHeight. */
    private fun compactRowHeight(): Int {
        val landscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        return maxOf(dp(if (landscape) 20 else 26), (rowHeight() * 0.58f).toInt())
    }

    /** The current language's board rows in reading order. */
    private fun compactRows(): List<List<String>> {
        val board = LayoutBoards.of(keyboardLayout())
        return if (Languages.of(prefs.language).rtl) board.rows.map { it.reversed() } else board.rows
    }

    private fun openSearch() {
        val searchable = isEmojiPanel() || panelTab == GIF || panelTab == STICKER || panelTab == CLIPBOARD
        if (!searchable || searchOpen) return
        searchOpen = true
        searchQuery = ""
        toneFor = null
        post { render(); fadeInBody() }
    }

    private fun closeSearch() {
        if (!searchOpen) return
        searchOpen = false
        searchQuery = ""
        toneFor = null
        post { render(); fadeInBody() }
    }

    private fun clearSearch() {
        if (searchQuery.isEmpty()) return
        searchQuery = ""
        syncSearch()
    }

    private fun appendSearch(text: String) {
        if (!searchOpen) return
        if (text == " " && (searchQuery.isEmpty() || searchQuery.endsWith(" "))) return
        if (searchQuery.length + text.length > 64) return
        searchQuery += text
        syncSearch()
    }

    private fun deleteSearch() {
        if (searchQuery.isEmpty()) return
        val cut = searchQuery.offsetByCodePoints(searchQuery.length, -1)
        searchQuery = searchQuery.substring(0, cut)
        syncSearch()
    }

    /** Refreshes only the field and live results so the compact keyboard stays in place. */
    private fun syncSearch() {
        val hint = context.getString(searchHintRes())
        searchFieldView?.let { field ->
            field.text = if (searchQuery.isEmpty()) hint else searchQuery
            field.setTextColor(if (searchQuery.isEmpty()) palette.muted else palette.text)
        }
        searchClearButton?.visibility = if (searchQuery.isEmpty()) View.INVISIBLE else View.VISIBLE
        if (toneFor == null) populateSearchResults()
    }

    /** A tappable search field at the top of every emoji, GIF, sticker and clipboard panel. */
    private fun addSearchRow(active: Boolean) {
        val height = tabHeight()
        val hint = context.getString(searchHintRes())
        val line = row(height)
        val lead = pill("") { if (active) closeSearch() else openSearch() }
        lead.icon = if (active) R.drawable.ic_back else R.drawable.ic_search
        lead.special = true
        lead.contentDescription = if (active) context.getString(R.string.close_search) else hint
        line.addView(lead, LayoutParams(dp(42), LayoutParams.MATCH_PARENT))
        val field = TextView(context)
        field.gravity = Gravity.CENTER_VERTICAL or Gravity.START
        field.typeface = face
        field.textSize = 15f
        field.maxLines = 1
        field.ellipsize = TextUtils.TruncateAt.END
        field.setPadding(dp(12), 0, dp(12), 0)
        field.textDirection = View.TEXT_DIRECTION_FIRST_STRONG
        field.background = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(palette.keyTop, palette.keyBottom),
        ).apply {
            cornerRadius = dp(intArrayOf(16, 10, 6)[prefs.shape.coerceIn(0, 2)]).toFloat()
            setStroke(dp(1), if (active) palette.accent else palette.border)
        }
        field.text = hint
        field.setTextColor(palette.muted)
        if (!active) field.setOnClickListener { openSearch() }
        line.addView(field, LayoutParams(0, LayoutParams.MATCH_PARENT, 1f).also {
            it.setMargins(dp(3), dp(2), dp(3), dp(2))
        })
        if (active) {
            searchFieldView = field
            field.text = if (searchQuery.isEmpty()) hint else searchQuery
            field.setTextColor(if (searchQuery.isEmpty()) palette.muted else palette.text)
            val clear = pill("") { clearSearch() }
            clear.icon = R.drawable.ic_close
            clear.special = true
            clear.contentDescription = context.getString(R.string.clear_search)
            clear.visibility = if (searchQuery.isEmpty()) View.INVISIBLE else View.VISIBLE
            searchClearButton = clear
            line.addView(clear, LayoutParams(dp(42), LayoutParams.MATCH_PARENT))
        }
    }

    /** Live results plus a compact keyboard made from the active language's own rows. */
    private fun renderSearchPanel() {
        val total = bodyHeight()
        val tabH = tabHeight()
        val toned = toneFor?.takeIf { isEmojiPanel() }
        if (toned != null) {
            val tones = row(tabH)
            renderTones(tones, toned)
        } else {
            addSearchRow(true)
        }
        val rows = compactRows()
        val keyH = compactRowHeight()
        val resultsH = total - tabH - rows.size * keyH
        val host = FrameLayout(context)
        searchResultsHost = host
        addView(host, LayoutParams(LayoutParams.MATCH_PARENT, resultsH))
        populateSearchResults()
        addCompactKeyboard(rows, keyH)
    }

    private fun addCompactKeyboard(rows: List<List<String>>, height: Int) {
        val landscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        val tight = height <= dp(28)
        rows.forEachIndexed { index, labels ->
            val line = row(height)
            for (label in labels) {
                if (label.isEmpty()) {
                    line.addView(View(context), LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))
                    continue
                }
                val key = pill(label) { appendSearch(label) }
                key.immediate = true
                key.insetX = 1.6f
                key.insetY = if (tight) 2.0f else 2.6f
                key.textSizeSp = when {
                    tight -> 13f
                    labels.size > 11 -> 13f
                    labels.size > 8 -> 15f
                    else -> 18f
                }
                line.place(key, 1f)
            }
            if (index == rows.lastIndex) {
                val space = pill(context.getString(R.string.space)) { appendSearch(" ") }
                space.immediate = true
                space.special = true
                space.insetX = 1.6f
                space.insetY = if (tight) 2.0f else 2.6f
                space.textSizeSp = when {
                    tight -> 9f
                    landscape -> 9f
                    else -> 10f
                }
                line.place(space, 1.35f)
                val delete = pill("") { deleteSearch() }
                delete.icon = R.drawable.ic_backspace
                delete.immediate = true
                delete.repeats = true
                delete.special = true
                delete.insetX = 1.6f
                delete.insetY = if (tight) 2.0f else 2.6f
                delete.contentDescription = context.getString(R.string.backspace)
                if (prefs.sound) delete.sound = AudioManager.FX_KEYPRESS_DELETE
                line.place(delete, 1.25f)
            }
        }
    }

    private fun populateSearchResults() {
        val container = searchResultsHost ?: return
        container.removeAllViews()
        val query = searchQuery
        when {
            panelTab == CLIPBOARD -> populateClipboardSearch(container, query)
            panelTab == GIF -> populateMediaSearch(container, GifData.all, R.string.no_gifs_found, query, isGif = true)
            panelTab == STICKER -> populateMediaSearch(container, StickerData.all, R.string.no_stickers_found, query, isGif = false)
            else -> {
                val keywords = EmojiKeywordStore.load(context, prefs.language)
                val results = EmojiSearch.filter(supportedEmoji, keywords, query)
                if (results.isEmpty()) {
                    container.addView(
                        messageView(context.getString(R.string.no_emoji_found)),
                        FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT),
                    )
                } else {
                    val landscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
                    val grid = GridView(context)
                    grid.numColumns = if (landscape) 14 else 8
                    grid.stretchMode = GridView.STRETCH_COLUMN_WIDTH
                    grid.selector = GradientDrawable()
                    grid.adapter = ItemsAdapter(results, ascii = false, cellHeight = dp(38), emojiTextSize = 22f)
                    if (toneFor != null) grid.setSelection(gridPosition)
                    container.addView(grid, FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
                }
            }
        }
    }

    private fun populateMediaSearch(
        container: FrameLayout,
        items: List<MediaItem>,
        emptyMessage: Int,
        query: String,
        isGif: Boolean,
    ) {
        val keywords = EmojiKeywordStore.load(context, prefs.language)
        val results = MediaSearch.filter(items, query, keywords)
        if (results.isEmpty()) {
            container.addView(
                messageView(context.getString(emptyMessage)),
                FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT),
            )
            return
        }
        val landscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        val grid = GridView(context)
        grid.numColumns = if (landscape) 10 else 6
        grid.stretchMode = GridView.STRETCH_COLUMN_WIDTH
        grid.selector = GradientDrawable()
        grid.adapter = MediaAdapter(results, isGif)
        container.addView(grid, FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }

    private fun populateClipboardSearch(container: FrameLayout, query: String) {
        val clips = host.clips()
        val filtered = TextSearch.filterTexts(clips, query)
        when {
            clips.isEmpty() -> container.addView(
                messageView(context.getString(R.string.clipboard_empty)),
                FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT),
            )
            filtered.isEmpty() -> container.addView(
                messageView(context.getString(R.string.clipboard_no_matches)),
                FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT),
            )
            else -> container.addView(
                clipboardList(filtered, null),
                FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT),
            )
        }
    }

    private fun messageView(value: String) = TextView(context).apply {
        text = value
        gravity = Gravity.CENTER
        typeface = face
        textSize = 15f
        setTextColor(palette.muted)
        setPadding(dp(16), dp(12), dp(16), dp(12))
    }

    private fun mediaCategoryTitle(key: String): String = context.getString(
        when (key) {
            "love" -> R.string.gif_cat_love
            "fun" -> R.string.gif_cat_fun
            "faces" -> R.string.sticker_cat_faces
            "cute" -> R.string.sticker_cat_cute
            "rune" -> R.string.sticker_cat_rune
            else -> R.string.gif_cat_reactions
        }
    )

    /** The arrangements available for the selected language, reachable from the bar itself. */
    private fun renderLayoutPanel() {
        val language = Languages.of(prefs.language)
        val current = prefs.layoutFor(language.code)
        val height = bodyHeight() / maxOf(language.layouts.size, 3)
        language.layouts.forEach { layout ->
            val line = row(height)
            val choice = pill(layout.label) {
                prefs.setLayout(language.code, layout)
                openPanel(-1)
            }
            choice.special = true
            choice.accented = layout == current
            choice.textSizeSp = if (language.layouts.size > 3) 16f else 20f
            choice.contentDescription =
                "${layout.label} layout" + if (layout == current) ", selected" else ""
            line.place(choice, 1f)
        }
    }

    private fun renderPanel() {
        val isAscii = panelTab == EmojiData.categories.size
        if (searchOpen && !isAscii) {
            renderSearchPanel()
            return
        }
        if (isAscii) searchOpen = false
        val total = bodyHeight()
        val tabH = tabHeight()
        val items = if (isAscii) EmojiData.asciiGroups[asciiGroup].items else if (panelTab == recentTab) EmojiUsage(prefs.emojiUsage).items
            else supported(panelTab)
        val searchH = if (isAscii) 0 else tabH
        if (searchH > 0) addSearchRow(false)

        val tabs = row(tabH)
        val toned = toneFor
        if (toned != null) renderTones(tabs, toned) else {
            val recent = pill("") { openPanel(recentTab) }
            recent.icon = R.drawable.ic_tab_recent
            recent.contentDescription = context.getString(R.string.recently_used)
            recent.special = true
            recent.accented = panelTab == recentTab
            recent.textSizeSp = 16f
            tabs.place(recent, 1f)
            EmojiData.categories.forEachIndexed { index, category ->
                val tab = pill("") { openPanel(index) }
                tab.icon = tabIcons[index]
                tab.contentDescription = category.name
                tab.special = true
                tab.accented = index == panelTab
                tab.textSizeSp = 16f
                tabs.place(tab, 1f)
            }
            val asciiTab = pill(":-)") { openPanel(EmojiData.categories.size) }
            asciiTab.contentDescription = context.getString(R.string.ascii_emoticons)
            asciiTab.special = true
            asciiTab.accented = isAscii
            asciiTab.textSizeSp = 14f
            tabs.place(asciiTab, 1.3f)
        }

        val chipHeight = if (isAscii) tabH * 4 / 5 else 0
        if (isAscii) renderAsciiGroups(chipHeight)

        val grid = GridView(context)
        val landscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        grid.numColumns = if (isAscii) { if (landscape) 4 else 2 } else { if (landscape) 14 else 8 }
        grid.stretchMode = GridView.STRETCH_COLUMN_WIDTH
        grid.selector = GradientDrawable()
        grid.adapter = ItemsAdapter(items, isAscii)
        grid.setSelection(if (toned != null) gridPosition else 0)
        addView(grid, LayoutParams(LayoutParams.MATCH_PARENT, total - searchH - tabH * 2 - chipHeight))
        addPanelControls(tabH)
    }

    /** Shared bottom row for the emoji, GIF and sticker panels. */
    private fun addPanelControls(height: Int) {
        val controls = row(height)
        controls.gravity = Gravity.CENTER
        val abc = pill("ABC") { openPanel(-1) }
        val space = pill(context.getString(R.string.space)) { host.type(" ") }
        val delete = pill("⌫") { host.backspace() }
        delete.contentDescription = context.getString(R.string.backspace)
        delete.repeats = true
        val enter = pill(enterLabel) { host.enter() }
        enter.contentDescription = context.getString(R.string.enter)
        enter.special = true
        abc.special = true
        delete.special = true
        listOf(abc, space, delete, enter).forEach { it.textSizeSp = 16f }
        delete.icon = R.drawable.ic_backspace
        if (enterLabel != "⏎") enter.textSizeSp = 13f
        if (enterLabel == "⏎") enter.icon = R.drawable.ic_enter
        controls.place(abc, 1.5f)
        controls.place(space, 4f)
        controls.place(delete, 1.5f)
        controls.place(enter, 1.7f)
    }

    private fun renderMediaPanel(isGif: Boolean) {
        if (searchOpen) {
            renderSearchPanel()
            return
        }
        val total = bodyHeight()
        val tabH = tabHeight()
        addSearchRow(false)
        val categories = if (isGif) GifData.categories else StickerData.categories
        val selected = (if (isGif) gifCategory else stickerCategory).coerceIn(0, categories.lastIndex)
        val tabs = row(tabH)
        categories.forEachIndexed { index, category ->
            val title = mediaCategoryTitle(category.key)
            val tab = pill(title) {
                if (isGif) gifCategory = index else stickerCategory = index
                post { render(); slideInGrid(if (index > selected) 1 else -1) }
            }
            tab.special = true
            tab.accented = index == selected
            tab.textSizeSp = 14f
            tab.contentDescription = title
            tabs.place(tab, 1f)
        }
        val grid = GridView(context)
        val landscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        grid.numColumns = if (landscape) 10 else 6
        grid.stretchMode = GridView.STRETCH_COLUMN_WIDTH
        grid.selector = GradientDrawable()
        grid.adapter = MediaAdapter(categories[selected].items, isGif)
        addView(grid, LayoutParams(LayoutParams.MATCH_PARENT, total - tabH * 3))
        addPanelControls(tabH)
    }

    private var gridPosition = 0

    /** In the order of the groups in emoji.txt. */
    private val tabIcons = intArrayOf(
        R.drawable.ic_emoji, R.drawable.ic_tab_people, R.drawable.ic_tab_nature, R.drawable.ic_tab_food,
        R.drawable.ic_tab_travel, R.drawable.ic_tab_activity, R.drawable.ic_tab_objects,
        R.drawable.ic_tab_symbols, R.drawable.ic_tab_flags,
    )

    private fun firstEmojiTab() = if (prefs.emojiUsage.isEmpty()) 0 else recentTab

    /** Not recorded while a password field has focus. */
    private fun remember(emoji: String) {
        if (kind == FieldKind.PASSWORD) return
        val usage = EmojiUsage(prefs.emojiUsage)
        usage.record(emoji)
        prefs.emojiUsage = usage.save()
    }

    /** Only what this phone's emoji font can draw. */
    private fun supported(category: Int): List<String> {
        val paint = Paint()
        return EmojiData.categories[category].items.filter { paint.hasGlyph(EmojiData.withTone(it, 0)) }
    }

    private fun renderTones(bar: LinearLayout, item: String) {
        for (tone in 0..EmojiData.tones.size) {
            val value = EmojiData.withTone(item, tone)
            val choice = pill(value) {
                prefs.setTone(item, tone)
                host.type(value)
                remember(value)
                toneFor = null
                post { render() }
            }
            choice.textSizeSp = 22f
            choice.special = true
            bar.place(choice, 1f)
        }
    }

    private fun renderAsciiGroups(height: Int) {
        val chips = LinearLayout(context)
        EmojiData.asciiGroups.forEachIndexed { index, group ->
            val chip = pill(group.name) {
                if (index != asciiGroup) {
                    val direction = if (index > asciiGroup) 1 else -1
                    asciiGroup = index
                    post { render(); slideInGrid(direction) }
                }
            }
            chip.special = true
            chip.accented = index == asciiGroup
            chip.textSizeSp = 13f
            chips.addView(chip, LayoutParams(dp(78), height))
        }
        val scroller = HorizontalScrollView(context)
        scroller.isHorizontalScrollBarEnabled = false
        scroller.addView(chips)
        addView(scroller, LayoutParams(LayoutParams.MATCH_PARENT, height))
        scroller.post { scroller.scrollTo((asciiGroup - 1) * dp(78), 0) }
    }

    fun refreshClipboard() {
        if (panelTab != CLIPBOARD) return
        post { if (searchOpen) syncSearch() else render() }
    }

    private fun renderClipboard() {
        val total = bodyHeight()
        val controlHeight = tabHeight()
        addSearchRow(false)
        val listHeight = total - controlHeight * 2
        val clips = host.clips()
        val empty = if (clips.isEmpty()) context.getString(R.string.clipboard_empty) else null
        addView(clipboardList(clips, empty), LayoutParams(LayoutParams.MATCH_PARENT, listHeight))

        val controls = row(controlHeight)
        val abc = pill("ABC") { openPanel(-1) }
        val delete = pill("⌫") { host.backspace() }
        delete.icon = R.drawable.ic_backspace
        delete.contentDescription = context.getString(R.string.backspace)
        delete.repeats = true
        val clear = pill(context.getString(R.string.clear)) {
            host.clearClips()
            post { render() }
        }
        listOf(abc, delete, clear).forEach { it.special = true; it.textSizeSp = 15f }
        controls.place(abc, 1f)
        controls.place(clear, 2f)
        controls.place(delete, 1f)
    }

    private fun renderClipboardSearch() {
        val total = bodyHeight()
        val tabH = tabHeight()
        addSearchRow(true)
        val rows = compactRows()
        val keyH = compactRowHeight()
        val resultsH = total - tabH - rows.size * keyH
        val container = FrameLayout(context)
        searchResultsHost = container
        addView(container, LayoutParams(LayoutParams.MATCH_PARENT, resultsH))
        populateSearchResults()
        addCompactKeyboard(rows, keyH)
    }

    private fun clipboardList(clips: List<String>, emptyText: String?): ScrollView {
        val list = LinearLayout(context)
        list.orientation = VERTICAL
        fun entry(value: String, action: (() -> Unit)?) {
            val cell = TextView(context)
            cell.text = value.take(200)
            cell.maxLines = 2
            cell.ellipsize = TextUtils.TruncateAt.END
            cell.typeface = face
            cell.textSize = 15f
            cell.gravity = Gravity.CENTER_VERTICAL
            cell.minHeight = dp(46)
            cell.setTextColor(palette.text)
            cell.setPadding(dp(16), dp(8), dp(16), dp(8))
            if (action != null) {
                cell.background = GradientDrawable(
                    GradientDrawable.Orientation.TOP_BOTTOM,
                    intArrayOf(palette.keyTop, palette.keyBottom),
                ).apply { cornerRadius = dp(12).toFloat(); setStroke(dp(1), palette.border) }
                cell.setOnClickListener { action() }
            }
            val params = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
            params.setMargins(dp(4), dp(3), dp(4), dp(3))
            list.addView(cell, params)
        }
        if (clips.isEmpty() && emptyText != null) entry(emptyText, null)
        for (clip in clips) entry(clip) { host.type(clip) }
        val scroller = ScrollView(context)
        scroller.addView(list)
        return scroller
    }

    private fun mediaCellBackground() = InsetDrawable(
        GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(palette.keyTop, palette.keyBottom),
        ).apply {
            cornerRadius = dp(12).toFloat()
            setStroke(dp(1), palette.border)
        },
        dp(3),
    )

    private fun chooseMedia(item: MediaItem) {
        if (prefs.sound) playKeySound(context, AudioManager.FX_KEYPRESS_STANDARD)
        host.commitMedia(item.asset, item.mime)
    }

    private inner class MediaAdapter(val items: List<MediaItem>, val isGif: Boolean) : BaseAdapter() {
        override fun getCount() = items.size
        override fun getItem(position: Int) = items[position]
        override fun getItemId(position: Int) = position.toLong()

        // GridView measures its first cell before layout and flags its LayoutParams with
        // forceAdd so the cell is attached on layout. Rebinding must keep that same
        // LayoutParams object, or the cell is recycled without ever being attached and
        // its clicks are lost.
        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val item = items[position]
            val view: View = if (isGif) {
                val gif = convertView as? GifView ?: GifView(context).apply {
                    setPadding(dp(7), dp(7), dp(7), dp(7))
                    background = mediaCellBackground()
                    layoutParams = AbsListView.LayoutParams(LayoutParams.MATCH_PARENT, dp(56))
                }
                gif.setAsset(item.asset)
                gif.contentDescription = item.label
                gif.setOnClickListener { chooseMedia(item) }
                gif
            } else {
                val sticker = convertView as? StickerView ?: StickerView(context).apply {
                    scaleType = ImageView.ScaleType.FIT_CENTER
                    setPadding(dp(7), dp(7), dp(7), dp(7))
                    background = mediaCellBackground()
                    layoutParams = AbsListView.LayoutParams(LayoutParams.MATCH_PARENT, dp(56))
                }
                sticker.setImageBitmap(StickerImages.load(context, item.asset))
                sticker.contentDescription = item.label
                sticker.setOnClickListener { chooseMedia(item) }
                sticker
            }
            return view
        }
    }

    private inner class ItemsAdapter(
        val items: List<String>,
        val ascii: Boolean,
        val cellHeight: Int = dp(44),
        val emojiTextSize: Float = 24f,
    ) : BaseAdapter() {
        override fun getCount() = items.size
        override fun getItem(position: Int) = items[position]
        override fun getItemId(position: Int) = position.toLong()

        // A GridView must be able to scroll from a touch that starts on a cell, so
        // cells are plain TextViews rather than RuneKeyViews.
        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val cell = convertView as? android.widget.TextView ?: android.widget.TextView(context).apply {
                gravity = Gravity.CENTER
                maxLines = 1
                textSize = if (ascii) 15f else emojiTextSize
                if (ascii) {
                    setAutoSizeTextTypeUniformWithConfiguration(9, 15, 1, TypedValue.COMPLEX_UNIT_SP)
                    setPadding(dp(8), 0, dp(8), 0)
                }
                setTextColor(palette.text)
                typeface = face
                layoutParams = AbsListView.LayoutParams(LayoutParams.MATCH_PARENT, cellHeight)
            }
            val raw = items[position]
            val toneable = !ascii && EmojiData.hasTones(raw)
            val item = if (ascii) raw else EmojiData.withTone(raw, if (toneable) prefs.tone(raw) else 0)
            cell.text = item
            cell.setOnLongClickListener(if (toneable) View.OnLongClickListener {
                toneFor = raw
                gridPosition = position
                post { render() }
                true
            } else null)
            cell.isLongClickable = toneable
            if (ascii) {
                cell.background = InsetDrawable(
                    GradientDrawable(
                        GradientDrawable.Orientation.TOP_BOTTOM,
                        intArrayOf(palette.keyTop, palette.keyBottom),
                    ).apply { cornerRadius = dp(12).toFloat(); setStroke(dp(1), palette.border) },
                    dp(3),
                )
            }
            cell.setOnClickListener {
                if (prefs.sound) playKeySound(context, AudioManager.FX_KEYPRESS_STANDARD)
                host.type(item)
                if (!ascii) remember(item)
            }
            return cell
        }
    }
}

// Copyright (c) 2026 Rıdvan. MIT License.
package com.runeboard.keyboard.ui

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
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
import android.view.HapticFeedbackConstants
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
import android.widget.Toast
import com.runeboard.keyboard.R
import com.runeboard.keyboard.core.*
import com.runeboard.keyboard.engine.*
import com.runeboard.keyboard.engine.swipe.TouchKey
import com.runeboard.keyboard.net.GiphyRepository
import com.runeboard.keyboard.net.TranslateRepository
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.roundToInt

/** What the keyboard needs from whoever owns it (the IME, or the settings preview). */
interface KeyboardHost {
    fun type(text: String)
    fun backspace()
    fun enter()
    fun chooseKeyboard()
    fun openSettings()
    /** Clipboard history, pinned items first. */
    fun clips(): List<String> = emptyList()
    fun clearClips() {}
    /** Clips the user pinned, so Clear keeps them. */
    fun pinnedClips(): Set<String> = emptySet()
    fun toggleClipPin(text: String) {}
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
    /** Moves the caret one character left or right. */
    fun moveCursor(left: Boolean) {}
    /** Selects all text in the field; true when there was text to select. */
    fun selectAll(): Boolean = false
    /** Copies the selected text; true on success. */
    fun copySelection(): Boolean = false
    /** Copies and removes the selected text; true on success. */
    fun cutSelection(): Boolean = false
    /** Opens the share sheet for the selected text; true on success. */
    fun shareSelection(): Boolean = false
    /** Deletes one word (and the spaces after it) before the cursor. */
    fun deleteWord() {}
    /** Pastes the current clipboard text at the cursor. */
    fun pasteClipboard(): Boolean = false
    /** Undoes or redoes the last edit the keyboard wrote. */
    fun undo(): Boolean = false
    fun redo(): Boolean = false
}

@SuppressLint("ViewConstructor")
class KeyboardView(context: Context, private val host: KeyboardHost) : LinearLayout(context) {

    private companion object {
        const val CLIPBOARD = -2
        const val LAYOUT = -3
        const val GIF = -4
        const val STICKER = -5
        const val TRANSLATE = -6
        const val HANDWRITING = -7
        const val EDIT = -8
        const val TRANSLATE_IDLE = 0
        const val TRANSLATE_LOADING = 1
        const val TRANSLATE_DONE = 2
        const val TRANSLATE_FAILED = 3
        /** Live translation waits for a short pause in typing before it calls the API. */
        const val TRANSLATE_DELAY_MS = 450L
        /** How long the menu waits after the last key before it takes the bar back. */
        const val MENU_AFTER_TYPING_MS = 1800L
        /** How long a copied text stays in the top bar, like Gboard. */
        const val CLIP_CHIP_MS = 6000L
        /** GIPHY search waits for a short pause in typing instead of calling per key. */
    }

    private val prefs = Prefs(context)
    private val palette = Palette.of(context, prefs.theme, prefs.colorOverrides(), prefs.keyAlpha)
    private val density = resources.displayMetrics.density
    private val shift = ShiftState()
    private val engine = TypingEngine(context, prefs)
    private var suggestionStrip: SuggestionStrip? = null
    private var toolbarRow: LinearLayout? = null
    private var showingSuggestions = false
    private var menuRunnable: Runnable? = null
    private var suggestionRequest = 0
    /** The smart bar, so the chip can blur what lies behind it. */
    private var smartBar: FrameLayout? = null
    /** The copied-text chip in the top bar, its label, and its auto-hide timer. */
    private var clipChip: View? = null
    private var clipChipLabel: TextView? = null
    private var clipChipText = ""
    private var clipChipShown = false
    private var clipChipRunnable: Runnable? = null

    private var page = Page.LETTERS
    private var kind = FieldKind.TEXT
    private var enterLabel = "⏎"
    /** -1 = keyboard; otherwise the emoji tab, where categories.size is ASCII. */
    private var panelTab = -1
    private var asciiGroup = 0
    private val recentTab = EmojiData.categories.size + 1
    /** The emoji whose skin tones are on offer, if any. */
    private var toneFor: String? = null
    /** In-panel search: typed query, and whether Enter has shown its results. */
    private var searchOpen = false
    private var searchSubmitted = false
    private var searchQuery = ""
    private var searchResultsHost: FrameLayout? = null
    private var searchFieldView: TextView? = null
    private var searchClearButton: RuneKeyView? = null
    private var gifCategory = 0
    private var stickerCategory = 0
    /** Translate mode: languages, the source text typed in this session and its latest result. */
    private var translateSource = prefs.translateFrom.ifEmpty { TranslateApi.defaultPair(prefs.language).first }
    private var translateTarget = prefs.translateTo.ifEmpty { TranslateApi.defaultPair(prefs.language).second }
    private var translateInput = ""
    private var translateResult = ""
    /** What this session last wrote into the editor, so the next update replaces just that. */
    private var translateCommitted = ""
    private var translateState = TRANSLATE_IDLE
    private var translateFailedShown = false
    /** 1 while choosing the source language, 2 for the target, 0 otherwise. */
    private var translateChoosing = 0
    private var translateGeneration = 0
    private var translatePending: Runnable? = null
    /** Invalidates late GIPHY callbacks after the panel or its results are rebuilt. */
    private var mediaGeneration = 0
    private var pendingSearch: Runnable? = null
    private val pendingSends = HashSet<String>()
    private val giphy by lazy { GiphyRepository.get(context) }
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
    private var swipeTimeBase = 0f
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

    // Hold on the space bar: drag moves the caret, a hold without a drag selects all text.
    private var spaceKey: RuneKeyView? = null
    private var cursorMode = false
    private var cursorProgress = 0f
    private var cursorAnimator: ValueAnimator? = null
    private var cursorPulse = 0f
    private var cursorPulseAnimator: ValueAnimator? = null
    private var cursorGlow = 0f
    private var cursorGlowAnimator: ValueAnimator? = null
    private var cursorDotX = 0f
    private var cursorDotAnimator: ValueAnimator? = null
    private var cursorTravel = 0f
    private var cursorStep = 0f
    /** Swipe-to-delete: how far the drag on backspace has travelled, and the last word pulse. */
    private var deleteStep = 0f
    private var deleteHaptic = 0L
    private var cursorFade: Runnable? = null
    private var cursorFadeGeneration = 0
    private val cursorBubble = Paint(Paint.ANTI_ALIAS_FLAG)
    private val cursorInk = Paint(Paint.ANTI_ALIAS_FLAG)
    private val cursorBox = RectF()
    private val cursorPath = Path()
    // Copy / Cut / Share bar shown above the space bar after a hold selects all text.
    private var cursorActionsProgress = 0f
    private var cursorActionsAnimator: ValueAnimator? = null
    private var cursorActionPress = -1
    private val actionBox = RectF()
    private val cursorLabel = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    // Hold on the full stop: a card of more punctuation marks, like Gboard. It is shown
    // while the finger is down and goes away when the finger lifts.
    private var punctOpen = false
    private var punctProgress = 0f
    private var punctAnimator: ValueAnimator? = null
    private var punctSourceKey: RuneKeyView? = null
    private var punctPress = -1
    private var punctItems: List<String> = emptyList()
    private val punctBox = RectF()
    private val punctMark = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val cursorActionLabels by lazy {
        listOf(context.getString(R.string.copy), context.getString(R.string.cut), context.getString(R.string.share))
    }

    private val face = keyTypeface(context, prefs.bold, prefs.fontFamily, prefs.italic)

    init { KeySound.refresh(context) }

    /** One pop-up letter; [progress] runs from 0 (inside the key) to 1 (fully risen). */
    private class Popup(val key: RuneKeyView, var label: String) {
        var progress = 0f
        var animator: ValueAnimator? = null
        var leave: Runnable? = null
        val shownAt = SystemClock.uptimeMillis()
    }

    /** Several can be on screen, so a quick next key does not cut the last one off. */
    private val popups = mutableListOf<Popup>()
    // Voice typing: Android's speech recogniser while the microphone button is on.
    private val voice by lazy { VoiceInput(context) }
    private var voiceActive = false
    private var voicePartial = ""
    private var voicePulse = 0f
    private var voicePulseAnimator: ValueAnimator? = null
    private val voiceListener = object : VoiceInput.Listener {
        override fun onVoiceListening() {
            voiceActive = true
            voicePartial = ""
            startVoicePulse()
            invalidate()
        }

        override fun onVoicePartial(text: String) {
            voicePartial = text
            invalidate()
        }

        override fun onVoiceResult(text: String) {
            stopVoice()
            host.type(text)
        }

        override fun onVoiceError(message: Int) {
            stopVoice()
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }
    }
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
        cursorLabel.typeface = face
        render()
        // Preview keyboards in settings and the theme creator do not need dictionaries.
        if (host.learningAllowed) engine.preload()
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
        // Square top corners remove the outer rounding; the pillow choice keeps it.
        val r = if (prefs.corners == 1) 0f else 22 * density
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
        if (cursorProgress > 0f) drawCursorOverlay(canvas)
        if (cursorActionsProgress > 0f) drawCursorActions(canvas)
        if (punctProgress > 0f) drawPunctuation(canvas)
        for (popup in popups) drawPopup(canvas, popup)
        if (voiceActive) drawVoiceBar(canvas)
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
        // The key transparency setting also thins the glass of the bubble.
        val base = palette.backgroundTop and 0x00FFFFFF
        bubble.style = Paint.Style.FILL
        bubble.shader = LinearGradient(
            0f, bubbleBox.top, 0f, bubbleBox.bottom,
            intArrayOf(bubbleFade(base or (0xE6 shl 24)), bubbleFade(base or (0xA6 shl 24)), bubbleFade(base or (0xCC shl 24))),
            floatArrayOf(0f, 0.6f, 1f), Shader.TileMode.CLAMP,
        )
        canvas.drawRoundRect(bubbleBox, radius, radius, bubble)
        bubble.shader = LinearGradient(
            0f, bubbleBox.top, 0f, bubbleBox.bottom,
            intArrayOf(bubbleFade(0x40FFFFFF), bubbleFade(0x08FFFFFF), bubbleFade(0x24FFFFFF)),
            floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP,
        )
        canvas.drawRoundRect(bubbleBox, radius, radius, bubble)
        bubble.style = Paint.Style.STROKE
        bubble.strokeWidth = 1.6f * density
        bubble.shader = LinearGradient(
            bubbleBox.left, bubbleBox.top, bubbleBox.right, bubbleBox.bottom,
            intArrayOf(bubbleFade(0x99FFFFFF.toInt()), bubbleFade(0x30FFFFFF), bubbleFade(0x66FFFFFF)),
            floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP,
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

    /** Multiplies a bubble colour's alpha by the key transparency setting. */
    private fun bubbleFade(color: Int): Int {
        if (palette.keyAlpha >= 255) return color
        val alpha = (color ushr 24) * palette.keyAlpha / 255
        return (color and 0x00FFFFFF) or (alpha shl 24)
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

    private fun beginSwipe(x: Float, y: Float, time: Float) {
        swipePoints.clear()
        swipeLetters.clear()
        lastSwipeLetter = null
        swipeTimeBase = time
        addSwipePoint(x, y, time)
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
    private fun addSwipePoint(x: Float, y: Float, time: Float) {
        val last = swipePoints.lastOrNull()
        if (last == null) {
            swipePoints += floatArrayOf(x, y, time - swipeTimeBase)
            trackLetter(x, y)
            return
        }
        val dx = x - last[0]
        val dy = y - last[1]
        val distance = hypot(dx, dy)
        if (distance < 1f) return
        swipePoints += floatArrayOf(x, y, time - swipeTimeBase)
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
        // even though the mirrored rows place the first letter on the right. The same
        // crossing is kept as the fallback for the engine, which reads the raw trail.
        val pattern = swipeLetters.joinToString("")
        val trail = FloatArray(swipePoints.size * 3)
        for (i in swipePoints.indices) {
            val point = swipePoints[i]
            trail[i * 3] = point[0]
            trail[i * 3 + 1] = point[1]
            trail[i * 3 + 2] = if (point.size > 2) point[2] else 0f
        }
        if (!swipeSpotsValid) buildSwipeSpots()
        val keys = ArrayList<TouchKey>(swipeSpots.size)
        for ((box, label) in swipeSpots) keys += TouchKey(label, box.centerX(), box.centerY())
        cancelSwipe()
        if (pattern.isEmpty()) return
        // A drag that never left its first key is still a tap on that letter.
        if (pattern.length == 1) {
            typeCharacter(Key(Code.TEXT, pattern))
            return
        }
        if (!swipeReady()) return
        val id = ++swipeRequest
        val previous = WordContext.previousWord(host.textBeforeCursor(96))
        engine.swipePath(keys, trail, previous, pattern) { words ->
            if (id != swipeRequest || !swipeReady()) return@swipePath
            words.firstOrNull()?.let(::insertSwipeWord)
        }
    }

    /** The Copy / Cut / Share bar takes its own taps before the keys below it. */
    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (punctOpen) {
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    val hit = punctuationAt(ev.x, ev.y)
                    if (hit >= 0) {
                        punctPress = hit
                        invalidate()
                    } else {
                        closePunctuation()
                    }
                    return true
                }
                MotionEvent.ACTION_MOVE -> {
                    val hit = punctuationAt(ev.x, ev.y)
                    if (hit != punctPress) {
                        punctPress = hit
                        if (prefs.haptics && hit >= 0) {
                            performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        }
                        invalidate()
                    }
                    return true
                }
                MotionEvent.ACTION_UP -> {
                    val hit = punctuationAt(ev.x, ev.y)
                    val mark = punctItems.getOrNull(hit)
                    closePunctuation()
                    if (mark != null) {
                        typePunctuation(mark)
                    } else {
                        // A hold that lifts where it started is still a tap on the full stop.
                        val source = punctSourceKey
                        if (source != null && viewRectOnKeyboard(source).contains(ev.x, ev.y)) {
                            typePunctuation(source.label)
                        }
                    }
                    return true
                }
                MotionEvent.ACTION_CANCEL -> {
                    closePunctuation()
                    return true
                }
            }
        }
        if (cursorActionsProgress > 0f || cursorActionPress >= 0) {
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    val hit = cursorActionAt(ev.x, ev.y)
                    if (hit >= 0) {
                        cursorActionPress = hit
                        invalidate()
                        return true
                    }
                    dismissCursorActions()
                }
                MotionEvent.ACTION_MOVE -> if (cursorActionPress >= 0) {
                    val hit = cursorActionAt(ev.x, ev.y)
                    if (hit != cursorActionPress) {
                        cursorActionPress = hit
                        invalidate()
                    }
                    return true
                }
                MotionEvent.ACTION_UP -> {
                    if (cursorActionPress >= 0) {
                        val hit = cursorActionAt(ev.x, ev.y)
                        val pressed = cursorActionPress
                        cursorActionPress = -1
                        invalidate()
                        if (hit == pressed) runCursorAction(pressed)
                        return true
                    }
                }
                MotionEvent.ACTION_CANCEL -> if (cursorActionPress >= 0) {
                    cursorActionPress = -1
                    invalidate()
                    return true
                }
            }
        }
        return super.dispatchTouchEvent(ev)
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
                beginSwipe(ev.x, ev.y, ev.eventTime.toFloat())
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
                        addSwipePoint(ev.x, ev.y, ev.eventTime.toFloat())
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
                addSwipePoint(ev.x, ev.y, ev.eventTime.toFloat())
                invalidate()
            }
            MotionEvent.ACTION_UP -> {
                addSwipePoint(ev.x, ev.y, ev.eventTime.toFloat())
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
        searchSubmitted = false
        searchQuery = ""
        translateChoosing = 0
        stopTranslateSession()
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

    private fun dp(v: Float): Float = v * density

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
        cancelPendingSearch()
        resetCursorOverlay()
        mediaGeneration++
        swipeSpotsValid = false
        closePunctuation()
        popups.toList().forEach(::drop)
        removeAllViews()
        letterKeys.clear()
        shiftKey = null
        spaceKey = null
        suggestionStrip = null
        toolbarRow = null
        smartBar = null
        clipChipRunnable?.let(::removeCallbacks)
        clipChipRunnable = null
        clipChip = null
        clipChipLabel = null
        clipChipShown = false
        clipChipText = ""
        searchResultsHost = null
        searchFieldView = null
        searchClearButton = null
        renderSmartBar()
        when {
            panelTab == CLIPBOARD -> if (searchOpen) renderClipboardSearch() else renderClipboard()
            panelTab == LAYOUT -> renderLayoutPanel()
            panelTab == TRANSLATE -> renderTranslatePanel()
            panelTab == HANDWRITING -> renderHandwritingPanel()
            panelTab == EDIT -> renderEditPanel()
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
        smartBar = bar
        val params = LayoutParams(LayoutParams.MATCH_PARENT, barHeight())
        params.setMargins(dp(2), 0, dp(2), dp(3))
        addView(bar, params)
        bar.background = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(palette.specialTop, palette.specialBottom),
        ).apply {
            cornerRadius = dp(if (prefs.corners == 1) 4 else intArrayOf(18, 12, 8)[prefs.shape.coerceIn(0, 2)]).toFloat()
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
        // The copied-text chip sits on top of both layers, centred, and stays hidden until a copy.
        val chip = buildClipChip()
        clipChip = chip
        bar.addView(chip, FrameLayout.LayoutParams(
            LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT, Gravity.CENTER_HORIZONTAL,
        ).apply { setMargins(dp(4), dp(1), dp(4), dp(1)) })
    }

    /**
     * Shows a copied text in the top bar for [CLIP_CHIP_MS]. A tap types it, the cross puts
     * it away, and typing in the field puts it away too, like Gboard.
     */
    fun showClipSuggestion(text: String?) {
        val clean = text?.trim().orEmpty()
        if (clean.isEmpty() || kind == FieldKind.PASSWORD || panelTab != -1) return
        val chip = clipChip ?: return
        clipChipText = clean
        clipChipShown = true
        clipChipLabel?.text = clean
        chip.animate().cancel()
        chip.alpha = 1f
        // No copy of the bar is taken: the chip is a solid tile, so nothing of the bar can
        // show through it.
        chip.visibility = VISIBLE
        clipChipRunnable?.let(::removeCallbacks)
        clipChipRunnable = Runnable { hideClipChip() }.also { postDelayed(it, CLIP_CHIP_MS) }
    }

    private fun hideClipChip() {
        clipChipRunnable?.let(::removeCallbacks)
        clipChipRunnable = null
        clipChipShown = false
        val chip = clipChip ?: return
        if (chip.visibility != VISIBLE) return
        chip.animate().cancel()
        chip.animate().alpha(0f).setDuration(120).withEndAction {
            if (clipChipShown) return@withEndAction
            chip.visibility = INVISIBLE
        }.start()
    }

    /** A tap on the chip types the copied text at the cursor. */
    private fun insertClipChip() {
        val text = clipChipText
        hideClipChip()
        if (text.isEmpty()) return
        if (prefs.sound) playKeySound(context, AudioManager.FX_KEYPRESS_STANDARD)
        host.type(text)
        post { refreshSuggestions(true) }
    }

    /** Clipboard icon, the copied text and a cross, on a solid tile like a wide key. */
    private fun buildClipChip(): GlassChip {
        val chip = GlassChip(context)
        chip.orientation = HORIZONTAL
        chip.gravity = Gravity.CENTER_VERTICAL
        chip.setPadding(dp(12), 0, dp(4), 0)
        // INVISIBLE, not GONE: the chip keeps its size, so the strip behind it can be copied.
        chip.visibility = INVISIBLE
        // The same tile shape the keys use, so the chip looks like one wide key.
        chip.radius = keyRadius(prefs.shape, dp(240).toFloat(), (barHeight() - dp(2)).toFloat(), density)
        // Opaque, in the key colours: the bar and its icons cannot show through.
        chip.plateTop = palette.keyTop or (0xFF shl 24)
        chip.plateBottom = palette.keyBottom or (0xFF shl 24)
        chip.rimColor = palette.border
        chip.isClickable = true
        chip.setOnClickListener { insertClipChip() }
        val icon = ImageView(context)
        icon.setImageResource(R.drawable.ic_clipboard)
        icon.setColorFilter(palette.text)
        icon.contentDescription = context.getString(R.string.clipboard)
        icon.isClickable = false
        chip.addView(icon, LinearLayout.LayoutParams(dp(20), dp(20)))
        val label = TextView(context)
        label.maxLines = 1
        label.ellipsize = TextUtils.TruncateAt.END
        label.textSize = 14.5f
        label.typeface = face
        label.setTextColor(palette.text)
        label.isClickable = false
        // The chip is as wide as its text up to this bound, so it stays centred on the bar.
        label.maxWidth = dp(200)
        chip.addView(label, LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
            marginStart = dp(8)
            marginEnd = dp(4)
        })
        clipChipLabel = label
        val close = TextView(context)
        close.text = "✕"
        close.textSize = 13f
        close.gravity = Gravity.CENTER
        close.setTextColor(palette.muted)
        close.contentDescription = context.getString(R.string.close)
        close.isClickable = true
        close.setOnClickListener { hideClipChip() }
        chip.addView(close, LinearLayout.LayoutParams(dp(44), LayoutParams.MATCH_PARENT))
        return chip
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
        // Typing takes the bar back from the copied-text chip.
        if (clipChipShown) hideClipChip()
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
        mediaGeneration++
        translateGeneration++
        cancelPendingTranslate()
        TranslateRepository.get(context).cancel()
        stopVoice()
        voice.destroy()
        cancelPendingSearch()
        resetCursorOverlay()
        cancelSwipe()
        finishHangul()
        menuRunnable?.let(::removeCallbacks)
        clipChipRunnable?.let(::removeCallbacks)
        clipChipRunnable = null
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
        it.borderless = prefs.borderless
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
        val inEmoji = panelTab in 0 until ascii || panelTab == recentTab || panelTab == GIF || panelTab == STICKER
        // The user picks buttons and their order; Settings always stays last.
        for (id in ToolbarLayout.decode(prefs.toolbar)) {
            when (id) {
                "numpad" -> item(context.getString(R.string.number_pad), R.drawable.ic_grid, panelTab == -1 && page == Page.NUMPAD) {
                    panelTab = -1
                    show(if (page == Page.NUMPAD) Page.LETTERS else Page.NUMPAD)
                }
                "emoji" -> item(context.getString(R.string.emoji), R.drawable.ic_emoji, inEmoji) {
                    openPanel(if (inEmoji) -1 else firstEmojiTab())
                }
                "ascii" -> item(context.getString(R.string.ascii_emoticons), R.drawable.ic_ascii, panelTab == ascii) {
                    openPanel(if (panelTab == ascii) -1 else ascii)
                }
                "translate" -> item(context.getString(R.string.translate), R.drawable.ic_translate, panelTab == TRANSLATE) {
                    openPanel(if (panelTab == TRANSLATE) -1 else TRANSLATE)
                }
                "voice" -> item(context.getString(R.string.voice_typing), R.drawable.ic_mic, voiceActive) { toggleVoice() }
                "handwriting" -> item(context.getString(R.string.handwriting), R.drawable.ic_handwriting, panelTab == HANDWRITING) {
                    openPanel(if (panelTab == HANDWRITING) -1 else HANDWRITING)
                }
                "edit" -> item(context.getString(R.string.advanced_editing), R.drawable.ic_edit, panelTab == EDIT) {
                    openPanel(if (panelTab == EDIT) -1 else EDIT)
                }
                "clipboard" -> item(context.getString(R.string.clipboard), R.drawable.ic_clipboard, panelTab == CLIPBOARD) {
                    openPanel(if (panelTab == CLIPBOARD) -1 else CLIPBOARD)
                }
                "layout" -> item(context.getString(R.string.keyboard_layout), R.drawable.ic_layout, panelTab == LAYOUT) {
                    openPanel(if (panelTab == LAYOUT) -1 else LAYOUT)
                }
                ToolbarLayout.SETTINGS -> item(context.getString(R.string.keyboard_settings), R.drawable.ic_settings, false) { host.openSettings() }
            }
        }
        return bar
    }

    private fun renderKeys() {
        val rows = Layouts.rows(
            page, kind, prefs.numberRow, keyboardLayout(), Languages.of(prefs.language),
            quick = QuickKeys.of(prefs.quickKey).key,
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
            Code.QUICK -> QuickKeys.of(prefs.quickKey).icon
            Code.ENTER -> if (enterLabel == "⏎") R.drawable.ic_enter else 0
            else -> 0
        }
        view.contentDescription = when (key.code) {
            Code.SHIFT -> context.getString(R.string.shift)
            Code.BACKSPACE -> context.getString(R.string.backspace)
            Code.ENTER -> context.getString(R.string.enter)
            Code.EMOJI -> context.getString(R.string.emoji_hold)
            Code.SPACE -> context.getString(R.string.space)
            Code.QUICK -> context.getString(QuickKeys.of(prefs.quickKey).name)
            else -> shown
        }
        view.onPress = when (key.code) {
            Code.TEXT -> ({
                if (searchInputActive()) searchLetter(key)
                else if (translateModeActive()) translateKeyLetter(key)
                else typeCharacter(key)
            })
            Code.SPACE -> ({
                if (searchInputActive()) appendSearch(" ")
                else if (translateModeActive()) translateAppend(" ")
                else onSpace()
            })
            Code.SHIFT -> ({ shift.tap(SystemClock.uptimeMillis()); refreshShift() })
            Code.BACKSPACE -> ({
                if (searchInputActive()) {
                    deleteSearch()
                } else if (translateModeActive()) {
                    translateBackspace()
                } else {
                    if (hangulInput.isNotEmpty()) {
                        hangulInput.deleteCharAt(hangulInput.length - 1)
                        val output = Hangul.compose(hangulInput)
                        host.replaceChars(hangulOutput.length, output)
                        hangulOutput = output
                    } else {
                        host.backspace()
                    }
                    post { refreshSuggestions(true) }
                }
            })
            Code.ENTER -> ({
                if (searchInputActive()) {
                    submitSearch()
                } else if (translateModeActive()) {
                    translateEnter()
                } else {
                    finishHangul()
                    val before = host.textBeforeCursor(96)
                    val typed = WordContext.currentWord(before)
                    if (host.learningAllowed && kind == FieldKind.TEXT && typed.isNotEmpty()) {
                        engine.learn(typed, WordContext.previousWord(before))
                    }
                    host.enter()
                    post { refreshSuggestions(true) }
                }
            })
            Code.EMOJI -> ({ if (!searchInputActive()) openPanel(firstEmojiTab()) })
            Code.QUICK -> ({ if (!searchInputActive()) runQuickKey() })
            Code.TO_LETTERS -> ({ show(Page.LETTERS) })
            Code.TO_NUMBERS -> ({ show(Page.NUMBERS) })
            Code.TO_SYMBOLS -> ({ show(Page.SYMBOLS) })
            Code.GAP -> ({})
        }
        view.repeats = key.code == Code.BACKSPACE
        if (key.code == Code.BACKSPACE) {
            // Hold and slide left: each key-width deletes a whole word, like Gboard.
            view.dragOnHold = true
            view.onHoldMove = { dx, _ -> dragDelete(dx) }
            view.onHoldRelease = { resetSwipeDelete() }
        }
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
        if (key.code == Code.SPACE) {
            spaceKey = view
            // On the main board a hold on space moves the caret or selects all text;
            // in panel search the space bar stays a plain space key.
            if (panelTab == -1) {
                view.onHold = { beginSpaceCursor(view) }
                view.dragOnHold = true
                view.onHoldMove = { dx, _ -> dragSpaceCursor(dx) }
                view.onHoldRelease = { moved -> endSpaceCursor(moved, view) }
            }
        }
        if (key.code == Code.ENTER && enterLabel != "⏎") view.accented = true
        val alternate = if (page == Page.LETTERS) Languages.of(prefs.language).hold[key.label] else null
        if (alternate != null) view.onHold = {
            finishHangul()
            val typed = if (shift.isUpper) alternate.uppercase(locale) else alternate
            showAlternate(view, typed)
            if (searchInputActive()) appendSearch(typed)
            else if (translateModeActive()) translateAppend(typed)
            else host.type(typed)
            shift.consume()
            refreshShift()
        }
        // A hold on the full stop offers more punctuation marks, like Gboard.
        if (page == Page.LETTERS && key.code == Code.TEXT && view.onHold == null &&
            key.label == Languages.of(prefs.language).period
        ) view.onHold = { showPunctuation(view) }
        val letterKey = page == Page.LETTERS && key.code == Code.TEXT &&
            key.label.isNotEmpty() && key.label.all { it.isLetter() }
        if (letterKey) letterKeys += LetterKey(view, key.label, key.shifted)
        // Keys with a hold action must wait for the lift to tell a tap from a hold.
        // Letter keys also wait while glide typing is on, so a swipe can take over.
        view.immediate = view.onHold == null && when (key.code) {
            Code.SPACE, Code.BACKSPACE, Code.SHIFT, Code.QUICK -> true
            Code.TEXT -> !(letterKey && swipeReady())
            else -> false
        }
        return view
    }

    /** The small key left of the space bar runs the action picked in Settings > Typing. */
    private fun runQuickKey() {
        when (prefs.quickKey) {
            QuickKeys.CLIPBOARD -> openPanel(if (panelTab == CLIPBOARD) -1 else CLIPBOARD)
            QuickKeys.VOICE -> toggleVoice()
            QuickKeys.HANDWRITING -> openPanel(if (panelTab == HANDWRITING) -1 else HANDWRITING)
            QuickKeys.EDIT -> openPanel(if (panelTab == EDIT) -1 else EDIT)
            QuickKeys.TRANSLATE -> openPanel(if (panelTab == TRANSLATE) -1 else TRANSLATE)
            QuickKeys.ASCII -> openPanel(if (panelTab == EmojiData.categories.size) -1 else EmojiData.categories.size)
            QuickKeys.GIF -> openPanel(if (panelTab == GIF) -1 else GIF)
            QuickKeys.STICKER -> openPanel(if (panelTab == STICKER) -1 else STICKER)
            QuickKeys.LAYOUT -> openPanel(if (panelTab == LAYOUT) -1 else LAYOUT)
            QuickKeys.NUMPAD -> {
                panelTab = -1
                show(if (page == Page.NUMPAD) Page.LETTERS else Page.NUMPAD)
            }
            QuickKeys.SETTINGS -> host.openSettings()
            else -> openPanel(firstEmojiTab())
        }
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

    /** The marks of the hold card; the language's own comma and full stop come last. */
    private fun punctuationMarks(): List<String> {
        val language = Languages.of(prefs.language)
        return listOf(
            "&", "%", "+", "\"", "-", ":", "'", "@",
            ";", "/", "(", ")", "#", "!", language.comma, language.period,
        ).distinct()
    }

    /** A hold on the full stop opens the punctuation card over the keys. */
    private fun showPunctuation(key: RuneKeyView) {
        if (panelTab != -1 || kind == FieldKind.PASSWORD) return
        punctItems = punctuationMarks()
        if (punctItems.isEmpty()) return
        punctOpen = true
        punctPress = -1
        punctSourceKey = key
        key.cancelPress()
        animatePunctuation(1f)
        if (prefs.haptics) performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        invalidate()
    }

    private fun closePunctuation() {
        if (!punctOpen) return
        punctOpen = false
        punctPress = -1
        punctSourceKey = null
        animatePunctuation(0f)
    }

    /** The card grows and fades in on the hold, and shrinks and fades out on the lift. */
    private fun animatePunctuation(target: Float) {
        punctAnimator?.cancel()
        val from = punctProgress
        if (from == target) return
        punctAnimator = ValueAnimator.ofFloat(from, target).apply {
            duration = if (target > from) 150L else 110L
            interpolator = if (target > from) DecelerateInterpolator(1.6f) else AccelerateDecelerateInterpolator()
            addUpdateListener {
                punctProgress = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    /** Where a view sits on the keyboard, in keyboard pixels. */
    private fun viewRectOnKeyboard(view: View): RectF {
        var x = 0f
        var y = 0f
        var v: View? = view
        while (v != null && v !== this) {
            x += v.left
            y += v.top
            v = v.parent as? View
        }
        return RectF(x, y, x + view.width, y + view.height)
    }

    private fun punctuationBox(): RectF {
        val pad = dp(8f)
        val cardW = minOf(width - dp(16f), dp(360f))
        val cardH = dp(104f)
        val left = (width - cardW) / 2f
        val top = ((height - cardH) / 2f).coerceAtLeast(pad)
        punctBox.set(left, top, left + cardW, top + cardH)
        return punctBox
    }

    private fun punctuationAt(x: Float, y: Float): Int {
        if (!punctOpen) return -1
        val box = punctuationBox()
        if (!box.contains(x, y)) return -1
        val pad = dp(6f)
        val columns = 8
        val rows = maxOf(1, ceil(punctItems.size / columns.toFloat()).toInt())
        val cellW = (box.width() - pad * 2) / columns
        val cellH = (box.height() - pad * 2) / rows
        val col = ((x - box.left - pad) / cellW).toInt().coerceIn(0, columns - 1)
        val row = ((y - box.top - pad) / cellH).toInt().coerceIn(0, rows - 1)
        val index = row * columns + col
        return if (index in punctItems.indices) index else -1
    }

    private fun typePunctuation(mark: String) {
        if (prefs.sound) playKeySound(context, AudioManager.FX_KEYPRESS_STANDARD)
        if (searchInputActive()) appendSearch(mark)
        else if (translateModeActive()) translateAppend(mark)
        else {
            host.type(mark)
            post { refreshSuggestions(true) }
        }
    }

    private fun drawPunctuation(canvas: Canvas) {
        if (punctProgress <= 0f) return
        val box = punctuationBox()
        val alpha = (255 * punctProgress).toInt().coerceIn(0, 255)
        val scale = 0.88f + 0.12f * punctProgress
        val save = canvas.save()
        canvas.scale(scale, scale, box.centerX(), box.centerY())
        val radius = keyRadius(prefs.shape, box.width(), box.height(), density)
        val plate = cursorBubble
        plate.shader = null
        plate.style = Paint.Style.FILL
        plate.color = palette.shadow
        plate.alpha = alpha
        canvas.drawRoundRect(box.left + dp(1f), box.top + dp(3f), box.right - dp(1f), box.bottom + dp(3f), radius, radius, plate)
        plate.color = palette.surface
        plate.alpha = alpha
        canvas.drawRoundRect(box, radius, radius, plate)
        plate.style = Paint.Style.STROKE
        plate.strokeWidth = 1.2f * density
        plate.color = palette.backgroundBottom
        plate.alpha = alpha
        canvas.drawRoundRect(box, radius, radius, plate)
        plate.style = Paint.Style.FILL
        plate.alpha = 255

        val pad = dp(6f)
        val columns = 8
        val rows = maxOf(1, ceil(punctItems.size / columns.toFloat()).toInt())
        val cellW = (box.width() - pad * 2) / columns
        val cellH = (box.height() - pad * 2) / rows
        punctMark.typeface = face
        punctItems.forEachIndexed { index, mark ->
            val left = box.left + pad + (index % columns) * cellW
            val top = box.top + pad + (index / columns) * cellH
            // The mark under the finger gets a filled dot, like Gboard, so the choice is
            // obvious against the eight marks around it.
            if (index == punctPress) {
                plate.color = palette.accent
                plate.alpha = alpha
                canvas.drawCircle(
                    left + cellW / 2f,
                    top + cellH / 2f,
                    minOf(cellW, cellH) * 0.46f,
                    plate,
                )
                plate.alpha = 255
            }
            punctMark.color = if (index == punctPress) palette.onAccent else palette.text
            punctMark.alpha = alpha
            punctMark.textSize = dp(23f)
            val room = cellW - dp(8f)
            val measured = punctMark.measureText(mark)
            if (measured > room && measured > 0) punctMark.textSize *= room / measured
            canvas.drawText(
                mark, left + cellW / 2f,
                top + cellH / 2f - (punctMark.ascent() + punctMark.descent()) / 2f, punctMark,
            )
        }
        punctMark.alpha = 255
        canvas.restoreToCount(save)
    }

    /** Swipe left on backspace: removes a word per step, with a tick so it feels each one. */
    private fun dragDelete(dx: Float) {
        deleteStep += dx
        val step = dp(36f)
        var words = 0
        while (deleteStep <= -step) {
            deleteStep += step
            if (searchInputActive()) {
                deleteSearchWord()
            } else if (translateModeActive()) {
                deleteTranslateWord()
            } else {
                host.deleteWord()
            }
            words++
        }
        if (deleteStep > 0f) deleteStep = 0f
        if (words > 0) {
            val now = SystemClock.uptimeMillis()
            if (prefs.haptics && now - deleteHaptic > 40L) {
                deleteHaptic = now
                performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            }
            if (!searchInputActive()) post { refreshSuggestions(true) }
        }
    }

    private fun resetSwipeDelete() {
        deleteStep = 0f
    }

    /** Hold on space: the key lights up in the accent color and a glass bubble slides in. */
    private fun beginSpaceCursor(key: RuneKeyView) {
        resetCursorOverlay()
        cancelSwipe()
        cursorMode = true
        key.accented = true
        if (prefs.haptics) performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        animateCursorProgress(1f, 140)
    }

    /** Each small step of the drag moves the caret one character, with a tick and a pulse. */
    private fun dragSpaceCursor(dx: Float) {
        if (!cursorMode) return
        cursorTravel += dx
        cursorStep += dx
        val step = dp(9f)
        var hops = 0
        while (abs(cursorStep) >= step) {
            val left = cursorStep < 0f
            cursorStep += if (left) step else -step
            host.moveCursor(left)
            hops++
        }
        if (hops > 0) {
            if (prefs.haptics) performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            pulseCursorDot()
        }
        slideCursorDot()
    }

    /** A hold released without a drag selects all text; the bubble then fades away. */
    private fun endSpaceCursor(moved: Boolean, key: RuneKeyView?) {
        if (!cursorMode) return
        cursorMode = false
        (key ?: spaceKey)?.accented = false
        var selected = false
        if (!moved) {
            selected = host.selectAll()
            if (prefs.haptics) performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
            if (selected) {
                cursorGlowAnimator?.cancel()
                cursorGlowAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
                    duration = 420
                    addUpdateListener { cursorGlow = it.animatedValue as Float; invalidate() }
                    start()
                }
            }
        }
        val generation = ++cursorFadeGeneration
        cursorFade?.let(::removeCallbacks)
        cursorFade = Runnable {
            cursorFade = null
            if (generation != cursorFadeGeneration) return@Runnable
            fadeCursorOut()
            // The bubble gives way to the Copy / Cut / Share bar when text got selected.
            if (selected) showCursorActions()
        }.also { postDelayed(it, if (moved) 90L else 220L) }
    }

    /** Solid bar above the space bar with Copy, Cut and Share for the selected text. */
    private fun showCursorActions() {
        cursorActionsAnimator?.cancel()
        cursorActionsAnimator = null
        cursorActionPress = -1
        // Shown at once at full strength, so the labels are always solid and easy to read.
        cursorActionsProgress = 1f
        invalidate()
    }

    private fun dismissCursorActions() {
        if (cursorActionsProgress <= 0f && cursorActionsAnimator == null) return
        cursorActionPress = -1
        cursorActionsAnimator?.cancel()
        cursorActionsAnimator = ValueAnimator.ofFloat(cursorActionsProgress, 0f).apply {
            duration = 140
            addUpdateListener { cursorActionsProgress = it.animatedValue as Float; invalidate() }
            start()
        }
    }

    private fun cursorActionsBox(): RectF {
        val key = spaceKey
        val spaceTop = if (key != null && key.height > 0) {
            val box = Rect(0, 0, key.width, key.height)
            offsetDescendantRectToMyCoords(key, box)
            box.top.toFloat()
        } else {
            (height - rowHeight() - dp(12)).toFloat()
        }
        val w = minOf(width - dp(24), dp(246)).toFloat()
        val h = dp(44f)
        val bottom = (spaceTop - dp(5)).coerceAtLeast(h + dp(6))
        val left = (width - w) / 2f
        actionBox.set(left, bottom - h, left + w, bottom)
        return actionBox
    }

    private fun cursorActionAt(x: Float, y: Float): Int {
        if (cursorActionsProgress < 0.3f) return -1
        val box = cursorActionsBox()
        if (!box.contains(x, y)) return -1
        return ((x - box.left) / (box.width() / 3f)).toInt().coerceIn(0, 2)
    }

    private fun runCursorAction(index: Int) {
        when (index) {
            0 -> host.copySelection()
            1 -> host.cutSelection()
            else -> host.shareSelection()
        }
        if (prefs.haptics) performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        dismissCursorActions()
    }

    private fun drawCursorActions(canvas: Canvas) {
        val p = cursorActionsProgress
        if (p <= 0f) return
        val box = cursorActionsBox()
        val radius = keyRadius(prefs.shape, box.width(), box.height(), density)
        val layer = canvas.saveLayerAlpha(0f, 0f, width.toFloat(), height.toFloat(), (p * 255).toInt().coerceIn(0, 255))
        val scale = 0.88f + 0.12f * p
        canvas.scale(scale, scale, box.centerX(), box.bottom)
        canvas.translate(0f, (1f - p) * dp(10f))

        // Opaque plate: no shader, no see-through, so the labels stay readable over the keys.
        cursorBubble.style = Paint.Style.FILL
        cursorBubble.shader = null
        cursorBubble.color = palette.shadow
        canvas.drawRoundRect(box.left + dp(1), box.top + dp(3), box.right - dp(1), box.bottom + dp(3), radius, radius, cursorBubble)
        cursorBubble.color = palette.surface
        canvas.drawRoundRect(box, radius, radius, cursorBubble)
        cursorBubble.color = palette.backgroundBottom
        cursorBubble.strokeWidth = 1.2f * density
        cursorBubble.style = Paint.Style.STROKE
        canvas.drawRoundRect(box, radius, radius, cursorBubble)
        cursorBubble.style = Paint.Style.FILL

        val labels = cursorActionLabels
        val slot = box.width() / 3f
        for (i in 0 until 3) {
            val left = box.left + i * slot
            val right = left + slot
            if (i == cursorActionPress) {
                val pad = dp(3f)
                cursorBubble.color = palette.highlight
                canvas.drawRoundRect(left + pad, box.top + pad, right - pad, box.bottom - pad, radius - pad, radius - pad, cursorBubble)
            }
            if (i > 0) {
                cursorInk.shader = null
                cursorInk.style = Paint.Style.STROKE
                cursorInk.strokeWidth = density
                cursorInk.color = (palette.muted and 0x00FFFFFF) or (0x55 shl 24)
                canvas.drawLine(left, box.top + dp(11f), left, box.bottom - dp(11f), cursorInk)
            }
            cursorLabel.textSize = dp(14f)
            cursorLabel.color = if (i == cursorActionPress) palette.accent else palette.text
            val room = slot - dp(10f)
            val measured = cursorLabel.measureText(labels[i])
            if (measured > room && measured > 0) cursorLabel.textSize *= room / measured
            canvas.drawText(
                labels[i], (left + right) / 2f,
                box.centerY() - (cursorLabel.ascent() + cursorLabel.descent()) / 2f, cursorLabel,
            )
        }

        cursorInk.shader = null
        cursorInk.style = Paint.Style.STROKE
        cursorInk.strokeWidth = 1.4f * density
        cursorInk.color = (palette.accent and 0x00FFFFFF) or (0x99 shl 24)
        canvas.drawRoundRect(box, radius, radius, cursorInk)
        canvas.restoreToCount(layer)
    }

    private fun animateCursorProgress(target: Float, millis: Long) {
        cursorAnimator?.cancel()
        cursorAnimator = ValueAnimator.ofFloat(cursorProgress, target).apply {
            duration = millis
            addUpdateListener {
                cursorProgress = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    private fun fadeCursorOut() {
        cursorAnimator?.cancel()
        cursorAnimator = ValueAnimator.ofFloat(cursorProgress, 0f).apply {
            duration = 200
            addUpdateListener {
                cursorProgress = it.animatedValue as Float
                if (it.animatedFraction >= 1f && !cursorMode) {
                    cursorTravel = 0f
                    cursorDotX = 0f
                    cursorPulse = 0f
                    cursorGlow = 0f
                }
                invalidate()
            }
            start()
        }
    }

    private fun pulseCursorDot() {
        cursorPulseAnimator?.cancel()
        cursorPulse = 0f
        cursorPulseAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 220
            addUpdateListener { cursorPulse = it.animatedValue as Float; invalidate() }
            start()
        }
    }

    private fun slideCursorDot() {
        val target = (cursorTravel / dp(220f)).coerceIn(-1f, 1f)
        cursorDotAnimator?.cancel()
        cursorDotAnimator = ValueAnimator.ofFloat(cursorDotX, target).apply {
            duration = 90
            addUpdateListener { cursorDotX = it.animatedValue as Float; invalidate() }
            start()
        }
    }

    private fun resetCursorOverlay() {
        cursorFadeGeneration++
        cursorFade?.let(::removeCallbacks)
        cursorFade = null
        cursorAnimator?.cancel()
        cursorAnimator = null
        cursorPulseAnimator?.cancel()
        cursorPulseAnimator = null
        cursorDotAnimator?.cancel()
        cursorDotAnimator = null
        cursorGlowAnimator?.cancel()
        cursorGlowAnimator = null
        cursorActionsAnimator?.cancel()
        cursorActionsAnimator = null
        cursorActionsProgress = 0f
        cursorActionPress = -1
        cursorMode = false
        deleteStep = 0f
        cursorProgress = 0f
        cursorTravel = 0f
        cursorStep = 0f
        cursorDotX = 0f
        cursorPulse = 0f
        cursorGlow = 0f
    }

    /** Glass bubble above the space bar with two chevrons, a track and a glowing caret dot. */
    private fun drawCursorOverlay(canvas: Canvas) {
        val p = cursorProgress
        if (p <= 0f) return
        val key = spaceKey
        val spaceTop = if (key != null && key.height > 0) {
            val box = Rect(0, 0, key.width, key.height)
            offsetDescendantRectToMyCoords(key, box)
            box.top.toFloat()
        } else {
            (height - rowHeight() - dp(12)).toFloat()
        }
        val w = minOf(width - dp(24), dp(214)).toFloat()
        val h = dp(50f)
        val bottom = (spaceTop - dp(5)).coerceAtLeast(h + dp(6))
        val left = (width - w) / 2f
        val top = bottom - h
        cursorBox.set(left, top, left + w, bottom)
        val cx = cursorBox.centerX()
        val cy = cursorBox.centerY()
        val radius = keyRadius(prefs.shape, w, h, density)

        val layer = canvas.saveLayerAlpha(0f, 0f, width.toFloat(), height.toFloat(), (p * 255).toInt().coerceIn(0, 255))
        val scale = 0.84f + 0.16f * p + cursorGlow * 0.05f
        canvas.scale(scale, scale, cx, bottom)
        canvas.translate(0f, (1f - p) * dp(16f))

        cursorBubble.style = Paint.Style.FILL
        cursorBubble.shader = null
        cursorBubble.color = palette.shadow
        canvas.drawRoundRect(cursorBox.left + dp(1), cursorBox.top + dp(3), cursorBox.right - dp(1), cursorBox.bottom + dp(3), radius, radius, cursorBubble)
        // Nearly opaque plate: about 10% see-through.
        cursorBubble.shader = null
        cursorBubble.color = (palette.surface and 0x00FFFFFF) or (0xE6 shl 24)
        canvas.drawRoundRect(cursorBox, radius, radius, cursorBubble)
        cursorBubble.color = palette.backgroundBottom
        cursorBubble.strokeWidth = 1.2f * density
        cursorBubble.style = Paint.Style.STROKE
        canvas.drawRoundRect(cursorBox, radius, radius, cursorBubble)
        cursorBubble.style = Paint.Style.FILL

        val trackHalf = cursorBox.width() / 2f - dp(28f)
        cursorInk.shader = null
        cursorInk.style = Paint.Style.STROKE
        cursorInk.strokeCap = Paint.Cap.ROUND
        cursorInk.strokeWidth = 2f * density
        cursorInk.color = palette.muted
        canvas.drawLine(cx - trackHalf, cy, cx + trackHalf, cy, cursorInk)

        val leftHot = cursorDotX < -0.04f
        val rightHot = cursorDotX > 0.04f
        drawChevron(canvas, cx - trackHalf - dp(10f), cy, -1, if (leftHot) palette.accent else palette.muted)
        drawChevron(canvas, cx + trackHalf + dp(10f), cy, 1, if (rightHot) palette.accent else palette.muted)

        val dotX = cx + cursorDotX * trackHalf
        cursorInk.style = Paint.Style.FILL
        cursorInk.shader = null
        val pulse = cursorPulse
        if (pulse > 0f) {
            cursorInk.color = (palette.accent and 0x00FFFFFF) or (((1f - pulse) * 0x99).toInt().coerceIn(0, 255) shl 24)
            canvas.drawCircle(dotX, cy, dp(6f) + pulse * dp(15f), cursorInk)
        }
        cursorInk.color = (palette.accent and 0x00FFFFFF) or (0x40 shl 24)
        canvas.drawCircle(dotX, cy, dp(10f), cursorInk)
        cursorInk.style = Paint.Style.FILL
        cursorInk.color = palette.accent
        canvas.drawCircle(dotX, cy, dp(5.5f), cursorInk)
        cursorInk.color = 0xB3FFFFFF.toInt()
        canvas.drawCircle(dotX - dp(1.8f), cy - dp(1.8f), dp(1.6f), cursorInk)

        cursorInk.shader = null
        cursorInk.style = Paint.Style.STROKE
        cursorInk.color = palette.accent
        cursorInk.strokeWidth = 1.6f * density
        canvas.drawRoundRect(cursorBox, radius, radius, cursorInk)

        if (cursorGlow > 0f) {
            cursorInk.style = Paint.Style.STROKE
            cursorInk.strokeWidth = (3f * (1f - cursorGlow) + 1f) * density
            cursorInk.color = (palette.accent and 0x00FFFFFF) or (((1f - cursorGlow) * 0xB3).toInt().coerceIn(0, 255) shl 24)
            canvas.drawCircle(cx, cy, dp(26f) + cursorGlow * dp(34f), cursorInk)
        }
        canvas.restoreToCount(layer)
    }

    private fun drawChevron(canvas: Canvas, x: Float, y: Float, direction: Int, color: Int) {
        cursorInk.shader = null
        cursorInk.style = Paint.Style.FILL
        cursorInk.color = color
        cursorPath.reset()
        val size = dp(4.5f)
        val half = dp(6f)
        cursorPath.moveTo(x - direction * size, y)
        cursorPath.lineTo(x + direction * size, y - half)
        cursorPath.lineTo(x + direction * size, y + half)
        cursorPath.close()
        canvas.drawPath(cursorPath, cursorInk)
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
        searchSubmitted = false
        searchQuery = ""
        translateChoosing = 0
        stopTranslateSession()
        stopVoice()
        if (tab == TRANSLATE && page == Page.NUMPAD) page = Page.LETTERS
        // A deliberate panel change is a fresh chance to reach GIPHY after a failed request.
        if (tab == GIF || tab == STICKER) GiphyRepository.resetCooldown()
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

    /** True while the search field takes typed letters; Enter then shows the results. */
    private fun searchInputActive() = searchOpen && !searchSubmitted

    /** Enter in the search field: keep the query and show its results in place of the keys. */
    private fun submitSearch() {
        if (!searchInputActive()) return
        searchSubmitted = true
        toneFor = null
        post { render(); fadeInBody() }
    }

    /** Tapping the search field while results are shown returns to typing. */
    private fun editSearch() {
        if (!searchOpen || !searchSubmitted) return
        searchSubmitted = false
        post { render(); fadeInBody() }
    }

    /** A letter key on the full keyboard while the search field is active. */
    private fun searchLetter(key: Key) {
        val shifted = shift.isUpper && key.shifted != null
        val label = if (shifted) key.shifted!! else key.label
        if (label.isEmpty()) return
        val letter = label.all { it.isLetter() }
        val text = if (!shifted && letter && shift.isUpper) label.uppercase(locale) else label
        if (appendSearch(text) && letter && shift.isUpper) {
            shift.consume()
            refreshShift()
        }
    }

    private fun openSearch() {
        val searchable = isEmojiPanel() || panelTab == GIF || panelTab == STICKER || panelTab == CLIPBOARD
        if (!searchable || searchOpen) return
        searchOpen = true
        searchSubmitted = false
        searchQuery = ""
        toneFor = null
        // Search always starts on the letter board, even if the number pad was showing.
        if (page == Page.NUMPAD) page = Page.LETTERS
        // Reopening search retries GIPHY even if the last request failed.
        if (panelTab == GIF || panelTab == STICKER) GiphyRepository.resetCooldown()
        post { render(); fadeInBody() }
    }

    private fun closeSearch() {
        if (!searchOpen) return
        searchOpen = false
        searchSubmitted = false
        searchQuery = ""
        toneFor = null
        post { render(); fadeInBody() }
    }

    private fun clearSearch() {
        if (searchQuery.isEmpty()) return
        searchQuery = ""
        if (searchSubmitted) post { render() } else syncSearch()
    }

    private fun appendSearch(text: String): Boolean {
        if (!searchOpen) return false
        if (text == " " && (searchQuery.isEmpty() || searchQuery.endsWith(" "))) return false
        if (searchQuery.length + text.length > 64) return false
        searchQuery += text
        syncSearch()
        return true
    }

    private fun deleteSearch() {
        if (searchQuery.isEmpty()) return
        val cut = searchQuery.offsetByCodePoints(searchQuery.length, -1)
        searchQuery = searchQuery.substring(0, cut)
        syncSearch()
    }

    private fun deleteSearchWord() {
        if (searchQuery.isEmpty()) return
        var cut = searchQuery.length
        while (cut > 0 && searchQuery[cut - 1] == ' ') cut--
        val wordEnd = cut
        while (cut > 0 && searchQuery[cut - 1] != ' ') cut--
        // Already only spaces: drop them too.
        searchQuery = searchQuery.substring(0, if (cut == wordEnd) 0 else cut)
        syncSearch()
    }

    /** Updates only the search field and its clear button; results wait for Enter. */
    private fun syncSearch() {
        val hint = context.getString(searchHintRes())
        searchFieldView?.let { field ->
            field.text = if (searchQuery.isEmpty()) hint else searchQuery
            field.setTextColor(if (searchQuery.isEmpty()) palette.muted else palette.text)
        }
        searchClearButton?.visibility = if (searchQuery.isEmpty()) View.INVISIBLE else View.VISIBLE
    }

    /**
     * Top row of the emoji, GIF and sticker panels: a search button and one switch for
     * Emoji, Stickers and GIF. While searching, the same row becomes the search field.
     */
    private fun addPanelHeader(active: Boolean, searchable: Boolean = true) {
        if (active) {
            addSearchRow(true, searchSubmitted)
            return
        }
        val height = tabHeight()
        val line = row(height)
        val search = pill("") { openSearch() }
        search.icon = R.drawable.ic_search
        search.special = true
        search.contentDescription = context.getString(searchHintRes())
        if (searchable) {
            line.addView(search, LayoutParams(dp(42), LayoutParams.MATCH_PARENT))
        } else {
            line.addView(View(context), LayoutParams(dp(42), LayoutParams.MATCH_PARENT))
        }
        fun section(label: String, tab: Int, selected: Boolean) {
            val choice = pill(label) { if (!selected) openPanel(tab) }
            choice.special = true
            choice.accented = selected
            choice.textSizeSp = 14f
            choice.contentDescription = label
            line.place(choice, 1f)
        }
        val media = panelTab == GIF || panelTab == STICKER
        section(context.getString(R.string.emoji), firstEmojiTab(), !media)
        section(context.getString(R.string.stickers), STICKER, panelTab == STICKER)
        section(context.getString(R.string.gif), GIF, panelTab == GIF)
    }

    /** A tappable search field at the top of every emoji, GIF, sticker and clipboard panel. */
    private fun addSearchRow(active: Boolean, resultsMode: Boolean = false) {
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
        else if (resultsMode) field.setOnClickListener { editSearch() }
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

    /**
     * Search field plus the full-size keyboard while typing; after Enter the results
     * take the place of the keys. Tapping the field again returns to typing.
     */
    private fun renderSearchPanel() {
        val total = bodyHeight()
        val tabH = tabHeight()
        val toned = toneFor?.takeIf { isEmojiPanel() }
        if (searchInputActive()) {
            if (toned != null) {
                val tones = row(tabH)
                renderTones(tones, toned)
            } else {
                addSearchRow(true)
            }
            renderSearchBoard()
            return
        }
        if (toned != null) {
            val tones = row(tabH)
            renderTones(tones, toned)
        } else {
            addSearchRow(true, resultsMode = true)
        }
        val online = onlineMediaPanel()
        val landscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        val markH = if (online) if (landscape) dp(15) else dp(19) else 0
        val host = FrameLayout(context)
        searchResultsHost = host
        addView(host, LayoutParams(LayoutParams.MATCH_PARENT, total - tabH * 2 - markH))
        if (online) addAttributionMark(markH)
        populateSearchResults()
        addPanelControls(tabH)
    }

    /** The active language's normal full-size keyboard; its keys type into the search field. */
    private fun renderSearchBoard() {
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

    /** GIPHY is used only when a key was built in and no failed request is cooling down. */
    private fun onlineMediaPanel(): Boolean =
        (panelTab == GIF || panelTab == STICKER) && GiphyRepository.configured && !GiphyRepository.inCooldown()

    private fun cancelPendingSearch() {
        pendingSearch?.let(::removeCallbacks)
        pendingSearch = null
    }

    /** Official "Powered by GIPHY" mark, aligned to the end of a row. */
    private fun addAttributionMark(height: Int, parent: LinearLayout? = null) {
        val markHeight = minOf(height - dp(2), dp(20)).coerceAtLeast(dp(10))
        val markWidth = (markHeight * 200f / 26f).toInt()
        val mark = ImageView(context)
        mark.setImageResource(if (palette.night) R.drawable.ic_powered_by_giphy_dark else R.drawable.ic_powered_by_giphy_light)
        mark.scaleType = ImageView.ScaleType.FIT_CENTER
        mark.contentDescription = context.getString(R.string.powered_by_giphy)
        val params = LayoutParams(markWidth, markHeight).apply {
            gravity = Gravity.CENTER_VERTICAL
            marginEnd = dp(6)
        }
        if (parent != null) {
            parent.addView(mark, params)
        } else {
            val strip = LinearLayout(context)
            strip.orientation = HORIZONTAL
            strip.gravity = Gravity.END or Gravity.CENTER_VERTICAL
            strip.addView(mark, params)
            addView(strip, LayoutParams(LayoutParams.MATCH_PARENT, height))
        }
    }

    private fun populateSearchResults() {
        val container = searchResultsHost ?: return
        container.removeAllViews()
        val query = searchQuery
        when {
            panelTab == CLIPBOARD -> populateClipboardSearch(container, query)
            panelTab == GIF && onlineMediaPanel() -> populateOnlineMedia(container, GiphyKind.GIF, query)
            panelTab == STICKER && onlineMediaPanel() -> populateOnlineMedia(container, GiphyKind.STICKER, query)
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
        val grid = GridView(context)
        grid.numColumns = mediaColumns(isGif)
        grid.stretchMode = GridView.STRETCH_COLUMN_WIDTH
        grid.selector = GradientDrawable()
        grid.adapter = MediaAdapter(results, isGif)
        container.addView(grid, FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }

    /**
     * Requests GIPHY trending (blank query) or search results into [container]. A failed
     * request starts a cooldown and rebuilds the panel from the bundled catalogue.
     */
    private fun populateOnlineMedia(container: FrameLayout, kind: GiphyKind, query: String) {
        val generation = ++mediaGeneration
        val trimmed = GiphyApi.limitQuery(query)
        val loading = if (trimmed.isEmpty()) R.string.giphy_loading else R.string.giphy_searching
        container.removeAllViews()
        container.addView(
            messageView(context.getString(loading)),
            FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT),
        )
        giphy.load(kind, trimmed, prefs.language) { items, failed ->
            if (generation != mediaGeneration) return@load
            if (failed || items == null) {
                GiphyRepository.enterCooldown()
                Toast.makeText(context, R.string.giphy_unreachable, Toast.LENGTH_SHORT).show()
                render()
                return@load
            }
            container.removeAllViews()
            if (items.isEmpty()) {
                val message = if (kind == GiphyKind.GIF) R.string.no_gifs_found else R.string.no_stickers_found
                container.addView(
                    messageView(context.getString(message)),
                    FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT),
                )
                return@load
            }
            val grid = GridView(context)
            grid.numColumns = mediaColumns(kind == GiphyKind.GIF)
            grid.stretchMode = GridView.STRETCH_COLUMN_WIDTH
            grid.selector = GradientDrawable()
            grid.adapter = OnlineMediaAdapter(items)
            container.addView(grid, FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        }
    }

    private fun chooseOnlineMedia(item: GiphyItem) {
        if (prefs.sound) playKeySound(context, AudioManager.FX_KEYPRESS_STANDARD)
        // One tap starts one download/insertion, even if the tile is tapped again while loading.
        if (!pendingSends.add(item.send.url)) return
        giphy.sendFile(item) { media ->
            pendingSends.remove(item.send.url)
            if (media == null) {
                Toast.makeText(context, R.string.giphy_send_failed, Toast.LENGTH_SHORT).show()
            } else {
                host.commitMedia(media.asset, media.mime)
            }
        }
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
        val searchH = tabH
        addPanelHeader(false, searchable = !isAscii)

        val toned = toneFor
        if (isAscii) {
            // The ascii groups take the place of the category row: no extra row stacked below.
            renderAsciiGroups(tabH)
        } else {
            val tabs = row(tabH)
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
        }

        val grid = GridView(context)
        val landscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        grid.numColumns = if (isAscii) { if (landscape) 4 else 2 } else { if (landscape) 14 else 8 }
        grid.stretchMode = GridView.STRETCH_COLUMN_WIDTH
        grid.selector = GradientDrawable()
        grid.adapter = ItemsAdapter(items, isAscii)
        grid.setSelection(if (toned != null) gridPosition else 0)
        addView(grid, LayoutParams(LayoutParams.MATCH_PARENT, total - searchH - tabH * 2))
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

    private fun translateModeActive() = panelTab == TRANSLATE && translateChoosing == 0

    /**
     * Translate mode, like Gboard: a language row on top and the normal keys below.
     * Typing goes straight into the editor; the text is swapped for its translation live.
     */
    private fun renderTranslatePanel() {
        if (!TranslateApi.isKnown(translateSource) || !TranslateApi.isKnown(translateTarget) ||
            translateSource == translateTarget
        ) {
            val pair = TranslateApi.defaultPair(prefs.language)
            translateSource = pair.first
            translateTarget = pair.second
        }
        if (translateChoosing != 0) {
            renderTranslateLanguages()
            return
        }
        // The language row sits above the keys; the keys keep their normal full size.
        addTranslateLanguageRow(tabHeight())
        renderKeys()
    }

    private fun addTranslateLanguageRow(height: Int) {
        val line = row(height)
        val from = pill(TranslateApi.nameFor(translateSource)) {
            translateChoosing = 1
            post { render(); fadeInBody() }
        }
        from.special = true
        from.textSizeSp = 14f
        from.contentDescription = context.getString(R.string.translate_source) + ", " + TranslateApi.nameFor(translateSource)
        line.place(from, 1.6f)
        val swap = pill("↔") { swapTranslateLanguages() }
        swap.special = true
        swap.textSizeSp = 16f
        swap.contentDescription = context.getString(R.string.translate_swap)
        line.addView(swap, LayoutParams(dp(44), LayoutParams.MATCH_PARENT))
        val to = pill(TranslateApi.nameFor(translateTarget)) {
            translateChoosing = 2
            post { render(); fadeInBody() }
        }
        to.special = true
        to.textSizeSp = 14f
        to.contentDescription = context.getString(R.string.translate_target) + ", " + TranslateApi.nameFor(translateTarget)
        line.place(to, 1.6f)
    }

    // ---- Voice typing ----

    /** Microphone button: starts listening, or stops when already on. */
    private fun toggleVoice() {
        if (voiceActive) {
            stopVoice()
            return
        }
        if (!hasMicPermission()) {
            Toast.makeText(context, R.string.voice_permission_needed, Toast.LENGTH_SHORT).show()
            return
        }
        val started = voice.start(voiceListener, Languages.of(prefs.language).locale, prefs.voiceOffline)
        if (!started) Toast.makeText(context, R.string.voice_unavailable, Toast.LENGTH_SHORT).show()
    }

    private fun hasMicPermission(): Boolean =
        context.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED

    /** Called when the keyboard window goes away (for example the app is switched away). */
    fun onKeyboardHidden() {
        stopVoice()
        cancelPendingTranslate()
        TranslateRepository.get(context).cancel()
        cancelPendingSearch()
        menuRunnable?.let(::removeCallbacks)
    }

    private fun stopVoice() {
        voicePulseAnimator?.cancel()
        voicePulseAnimator = null
        voicePulse = 0f
        if (!voiceActive && voicePartial.isEmpty()) return
        voiceActive = false
        voicePartial = ""
        // A quiet cancel; the listener ignores late callbacks because the recogniser is gone.
        voice.stop()
        invalidate()
    }

    private fun startVoicePulse() {
        voicePulseAnimator?.cancel()
        // With system animations turned off, show a steady dot instead of repainting forever.
        if (!ValueAnimator.areAnimatorsEnabled()) {
            voicePulseAnimator = null
            voicePulse = 0.5f
            invalidate()
            return
        }
        voicePulseAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 700
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.REVERSE
            addUpdateListener {
                voicePulse = it.animatedValue as Float
                if (voiceActive) invalidate()
            }
            start()
        }
    }

    /** Glass capsule above the space bar: pulsing microphone dot and the heard words. */
    private fun drawVoiceBar(canvas: Canvas) {
        val key = spaceKey
        val spaceTop = if (key != null && key.height > 0) {
            val box = Rect(0, 0, key.width, key.height)
            offsetDescendantRectToMyCoords(key, box)
            box.top.toFloat()
        } else {
            (height - rowHeight() - dp(12)).toFloat()
        }
        val w = minOf(width - dp(24), dp(240)).toFloat()
        val h = dp(46f)
        val bottom = (spaceTop - dp(5)).coerceAtLeast(h + dp(6))
        val left = (width - w) / 2f
        bubbleBox.set(left, bottom - h, left + w, bottom)
        val radius = keyRadius(prefs.shape, w, h, density)
        val layer = canvas.saveLayerAlpha(0f, 0f, width.toFloat(), height.toFloat(), 255)
        cursorBubble.style = Paint.Style.FILL
        cursorBubble.shader = null
        cursorBubble.color = palette.shadow
        canvas.drawRoundRect(bubbleBox.left + dp(1), bubbleBox.top + dp(3), bubbleBox.right - dp(1), bubbleBox.bottom + dp(3), radius, radius, cursorBubble)
        cursorBubble.color = (palette.surface and 0x00FFFFFF) or (0xE6 shl 24)
        canvas.drawRoundRect(bubbleBox, radius, radius, cursorBubble)
        cursorBubble.style = Paint.Style.STROKE
        cursorBubble.strokeWidth = 1.6f * density
        cursorBubble.color = palette.accent
        canvas.drawRoundRect(bubbleBox, radius, radius, cursorBubble)
        cursorBubble.style = Paint.Style.FILL
        // Pulsing dot on the left.
        val dotX = bubbleBox.left + dp(22f)
        val cy = bubbleBox.centerY()
        cursorBubble.color = (palette.accent and 0x00FFFFFF) or (((1f - voicePulse) * 0x99).toInt().coerceIn(0, 255) shl 24)
        canvas.drawCircle(dotX, cy, dp(7f) + voicePulse * dp(6f), cursorBubble)
        cursorBubble.color = palette.accent
        canvas.drawCircle(dotX, cy, dp(5f), cursorBubble)
        // Heard words, or a waiting label.
        val label = voicePartial.ifEmpty { context.getString(R.string.voice_listening) }
        cursorLabel.textSize = dp(14f)
        cursorLabel.color = palette.text
        val room = bubbleBox.width() - dp(46f)
        var size = dp(14f)
        var measured = cursorLabel.measureText(label)
        if (measured > room && measured > 0) {
            size *= room / measured
            cursorLabel.textSize = size
        }
        canvas.drawText(label, dotX + dp(14f) + room / 2f, cy - (cursorLabel.ascent() + cursorLabel.descent()) / 2f, cursorLabel)
        canvas.restoreToCount(layer)
    }

    // ---- Handwriting ----

    /** A drawing pad over the keys; printed letters are turned into text after a pause. */
    private fun renderHandwritingPanel() {
        val total = bodyHeight()
        val controls = tabHeight()
        val pad = HandwritingView(context, palette) { letter ->
            if (letter != null && panelTab == HANDWRITING) {
                host.type(letter.toString())
                if (prefs.haptics) performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                if (prefs.sound) playKeySound(context, AudioManager.FX_KEYPRESS_STANDARD)
            }
        }
        addView(pad, LayoutParams(LayoutParams.MATCH_PARENT, total - controls).apply {
            setMargins(dp(4), dp(4), dp(4), dp(4))
        })
        addPanelControls(controls)
    }

    // ---- Advanced text editing ----

    /** Editing keys: cursor moves, selection, clipboard, undo and redo. */
    private fun renderEditPanel() {
        val height = bodyHeight() / 3
        val first = row(height)
        fun editKey(line: LinearLayout, label: String, description: String, action: () -> Unit) {
            val key = pill(label) { action(); post { render() } }
            key.special = true
            key.textSizeSp = 14f
            key.contentDescription = description
            line.place(key, 1f)
        }
        editKey(first, "←", context.getString(R.string.cursor_left)) { host.moveCursor(true) }
        editKey(first, "→", context.getString(R.string.cursor_right)) { host.moveCursor(false) }
        editKey(first, context.getString(R.string.edit_delete_word), context.getString(R.string.edit_delete_word)) { host.deleteWord() }
        editKey(first, context.getString(R.string.edit_select_all), context.getString(R.string.edit_select_all)) { host.selectAll() }
        val second = row(height)
        editKey(second, context.getString(R.string.copy), context.getString(R.string.copy)) { host.copySelection() }
        editKey(second, context.getString(R.string.cut), context.getString(R.string.cut)) { host.cutSelection() }
        editKey(second, context.getString(R.string.edit_paste), context.getString(R.string.edit_paste)) { host.pasteClipboard() }
        editKey(second, context.getString(R.string.share), context.getString(R.string.share)) { host.shareSelection() }
        val third = row(height)
        editKey(third, context.getString(R.string.edit_undo), context.getString(R.string.edit_undo)) { host.undo() }
        editKey(third, context.getString(R.string.edit_redo), context.getString(R.string.edit_redo)) { host.redo() }
        editKey(third, "ABC", context.getString(R.string.letters)) { openPanel(-1) }
        editKey(third, "⌫", context.getString(R.string.backspace)) { host.backspace() }
    }

    private fun translateFieldBackground(active: Boolean) = GradientDrawable(
        GradientDrawable.Orientation.TOP_BOTTOM,
        intArrayOf(palette.keyTop, palette.keyBottom),
    ).apply {
        cornerRadius = dp(intArrayOf(16, 10, 6)[prefs.shape.coerceIn(0, 2)]).toFloat()
        setStroke(dp(1), if (active) palette.accent else palette.border)
    }

    private fun cancelPendingTranslate() {
        translatePending?.let(::removeCallbacks)
        translatePending = null
    }

    /**
     * Live translation: waits for a short pause in typing, then asks MyMemory. An empty
     * text clears the result; older requests are dropped by their generation number.
     */
    private fun autoTranslate() {
        cancelPendingTranslate()
        translateGeneration++
        if (translateInput.isBlank()) {
            translateResult = ""
            translateState = TRANSLATE_IDLE
            return
        }
        translateState = TRANSLATE_LOADING
        val runnable = Runnable { startTranslate() }
        translatePending = runnable
        postDelayed(runnable, TRANSLATE_DELAY_MS)
    }

    /** Language chooser inside the translate panel: a title and a grid of native names. */
    private fun renderTranslateLanguages() {
        val total = bodyHeight()
        val tabH = tabHeight()
        val head = row(tabH)
        val back = pill("") { translateChoosing = 0; post { render(); fadeInBody() } }
        back.icon = R.drawable.ic_back
        back.special = true
        back.contentDescription = context.getString(R.string.close_search)
        head.addView(back, LayoutParams(dp(42), LayoutParams.MATCH_PARENT))
        val title = TextView(context)
        title.gravity = Gravity.CENTER_VERTICAL or Gravity.START
        title.typeface = face
        title.textSize = 15f
        title.setTextColor(palette.text)
        title.setPadding(dp(10), 0, dp(10), 0)
        title.text = context.getString(if (translateChoosing == 1) R.string.translate_source else R.string.translate_target)
        head.addView(title, LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))
        val grid = GridView(context)
        val landscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        grid.numColumns = if (landscape) 4 else 3
        grid.stretchMode = GridView.STRETCH_COLUMN_WIDTH
        grid.selector = GradientDrawable()
        grid.horizontalSpacing = dp(4)
        grid.verticalSpacing = dp(4)
        grid.setPadding(dp(6), dp(4), dp(6), dp(6))
        grid.clipToPadding = false
        grid.adapter = LanguageAdapter(TranslateApi.languages)
        addView(grid, LayoutParams(LayoutParams.MATCH_PARENT, (total - tabH * 2).coerceAtLeast(tabH)))
        val controls = row(tabH)
        val abc = pill("ABC") { openPanel(-1) }
        abc.special = true
        abc.textSizeSp = 16f
        controls.place(abc, 1f)
    }

    /** Puts text into the editor in place of what this session last wrote there. */
    private fun showTranslateInEditor(text: String) {
        val shown = translateCommitted
        if (shown.isNotEmpty()) {
            if (host.textBeforeCursor(shown.length) == shown) {
                host.replaceChars(shown.length, text)
            } else {
                // The caret moved or the field changed elsewhere: write here and start over.
                if (text.isNotEmpty()) host.type(text)
            }
        } else if (text.isNotEmpty()) {
            host.type(text)
        }
        translateCommitted = text
    }

    /** Drops the session: what is already in the editor stays, the typing state is cleared. */
    private fun stopTranslateSession() {
        cancelPendingTranslate()
        translateGeneration++
        translateInput = ""
        translateResult = ""
        translateCommitted = ""
        translateState = TRANSLATE_IDLE
        translateFailedShown = false
    }

    /** Asks MyMemory for the source text; a fresh answer replaces the source shown in the field. */
    private fun startTranslate() {
        cancelPendingTranslate()
        val text = translateInput.trim()
        if (text.isEmpty() || translateSource == translateTarget) return
        val id = ++translateGeneration
        translateState = TRANSLATE_LOADING
        TranslateRepository.get(context).translate(text, translateSource, translateTarget) { value ->
            if (id != translateGeneration || !translateModeActive()) return@translate
            if (value == null) {
                if (translateState != TRANSLATE_FAILED) {
                    translateState = TRANSLATE_FAILED
                    if (!translateFailedShown) {
                        translateFailedShown = true
                        Toast.makeText(context, R.string.translate_failed, Toast.LENGTH_SHORT).show()
                    }
                }
                return@translate
            }
            translateFailedShown = false
            translateState = TRANSLATE_DONE
            translateResult = value
            val shown = translateCommitted
            if (shown.isEmpty() || host.textBeforeCursor(shown.length) != shown) return@translate
            host.replaceChars(shown.length, value)
            translateCommitted = value
        }
    }

    private fun translateKeyLetter(key: Key) {
        val shifted = shift.isUpper && key.shifted != null
        val label = if (shifted) key.shifted!! else key.label
        if (label.isEmpty()) return
        val letter = label.all { it.isLetter() }
        val text = if (!shifted && letter && shift.isUpper) label.uppercase(locale) else label
        if (translateAppend(text) && letter && shift.isUpper) {
            shift.consume()
            refreshShift()
        }
    }

    /** Types a letter or space into the editor at once; the translation follows after a pause. */
    private fun translateAppend(text: String): Boolean {
        if (!translateModeActive()) return false
        if (text == " " && (translateInput.isEmpty() || translateInput.endsWith(" "))) return false
        if (translateInput.length + text.length > TranslateApi.MAX_INPUT_CHARS) return false
        translateInput += text
        showTranslateInEditor(translateInput)
        autoTranslate()
        return true
    }

    private fun translateBackspace() {
        if (!translateModeActive()) return
        if (translateInput.isEmpty()) {
            host.backspace()
            return
        }
        val cut = translateInput.offsetByCodePoints(translateInput.length, -1)
        translateInput = translateInput.substring(0, cut)
        showTranslateInEditor(translateInput)
        autoTranslate()
    }

    private fun deleteTranslateWord() {
        if (translateInput.isEmpty()) {
            host.deleteWord()
            return
        }
        var cut = translateInput.length
        while (cut > 0 && translateInput[cut - 1] == ' ') cut--
        val wordEnd = cut
        while (cut > 0 && translateInput[cut - 1] != ' ') cut--
        translateInput = translateInput.substring(0, if (cut == wordEnd) 0 else cut)
        showTranslateInEditor(translateInput)
        autoTranslate()
    }

    /** Enter keeps the translated text in the field and starts a fresh sentence on the next line. */
    private fun translateEnter() {
        stopTranslateSession()
        host.enter()
    }

    private fun chooseTranslateLanguage(code: String) {
        if (translateChoosing == 1) {
            if (code == translateTarget) translateTarget = translateSource
            translateSource = code
        } else {
            if (code == translateSource) translateSource = translateTarget
            translateTarget = code
        }
        prefs.translateFrom = translateSource
        prefs.translateTo = translateTarget
        cancelPendingTranslate()
        translateGeneration++
        translateChoosing = 0
        translateFailedShown = false
        val hasText = translateInput.isNotBlank()
        if (hasText) {
            translateResult = ""
            translateState = TRANSLATE_LOADING
            showTranslateInEditor(translateInput)
        } else {
            translateState = TRANSLATE_IDLE
        }
        post { render(); fadeInBody() }
        if (hasText) {
            val runnable = Runnable { startTranslate() }
            translatePending = runnable
            postDelayed(runnable, TRANSLATE_DELAY_MS)
        }
    }

    /** Swap button: trades the languages, and a finished result with the source text. */
    private fun swapTranslateLanguages() {
        val oldSource = translateSource
        translateSource = translateTarget
        translateTarget = oldSource
        prefs.translateFrom = translateSource
        prefs.translateTo = translateTarget
        cancelPendingTranslate()
        translateGeneration++
        translateChoosing = 0
        translateFailedShown = false
        val hasText = translateInput.isNotBlank()
        if (hasText && translateState == TRANSLATE_DONE && translateResult.isNotEmpty()) {
            val oldInput = translateInput
            translateInput = translateResult
            translateResult = oldInput
            showTranslateInEditor(translateResult)
            post { render() }
        } else if (hasText) {
            translateResult = ""
            translateState = TRANSLATE_LOADING
            showTranslateInEditor(translateInput)
            post { render() }
            val runnable = Runnable { startTranslate() }
            translatePending = runnable
            postDelayed(runnable, TRANSLATE_DELAY_MS)
        } else {
            translateResult = ""
            translateState = TRANSLATE_IDLE
            post { render() }
        }
    }

    private fun renderMediaPanel(isGif: Boolean) {
        if (searchOpen) {
            renderSearchPanel()
            return
        }
        if (onlineMediaPanel()) {
            renderOnlineMediaPanel(isGif)
            return
        }
        val total = bodyHeight()
        val tabH = tabHeight()
        addPanelHeader(false)
        val categories = if (isGif) GifData.categories else StickerData.categories
        // The user's own sticker packs follow the built-in categories as extra tabs.
        val packs = if (isGif) emptyList() else StickerPacks.load(context)
        val entries = ArrayList<Pair<String, List<MediaItem>>>()
        categories.forEach { entries += mediaCategoryTitle(it.key) to it.items }
        packs.forEach { entries += it.name to StickerPacks.items(it) }
        val selected = (if (isGif) gifCategory else stickerCategory).coerceIn(0, entries.lastIndex)
        val tabs = row(tabH)
        entries.forEachIndexed { index, entry ->
            val title = entry.first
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
        if (!isGif) {
            // "+" opens settings, where own sticker packs are created and filled.
            val add = pill("+") { host.openSettings() }
            add.special = true
            add.textSizeSp = 18f
            add.contentDescription = context.getString(R.string.new_sticker_pack)
            tabs.place(add, 0.8f)
        }
        val grid = GridView(context)
        grid.numColumns = mediaColumns(isGif)
        grid.stretchMode = GridView.STRETCH_COLUMN_WIDTH
        grid.selector = GradientDrawable()
        grid.adapter = MediaAdapter(entries[selected].second, isGif)
        addView(grid, LayoutParams(LayoutParams.MATCH_PARENT, total - tabH * 3))
        addPanelControls(tabH)
    }

    /** Online GIF/sticker browse: search row, a Trending tab with the GIPHY mark, and the results. */
    private fun renderOnlineMediaPanel(isGif: Boolean) {
        val kind = if (isGif) GiphyKind.GIF else GiphyKind.STICKER
        val total = bodyHeight()
        val tabH = tabHeight()
        addPanelHeader(false)
        val packs = if (isGif) emptyList() else StickerPacks.load(context)
        // Index 0 is the GIPHY trending list; 1.. are the user's own sticker packs.
        val selectedPack = stickerCategory.coerceIn(0, packs.size)
        val tabs = row(tabH)
        fun tabItem(title: String, selected: Boolean, action: () -> Unit) {
            val tab = pill(title) { action() }
            tab.special = true
            tab.accented = selected
            tab.textSizeSp = 14f
            tab.contentDescription = title
            tabs.place(tab, 1f)
        }
        tabItem(context.getString(R.string.giphy_trending), selectedPack == 0) {
            stickerCategory = 0
            GiphyRepository.resetCooldown()
            post { render(); slideInGrid(-1) }
        }
        packs.forEachIndexed { index, pack ->
            tabItem(pack.name, selectedPack == index + 1) {
                stickerCategory = index + 1
                post { render(); slideInGrid(if (index + 1 > selectedPack) 1 else -1) }
            }
        }
        if (!isGif) {
            val add = pill("+") { host.openSettings() }
            add.special = true
            add.textSizeSp = 18f
            add.contentDescription = context.getString(R.string.new_sticker_pack)
            tabs.place(add, 0.8f)
        }
        if (packs.isEmpty()) addAttributionMark(tabH, tabs)
        val host = FrameLayout(context)
        addView(host, LayoutParams(LayoutParams.MATCH_PARENT, total - tabH * 3))
        if (selectedPack == 0) {
            populateOnlineMedia(host, kind, "")
        } else {
            val grid = GridView(context)
            grid.numColumns = mediaColumns(false)
            grid.stretchMode = GridView.STRETCH_COLUMN_WIDTH
            grid.selector = GradientDrawable()
            grid.adapter = MediaAdapter(StickerPacks.items(packs[selectedPack - 1]), false)
            host.addView(grid, FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        }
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
        post { if (searchInputActive()) syncSearch() else render() }
    }

    private fun renderClipboard() {
        val total = bodyHeight()
        val controlHeight = tabHeight()
        addSearchRow(false)
        val listHeight = total - controlHeight * 2
        val clips = host.clips()
        val empty = if (clips.isEmpty()) context.getString(R.string.clipboard_empty) else null
        addView(clipboardList(clips, empty), LayoutParams(LayoutParams.MATCH_PARENT, listHeight))
        addClipboardControls(controlHeight)
    }

    private fun addClipboardControls(controlHeight: Int) {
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
        if (searchInputActive()) {
            addSearchRow(true)
            renderSearchBoard()
            return
        }
        addSearchRow(true, resultsMode = true)
        val container = FrameLayout(context)
        searchResultsHost = container
        addView(container, LayoutParams(LayoutParams.MATCH_PARENT, total - tabH * 2))
        populateSearchResults()
        addClipboardControls(tabH)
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
            val params = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
            params.setMargins(dp(4), dp(3), dp(4), dp(3))
            if (action == null) {
                list.addView(cell, params)
                return
            }
            cell.background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(palette.keyTop, palette.keyBottom),
            ).apply { cornerRadius = dp(12).toFloat(); setStroke(dp(1), palette.border) }
            cell.setOnClickListener { action() }
            val pinned = value in host.pinnedClips()
            val pin = pill("") {
                host.toggleClipPin(value)
                post { render() }
            }
            pin.icon = R.drawable.ic_pin
            pin.special = true
            pin.accented = pinned
            pin.contentDescription = context.getString(if (pinned) R.string.unpin_clip else R.string.pin_clip)
            val line = LinearLayout(context).apply {
                orientation = HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            line.addView(cell, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
            line.addView(pin, LayoutParams(dp(50), dp(46)))
            list.addView(line, params)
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

    /** GIF cells are larger and fewer per row; sticker cells keep the key-tile grid. */
    private fun mediaColumns(isGif: Boolean): Int {
        val landscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        return if (isGif) {
            if (landscape) 7 else 4
        } else {
            if (landscape) 10 else 6
        }
    }

    private fun gifCellHeight(): Int =
        dp(if (resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE) 58 else 72)

    /** Grid cells for GIPHY results: previews play in place, taps download and insert the file. */
    private inner class OnlineMediaAdapter(val items: List<GiphyItem>) : BaseAdapter() {
        override fun getCount() = items.size
        override fun getItem(position: Int) = items[position]
        override fun getItemId(position: Int) = position.toLong()

        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val item = items[position]
            val gif = convertView as? GifView ?: GifView(context).apply {
                if (item.kind == GiphyKind.GIF) {
                    // GIFs sit on the panel background with spacing and no key tile behind them.
                    setPadding(dp(4), dp(4), dp(4), dp(4))
                    layoutParams = AbsListView.LayoutParams(LayoutParams.MATCH_PARENT, gifCellHeight())
                } else {
                    setPadding(dp(7), dp(7), dp(7), dp(7))
                    background = mediaCellBackground()
                    layoutParams = AbsListView.LayoutParams(LayoutParams.MATCH_PARENT, dp(56))
                }
            }
            val tag = item.preview.url
            gif.tag = tag
            gif.clearSource()
            gif.contentDescription = item.title.ifEmpty {
                context.getString(if (item.kind == GiphyKind.GIF) R.string.gif else R.string.stickers)
            }
            gif.setOnClickListener { chooseOnlineMedia(item) }
            giphy.previewFile(item) { file, mime ->
                if (gif.tag != tag || file == null) return@previewFile
                gif.setFile(file, mime)
            }
            return gif
        }
    }

    private inner class MediaAdapter(val items: List<MediaItem>, val isGif: Boolean) : BaseAdapter() {
        override fun getCount() = items.size
        override fun getItem(position: Int) = items[position]
        override fun getItemId(position: Int) = position.toLong()

        /** One grid column's width, taken from the keyboard itself, not from the screen. */
        private val cellWidth: Int by lazy {
            val available = if (width > 0) width - paddingLeft - paddingRight
            else resources.displayMetrics.widthPixels - paddingLeft - paddingRight
            (available / mediaColumns(isGif)).coerceAtLeast(dp(44))
        }

        /**
         * A sticker tile follows the picture's own shape, so the border around it has no
         * empty strip: a wide picture gets a short tile, a tall one a taller tile. The
         * height stays inside [46dp, 120dp] so every tile is still easy to tap.
         */
        private fun stickerCellHeight(bitmap: Bitmap?): Int {
            if (bitmap == null || bitmap.width <= 0 || bitmap.height <= 0) return dp(56)
            val inner = (cellWidth - dp(14)).coerceAtLeast(dp(24))
            val height = (inner * bitmap.height.toFloat() / bitmap.width).roundToInt() + dp(14)
            return height.coerceIn(dp(46), dp(120))
        }

        // GridView measures its first cell before layout and flags its LayoutParams with
        // forceAdd so the cell is attached on layout. Rebinding must keep that same
        // LayoutParams object, or the cell is recycled without ever being attached and
        // its clicks are lost.
        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val item = items[position]
            val view: View = if (isGif) {
                val gif = convertView as? GifView ?: GifView(context).apply {
                    // GIFs sit on the panel background with spacing and no key tile behind them.
                    setPadding(dp(4), dp(4), dp(4), dp(4))
                    layoutParams = AbsListView.LayoutParams(LayoutParams.MATCH_PARENT, gifCellHeight())
                }
                gif.setAsset(item.asset)
                gif.contentDescription = item.label
                gif.setOnClickListener { chooseMedia(item) }
                gif
            } else {
                val bitmap = StickerImages.load(context, item.asset)
                val height = stickerCellHeight(bitmap)
                val sticker = convertView as? StickerView ?: StickerView(context).apply {
                    scaleType = ImageView.ScaleType.FIT_CENTER
                    setPadding(dp(7), dp(7), dp(7), dp(7))
                    background = mediaCellBackground()
                    layoutParams = AbsListView.LayoutParams(LayoutParams.MATCH_PARENT, height)
                }
                // Same LayoutParams object, new height: the tile grows or shrinks with the
                // picture, and a recycled cell picks up the shape of the sticker it now shows.
                (sticker.layoutParams as? AbsListView.LayoutParams)?.height = height
                sticker.setImageBitmap(bitmap)
                sticker.contentDescription = item.label
                sticker.setOnClickListener { chooseMedia(item) }
                sticker
            }
            return view
        }
    }

    /** Language cells in the translate panel chooser: plain TextViews so the grid scrolls. */
    private inner class LanguageAdapter(val items: List<TranslateLanguage>) : BaseAdapter() {
        override fun getCount() = items.size
        override fun getItem(position: Int) = items[position]
        override fun getItemId(position: Int) = position.toLong()

        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val cell = convertView as? TextView ?: TextView(context).apply {
                gravity = Gravity.CENTER
                maxLines = 1
                typeface = face
                setAutoSizeTextTypeUniformWithConfiguration(11, 15, 1, TypedValue.COMPLEX_UNIT_SP)
                setPadding(dp(8), 0, dp(8), 0)
                background = translateFieldBackground(false)
                layoutParams = AbsListView.LayoutParams(LayoutParams.MATCH_PARENT, dp(44))
            }
            val lang = items[position]
            val selected = if (translateChoosing == 1) lang.code == translateSource else lang.code == translateTarget
            cell.text = lang.name
            cell.setTextColor(if (selected) palette.accent else palette.text)
            cell.contentDescription = lang.name + if (selected) ", selected" else ""
            cell.setOnClickListener { chooseTranslateLanguage(lang.code) }
            return cell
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

/**
 * The copied-text chip. It draws an opaque plate in the key shape, so the toolbar icons
 * can never sit behind the text.
 */
class GlassChip(context: Context) : LinearLayout(context) {
    var radius = 0f
    var plateTop = 0
    var plateBottom = 0
    var rimColor = 0

    private val plate = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val box = RectF()

    init {
        // A ViewGroup skips onDraw unless this is cleared, and the plate is the onDraw.
        setWillNotDraw(false)
    }

    override fun onDraw(canvas: Canvas) {
        box.set(0f, 0f, width.toFloat(), height.toFloat())
        if (box.isEmpty) return
        plate.shader = LinearGradient(
            0f, 0f, 0f, height.toFloat(), plateTop, plateBottom, Shader.TileMode.CLAMP,
        )
        canvas.drawRoundRect(box, radius, radius, plate)
        rim.color = rimColor
        rim.strokeWidth = resources.displayMetrics.density
        canvas.drawRoundRect(box, radius, radius, rim)
    }
}

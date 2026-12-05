// Copyright (c) 2026 Rıdvan. MIT License.
package com.liquidpill.keyboard.ui

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Shader
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.media.AudioManager
import android.graphics.drawable.GradientDrawable
import android.os.SystemClock
import android.text.TextUtils
import android.widget.ScrollView
import android.widget.TextView
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.DecelerateInterpolator
import android.widget.AbsListView
import android.widget.BaseAdapter
import android.widget.GridView
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import com.liquidpill.keyboard.R
import com.liquidpill.keyboard.core.*
import java.util.Locale

/** What the keyboard needs from whoever owns it (the IME, or the settings preview). */
interface KeyboardHost {
    fun type(text: String)
    fun backspace()
    fun enter()
    fun chooseKeyboard()
    fun openSettings()
    fun clips(): List<String> = emptyList()
    fun clearClips() {}
}

@SuppressLint("ViewConstructor")
class KeyboardView(context: Context, private val host: KeyboardHost) : LinearLayout(context) {

    private companion object { const val CLIPBOARD = -2 }

    private val prefs = Prefs(context)
    private val palette = Palette.of(context, prefs.theme)
    private val density = resources.displayMetrics.density
    private val shift = ShiftState()

    private var page = Page.LETTERS
    private var kind = FieldKind.TEXT
    private var enterLabel = "⏎"
    /** -1 = keyboard; otherwise the emoji tab, where categories.size is ASCII. */
    private var panelTab = -1
    private var asciiGroup = 0
    private val recentTab = EmojiData.categories.size + 1
    /** The emoji whose skin tones are on offer, if any. */
    private var toneFor: String? = null
    private val letterKeys = mutableListOf<Pair<PillKeyView, String>>()
    private val locale = Locale.forLanguageTag(if (prefs.turkish) "tr" else "en")
    private var shiftKey: PillKeyView? = null

    private val face = keyTypeface(prefs.bold)

    /** One pop-up letter; [progress] runs from 0 (inside the key) to 1 (fully risen). */
    private class Popup(val key: PillKeyView, val label: String) {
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
    }

    private val backdrop = Backdrop.load(context, prefs.background, prefs.blur)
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
        val r = 28 * density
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

    /** The enlarged letters that rise above pressed keys. */
    override fun dispatchDraw(canvas: Canvas) {
        super.dispatchDraw(canvas)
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

    private fun preview(key: PillKeyView, down: Boolean) {
        if (down) {
            popups.filter { it.key === key }.forEach(::drop)
            val popup = Popup(key, key.label)
            popups += popup
            move(popup, 1f, 130)
        } else {
            val popup = popups.lastOrNull { it.key === key && it.leave == null } ?: return
            // Even a very quick tap finishes rising before it starts to leave.
            val wait = maxOf(0L, 120 - (SystemClock.uptimeMillis() - popup.shownAt))
            popup.leave = Runnable { move(popup, 0f, 190) }.also { postDelayed(it, wait) }
        }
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

    /** Resets to the right page for a newly focused field. */
    fun configure(kind: FieldKind, enterLabel: String) {
        this.kind = kind
        this.enterLabel = enterLabel
        page = if (kind == FieldKind.NUMBER) Page.NUMPAD else Page.LETTERS
        panelTab = -1
        shift.reset()
        render()
    }

    fun autoShift(capitalise: Boolean) {
        shift.auto(capitalise)
        refreshShift()
    }

    private fun dp(v: Int) = (v * density).toInt()

    private fun rowHeight(): Int {
        val landscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        val base = if (landscape) intArrayOf(36, 40, 44) else intArrayOf(49, 55, 61)
        return dp(base[prefs.size.coerceIn(0, 2)])
    }

    private fun numberRowHeight() = if (prefs.numberRow) rowHeight() * 4 / 5 else 0

    /** Height below the toolbar; every page and panel uses the same, so nothing jumps. */
    private fun bodyHeight() = rowHeight() * 4 + numberRowHeight()

    private fun render() {
        popups.toList().forEach(::drop)
        removeAllViews()
        letterKeys.clear()
        shiftKey = null
        renderToolbar()
        when {
            panelTab == CLIPBOARD -> renderClipboard()
            panelTab >= 0 -> renderPanel()
            else -> renderKeys()
        }
    }

    private fun row(height: Int) = LinearLayout(context).also {
        it.orientation = HORIZONTAL
        it.isMotionEventSplittingEnabled = true
        addView(it, LayoutParams(LayoutParams.MATCH_PARENT, height))
    }

    private fun pill(label: String, onPress: () -> Unit) = PillKeyView(context, palette, prefs.haptics).also {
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

    private fun renderToolbar() {
        val landscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        val bar = row(dp(if (landscape) 32 else 40))
        bar.background = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(palette.specialTop, palette.specialBottom),
        ).apply { cornerRadius = dp(intArrayOf(24, 12, 4)[prefs.shape.coerceIn(0, 2)]).toFloat()
            if (!prefs.clearKeys) setStroke(dp(1), palette.border)
        }
        (bar.layoutParams as LayoutParams).setMargins(dp(2), 0, dp(2), dp(3))
        fun item(name: String, icon: Int, selected: Boolean, action: () -> Unit) {
            val button = pill("", action)
            button.icon = icon
            button.flat = true
            button.underlined = selected
            button.contentDescription = name
            bar.place(button, 1f)
        }
        val ascii = EmojiData.categories.size
        item("Number pad", R.drawable.ic_grid, panelTab == -1 && page == Page.NUMPAD) {
            panelTab = -1
            show(if (page == Page.NUMPAD) Page.LETTERS else Page.NUMPAD)
        }
        val inEmoji = panelTab in 0 until ascii || panelTab == recentTab
        item("Emoji", R.drawable.ic_emoji, inEmoji) {
            openPanel(if (inEmoji) -1 else firstEmojiTab())
        }
        item("ASCII emoticons", R.drawable.ic_ascii, panelTab == ascii) {
            openPanel(if (panelTab == ascii) -1 else ascii)
        }
        item("Clipboard", R.drawable.ic_clipboard, panelTab == CLIPBOARD) {
            openPanel(if (panelTab == CLIPBOARD) -1 else CLIPBOARD)
        }
        item("Keyboard settings", R.drawable.ic_settings, false) { host.openSettings() }
    }

    private fun renderKeys() {
        val rows = Layouts.rows(page, kind, prefs.numberRow)
        val numbersOnTop = page == Page.LETTERS && prefs.numberRow
        rows.forEachIndexed { index, keys ->
            val height = when {
                !numbersOnTop -> bodyHeight() / rows.size
                index == 0 -> numberRowHeight()
                else -> rowHeight()
            }
            val line = row(height)
            for (key in keys) {
                if (key.code == Code.GAP) line.place(View(context), key.weight) else line.place(keyView(key), key.weight)
            }
        }
        refreshShift()
    }

    private fun keyView(key: Key): PillKeyView {
        val view = pill(if (key.code == Code.ENTER) enterLabel else key.label) {}
        view.special = key.code != Code.TEXT && key.code != Code.SPACE
        if (key.code != Code.TEXT) view.textSizeSp = 17f
        if (key.code == Code.SPACE) {
            view.textSizeSp = 14f
            view.label = if (prefs.turkish) "Türkçe" else "English"
        }
        view.icon = when (key.code) {
            Code.BACKSPACE -> R.drawable.ic_backspace
            Code.EMOJI -> R.drawable.ic_emoji
            Code.ENTER -> if (enterLabel == "⏎") R.drawable.ic_enter else 0
            else -> 0
        }
        view.contentDescription = when (key.code) {
            Code.SHIFT -> "Shift"
            Code.BACKSPACE -> "Backspace"
            Code.ENTER -> "Enter"
            Code.EMOJI -> "Emoji, hold to switch keyboard"
            Code.SPACE -> "Space"
            else -> key.label
        }
        view.onPress = when (key.code) {
            Code.TEXT -> ({
                val letter = key.label.single().isLetter()
                host.type(if (letter && shift.isUpper) key.label.uppercase(locale) else key.label)
                if (letter) { shift.consume(); refreshShift() }
            })
            Code.SPACE -> ({ host.type(" ") })
            Code.SHIFT -> ({ shift.tap(SystemClock.uptimeMillis()); refreshShift() })
            Code.BACKSPACE -> ({ host.backspace() })
            Code.ENTER -> ({ host.enter() })
            Code.EMOJI -> ({ openPanel(firstEmojiTab()) })
            Code.TO_LETTERS -> ({ show(Page.LETTERS) })
            Code.TO_NUMBERS -> ({ show(Page.NUMBERS) })
            Code.TO_SYMBOLS -> ({ show(Page.SYMBOLS) })
            Code.GAP -> ({})
        }
        view.repeats = key.code == Code.BACKSPACE
        if (page == Page.LETTERS && key.label.singleOrNull()?.isDigit() == true) view.textSizeSp = 22f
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
        val alternate = if (prefs.turkish && page == Page.LETTERS) Layouts.turkishHold[key.label] else null
        if (alternate != null) view.onHold = {
            host.type(if (shift.isUpper) alternate.uppercase(locale) else alternate)
            shift.consume()
            refreshShift()
        }
        if (page == Page.LETTERS && key.code == Code.TEXT && key.label.single().isLetter()) letterKeys += view to key.label
        // Keys with a hold action must wait for the lift to tell a tap from a hold.
        view.immediate = view.onHold == null &&
            (key.code == Code.TEXT || key.code == Code.SPACE || key.code == Code.BACKSPACE || key.code == Code.SHIFT)
        return view
    }

    private fun refreshShift() {
        for ((view, base) in letterKeys) {
            view.label = if (shift.isUpper) base.uppercase(locale) else base
            view.contentDescription = view.label
        }
        shiftKey?.let {
            it.icon = if (shift.value == Shift.LOCKED) R.drawable.ic_caps else R.drawable.ic_shift
            it.accented = shift.value != Shift.OFF
            it.contentDescription = when (shift.value) {
                Shift.OFF -> "Shift off"
                Shift.ONCE -> "Shift on"
                Shift.LOCKED -> "Caps lock"
            }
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
        post { render(); fadeInBody() }
    }

    private fun renderPanel() {
        val total = bodyHeight()
        val tabHeight = rowHeight() * 4 / 5
        val isAscii = panelTab == EmojiData.categories.size
        val items = if (isAscii) EmojiData.asciiGroups[asciiGroup].items else if (panelTab == recentTab) EmojiUsage(prefs.emojiUsage).items
            else supported(panelTab)

        val tabs = row(tabHeight)
        val toned = toneFor
        if (toned != null) renderTones(tabs, toned) else {
        val recent = pill("") { openPanel(recentTab) }
        recent.icon = R.drawable.ic_tab_recent
        recent.contentDescription = if (prefs.turkish) "Son kullanılanlar" else "Recently used"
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
        asciiTab.contentDescription = "ASCII emoticons"
        asciiTab.special = true
        asciiTab.accented = isAscii
        asciiTab.textSizeSp = 14f
        tabs.place(asciiTab, 1.3f)
        }

        val chipHeight = if (isAscii) tabHeight * 4 / 5 else 0
        if (isAscii) renderAsciiGroups(chipHeight)

        val grid = GridView(context)
        val landscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        grid.numColumns = if (isAscii) { if (landscape) 4 else 2 } else { if (landscape) 14 else 8 }
        grid.stretchMode = GridView.STRETCH_COLUMN_WIDTH
        grid.selector = GradientDrawable()
        grid.adapter = ItemsAdapter(items, isAscii)
        grid.setSelection(if (toned != null) gridPosition else 0)
        addView(grid, LayoutParams(LayoutParams.MATCH_PARENT, total - tabHeight * 2 - chipHeight))

        val controls = row(tabHeight)
        controls.gravity = Gravity.CENTER
        val abc = pill("ABC") { openPanel(-1) }
        val space = pill("space") { host.type(" ") }
        val delete = pill("⌫") { host.backspace() }
        delete.contentDescription = "Backspace"
        delete.repeats = true
        val enter = pill(enterLabel) { host.enter() }
        enter.contentDescription = "Enter"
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
                asciiGroup = index
                post { render() }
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
        if (panelTab == CLIPBOARD) post { render() }
    }

    private fun renderClipboard() {
        val controlHeight = rowHeight() * 4 / 5
        val listHeight = bodyHeight() - controlHeight
        val clips = host.clips()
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
                ).apply { cornerRadius = dp(22).toFloat(); setStroke(dp(1), palette.border) }
                cell.setOnClickListener { action() }
            }
            val params = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
            params.setMargins(dp(4), dp(3), dp(4), dp(3))
            list.addView(cell, params)
        }
        if (clips.isEmpty()) {
            entry(if (prefs.turkish) "Pano boş. Bir metin kopyala." else "Clipboard is empty. Copy some text.", null)
        }
        for (clip in clips) entry(clip) { host.type(clip) }
        val scroller = ScrollView(context)
        scroller.addView(list)
        addView(scroller, LayoutParams(LayoutParams.MATCH_PARENT, listHeight))

        val controls = row(controlHeight)
        val abc = pill("ABC") { openPanel(-1) }
        val delete = pill("⌫") { host.backspace() }
        delete.icon = R.drawable.ic_backspace
        delete.contentDescription = "Backspace"
        delete.repeats = true
        val clear = pill(if (prefs.turkish) "Temizle" else "Clear") {
            host.clearClips()
            post { render() }
        }
        listOf(abc, delete, clear).forEach { it.special = true; it.textSizeSp = 15f }
        controls.place(abc, 1f)
        controls.place(clear, 2f)
        controls.place(delete, 1f)
    }

    private inner class ItemsAdapter(val items: List<String>, val ascii: Boolean) : BaseAdapter() {
        override fun getCount() = items.size
        override fun getItem(position: Int) = items[position]
        override fun getItemId(position: Int) = position.toLong()

        // A GridView must be able to scroll from a touch that starts on a cell, so
        // cells are plain TextViews rather than PillKeyViews.
        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val cell = convertView as? android.widget.TextView ?: android.widget.TextView(context).apply {
                gravity = Gravity.CENTER
                maxLines = 1
                textSize = if (ascii) 15f else 24f
                if (ascii) {
                    setAutoSizeTextTypeUniformWithConfiguration(9, 15, 1, TypedValue.COMPLEX_UNIT_SP)
                    setPadding(dp(8), 0, dp(8), 0)
                }
                setTextColor(palette.text)
                typeface = face
                layoutParams = AbsListView.LayoutParams(LayoutParams.MATCH_PARENT, dp(44))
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
                cell.background = android.graphics.drawable.InsetDrawable(
                    GradientDrawable(
                        GradientDrawable.Orientation.TOP_BOTTOM,
                        intArrayOf(palette.keyTop, palette.keyBottom),
                    ).apply { cornerRadius = dp(22).toFloat(); setStroke(dp(1), palette.border) },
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

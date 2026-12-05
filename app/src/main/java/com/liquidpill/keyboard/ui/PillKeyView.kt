// Copyright (c) 2026 Rıdvan. MIT License.
package com.liquidpill.keyboard.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.animation.DecelerateInterpolator

/**
 * One glass capsule. The view fills its whole cell and draws the pill inset,
 * so the visible gaps between keys are still touchable.
 */
@SuppressLint("ViewConstructor")
class PillKeyView(
    context: Context,
    private val palette: Palette,
    private val haptics: Boolean,
) : View(context) {

    var label: String = ""
        set(v) { field = v; invalidate() }
    var accented = false
        set(v) { field = v; rebuildShader(); invalidate() }
    var special = false
        set(v) { field = v; rebuildShader(); invalidate() }
    var textSizeSp = 25f
    /** Drawn instead of the label when set. */
    var icon = 0
        set(v) {
            field = v
            drawable = if (v == 0) null else context.getDrawable(v)?.mutate()
            invalidate()
        }
    private var drawable: Drawable? = null
    /** Toolbar buttons have no capsule; a selected one is underlined. */
    var flat = false
    var shape = 0
    var clear = false
        set(v) { field = v; rebuildShader(); invalidate() }
    /** An AudioManager key effect, or null for silence. */
    var sound: Int? = null
    var typeface: Typeface? = null
        set(v) { field = v; text.typeface = v; invalidate() }
    var underlined = false

    /** Backspace repeats while held. */
    var repeats = false
    /** Acts as soon as the finger lands, not when it lifts. */
    var immediate = false
    var onPress: () -> Unit = {}
    var onHold: (() -> Unit)? = null
    /** Told when a finger goes down on the key (true) and leaves it (false). */
    var onPreview: ((Boolean) -> Unit)? = null

    private val density = resources.displayMetrics.density
    private val rect = RectF()
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = density }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = density }
    private var held = false

    private val repeater = object : Runnable {
        override fun run() {
            held = true
            onPress()
            postDelayed(this, 55)
        }
    }
    private val longPress = Runnable {
        held = true
        onHold?.invoke()
    }

    init {
        isClickable = true
        isFocusable = true
        setOnClickListener { onPress() }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        val x = if (flat) 0f else 2.5f * density
        val y = if (flat) 0f else 5.5f * density
        rect.set(x, y, w - x, h - y)
        rebuildShader()
    }

    private fun rebuildShader() {
        if (rect.isEmpty) return
        if (clear && !accented) {
            // One even, see-through tint; function keys are a little fainter.
            val alpha = if (special) 0x4D else 0x73
            val dark = Color.red(palette.text) > 128
            fill.shader = null
            fill.color = Color.argb(if (dark) alpha / 3 else alpha, 255, 255, 255)
            return
        }
        fill.color = Color.BLACK
        val top = if (accented) palette.accent else if (special) palette.specialTop else palette.keyTop
        val bottom = if (accented) palette.accent else if (special) palette.specialBottom else palette.keyBottom
        // Clearer through the middle than at the edges, like a thick drop of glass.
        val middle = if (accented) top else bottom and 0x00FFFFFF or ((bottom ushr 24) * 7 / 8 shl 24)
        fill.shader = LinearGradient(
            0f, rect.top, 0f, rect.bottom,
            intArrayOf(top, middle, bottom), floatArrayOf(0f, 0.6f, 1f), Shader.TileMode.CLAMP,
        )
        // Light catches the upper left and lower right of the rim.
        rim.shader = LinearGradient(
            rect.left, rect.top, rect.right, rect.bottom,
            intArrayOf(0x80FFFFFF.toInt(), 0x24FFFFFF, 0x1AFFFFFF, 0x4DFFFFFF),
            floatArrayOf(0f, 0.35f, 0.65f, 1f), Shader.TileMode.CLAMP,
        )
    }

    override fun onDraw(canvas: Canvas) {
        val radius = keyRadius(shape, rect.width(), rect.height(), density)
        if (!flat) canvas.drawRoundRect(rect, radius, radius, fill)
        if (isPressed) {
            line.style = Paint.Style.FILL
            line.color = palette.pressed
            canvas.drawRoundRect(rect, radius, radius, line)
            line.style = Paint.Style.STROKE
        }
        if (!flat && !clear) {
            canvas.drawRoundRect(rect, radius, radius, rim)
        }
        if (underlined) {
            // The selected toolbar item sits in its own glass bubble with a white bar below.
            line.style = Paint.Style.FILL
            line.color = palette.specialTop
            canvas.drawRoundRect(rect, radius, radius, line)
            line.color = Color.WHITE
            val half = 12 * density
            canvas.drawRoundRect(
                rect.centerX() - half, rect.bottom - 3 * density, rect.centerX() + half, rect.bottom,
                2 * density, 2 * density, line,
            )
            line.style = Paint.Style.STROKE
        }
        val image = drawable
        if (image != null) {
            val half = (minOf(11 * density, rect.width() * 0.36f)).toInt()
            val x = rect.centerX().toInt()
            val y = rect.centerY().toInt()
            image.setBounds(x - half, y - half, x + half, y + half)
            image.setTint(if (accented) palette.onAccent else palette.text)
            image.draw(canvas)
            return
        }

        text.color = if (accented) palette.onAccent else palette.text
        text.textSize = textSizeSp * density
        val room = rect.width() - 12 * density
        val width = text.measureText(label)
        if (width > room && width > 0) text.textSize *= room / width
        canvas.drawText(label, rect.centerX(), rect.centerY() - (text.ascent() + text.descent()) / 2, text)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                held = false
                isPressed = true
                invalidate()
                animate().scaleX(0.94f).scaleY(0.94f).setDuration(70).setInterpolator(ease).start()
                // A key still waiting for its finger to lift goes first, so fast typing keeps its order.
                waiting?.flush()
                onPreview?.invoke(true)
                if (haptics) performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                sound?.let { playKeySound(context, it) }
                val delay = ViewConfiguration.getLongPressTimeout().toLong()
                if (repeats) postDelayed(repeater, delay) else if (onHold != null) postDelayed(longPress, delay)
                if (immediate) performClick() else waiting = this
            }
            MotionEvent.ACTION_MOVE -> {
                val slop = ViewConfiguration.get(context).scaledTouchSlop
                if (event.x < -slop || event.y < -slop || event.x > width + slop || event.y > height + slop) release()
            }
            MotionEvent.ACTION_UP -> {
                val click = isPressed && !held && !immediate
                release()
                if (click) performClick()
            }
            MotionEvent.ACTION_CANCEL -> release()
        }
        return true
    }

    private fun flush() {
        waiting = null
        if (!isPressed || held) return
        held = true
        removeCallbacks(longPress)
        performClick()
    }

    private companion object {
        val ease = DecelerateInterpolator(1.8f)
        var waiting: PillKeyView? = null
    }

    private fun release() {
        removeCallbacks(repeater)
        removeCallbacks(longPress)
        if (waiting === this) waiting = null
        isPressed = false
        invalidate()
        animate().scaleX(1f).scaleY(1f).setDuration(220).setInterpolator(ease).start()
        onPreview?.invoke(false)
    }

    override fun onDetachedFromWindow() {
        release()
        super.onDetachedFromWindow()
    }
}

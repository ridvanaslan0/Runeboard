// Copyright (c) 2026 Rıdvan. MIT License.
package com.runeboard.keyboard.ui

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
import kotlin.math.abs

/**
 * One glass capsule. The view fills its whole cell and draws the pill inset,
 * so the visible gaps between keys are still touchable.
 */
@SuppressLint("ViewConstructor")
class RuneKeyView(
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
    /** Toolbar buttons have no capsule; the selected one sits in a soft accent pill. */
    var flat = false
    var shape = 0
    var clear = false
        set(v) { field = v; rebuildShader(); invalidate() }
    /** No tile at all: only the letter sits on the background; a press shows a soft mark. */
    var borderless = false
        set(v) { field = v; invalidate() }
    /** An AudioManager key effect, or null for silence. */
    var sound: Int? = null
    var typeface: Typeface? = null
        set(v) { field = v; text.typeface = v; invalidate() }
    var underlined = false
        set(v) { field = v; invalidate() }

    /** Backspace repeats while held. */
    var repeats = false
    /** Acts as soon as the finger lands, not when it lifts. */
    var immediate = false
    /** Inset of the drawn tile inside its touch cell; compact keys use smaller values. */
    var insetX = 2.5f
    var insetY = 5.5f
    var onPress: () -> Unit = {}
    var onHold: (() -> Unit)? = null
    /**
     * A held key that follows the finger instead of cancelling when it leaves its cell.
     * [onHoldMove] gets the movement since the last call; [onHoldRelease] gets true when
     * the finger moved while the key was held.
     */
    var dragOnHold = false
    var onHoldMove: ((Float, Float) -> Unit)? = null
    var onHoldRelease: ((Boolean) -> Unit)? = null
    /** Told when a finger goes down on the key (true) and leaves it (false). */
    var onPreview: ((Boolean) -> Unit)? = null

    private val density = resources.displayMetrics.density
    private val rect = RectF()
    private val mark = RectF()
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val shadow = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = density }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = density }
    private var held = false
    private var moved = false
    private var lastX = 0f
    private var lastY = 0f
    private var dragX = 0f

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
        val x = if (flat || borderless) 0f else insetX * density
        val y = if (flat || borderless) 0f else insetY * density
        rect.set(x, y, w - x, h - y)
        rebuildShader()
    }

    private fun rebuildShader() {
        if (rect.isEmpty) return
        if (clear && !accented) {
            // One even, see-through tint; function keys are a little fainter.
            val base = if (special) 0x4D else 0x73
            val alpha = base * palette.keyAlpha / 255
            val dark = Color.red(palette.text) > 128
            fill.shader = null
            fill.color = Color.argb(if (dark) alpha / 3 else alpha, 255, 255, 255)
            return
        }
        fill.color = Color.BLACK
        val rawTop = if (accented) palette.accent else if (special) palette.specialTop else palette.keyTop
        val rawBottom = if (accented) palette.accent else if (special) palette.specialBottom else palette.keyBottom
        // The user-chosen key transparency applies to key tiles, not to the accent key.
        val top = if (accented) rawTop else faded(rawTop)
        val bottom = if (accented) rawBottom else faded(rawBottom)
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

    /** Multiplies a colour's alpha by the palette's key transparency setting. */
    private fun faded(color: Int): Int {
        if (palette.keyAlpha >= 255) return color
        val alpha = (color ushr 24) * palette.keyAlpha / 255
        return (color and 0x00FFFFFF) or (alpha shl 24)
    }

    override fun onDraw(canvas: Canvas) {
        val radius = keyRadius(shape, rect.width(), rect.height(), density)
        val selected = flat && underlined
        if (selected) {
            // A soft accent-tinted pill marks the active toolbar item instead of a line.
            mark.set(rect.left + 2 * density, rect.top + 4 * density, rect.right - 2 * density, rect.bottom - 4 * density)
            val pillRadius = keyRadius(shape, mark.width(), mark.height(), density)
            line.style = Paint.Style.FILL
            line.color = palette.highlight
            canvas.drawRoundRect(mark, pillRadius, pillRadius, line)
        }
        if (!flat && !borderless) {
            if (!clear && !isPressed) {
                // A diffuse drop shadow lifts the key off the background.
                val lift = 2.2f * density
                shadow.color = palette.shadow
                canvas.drawRoundRect(rect.left + density, rect.top + lift, rect.right - density, rect.bottom + lift, radius, radius, shadow)
            }
            canvas.drawRoundRect(rect, radius, radius, fill)
        } else if (borderless && accented) {
            // The action key keeps its colour so it is easy to find, but has no rim.
            canvas.drawRoundRect(rect, radius, radius, fill)
        }
        if (isPressed) {
            line.style = Paint.Style.FILL
            line.color = palette.pressed
            if (flat) {
                mark.set(rect.left + 2 * density, rect.top + 4 * density, rect.right - 2 * density, rect.bottom - 4 * density)
                canvas.drawRoundRect(mark, keyRadius(shape, mark.width(), mark.height(), density), keyRadius(shape, mark.width(), mark.height(), density), line)
            } else if (borderless) {
                // Only a soft translucent mark under the finger.
                mark.set(rect.left + density, rect.top + 3 * density, rect.right - density, rect.bottom - 3 * density)
                canvas.drawRoundRect(mark, keyRadius(shape, mark.width(), mark.height(), density), keyRadius(shape, mark.width(), mark.height(), density), line)
            } else {
                canvas.drawRoundRect(rect, radius, radius, line)
            }
            line.style = Paint.Style.STROKE
        }
        if (!flat && !clear && !borderless) {
            canvas.drawRoundRect(rect, radius, radius, rim)
        }
        val tint = when {
            accented -> palette.onAccent
            selected -> palette.accent
            else -> palette.text
        }
        val image = drawable
        if (image != null) {
            val half = minOf(11 * density, rect.width() * 0.36f, rect.height() * 0.36f).toInt()
            val x = rect.centerX().toInt()
            val y = rect.centerY().toInt()
            image.setBounds(x - half, y - half, x + half, y + half)
            image.setTint(tint)
            image.draw(canvas)
            return
        }

        text.color = tint
        // A borderless key has the room of its whole cell, so the letter can be a little larger.
        text.textSize = textSizeSp * density * (if (borderless) 1.06f else 1f)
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
                moved = false
                dragX = 0f
                lastX = event.x
                lastY = event.y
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
                if (dragOnHold) {
                    val dx = event.x - lastX
                    val dy = event.y - lastY
                    lastX = event.x
                    lastY = event.y
                    if (held || repeats) {
                        if (moved) {
                            onHoldMove?.invoke(dx, dy)
                        } else {
                            dragX += dx
                            if (abs(dragX) > ViewConfiguration.get(context).scaledTouchSlop) {
                                moved = true
                                // A swipe takes over from single-character delete repeats.
                                if (repeats) removeCallbacks(repeater)
                                onHoldMove?.invoke(dragX, dy)
                            }
                        }
                    }
                } else {
                    val slop = ViewConfiguration.get(context).scaledTouchSlop
                    if (event.x < -slop || event.y < -slop || event.x > width + slop || event.y > height + slop) release()
                }
            }
            MotionEvent.ACTION_UP -> {
                if (dragOnHold && (held || (repeats && moved))) {
                    val wasMoved = moved
                    release()
                    onHoldRelease?.invoke(wasMoved)
                } else {
                    val click = isPressed && !held && !immediate
                    release()
                    if (click) performClick()
                }
            }
            MotionEvent.ACTION_CANCEL -> {
                val wasHeld = dragOnHold && (held || (repeats && moved))
                release()
                if (wasHeld) onHoldRelease?.invoke(true)
            }
        }
        return true
    }

    /** Ends a press without a click, for a hold that opened another surface. */
    fun cancelPress() {
        held = true
        release()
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
        var waiting: RuneKeyView? = null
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

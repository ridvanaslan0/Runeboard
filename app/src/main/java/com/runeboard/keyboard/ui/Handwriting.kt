// Copyright (c) 2026 Rıdvan. MIT License.
package com.runeboard.keyboard.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.MotionEvent
import android.view.View
import com.runeboard.keyboard.R
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.sqrt

/**
 * Small on-device handwriting recogniser for printed letters and digits. The drawn ink
 * becomes a blurred grey mask and is compared with the same mask built from the phone's
 * own font, so it needs no model file, no network and no extra library.
 */
object HandwritingRecognizer {
    private const val GRID = 28
    private const val INNER = 22f
    private const val CHARS = "abcdefghijklmnopqrstuvwxyz0123456789çğıöşüÇĞİÖŞÜ.,!?"
    private val templates = arrayOfNulls<FloatArray>(CHARS.length)

    /** Best matching character for [strokes] (each a float array of x,y,x,y …), or null. */
    @Synchronized
    fun recognize(strokes: List<FloatArray>): Char? {
        val mask = rasterize(strokes) ?: return null
        var ink = 0f
        for (v in mask) ink += v
        if (ink < 4f) return null
        val drawn = blur(mask)
        var bestChar: Char? = null
        var bestScore = 0f
        for (i in CHARS.indices) {
            val template = templates[i] ?: builtTemplate(CHARS[i])?.also { templates[i] = it } ?: continue
            val score = cosine(drawn, template)
            if (score > bestScore) {
                bestScore = score
                bestChar = CHARS[i]
            }
        }
        return if (bestScore >= 0.5f) bestChar else null
    }

    /** Renders [ch] with the default font and turns it into a template mask. */
    private fun builtTemplate(ch: Char): FloatArray? {
        val px = 96
        val bitmap = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            typeface = Typeface.create("sans-serif", Typeface.NORMAL)
            textSize = 72f
            textAlign = Paint.Align.CENTER
        }
        val baseline = px / 2f - (paint.ascent() + paint.descent()) / 2f
        canvas.drawText(ch.toString(), px / 2f, baseline, paint)
        val pixels = IntArray(px * px)
        bitmap.getPixels(pixels, 0, px, 0, 0, px, px)
        bitmap.recycle()
        val points = ArrayList<FloatArray>()
        for (row in 0 until px) for (col in 0 until px) {
            if (Color.alpha(pixels[row * px + col]) > 96) points += floatArrayOf(col.toFloat(), row.toFloat())
        }
        if (points.isEmpty()) return null
        val mask = rasterize(points) ?: return null
        return blur(mask)
    }

    /** Maps the ink (polylines or single points) into the centred [GRID] box. */
    private fun rasterize(strokes: List<FloatArray>): FloatArray? {
        var minX = Float.MAX_VALUE
        var minY = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE
        var maxY = -Float.MAX_VALUE
        for (stroke in strokes) {
            var i = 0
            while (i + 1 < stroke.size) {
                val x = stroke[i]
                val y = stroke[i + 1]
                if (x < minX) minX = x
                if (x > maxX) maxX = x
                if (y < minY) minY = y
                if (y > maxY) maxY = y
                i += 2
            }
        }
        if (minX > maxX || minY > maxY) return null
        val w = maxOf(maxX - minX, 0.001f)
        val h = maxOf(maxY - minY, 0.001f)
        val scale = INNER / maxOf(w, h)
        val offsetX = (GRID - w * scale) / 2f
        val offsetY = (GRID - h * scale) / 2f
        val out = FloatArray(GRID * GRID)
        fun plot(x: Float, y: Float) {
            val gx = ((x - minX) * scale + offsetX).toInt()
            val gy = ((y - minY) * scale + offsetY).toInt()
            if (gx in 0 until GRID && gy in 0 until GRID) out[gy * GRID + gx] = 1f
        }
        for (stroke in strokes) {
            if (stroke.size < 2) continue
            if (stroke.size == 2) {
                plot(stroke[0], stroke[1])
                continue
            }
            var i = 0
            while (i + 3 < stroke.size) {
                val x0 = stroke[i]
                val y0 = stroke[i + 1]
                val x1 = stroke[i + 2]
                val y1 = stroke[i + 3]
                val steps = ceil(hypot(x1 - x0, y1 - y0)).toInt().coerceIn(1, 600)
                for (s in 0..steps) {
                    val t = s.toFloat() / steps
                    plot(x0 + (x1 - x0) * t, y0 + (y1 - y0) * t)
                }
                i += 2
            }
        }
        return out
    }

    /** Softens the mask so small stroke differences do not matter. */
    private fun blur(mask: FloatArray): FloatArray {
        var current = mask
        repeat(3) {
            val next = FloatArray(GRID * GRID)
            for (y in 0 until GRID) for (x in 0 until GRID) {
                var sum = 0f
                var count = 0
                for (dy in -1..1) for (dx in -1..1) {
                    val nx = x + dx
                    val ny = y + dy
                    if (nx in 0 until GRID && ny in 0 until GRID) {
                        sum += current[ny * GRID + nx]
                        count++
                    }
                }
                next[y * GRID + x] = sum / count
            }
            current = next
        }
        return current
    }

    private fun cosine(a: FloatArray, b: FloatArray): Float {
        var dot = 0f
        var na = 0f
        var nb = 0f
        for (i in a.indices) {
            dot += a[i] * b[i]
            na += a[i] * a[i]
            nb += b[i] * b[i]
        }
        val denom = sqrt(na * nb)
        return if (denom <= 0.000001f) 0f else dot / denom
    }
}

/**
 * Drawing pad for handwriting: the finger paints ink in the accent colour; after a short
 * pause the strokes are recognised and [onLetter] gets the character (or null).
 */
@SuppressLint("ViewConstructor")
class HandwritingView(
    context: Context,
    private val palette: Palette,
    private val onLetter: (Char?) -> Unit,
) : View(context) {

    private val strokes = ArrayList<ArrayList<Float>>()
    private var current: ArrayList<Float>? = null
    private val density = resources.displayMetrics.density
    private val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        strokeWidth = 5f * density
        color = palette.accent
    }
    private val hintPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = palette.muted
        textSize = 16f * density
        textAlign = Paint.Align.CENTER
    }
    private val hint = context.getString(R.string.handwriting_hint)
    private val finish = Runnable {
        if (strokes.isEmpty()) return@Runnable
        val snapshot = strokes.map { it.toFloatArray() }
        strokes.clear()
        current = null
        invalidate()
        onLetter(HandwritingRecognizer.recognize(snapshot))
    }

    init {
        background = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(palette.keyTop, palette.keyBottom),
        ).apply {
            cornerRadius = 16 * density
            setStroke(density.toInt().coerceAtLeast(1), palette.border)
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (strokes.isEmpty() && current == null) {
            val y = height / 2f - (hintPaint.ascent() + hintPaint.descent()) / 2f
            canvas.drawText(hint, width / 2f, y, hintPaint)
            return
        }
        for (stroke in strokes) drawStroke(canvas, stroke)
        current?.let { if (it.size >= 2) drawStroke(canvas, it) }
    }

    private fun drawStroke(canvas: Canvas, points: ArrayList<Float>) {
        if (points.size < 2) return
        var i = 2
        while (i + 1 < points.size) {
            canvas.drawLine(points[i - 2], points[i - 1], points[i], points[i + 1], ink)
            i += 2
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                removeCallbacks(finish)
                val stroke = ArrayList<Float>()
                stroke += event.x
                stroke += event.y
                strokes += stroke
                current = stroke
                invalidate()
            }
            MotionEvent.ACTION_MOVE -> {
                val stroke = current ?: return true
                val lastX = stroke[stroke.size - 2]
                val lastY = stroke[stroke.size - 1]
                if (hypot(event.x - lastX, event.y - lastY) >= 1.5f * density) {
                    stroke += event.x
                    stroke += event.y
                    invalidate()
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                current = null
                removeCallbacks(finish)
                postDelayed(finish, 700L)
            }
        }
        return true
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(finish)
        super.onDetachedFromWindow()
    }
}

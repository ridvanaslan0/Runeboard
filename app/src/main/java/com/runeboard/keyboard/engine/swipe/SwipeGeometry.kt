// Copyright (c) 2026 Rıdvan. MIT License.
package com.runeboard.keyboard.engine.swipe

import com.runeboard.keyboard.core.Script
import com.runeboard.keyboard.engine.Swipe
import kotlin.math.roundToInt

/** A letter key as the view lays it out: its label and its centre in view pixels. */
class TouchKey(val label: String, val x: Float, val y: Float)

/** A key in the normalized frame the emission model reads coordinates in. */
class SwipeKey(val token: Char, val x: Float, val y: Float)

/**
 * Maps the board and the finger path into the frame a swipe model expects, whatever the
 * layout: x and y run from 0 to 1, the outer key centres sit at 0.05/0.95 and the letter
 * rows at 0.167, 0.5 and 0.833, like a standard three row board. Only the letter keys and
 * their real positions are used, so QWERTY, AZERTY, Cyrillic, Indic or a custom board all
 * work without a new model.
 */
class SwipeFrame private constructor(
    val keys: List<SwipeKey>,
    private val minX: Float,
    private val minY: Float,
    private val spanX: Float,
    private val spanY: Float,
) {
    /** Frame coordinates of a view point. */
    fun project(x: Float, y: Float): FloatArray {
        val u = if (spanX <= 0f) 0.5f else 0.05f + 0.9f * (x - minX) / spanX
        val v = if (spanY <= 0f) 0.5f else 0.167f + 0.666f * (y - minY) / spanY
        return floatArrayOf(u, v)
    }

    /**
     * Resamples a raw trail of (x, y, time) triples in view pixels to [POINTS] points in
     * frame coordinates. The sample rate first follows the finger speed at 60 Hz, then the
     * path is cut to a fixed length, so a slow drag over one word and a fast flick give the
     * same input shape to the model.
     */
    fun normalize(points: FloatArray): FloatArray {
        val count = points.size / 3
        val out = FloatArray(POINTS * 2)
        if (count == 0) return out
        val px = FloatArray(count)
        val py = FloatArray(count)
        val key = FloatArray(count)
        val firstTime = points[2]
        for (i in 0 until count) {
            val p = project(points[i * 3], points[i * 3 + 1])
            px[i] = p[0]
            py[i] = p[1]
            key[i] = points[i * 3 + 2] - firstTime
        }
        var xs = px
        var ys = py
        // Uniform 60 Hz resample when the trail carries usable timestamps.
        if (key[count - 1] >= 8f) {
            val hz = 1000f / 60f
            val n = ((key[count - 1] / hz).roundToInt() + 1).coerceIn(2, 256)
            val rx = FloatArray(n)
            val ry = FloatArray(n)
            for (i in 0 until n) {
                val time = key[count - 1] * i / (n - 1).toFloat()
                var lo = 0
                var hi = count - 1
                while (lo < hi) {
                    val mid = (lo + hi) ushr 1
                    if (key[mid] < time) lo = mid + 1 else hi = mid
                }
                val j = lo.coerceAtLeast(1).coerceAtMost(count - 1)
                val span = key[j] - key[j - 1]
                val f = if (span <= 0f) 0f else ((time - key[j - 1]) / span).coerceIn(0f, 1f)
                rx[i] = px[j - 1] + (px[j] - px[j - 1]) * f
                ry[i] = py[j - 1] + (py[j] - py[j - 1]) * f
            }
            xs = rx
            ys = ry
            return indexResample(xs, ys, out)
        } else {
            // No usable time: resample by distance along the path instead.
            var travelled = 0f
            for (i in 1 until count) {
                key[i] = travelled
                val dx = px[i] - px[i - 1]
                val dy = py[i] - py[i - 1]
                travelled += kotlin.math.sqrt(dx * dx + dy * dy)
            }
        }
        return indexResample(xs, ys, out)
    }

    /** Cuts a series to [POINTS] samples by position along the path. */
    private fun indexResample(xs: FloatArray, ys: FloatArray, out: FloatArray): FloatArray {
        val last = xs.size - 1
        if (last < 1) {
            for (i in 0 until POINTS) {
                out[i * 2] = xs[0]
                out[i * 2 + 1] = ys[0]
            }
            return out
        }
        for (i in 0 until POINTS) {
            val pos = last * i / (POINTS - 1).toFloat()
            val lo = pos.toInt().coerceIn(0, last)
            val hi = (lo + 1).coerceAtMost(last)
            val f = pos - lo
            out[i * 2] = xs[lo] + (xs[hi] - xs[lo]) * f
            out[i * 2 + 1] = ys[lo] + (ys[hi] - ys[lo]) * f
        }
        return out
    }

    companion object {
        /** Trajectory length the models read, and the key slot limit. */
        const val POINTS = 64
        const val MAX_KEYS = 64

        /**
         * Builds the frame from the board. Labels are written with the same rules the
         * dictionary uses, so a key and a spelling always compare equal.
         */
        fun of(raw: List<TouchKey>, script: Script): SwipeFrame? {
            if (raw.isEmpty()) return null
            var minX = Float.MAX_VALUE
            var minY = Float.MAX_VALUE
            var maxX = -Float.MAX_VALUE
            var maxY = -Float.MAX_VALUE
            for (key in raw) {
                if (key.x < minX) minX = key.x
                if (key.y < minY) minY = key.y
                if (key.x > maxX) maxX = key.x
                if (key.y > maxY) maxY = key.y
            }
            val spanX = (maxX - minX).coerceAtLeast(1f)
            val spanY = (maxY - minY).coerceAtLeast(1f)
            val keys = ArrayList<SwipeKey>(raw.size)
            val seen = HashSet<Char>()
            for (key in raw) {
                val token = Swipe.normalize(key.label, script)
                if (token.length != 1) continue
                val c = token[0]
                if (!seen.add(c)) continue
                val x = 0.05f + 0.9f * (key.x - minX) / spanX
                val y = 0.167f + 0.666f * (key.y - minY) / spanY
                keys += SwipeKey(c, x, y)
                if (keys.size >= MAX_KEYS) break
            }
            if (keys.size < 2) return null
            return SwipeFrame(keys, minX, minY, spanX, spanY)
        }
    }
}

// Copyright (c) 2026 Rıdvan. MIT License.
package com.runeboard.keyboard.engine.swipe

import kotlin.math.min

/**
 * Turns a normalized finger path into per-step key scores. A score is 0 for a key directly
 * under the finger and falls with distance, so the decoder can add costs along a path. No
 * probability normalization is done on purpose: a softmax per step would spend probability
 * on every step and make short words win over the word the finger actually drew.
 *
 * The interface keeps the decoder free of the scoring method, so a learned model can be put
 * in place of the geometric scorer without touching the beam search, the dictionary, the
 * language packs or the view.
 */
interface EmissionSource {
    val name: String

    /** [path] holds [SwipeFrame.POINTS] points as x, y pairs. Null means "cannot score". */
    fun emissions(path: FloatArray, keys: List<SwipeKey>): Array<FloatArray>?
}

/**
 * Pure Kotlin fallback scorer, and the reference every model has to beat. Each step scores a
 * key by the square of the distance from the finger to the key centre, scaled so one key
 * width away is already a hopeless score. The decoder then rewards a word whose letters sit
 * under the trail in the order the finger went, which is the classic "needle" shape cost.
 * No model file, no download and no native code is needed.
 */
class GeometricEmissions(
    private val sigma: Float = 0.026f,
    private val cutoff: Float = 0.3f,
) : EmissionSource {
    /** Same scorer with a wider or narrower key reach, for tuning. */
    fun withSigma(value: Float) = GeometricEmissions(value, cutoff)
    override val name = "geometry"

    override fun emissions(path: FloatArray, keys: List<SwipeKey>): Array<FloatArray>? {
        val n = keys.size
        if (n < 2 || path.size < SwipeFrame.POINTS * 2) return null
        val steps = SwipeFrame.POINTS / 2
        val scale = 1f / (2f * sigma * sigma)
        val cap = cutoff * cutoff * scale
        val out = Array(steps) { FloatArray(n) }
        for (t in 0 until steps) {
            val x = (path[t * 4] + path[t * 4 + 2]) / 2f
            val y = (path[t * 4 + 1] + path[t * 4 + 3]) / 2f
            val row = out[t]
            for (k in 0 until n) {
                val dx = x - keys[k].x
                val dy = y - keys[k].y
                row[k] = -min((dx * dx + dy * dy) * scale, cap)
            }
        }
        return out
    }
}

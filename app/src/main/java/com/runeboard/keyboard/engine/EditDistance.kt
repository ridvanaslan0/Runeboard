// Copyright (c) 2026 Rıdvan. MIT License.
package com.runeboard.keyboard.engine

import kotlin.math.abs

/**
 * Damerau-Levenshtein distance (optimal string alignment), capped at [max].
 * Adjacent letter swaps count as one edit, which is the most common typing error.
 */
object EditDistance {
    /** Returns the distance, or [max] + 1 when it is certainly larger. */
    fun damerau(a: String, b: String, max: Int): Int {
        if (a == b) return 0
        if (abs(a.length - b.length) > max) return max + 1
        val n = b.length
        var prev2 = IntArray(n + 1)
        var prev = IntArray(n + 1) { it }
        var cur = IntArray(n + 1)
        for (i in 1..a.length) {
            cur[0] = i
            var rowMin = i
            val ca = a[i - 1]
            for (j in 1..n) {
                val cost = if (ca == b[j - 1]) 0 else 1
                var v = minOf(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + cost)
                if (i > 1 && j > 1 && ca == b[j - 2] && a[i - 2] == b[j - 1]) {
                    v = minOf(v, prev2[j - 2] + 1)
                }
                cur[j] = v
                if (v < rowMin) rowMin = v
            }
            if (rowMin > max) return max + 1
            val swap = prev2
            prev2 = prev
            prev = cur
            cur = swap
        }
        return prev[n].coerceAtMost(max + 1)
    }

    fun within(a: String, b: String, max: Int) = damerau(a, b, max) <= max
}

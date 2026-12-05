// Copyright (c) 2026 Rıdvan. MIT License.
package com.liquidpill.keyboard.core

/** Box blur over ARGB pixels. Three passes look close to a Gaussian blur. */
object Blur {
    fun box(pixels: IntArray, width: Int, height: Int, radius: Int, passes: Int = 3): IntArray {
        var src = pixels.copyOf()
        var dst = IntArray(src.size)
        repeat(passes) {
            for (horizontal in listOf(true, false)) {
                for (y in 0 until height) for (x in 0 until width) {
                    var a = 0; var r = 0; var g = 0; var b = 0
                    for (d in -radius..radius) {
                        val sx = if (horizontal) (x + d).coerceIn(0, width - 1) else x
                        val sy = if (horizontal) y else (y + d).coerceIn(0, height - 1)
                        val p = src[sy * width + sx]
                        a += p ushr 24; r += p shr 16 and 255; g += p shr 8 and 255; b += p and 255
                    }
                    val n = radius * 2 + 1
                    dst[y * width + x] = (a / n shl 24) or (r / n shl 16) or (g / n shl 8) or (b / n)
                }
                val swap = src; src = dst; dst = swap
            }
        }
        return src
    }
}

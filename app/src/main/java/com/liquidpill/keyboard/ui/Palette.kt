// Copyright (c) 2026 Rıdvan. MIT License.
package com.liquidpill.keyboard.ui

import android.content.Context
import android.content.res.Configuration

data class Palette(
    val backgroundTop: Int, val backgroundBottom: Int,
    val keyTop: Int, val keyBottom: Int,
    val specialTop: Int, val specialBottom: Int,
    val pressed: Int, val border: Int, val highlight: Int,
    val text: Int, val accent: Int, val onAccent: Int,
) {
    companion object {
        private fun c(v: Long) = v.toInt()

        // Frosted glass: pale grey keys on a cool grey ground, near-black ink.
        private val light = Palette(
            c(0xFFC6C7CD), c(0xFFB4B5BD), c(0x99F6F6FA), c(0x85ECEDF3),
            c(0x8CE4E5EE), c(0x80D8DAE6), c(0x40303448), c(0x80FFFFFF), c(0xB3FFFFFF),
            c(0xFF141320), c(0xFF22222E), c(0xFFFFFFFF),
        )
        // Smoked glass: charcoal with a faint violet corner and thin light rims.
        private val dark = Palette(
            c(0xFF2A2D34), c(0xFF302B40), c(0x30FFFFFF), c(0x1CFFFFFF),
            c(0x30FFFFFF), c(0x1CFFFFFF), c(0x55FFFFFF), c(0x24FFFFFF), c(0x38FFFFFF),
            c(0xFFF5F7FA), c(0xE6FFFFFF), c(0xFF22252C),
        )

        fun of(context: Context, theme: Int): Palette {
            val night = context.resources.configuration.uiMode and
                Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
            return if (theme == 2 || (theme == 0 && night)) dark else light
        }
    }
}

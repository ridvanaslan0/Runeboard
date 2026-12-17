// Copyright (c) 2026 Rıdvan. MIT License.
package com.runeboard.keyboard.ui

import android.content.Context
import android.content.res.Configuration
import android.graphics.Color

/**
 * One set of colour tokens for the keyboard and the settings screen. Light and dark
 * share the same roles so both surfaces stay readable over any background. The palette
 * follows the Runeboard mark: black, white tiles and a single strong red accent.
 */
data class Palette(
    val backgroundTop: Int, val backgroundBottom: Int,
    val keyTop: Int, val keyBottom: Int,
    val specialTop: Int, val specialBottom: Int,
    val pressed: Int, val border: Int, val highlight: Int,
    val text: Int, val accent: Int, val onAccent: Int,
    /** Opaque card and input surfaces for the settings screen. */
    val surface: Int, val surfaceMuted: Int, val muted: Int, val shadow: Int,
    val success: Int, val warning: Int, val danger: Int,
) {
    /** True when [text] is light, i.e. this is the dark palette. */
    val night: Boolean get() = Color.red(text) > 150

    companion object {
        private fun c(v: Long) = v.toInt()

        // Silver daylight: soft white tiles on a pale neutral ground with a red accent.
        private val light = Palette(
            backgroundTop = c(0xFFF3F3F5), backgroundBottom = c(0xFFE8E8EC),
            keyTop = c(0xF7FFFFFF), keyBottom = c(0xE8F4F4F6),
            specialTop = c(0xEBECECEF), specialBottom = c(0xDCE2E2E6),
            pressed = c(0x1F000000), border = c(0x24000000), highlight = c(0x20D71921),
            text = c(0xFF0B0B0C), accent = c(0xFFD71921), onAccent = c(0xFFFFFFFF),
            surface = c(0xFFFFFFFF), surfaceMuted = c(0xFFF1F1F4), muted = c(0xFF6E6E76),
            shadow = c(0x24000000), success = c(0xFF0E7C54), warning = c(0xFFB26A00),
            danger = c(0xFFC21F28),
        )
        // Pitch black: graphite tiles floating on black, white ink and a bright red accent.
        private val dark = Palette(
            backgroundTop = c(0xFF050506), backgroundBottom = c(0xFF101013),
            keyTop = c(0xFF232327), keyBottom = c(0xFF19191C),
            specialTop = c(0xFF2D2D32), specialBottom = c(0xFF1F1F23),
            pressed = c(0x33FFFFFF), border = c(0x26FFFFFF), highlight = c(0x33FF4D55),
            text = c(0xFFFAFAFA), accent = c(0xFFFF4D55), onAccent = c(0xFF0B0B0C),
            surface = c(0xFF121214), surfaceMuted = c(0xFF1C1C20), muted = c(0xFFA0A0A8),
            shadow = c(0x66000000), success = c(0xFF6EE7A8), warning = c(0xFFFFC56B),
            danger = c(0xFFFF6B72),
        )

        fun of(context: Context, theme: Int): Palette {
            val night = context.resources.configuration.uiMode and
                Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
            return if (theme == 2 || (theme == 0 && night)) dark else light
        }
    }
}

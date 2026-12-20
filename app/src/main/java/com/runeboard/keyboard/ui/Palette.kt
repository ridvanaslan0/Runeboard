// Copyright (c) 2026 Rıdvan. MIT License.
package com.runeboard.keyboard.ui

import android.content.Context
import android.content.res.Configuration
import android.graphics.Color

/**
 * One set of colour tokens for the keyboard and the settings screen. Light and dark
 * share the same roles so both surfaces stay readable over any background. The palette
 * follows the Runeboard mark: black, white tiles and a single strong red accent.
 *
 * [keyAlpha] is the key transparency multiplier: 255 keeps the designed key opacity,
 * lower values make key tiles more see-through.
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
    val keyAlpha: Int = 255,
) {
    /** True when [text] is light, i.e. this is the dark palette. */
    val night: Boolean get() = Color.red(text) > 150

    /** Replaces one token by name; unknown names leave this palette unchanged. */
    fun with(token: String, color: Int): Palette = when (token) {
        "backgroundTop" -> copy(backgroundTop = color)
        "backgroundBottom" -> copy(backgroundBottom = color)
        "keyTop" -> copy(keyTop = color)
        "keyBottom" -> copy(keyBottom = color)
        "specialTop" -> copy(specialTop = color)
        "specialBottom" -> copy(specialBottom = color)
        "pressed" -> copy(pressed = color)
        "border" -> copy(border = color)
        "highlight" -> copy(highlight = color)
        "text" -> copy(text = color)
        "accent" -> copy(accent = color)
        "onAccent" -> copy(onAccent = color)
        "surface" -> copy(surface = color)
        "surfaceMuted" -> copy(surfaceMuted = color)
        "muted" -> copy(muted = color)
        "shadow" -> copy(shadow = color)
        "success" -> copy(success = color)
        "warning" -> copy(warning = color)
        "danger" -> copy(danger = color)
        else -> this
    }

    /** The colour this palette currently uses for [token]. */
    fun colorOf(token: String): Int = when (token) {
        "backgroundTop" -> backgroundTop
        "backgroundBottom" -> backgroundBottom
        "keyTop" -> keyTop
        "keyBottom" -> keyBottom
        "specialTop" -> specialTop
        "specialBottom" -> specialBottom
        "pressed" -> pressed
        "border" -> border
        "highlight" -> highlight
        "text" -> text
        "accent" -> accent
        "onAccent" -> onAccent
        "surface" -> surface
        "surfaceMuted" -> surfaceMuted
        "muted" -> muted
        "shadow" -> shadow
        "success" -> success
        "warning" -> warning
        "danger" -> danger
        else -> text
    }

    /** Applies theme colour overrides and the key transparency multiplier. */
    fun customized(colors: Map<String, Int>, keyAlpha: Int): Palette =
        colors.entries.fold(this) { acc, entry -> acc.with(entry.key, entry.value) }
            .copy(keyAlpha = keyAlpha.coerceIn(0, 255))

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

        fun of(
            context: Context,
            theme: Int,
            colors: Map<String, Int> = emptyMap(),
            keyAlpha: Int = 255,
        ): Palette {
            val night = context.resources.configuration.uiMode and
                Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
            val base = if (theme == 2 || (theme == 0 && night)) dark else light
            return if (colors.isEmpty() && keyAlpha == 255) base else base.customized(colors, keyAlpha)
        }
    }
}

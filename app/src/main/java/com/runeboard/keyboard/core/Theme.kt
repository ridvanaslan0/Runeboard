// Copyright (c) 2026 Rıdvan. MIT License.
package com.runeboard.keyboard.core

import org.json.JSONObject
import java.util.Locale

/**
 * The keyboard look as one value, so a theme can be saved to a text file and shared.
 * [colors] holds only the colours changed from the built-in light or dark palette;
 * every key is a [ThemeCodec.colorTokens] name with an ARGB value.
 */
data class KeyboardTheme(
    val name: String = "",
    val colors: Map<String, Int> = emptyMap(),
    val keyAlpha: Int = 255,
    val shape: Int = 1,
    val clearKeys: Boolean = true,
    val bold: Boolean = true,
    val italic: Boolean = false,
    val font: String = ThemeCodec.DEFAULT_FONT,
    val sound: Int = 1,
    /** Top corners: 0 = oval, 1 = square. */
    val corners: Int = 0,
)

/**
 * Reads and writes Runeboard theme files: small JSON documents with a version number,
 * a name, colour overrides and the key style. A file that is not a theme, or one made
 * by a newer version, is rejected as a whole.
 */
object ThemeCodec {
    const val FORMAT_KEY = "runeboardTheme"
    const val VERSION = 1
    const val DEFAULT_FONT = "sans-serif"

    /** Font family names of the Android system font picker. */
    val fonts = listOf("sans-serif", "serif", "monospace", "casual", "cursive")

    /** Palette token names a theme may set. */
    val colorTokens = listOf(
        "backgroundTop", "backgroundBottom", "keyTop", "keyBottom",
        "specialTop", "specialBottom", "pressed", "border", "highlight",
        "text", "accent", "onAccent", "surface", "surfaceMuted", "muted",
        "shadow", "success", "warning", "danger",
    )

    private val shapes = listOf("capsule", "rounded", "square")
    private val sounds = listOf("off", "system", "custom")
    private val cornerStyles = listOf("oval", "square")

    fun encode(theme: KeyboardTheme): String {
        val json = JSONObject()
        json.put(FORMAT_KEY, VERSION)
        json.put("name", theme.name)
        val colors = JSONObject()
        for (token in colorTokens) theme.colors[token]?.let { colors.put(token, formatColor(it)) }
        json.put("colors", colors)
        json.put("keyAlpha", theme.keyAlpha.coerceIn(0, 255))
        json.put("shape", shapes[theme.shape.coerceIn(0, 2)])
        json.put("clearKeys", theme.clearKeys)
        json.put("bold", theme.bold)
        json.put("italic", theme.italic)
        json.put("font", if (theme.font in fonts) theme.font else DEFAULT_FONT)
        // Built-in sound presets are device-only; a theme file names them "system".
        json.put("sound", if (theme.sound <= 2) sounds[theme.sound.coerceIn(0, 2)] else "system")
        json.put("corners", cornerStyles[theme.corners.coerceIn(0, 1)])
        return json.toString(2)
    }

    /** Returns null when [text] is not a Runeboard theme or has a newer version. */
    fun decode(text: String): KeyboardTheme? {
        return try {
            val json = JSONObject(text.trim())
            if (!json.has(FORMAT_KEY)) return null
            val version = json.optInt(FORMAT_KEY, 0)
            if (version < 1 || version > VERSION) return null
            val colors = LinkedHashMap<String, Int>()
            val rawColors = json.optJSONObject("colors")
            if (rawColors != null) {
                for (token in colorTokens) {
                    val value = rawColors.optString(token, "")
                    if (value.isNotEmpty()) parseColor(value)?.let { colors[token] = it }
                }
            }
            val shapeName = json.optString("shape", "rounded")
            val soundName = json.optString("sound", "system")
            val fontName = json.optString("font", DEFAULT_FONT)
            val cornerName = json.optString("corners", "oval")
            KeyboardTheme(
                name = json.optString("name", "").take(60),
                colors = colors,
                keyAlpha = json.optInt("keyAlpha", 255).coerceIn(0, 255),
                shape = shapes.indexOf(shapeName).let { if (it < 0) 1 else it },
                clearKeys = json.optBoolean("clearKeys", true),
                bold = json.optBoolean("bold", true),
                italic = json.optBoolean("italic", false),
                font = if (fontName in fonts) fontName else DEFAULT_FONT,
                sound = sounds.indexOf(soundName).let { if (it < 0) 1 else it },
                corners = cornerStyles.indexOf(cornerName).let { if (it < 0) 0 else it },
            )
        } catch (_: Exception) {
            null
        }
    }

    /** "#RRGGBB" or "#AARRGGBB" (the # is optional); null for anything else. */
    fun parseColor(text: String): Int? {
        var hex = text.trim().removePrefix("#")
        if (hex.startsWith("0x", ignoreCase = true)) hex = hex.substring(2)
        if (hex.length != 6 && hex.length != 8) return null
        if (hex.any { it !in "0123456789abcdefABCDEF" }) return null
        val value = hex.toLong(16)
        return if (hex.length == 6) (0xFF shl 24) or value.toInt() else value.toInt()
    }

    /** Opaque colours as "#RRGGBB"; colours with alpha as "#AARRGGBB". */
    fun formatColor(color: Int): String =
        if ((color ushr 24) == 0xFF) String.format(Locale.ROOT, "#%06X", color and 0x00FFFFFF)
        else String.format(Locale.ROOT, "#%08X", color)

    /** Darkens (factor below 1) or lightens (above 1) a colour for a gradient partner. */
    fun shade(color: Int, factor: Float): Int {
        fun channel(c: Int): Int = Math.round(
            if (factor <= 1f) c * factor else c + (255 - c) * (factor - 1f),
        )
        val r = channel(color ushr 16 and 0xFF).coerceIn(0, 255)
        val g = channel(color ushr 8 and 0xFF).coerceIn(0, 255)
        val b = channel(color and 0xFF).coerceIn(0, 255)
        return (color and -0x1000000) or (r shl 16) or (g shl 8) or b
    }

    /** Near-black or near-white ink that stays readable on [color]. */
    fun contrastInk(color: Int): Int {
        val r = (color ushr 16 and 0xFF) / 255f
        val g = (color ushr 8 and 0xFF) / 255f
        val b = (color and 0xFF) / 255f
        val luminance = 0.2126f * r + 0.7152f * g + 0.0722f * b
        return if (luminance > 0.6f) 0xFF0B0B0C.toInt() else 0xFFFFFFFF.toInt()
    }

    /** Encodes colour overrides only; used to store them in preferences. */
    fun encodeColors(colors: Map<String, Int>): String {
        val json = JSONObject()
        for (token in colorTokens) colors[token]?.let { json.put(token, formatColor(it)) }
        return json.toString()
    }

    fun decodeColors(text: String): Map<String, Int> {
        if (text.isBlank()) return emptyMap()
        return try {
            val json = JSONObject(text)
            val out = LinkedHashMap<String, Int>()
            for (token in colorTokens) parseColor(json.optString(token, ""))?.let { out[token] = it }
            out
        } catch (_: Exception) {
            emptyMap()
        }
    }
}

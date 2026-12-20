package com.runeboard.keyboard

import com.runeboard.keyboard.core.KeyboardTheme
import com.runeboard.keyboard.core.ThemeCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeTest {

    @Test fun themeFileRoundTripKeepsEveryField() {
        val theme = KeyboardTheme(
            name = "Midnight",
            colors = mapOf("keyTop" to 0xFF232327.toInt(), "accent" to 0xFF14B8A6.toInt()),
            keyAlpha = 200,
            shape = 2,
            clearKeys = false,
            bold = false,
            italic = true,
            font = "serif",
            sound = 0,
        )
        val text = ThemeCodec.encode(theme)
        assertTrue(text.contains("runeboardTheme"))
        val decoded = ThemeCodec.decode(text)
        assertNotNull(decoded)
        assertEquals(theme, decoded)
    }

    @Test fun themeFileRejectsOtherJsonAndNewerVersions() {
        assertNull(ThemeCodec.decode("{\"name\":\"not a theme\"}"))
        assertNull(ThemeCodec.decode("not json at all"))
        assertNull(ThemeCodec.decode("{\"runeboardTheme\":99}"))
        // Unknown tokens and fonts are dropped instead of breaking the import.
        val decoded = ThemeCodec.decode(
            "{\"runeboardTheme\":1,\"name\":\"x\",\"font\":\"comic-sans\",\"shape\":\"weird\"," +
                "\"colors\":{\"keyTop\":\"#112233\",\"bogus\":\"#445566\"}}",
        )
        assertNotNull(decoded)
        assertEquals(mapOf("keyTop" to 0xFF112233.toInt()), decoded!!.colors)
        assertEquals(ThemeCodec.DEFAULT_FONT, decoded.font)
        assertEquals(1, decoded.shape)
    }

    @Test fun coloursParseAndFormatBothForms() {
        assertEquals(0xFF112233.toInt(), ThemeCodec.parseColor("#112233"))
        assertEquals(0xFF112233.toInt(), ThemeCodec.parseColor("112233"))
        assertEquals(0x80112233.toInt(), ThemeCodec.parseColor("#80112233"))
        assertNull(ThemeCodec.parseColor("#12345"))
        assertNull(ThemeCodec.parseColor("#GGGGGG"))
        assertEquals("#112233", ThemeCodec.formatColor(0xFF112233.toInt()))
        assertEquals("#80112233", ThemeCodec.formatColor(0x80112233.toInt()))
    }

    @Test fun shadeDarkensAndLightens() {
        assertEquals(0xFF808080.toInt(), ThemeCodec.shade(0xFFFFFFFF.toInt(), 0.5f))
        val darker = ThemeCodec.shade(0xFFD71921.toInt(), 0.88f)
        assertTrue((darker ushr 24) == 0xFF)
        assertTrue((darker and 0xFF) < 0x21)
        val lighter = ThemeCodec.shade(0xFF0B0B0C.toInt(), 1.2f)
        assertTrue((lighter and 0xFF) > 0x0C)
    }

    @Test fun colourOverridesRoundTripAndInkContrast() {
        val colors = mapOf("keyTop" to 0xFF101010.toInt(), "text" to 0xFFFFFFFF.toInt())
        assertEquals(colors, ThemeCodec.decodeColors(ThemeCodec.encodeColors(colors)))
        assertEquals(emptyMap<String, Int>(), ThemeCodec.decodeColors(""))
        assertEquals(0xFF0B0B0C.toInt(), ThemeCodec.contrastInk(0xFFFFFFFF.toInt()))
        assertEquals(0xFFFFFFFF.toInt(), ThemeCodec.contrastInk(0xFFD71921.toInt()))
    }
}

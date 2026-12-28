// Copyright (c) 2026 Rıdvan. MIT License.
package com.runeboard.keyboard.ui

import android.app.LocaleManager
import android.content.Context
import android.os.Build
import com.runeboard.keyboard.core.KeyboardLayout
import com.runeboard.keyboard.core.KeyboardTheme
import com.runeboard.keyboard.core.Languages
import com.runeboard.keyboard.core.ThemeCodec
import java.util.Locale

/** Appearance settings only. Typed text is never written anywhere. */
class Prefs(context: Context) {
    companion object {
        /** A key kind that follows the main key sound instead of having its own. */
        const val SAME_AS_KEYS = -1
    }

    private val app = context.applicationContext
    // Device-protected storage stays readable after a reboot, before the first unlock.
    private val store = app.createDeviceProtectedStorageContext()
        .getSharedPreferences("appearance", Context.MODE_PRIVATE)

    /** 0 = follow system, 1 = light, 2 = dark. */
    var theme: Int
        get() = store.getInt("theme", 1)
        set(v) = store.edit().putInt("theme", v).apply()

    /** 0 = compact, 1 = normal, 2 = tall. */
    var size: Int
        get() = store.getInt("size", 1)
        set(v) = store.edit().putInt("size", v).apply()

    /**
     * The language code from [Languages]. A fresh install follows the system language,
     * so the app starts with the dictionary the device is already using. Older builds
     * only stored a Turkish on/off switch, so that value is migrated on first read.
     */
    var language: String
        get() {
            store.getString("language", null)?.let { return it }
            val migrated = if (store.getBoolean("turkish", false)) "tr" else defaultLanguage()
            store.edit().putString("language", migrated).apply()
            return migrated
        }
        set(v) = store.edit().putString("language", v).apply()

    /**
     * The system language, unless this app has its own locale override (Android 13+).
     * Both are better sources than the process default for a keyboard that also runs
     * before an Activity is created.
     */
    private fun defaultLanguage(): String {
        var locale: Locale? = null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val locales = app.getSystemService(LocaleManager::class.java)?.applicationLocales
            if (locales != null && !locales.isEmpty) locale = locales[0]
        }
        if (locale == null) {
            val system = app.resources.configuration.locales
            locale = if (system.isEmpty) Locale.getDefault() else system[0]
        }
        return Languages.system(locale).code
    }

    /**
     * The layout saved for [language], or that language's Gboard-like default. Layouts are
     * stored per language, so switching from Turkish to Arabic also switches the keys.
     * The old 1.3.0 integer setting is migrated once (0 = QWERTY, 1 = AZERTY, 2 = Turkish F).
     */
    fun layoutFor(language: String): KeyboardLayout {
        val spec = Languages.of(language)
        store.getString("layout_$language", null)?.let { name ->
            val saved = KeyboardLayout.entries.firstOrNull { it.name == name }
            if (saved != null && saved in spec.layouts) return saved
        }
        if (!store.getBoolean("layout_migrated", false)) {
            val legacy = KeyboardLayout.entries.getOrNull(store.getInt("layout", -1))
            store.edit().putBoolean("layout_migrated", true).remove("layout").apply()
            if (legacy != null && legacy in spec.layouts) {
                store.edit().putString("layout_$language", legacy.name).apply()
                return legacy
            }
        }
        return spec.defaultLayout
    }

    fun setLayout(language: String, layout: KeyboardLayout) {
        if (layout !in Languages.of(language).layouts) return
        store.edit().putString("layout_$language", layout.name).apply()
    }

    /** The action of the small key left of the space bar; see [QuickKeys]. */
    var quickKey: String
        get() = store.getString("quickKey", QuickKeys.EMOJI) ?: QuickKeys.EMOJI
        set(v) = store.edit().putString("quickKey", v).apply()

    /** Draw a word by gliding over its letters instead of tapping them. */
    var swipe: Boolean
        get() = store.getBoolean("swipe", true)
        set(v) = store.edit().putBoolean("swipe", v).apply()

    /**
     * Swipe decoding with the new shape engine (beam search over the dictionary). When it
     * is off the keyboard uses the older matcher that only reads the crossed letters.
     */
    var swipeShape: Boolean
        get() = store.getBoolean("swipeShape", true)
        set(v) = store.edit().putBoolean("swipeShape", v).apply()

    var numberRow: Boolean
        get() = store.getBoolean("numberRow", true)
        set(v) = store.edit().putBoolean("numberRow", v).apply()

    /** 0 = small, 1 = medium, 2 = large. */
    var bottomGap: Int
        get() = store.getInt("bottomGap", 1)
        set(v) = store.edit().putInt("bottomGap", v).apply()

    /** See [Backdrop]. */
    var background: Int
        get() = store.getInt("background", Backdrop.COLORS)
        set(v) = store.edit().putInt("background", v).apply()

    /** 0 = none, 1 = light, 2 = medium, 3 = strong. */
    var blur: Int
        get() = store.getInt("blur", 2)
        set(v) = store.edit().putInt("blur", v).apply()

    /** The skin tone last chosen for one emoji; 0 is the default. */
    fun tone(item: String) = store.getInt("tone:$item", 0)
    fun setTone(item: String, tone: Int) = store.edit().putInt("tone:$item", tone).apply()

    var emojiUsage: String
        get() = store.getString("emojiUsage", "") ?: ""
        set(v) = store.edit().putString("emojiUsage", v).apply()

    /** 0 = capsule, 1 = rounded, 2 = square. */
    var shape: Int
        get() = store.getInt("shape", 1)
        set(v) = store.edit().putInt("shape", v).apply()

    /** Flat see-through keys instead of the glass rim and gradient. */
    var clearKeys: Boolean
        get() = store.getBoolean("clearKeys", true)
        set(v) = store.edit().putBoolean("clearKeys", v).apply()

    /** Keys without any tile or rim: the letters sit straight on the background. */
    var borderless: Boolean
        get() = store.getBoolean("borderless", false)
        set(v) = store.edit().putBoolean("borderless", v).apply()

    /** The look of the settings screen: 0 = liquid glass cards, 1 = flat material. */
    var surfaceStyle: Int
        get() = store.getInt("surfaceStyle", 0).coerceIn(0, 1)
        set(v) = store.edit().putInt("surfaceStyle", v.coerceIn(0, 1)).apply()

    /** Capital letter at the start of a sentence. */
    var autoCaps: Boolean
        get() = store.getBoolean("autoCaps", true)
        set(v) = store.edit().putBoolean("autoCaps", v).apply()

    /** The word suggestion bar above the keys. */
    var suggestions: Boolean
        get() = store.getBoolean("suggestions", true)
        set(v) = store.edit().putBoolean("suggestions", v).apply()

    /** Rewrite misspelled words when Space is pressed. */
    var autocorrect: Boolean
        get() = store.getBoolean("autocorrect", true)
        set(v) = store.edit().putBoolean("autocorrect", v).apply()

    /** "word  " becomes "word. ". */
    var doubleSpace: Boolean
        get() = store.getBoolean("doubleSpace", true)
        set(v) = store.edit().putBoolean("doubleSpace", v).apply()

    var bold: Boolean
        get() = store.getBoolean("bold", true)
        set(v) = store.edit().putBoolean("bold", v).apply()

    /**
     * 0 = off, 1 = system click, 2 = imported sound file, 3 and up = a built-in preset.
     * Every value up to the last preset must be kept, or choosing a preset would be lost.
     */
    var soundMode: Int
        get() = if (store.contains("soundMode")) store.getInt("soundMode", 1)
            else if (store.getBoolean("sound", true)) 1 else 0
        set(v) = store.edit().putInt("soundMode", v.coerceIn(KeySound.MODE_OFF, KeySound.MODE_LAST)).apply()

    /** True whenever any key sound is wanted; the view then asks the sound layer to play. */
    var sound: Boolean
        get() = (0 until KeySound.SLOTS).any { soundModeFor(it) != KeySound.MODE_OFF }
        set(v) {
            soundMode = if (v) KeySound.MODE_SYSTEM else KeySound.MODE_OFF
            if (!v) for (kind in 1 until KeySound.SLOTS) setSoundModeFor(kind, SAME_AS_KEYS)
        }

    /**
     * The sound of one key kind (0 letters and others, 1 space bar, 2 backspace, 3 Enter).
     * A kind without its own choice follows the key sound.
     */
    fun soundModeFor(kind: Int): Int {
        val own = when (kind) {
            KeySound.SLOT_SPACE -> store.getInt("soundSpace", SAME_AS_KEYS)
            KeySound.SLOT_DELETE -> store.getInt("soundDelete", SAME_AS_KEYS)
            KeySound.SLOT_ENTER -> store.getInt("soundEnter", SAME_AS_KEYS)
            else -> return soundMode
        }
        return if (own == SAME_AS_KEYS) soundMode else own
    }

    /** [mode] is a sound mode, or [SAME_AS_KEYS] so the kind follows the key sound. */
    fun setSoundModeFor(kind: Int, mode: Int) {
        val key = when (kind) {
            KeySound.SLOT_SPACE -> "soundSpace"
            KeySound.SLOT_DELETE -> "soundDelete"
            KeySound.SLOT_ENTER -> "soundEnter"
            else -> return
        }
        val value = if (mode == SAME_AS_KEYS) SAME_AS_KEYS
        else mode.coerceIn(KeySound.MODE_OFF, KeySound.MODE_LAST)
        store.edit().putInt(key, value).apply()
    }

    var haptics: Boolean
        get() = store.getBoolean("haptics", true)
        set(v) = store.edit().putBoolean("haptics", v).apply()

    /** Last translation language pair; empty means the keyboard language and its partner. */
    var translateFrom: String
        get() = store.getString("translateFrom", "") ?: ""
        set(v) = store.edit().putString("translateFrom", v).apply()

    var translateTo: String
        get() = store.getString("translateTo", "") ?: ""
        set(v) = store.edit().putString("translateTo", v).apply()

    /** Colour overrides of the active look, encoded by [ThemeCodec]; empty = built-in colours. */
    var customColors: String
        get() = store.getString("customColors", "") ?: ""
        set(v) = store.edit().putString("customColors", v).apply()

    fun colorOverrides(): Map<String, Int> = ThemeCodec.decodeColors(customColors)

    fun addColor(token: String, color: Int) {
        if (token !in ThemeCodec.colorTokens) return
        val map = LinkedHashMap(colorOverrides())
        map[token] = color
        customColors = ThemeCodec.encodeColors(map)
    }

    /** Key transparency multiplier: 255 = as designed, lower = more see-through. */
    var keyAlpha: Int
        get() = store.getInt("keyAlpha", 255)
        set(v) = store.edit().putInt("keyAlpha", v.coerceIn(0, 255)).apply()

    /** Android font family name for key labels. */
    var fontFamily: String
        get() = store.getString("fontFamily", ThemeCodec.DEFAULT_FONT) ?: ThemeCodec.DEFAULT_FONT
        set(v) = store.edit().putString("fontFamily", v).apply()

    var italic: Boolean
        get() = store.getBoolean("italic", false)
        set(v) = store.edit().putBoolean("italic", v).apply()

    /** Visible toolbar buttons in order, stored by [com.runeboard.keyboard.core.ToolbarLayout]. */
    var toolbar: String
        get() = store.getString("toolbar", "") ?: ""
        set(v) = store.edit().putString("toolbar", v).apply()

    /** Ask the speech recogniser to work offline when the phone has the language pack. */
    var voiceOffline: Boolean
        get() = store.getBoolean("voiceOffline", false)
        set(v) = store.edit().putBoolean("voiceOffline", v).apply()

    /** True after the first-run setup wizard was finished or skipped. */
    var wizardDone: Boolean
        get() = store.getBoolean("wizardDone", false)
        set(v) = store.edit().putBoolean("wizardDone", v).apply()

    /** Corners of the top bar and keyboard: 0 = oval (default), 1 = square. */
    var corners: Int
        get() = store.getInt("corners", 0).coerceIn(0, 1)
        set(v) = store.edit().putInt("corners", v.coerceIn(0, 1)).apply()

    /** Name of the last imported or exported theme; empty for the built-in look. */
    var themeName: String
        get() = store.getString("themeName", "") ?: ""
        set(v) = store.edit().putString("themeName", v.trim().take(60)).apply()

    /** A snapshot of every look setting as a shareable [KeyboardTheme]. */
    fun theme(): KeyboardTheme = KeyboardTheme(
        name = themeName,
        colors = colorOverrides(),
        keyAlpha = keyAlpha,
        shape = shape,
        clearKeys = clearKeys,
        bold = bold,
        italic = italic,
        font = fontFamily,
        sound = soundMode,
        corners = corners,
    )

    /** Applies a theme from a file over the current light or dark base. */
    fun applyTheme(t: KeyboardTheme) {
        store.edit()
            .putString("themeName", t.name)
            .putString("customColors", ThemeCodec.encodeColors(t.colors))
            .putInt("keyAlpha", t.keyAlpha.coerceIn(0, 255))
            .putInt("shape", t.shape.coerceIn(0, 2))
            .putBoolean("clearKeys", t.clearKeys)
            .putBoolean("bold", t.bold)
            .putBoolean("italic", t.italic)
            .putString("fontFamily", if (t.font in ThemeCodec.fonts) t.font else ThemeCodec.DEFAULT_FONT)
            .putInt("soundMode", t.sound.coerceIn(0, 2))
            .putInt("corners", t.corners.coerceIn(0, 1))
            .apply()
    }

    /** Back to the built-in look. A sound file already imported stays on disk. */
    fun resetLook() {
        store.edit()
            .putString("themeName", "")
            .putString("customColors", "")
            .putInt("keyAlpha", 255)
            .putInt("shape", 1)
            .putBoolean("clearKeys", true)
            .putBoolean("borderless", false)
            .putBoolean("bold", true)
            .putBoolean("italic", false)
            .putString("fontFamily", ThemeCodec.DEFAULT_FONT)
            .putInt("soundMode", 1)
            .putInt("corners", 0)
            .putString("toolbar", "")
            .apply()
    }
}

// Copyright (c) 2026 Rıdvan. MIT License.
package com.runeboard.keyboard.ui

import android.app.LocaleManager
import android.content.Context
import android.os.Build
import com.runeboard.keyboard.core.KeyboardLayout
import com.runeboard.keyboard.core.Languages
import java.util.Locale

/** Appearance settings only. Typed text is never written anywhere. */
class Prefs(context: Context) {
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

    /** Draw a word by gliding over its letters instead of tapping them. */
    var swipe: Boolean
        get() = store.getBoolean("swipe", true)
        set(v) = store.edit().putBoolean("swipe", v).apply()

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

    var sound: Boolean
        get() = store.getBoolean("sound", true)
        set(v) = store.edit().putBoolean("sound", v).apply()

    var haptics: Boolean
        get() = store.getBoolean("haptics", true)
        set(v) = store.edit().putBoolean("haptics", v).apply()
}

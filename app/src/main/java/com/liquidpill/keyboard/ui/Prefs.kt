// Copyright (c) 2026 Rıdvan. MIT License.
package com.liquidpill.keyboard.ui

import android.content.Context

/** Appearance settings only. Typed text is never written anywhere. */
class Prefs(context: Context) {
    // Device-protected storage stays readable after a reboot, before the first unlock.
    private val store = context.createDeviceProtectedStorageContext()
        .getSharedPreferences("appearance", Context.MODE_PRIVATE)

    /** 0 = follow system, 1 = light, 2 = dark. */
    var theme: Int
        get() = store.getInt("theme", 1)
        set(v) = store.edit().putInt("theme", v).apply()

    /** 0 = compact, 1 = normal, 2 = tall. */
    var size: Int
        get() = store.getInt("size", 1)
        set(v) = store.edit().putInt("size", v).apply()

    var turkish: Boolean
        get() = store.getBoolean("turkish", false)
        set(v) = store.edit().putBoolean("turkish", v).apply()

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

    /** 0 = pill, 1 = rounded, 2 = square. */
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

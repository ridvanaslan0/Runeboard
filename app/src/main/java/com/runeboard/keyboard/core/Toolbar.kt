// Copyright (c) 2026 Rıdvan. MIT License.
package com.runeboard.keyboard.core

/**
 * Toolbar buttons, in the order they are shown. The user picks which buttons appear
 * and their order in settings; Settings itself is always shown at the end so the
 * toolbar is never empty and its screen stays one tap away.
 */
object ToolbarLayout {
    const val SETTINGS = "settings"

    /** Every button in the built-in order. */
    val all = listOf(
        "numpad", "emoji", "ascii", "translate", "voice",
        "handwriting", "edit", "clipboard", "layout", SETTINGS,
    )

    /** Buttons the user can hide or move. */
    val customizable: List<String> = all - SETTINGS

    /**
     * Reads the saved list. Empty means the built-in layout. Unknown names are dropped,
     * missing known ones stay hidden, and Settings is always last.
     */
    fun decode(saved: String): List<String> {
        if (saved.isBlank()) return all
        val picked = saved.split(',').map { it.trim() }.filter { it in all }.distinct().toMutableList()
        picked.remove(SETTINGS)
        picked.add(SETTINGS)
        return picked
    }

    /** Stores [ids] (Settings is always added at the end). */
    fun encode(ids: List<String>): String {
        val out = ids.filter { it in all && it != SETTINGS }.distinct().toMutableList()
        out.add(SETTINGS)
        return out.joinToString(",")
    }
}

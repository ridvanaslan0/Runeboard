// Copyright (c) 2026 Rıdvan. MIT License.
package com.runeboard.keyboard.ui

import com.runeboard.keyboard.R
import com.runeboard.keyboard.core.Code
import com.runeboard.keyboard.core.Key

/**
 * One choice for the small key left of the space bar: [name] is the label in the pickers,
 * [icon] is drawn instead of a letter (0 when the key shows its text) and [key] is what
 * the board draws and types.
 */
data class QuickKeyOption(val id: String, val name: Int, val icon: Int, val key: Key)

/** Everything the small key can do, in the order the pickers show it. */
object QuickKeys {
    const val EMOJI = "emoji"
    const val COMMA = "comma"
    const val PERIOD = "period"
    const val CLIPBOARD = "clipboard"
    const val VOICE = "voice"
    const val HANDWRITING = "handwriting"
    const val EDIT = "edit"
    const val TRANSLATE = "translate"
    const val ASCII = "ascii"
    const val GIF = "gif"
    const val STICKER = "sticker"
    const val LAYOUT = "layout"
    const val NUMPAD = "numpad"
    const val SETTINGS = "settings"

    private fun action(id: String, name: Int, icon: Int) =
        QuickKeyOption(id, name, icon, Key(Code.QUICK, "", 1.2f))

    val all: List<QuickKeyOption> = listOf(
        QuickKeyOption(EMOJI, R.string.emoji, R.drawable.ic_emoji, Key(Code.EMOJI, "☺", 1.2f)),
        QuickKeyOption(COMMA, R.string.quick_comma, 0, Key(Code.TEXT, ",", 1.2f)),
        QuickKeyOption(PERIOD, R.string.quick_period, 0, Key(Code.TEXT, ".", 1.2f)),
        action(CLIPBOARD, R.string.clipboard, R.drawable.ic_clipboard),
        action(VOICE, R.string.voice_typing, R.drawable.ic_mic),
        action(HANDWRITING, R.string.handwriting, R.drawable.ic_handwriting),
        action(EDIT, R.string.advanced_editing, R.drawable.ic_edit),
        action(TRANSLATE, R.string.translate, R.drawable.ic_translate),
        action(ASCII, R.string.ascii_emoticons, R.drawable.ic_ascii),
        action(GIF, R.string.gif, R.drawable.ic_gif),
        action(STICKER, R.string.stickers, R.drawable.ic_sticker),
        action(LAYOUT, R.string.keyboard_layout, R.drawable.ic_layout),
        action(NUMPAD, R.string.number_pad, R.drawable.ic_grid),
        action(SETTINGS, R.string.keyboard_settings, R.drawable.ic_settings),
    )

    /** The saved choice, or the emoji key when the id is unknown. */
    fun of(id: String?): QuickKeyOption = all.firstOrNull { it.id == id } ?: all.first()
}

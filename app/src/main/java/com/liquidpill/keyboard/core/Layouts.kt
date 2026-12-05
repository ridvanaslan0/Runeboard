// Copyright (c) 2026 Rıdvan. MIT License.
package com.liquidpill.keyboard.core

enum class Page { LETTERS, NUMBERS, SYMBOLS, NUMPAD }

enum class FieldKind { TEXT, EMAIL, URI, PASSWORD, NUMBER }

enum class Code { TEXT, SHIFT, BACKSPACE, SPACE, ENTER, EMOJI, TO_LETTERS, TO_NUMBERS, TO_SYMBOLS, GAP }

/** [weight] is the key width relative to one letter key. */
data class Key(val code: Code, val label: String = "", val weight: Float = 1f)

object Layouts {
    private fun chars(s: String) = s.map { Key(Code.TEXT, it.toString()) }
    private val backspace = Key(Code.BACKSPACE, "⌫", 1.5f)
    private val gap = Key(Code.GAP, weight = 0.5f)

    fun rows(page: Page, kind: FieldKind = FieldKind.TEXT, numberRow: Boolean = false): List<List<Key>> = when (page) {
        Page.LETTERS -> listOfNotNull(
            if (numberRow) chars("1234567890") else null,
            chars("qwertyuiop"),
            listOf(gap) + chars("asdfghjkl") + gap,
            listOf(Key(Code.SHIFT, "⇧", 1.5f)) + chars("zxcvbnm") + backspace,
            bottom(Key(Code.TO_NUMBERS, "123", 1.4f), kind),
        )
        Page.NUMBERS -> listOf(
            chars("1234567890"),
            chars("-/:;()$&@\""),
            listOf(Key(Code.TO_SYMBOLS, "#+=", 1.5f), gap) + chars(".,?!'") .map { it.copy(weight = 1.2f) } + gap + backspace,
            bottom(Key(Code.TO_LETTERS, "ABC", 1.4f), kind),
        )
        Page.SYMBOLS -> listOf(
            chars("[]{}#%^*+="),
            chars("_\\|~<>€£¥•"),
            listOf(Key(Code.TO_NUMBERS, "123", 1.5f), gap) + chars(".,?!'").map { it.copy(weight = 1.2f) } + gap + backspace,
            bottom(Key(Code.TO_LETTERS, "ABC", 1.4f), kind),
        )
        Page.NUMPAD -> listOf(
            chars("123") + Key(Code.TEXT, "-"),
            chars("456") + Key(Code.TEXT, "+"),
            chars("789") + Key(Code.BACKSPACE, "⌫"),
            chars("*0#.") ,
            listOf(Key(Code.TO_LETTERS, "ABC"), Key(Code.EMOJI, "☺"), Key(Code.TEXT, ","), Key(Code.ENTER, "⏎")),
        )
    }

    private fun bottom(toggle: Key, kind: FieldKind): List<Key> {
        val extra = when (kind) {
            FieldKind.EMAIL -> Key(Code.TEXT, "@")
            FieldKind.URI -> Key(Code.TEXT, "/")
            else -> null
        }
        return listOfNotNull(
            toggle.copy(weight = 1.5f),
            Key(Code.EMOJI, "☺", 1.2f),
            extra,
            Key(Code.SPACE, "space", if (extra == null) 4.8f else 3.8f),
            Key(Code.TEXT, "."),
            Key(Code.ENTER, "⏎", 1.5f),
        )
    }

    /** Typed by holding a letter when the language is Turkish. */
    val turkishHold = mapOf("c" to "ç", "g" to "ğ", "i" to "ı", "o" to "ö", "s" to "ş", "u" to "ü")
}

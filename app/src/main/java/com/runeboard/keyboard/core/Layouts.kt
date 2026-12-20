// Copyright (c) 2026 Rıdvan. MIT License.
package com.runeboard.keyboard.core

enum class Page { LETTERS, NUMBERS, SYMBOLS, NUMPAD }

enum class FieldKind { TEXT, EMAIL, URI, PASSWORD, NUMBER }

enum class Code { TEXT, SHIFT, BACKSPACE, SPACE, ENTER, EMOJI, QUICK, TO_LETTERS, TO_NUMBERS, TO_SYMBOLS, GAP }

/**
 * Letter arrangements. The first twelve keep their original preferences indexes so an
 * update from 1.4.0 still reads the saved layout correctly. Everything after them is new.
 */
enum class KeyboardLayout(val label: String) {
    QWERTY("QWERTY"),
    AZERTY("AZERTY"),
    F("Turkish F"),
    QWERTZ("QWERTZ"),
    TURKISH_Q("Turkish Q"),
    ARABIC("Arabic"),
    PERSIAN("Persian"),
    RUSSIAN("Russian"),
    UKRAINIAN("Ukrainian"),
    GREEK("Greek"),
    HEBREW("Hebrew"),
    URDU("Urdu"),
    ALBANIAN("Albanian"),
    AMHARIC("Amharic"),
    ARMENIAN("Armenian"),
    ARMENIAN_TYPEWRITER("Armenian Typewriter"),
    ASSAMESE("Assamese"),
    AZERI("Azerbaijani"),
    BELARUSIAN("Belarusian"),
    BENGALI("Bengali"),
    BULGARIAN("Bulgarian"),
    BURMESE("Burmese"),
    COLEMAK("Colemak"),
    CROATIAN("Croatian"),
    DANISH("Danish"),
    DVORAK("Dvorak"),
    ESTONIAN("Estonian"),
    GEORGIAN("Georgian"),
    GUJARATI("Gujarati"),
    HANGUL("Hangul"),
    HINDI("Hindi"),
    ICELANDIC("Icelandic"),
    JAPANESE("Japanese"),
    KANNADA("Kannada"),
    KAZAKH("Kazakh"),
    KHMER("Khmer"),
    KYRGYZ("Kyrgyz"),
    LAO("Lao"),
    MACEDONIAN("Macedonian"),
    MALAYALAM("Malayalam"),
    MONGOLIAN("Mongolian"),
    NORWEGIAN("Norwegian"),
    ODIA("Odia"),
    PASHTO("Pashto"),
    PINYIN("Pinyin"),
    PUNJABI("Punjabi"),
    SERBIAN("Serbian"),
    SERBIAN_LATIN("Serbian Latin"),
    SINDHI("Sindhi"),
    SINHALA("Sinhala"),
    SORANI("Sorani"),
    SWEDISH("Swedish"),
    TAJIK("Tajik"),
    TAMIL("Tamil"),
    TELUGU("Telugu"),
    THAI("Thai"),
    TIBETAN("Tibetan"),
    UYGHUR("Uyghur"),
}

/**
 * [weight] is the key width relative to one letter key. [shifted] is the label typed while
 * Shift is on; boards that put independent vowels or small kana on a shift layer use it.
 * A label can contain more than one character (Arabic lam-alef, Tamil ligatures).
 */
data class Key(
    val code: Code,
    val label: String = "",
    val weight: Float = 1f,
    val shifted: String? = null,
)

object Layouts {
    private fun chars(s: String) = s.map { Key(Code.TEXT, it.toString()) }
    private fun chars(labels: List<String>) = labels.map { Key(Code.TEXT, it) }
    private val backspace = Key(Code.BACKSPACE, "⌫", 1.5f)
    private val shiftKey = Key(Code.SHIFT, "⇧", 1.5f)
    /** The small key left of the space bar; the keyboard replaces it with the saved choice. */
    val quickKey = Key(Code.EMOJI, "☺", 1.2f)

    /** Letter rows plus the bottom row. Some scripts need four or five letter rows. */
    fun letterRowCount(layout: KeyboardLayout): Int = LayoutBoards.of(layout).rows.size + 1

    fun rows(
        page: Page,
        kind: FieldKind = FieldKind.TEXT,
        numberRow: Boolean = false,
        layout: KeyboardLayout = KeyboardLayout.QWERTY,
        language: Language = Languages.of("en"),
        quick: Key = quickKey,
    ): List<List<Key>> = when (page) {
        Page.LETTERS -> listOfNotNull(
            if (numberRow) digits(language) else null,
        ) + letterRows(layout, kind, language, quick)
        Page.NUMBERS -> listOf(
            chars("1234567890"),
            chars("-/:;()$&@\""),
            listOf(Key(Code.TO_SYMBOLS, "#+=", 1.5f), gap) + punctuation(language) + gap + backspace,
            bottom(Key(Code.TO_LETTERS, "ABC", 1.4f), kind, language),
        )
        Page.SYMBOLS -> listOf(
            chars("[]{}#%^*+="),
            chars("_\\|~<>€£¥•"),
            listOf(Key(Code.TO_NUMBERS, "123", 1.5f), gap) + punctuation(language) + gap + backspace,
            bottom(Key(Code.TO_LETTERS, "ABC", 1.4f), kind, language),
        )
        Page.NUMPAD -> listOf(
            chars("123") + Key(Code.TEXT, "-"),
            chars("456") + Key(Code.TEXT, "+"),
            chars("789") + Key(Code.BACKSPACE, "⌫"),
            chars("*0#."),
            listOf(Key(Code.TO_LETTERS, "ABC"), Key(Code.EMOJI, "☺"), Key(Code.TEXT, ","), Key(Code.ENTER, "⏎")),
        )
    }

    private val gap = Key(Code.GAP, weight = 0.5f)

    /** The number row in the script the language actually uses (Devanagari, Thai, …). */
    private fun digits(language: Language): List<Key> {
        val native = language.digits
        return "1234567890".map { digit ->
            val index = digit.digitToInt()
            Key(Code.TEXT, if (index in native.indices) native[index].toString() else digit.toString())
        }
    }

    /**
     * Number and symbol pages share the language's own comma and period (Arabic, Persian,
     * Devanagari and Thai boards use their native marks) instead of hard-coded ASCII.
     */
    private fun punctuation(language: Language): List<Key> {
        val marks = listOf(language.comma, language.period, "?", "!", "'").distinct()
        return marks.map { Key(Code.TEXT, it, 6f / marks.size) }
    }

    /**
     * Builds the letter rows from the generated board data. Shorter rows are centred with
     * gap keys, and the shift key only appears when the board has a shifted layer or the
     * language uses letter case.
     */
    private fun letterRows(
        layout: KeyboardLayout,
        kind: FieldKind,
        language: Language,
        quick: Key,
    ): List<List<Key>> {
        val board = LayoutBoards.of(layout)
        val rows = if (language.rtl) board.rows.map { it.reversed() } else board.rows
        val shiftedRows = if (language.rtl) board.shifted.map { it.reversed() } else board.shifted
        val target = rows.maxOfOrNull { it.size } ?: 0
        val hasShifted = shiftedRows.any { row -> row.any { it.isNotEmpty() } }
        val shift = hasShifted || language.caseSensitive
        val last = rows.lastIndex
        return rows.mapIndexed { index, labels ->
            val extras = (if (shift) 1.5f else 0f) + 1.5f
            val missing = (target - labels.size - (if (index == last) extras else 0f)).coerceAtLeast(0f)
            val side = if (missing > 0f) Key(Code.GAP, weight = missing / 2f) else null
            val keys = labels.mapIndexed { i, label ->
                val alt = shiftedRows.getOrNull(index)?.getOrNull(i)?.takeIf { it.isNotEmpty() && it != label }
                Key(Code.TEXT, label, 1f, alt)
            }
            buildList {
                if (side != null) add(side)
                if (index == last && shift) add(shiftKey)
                addAll(keys)
                if (index == last) {
                    add(backspace)
                }
                if (side != null) add(side)
            }
        } + listOf(bottom(Key(Code.TO_NUMBERS, "123", 1.4f), kind, language, quick))
    }

    /** [quick] is the small key left of the space bar; other pages keep the emoji key. */
    private fun bottom(toggle: Key, kind: FieldKind, language: Language, quick: Key = quickKey): List<Key> {
        val extra = when (kind) {
            FieldKind.EMAIL -> Key(Code.TEXT, "@")
            FieldKind.URI -> Key(Code.TEXT, "/")
            else -> null
        }
        return listOfNotNull(
            toggle.copy(weight = 1.5f),
            quick,
            extra,
            Key(Code.SPACE, "space", if (extra == null) 4.8f else 3.8f),
            Key(Code.TEXT, language.period),
            Key(Code.ENTER, "⏎", 1.5f),
        )
    }
}

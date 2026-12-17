// Copyright (c) 2026 Rıdvan. MIT License.
package com.runeboard.keyboard.engine

import java.util.Locale

/** True for combining marks, which belong to the word in Indic and Southeast Asian scripts. */
fun isWordMark(c: Char): Boolean = when (Character.getType(c)) {
    Character.NON_SPACING_MARK.toInt(),
    Character.COMBINING_SPACING_MARK.toInt(),
    Character.ENCLOSING_MARK.toInt() -> true
    else -> false
}

/** Letters, digits, combining marks and the joiners used by complex scripts. */
fun isWordCodePoint(c: Char): Boolean =
    c.isLetterOrDigit() || isWordMark(c) || c == '\'' || c == '’' ||
        c == '\u200C' || c == '\u200D'

/** Lowercases typed words for dictionary lookup, with Turkish dotted/dotless i handled. */
fun normalizeWord(raw: String, locale: Locale): String =
    raw.lowercase(locale)
        .replace('’', '\'')
        .filter { it.isLetter() || isWordMark(it) || it == '\'' || it == '\u200C' || it == '\u200D' }
        .trim('\'')
        .take(64)

/**
 * Gives a suggestion the capitalisation of what the user has typed:
 * "Tel" -> "Telefon", all caps stay all caps, otherwise lowercase.
 */
fun applyCase(sample: String, word: String, locale: Locale): String {
    val letters = sample.filter { it.isLetter() }
    return when {
        letters.length >= 2 && letters.all { it.isUpperCase() } -> word.uppercase(locale)
        sample.firstOrNull()?.isUpperCase() == true ->
            word.replaceFirstChar { if (it.isLowerCase()) it.titlecase(locale) else it.toString() }
        else -> word
    }
}

/** Small text-editing rules that are independent of Android views. */
object SmartEdit {
    private fun wordEnd(before: String, index: Int): Boolean {
        if (index < 0) return false
        val c = before[index]
        return c.isLetterOrDigit() || c == '\'' || c == '’'
    }

    /** True when text already ends with two spaces after a word. */
    fun doubleSpacePeriod(before: String): Boolean =
        before.endsWith("  ") && wordEnd(before, before.length - 3)

    /**
     * True on the second Space press after a word: the text ends with one space that
     * should become ". ". This is what turns two presses into a period, not three.
     */
    fun singleSpacePeriod(before: String): Boolean =
        before.endsWith(" ") && !before.endsWith("  ") && wordEnd(before, before.length - 2)
}

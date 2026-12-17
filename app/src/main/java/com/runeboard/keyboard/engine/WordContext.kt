// Copyright (c) 2026 Rıdvan. MIT License.
package com.runeboard.keyboard.engine

/** Reads the word being typed and the one before it from the text before the cursor. */
object WordContext {
    fun isWordChar(c: Char) = isWordCodePoint(c)

    /** The unfinished word at the cursor, or "" when the cursor follows a space or punctuation. */
    fun currentWord(text: String): String {
        if (text.isEmpty() || !isWordChar(text[text.length - 1])) return ""
        var start = text.length
        while (start > 0 && isWordChar(text[start - 1])) start--
        return text.substring(start)
    }

    /** The completed word before the one being typed, skipping spaces and punctuation. */
    fun previousWord(text: String): String {
        var i = text.length
        while (i > 0 && isWordChar(text[i - 1])) i--
        while (i > 0 && !isWordChar(text[i - 1])) i--
        val end = i
        while (i > 0 && isWordChar(text[i - 1])) i--
        return text.substring(i, end)
    }
}

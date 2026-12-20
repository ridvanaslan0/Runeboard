// Copyright (c) 2026 Rıdvan. MIT License.
package com.runeboard.keyboard.core

import java.text.Normalizer
import java.util.Locale

/**
 * Case-, diacritic- and script-mark-insensitive matching shared by the emoji, GIF,
 * sticker and clipboard searches. Folding keeps letters of every script, so searching
 * in Turkish, Arabic, Devanagari or Japanese all compare the words the same way.
 */
object TextSearch {
    private val spaces = Regex("\\s+")

    fun fold(text: String): String {
        // Root lower-casing plus NFD makes Turkish İ/I, accents and Arabic harakat
        // comparable no matter which keyboard language is active.
        val lower = Normalizer.normalize(text.lowercase(Locale.ROOT), Normalizer.Form.NFD)
        val out = StringBuilder(lower.length)
        var i = 0
        while (i < lower.length) {
            val cp = lower.codePointAt(i)
            i += Character.charCount(cp)
            when (cp) {
                'ı'.code -> out.append('i')
                'ß'.code -> out.append("ss")
                'æ'.code -> out.append("ae")
                'œ'.code -> out.append("oe")
                'ø'.code -> out.append('o')
                'đ'.code, 'ð'.code -> out.append('d')
                'ł'.code -> out.append('l')
                'þ'.code -> out.append("th")
                else -> when (Character.getType(cp)) {
                    Character.NON_SPACING_MARK.toInt(),
                    Character.COMBINING_SPACING_MARK.toInt(),
                    Character.ENCLOSING_MARK.toInt(),
                    -> Unit
                    else -> if (Character.isLetterOrDigit(cp)) out.appendCodePoint(cp) else out.append(' ')
                }
            }
        }
        return out.toString().trim().replace(spaces, " ")
    }

    /** Folded query tokens; empty when the query is blank. */
    fun tokens(query: String): List<String> =
        fold(query).split(' ').filter { it.isNotEmpty() }.distinct()

    /**
     * Every query token must occur in at least one already-folded keyword. Exact keyword
     * matches score best, then prefix matches, then matches inside a longer word.
     */
    fun score(keywords: List<String>, tokens: List<String>): Int? {
        if (tokens.isEmpty()) return 0
        var total = 0
        for (token in tokens) {
            var best = Int.MAX_VALUE
            for (word in keywords) {
                val at = word.indexOf(token)
                if (at < 0) continue
                val score = when {
                    word == token -> 0
                    at == 0 -> 1
                    else -> 2
                }
                if (score < best) best = score
                if (best == 0) break
            }
            if (best == Int.MAX_VALUE) return null
            total += best
        }
        return total
    }

    /** Clipboard-style filtering: every token has to appear somewhere in the text. */
    fun filterTexts(texts: List<String>, query: String): List<String> {
        val tokens = tokens(query)
        if (tokens.isEmpty()) return texts
        return texts.filter { text ->
            val folded = fold(text)
            tokens.all { folded.contains(it) }
        }
    }
}

object EmojiSearch {
    /**
     * Filters [items] using bundled CLDR keywords for the active keyboard language.
     * Results put exact and prefix matches before matches inside longer words, keeping
     * the original emoji order for ties.
     */
    fun filter(items: List<String>, keywords: Map<String, List<String>>, query: String): List<String> {
        val tokens = TextSearch.tokens(query)
        if (tokens.isEmpty()) return items
        return items.withIndex()
            .mapNotNull { (index, item) ->
                val words = keywords[EmojiData.searchKey(item)] ?: return@mapNotNull null
                val score = TextSearch.score(words, tokens) ?: return@mapNotNull null
                Ranked(item, score, index)
            }
            .sortedWith(compareBy<Ranked<String>> { it.score }.thenBy { it.index })
            .map { it.value }
    }

    fun keywordsFor(item: String, keywords: Map<String, List<String>>): List<String> =
        keywords[EmojiData.searchKey(item)].orEmpty()
}

object MediaSearch {
    private data class Entry(val item: MediaItem, val words: List<String>)

    /** Folds direct tags plus the localized names of each item's related emoji. */
    fun keywordsFor(item: MediaItem, emojiKeywords: Map<String, List<String>>): List<String> {
        val words = LinkedHashSet<String>()
        words += TextSearch.tokens(item.tags)
        for (emoji in item.emojiTags.split(' ')) {
            if (emoji.isNotEmpty()) words += EmojiSearch.keywordsFor(emoji, emojiKeywords)
        }
        return words.toList()
    }

    // Keyword lists are rebuilt only when the catalogue or the language table changes,
    // not on every typed letter; the panel calls filter once per keystroke.
    private var cachedItems: List<MediaItem>? = null
    private var cachedKeywords: Map<String, List<String>>? = null
    private var cachedEntries: List<Entry> = emptyList()

    private fun entriesFor(items: List<MediaItem>, emojiKeywords: Map<String, List<String>>): List<Entry> {
        if (items === cachedItems && emojiKeywords === cachedKeywords) return cachedEntries
        val entries = items.map { Entry(it, keywordsFor(it, emojiKeywords)) }
        cachedItems = items
        cachedKeywords = emojiKeywords
        cachedEntries = entries
        return entries
    }

    fun filter(
        items: List<MediaItem>,
        query: String,
        emojiKeywords: Map<String, List<String>>,
    ): List<MediaItem> {
        val tokens = TextSearch.tokens(query)
        if (tokens.isEmpty()) return items
        val entries = entriesFor(items, emojiKeywords)
        return entries.withIndex()
            .mapNotNull { (index, entry) ->
                val score = TextSearch.score(entry.words, tokens) ?: return@mapNotNull null
                Ranked(entry.item, score, index)
            }
            .sortedWith(compareBy<Ranked<MediaItem>> { it.score }.thenBy { it.index })
            .map { it.value }
    }
}

private data class Ranked<T>(val value: T, val score: Int, val index: Int)

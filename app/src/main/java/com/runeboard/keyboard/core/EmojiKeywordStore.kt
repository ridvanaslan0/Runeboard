// Copyright (c) 2026 Rıdvan. MIT License.
package com.runeboard.keyboard.core

import android.content.Context
import android.content.res.AssetManager

/**
 * Loads the bundled CLDR emoji keywords for one keyboard language. Only one language
 * table is kept in memory at a time; a missing table falls back to English, and a
 * missing entry returns no keywords so nothing is downloaded at runtime.
 */
object EmojiKeywordStore {
    private var cachedLanguage: String? = null
    private var cached: Map<String, List<String>> = emptyMap()

    @Synchronized
    fun load(context: Context, language: String): Map<String, List<String>> {
        if (language == cachedLanguage) return cached
        val assets = context.applicationContext.assets
        val items = EmojiData.allItems
        val lines = read(assets, "emoji_search/$language.txt") ?: read(assets, "emoji_search/en.txt")
        val table = if (lines == null) emptyMap() else buildMap(items, lines)
        cachedLanguage = language
        cached = table
        return table
    }

    /** Drops the loaded table when the system needs memory; it is read again on next use. */
    @Synchronized
    fun trim() {
        cachedLanguage = null
        cached = emptyMap()
    }

    private fun buildMap(items: List<String>, lines: List<String>): Map<String, List<String>> {
        val table = HashMap<String, List<String>>(items.size)
        items.forEachIndexed { index, item ->
            val line = lines.getOrNull(index)?.trim().orEmpty()
            if (line.isNotEmpty()) {
                table[EmojiData.searchKey(item)] = line.split(' ').filter { it.isNotEmpty() }
            }
        }
        return table
    }

    private fun read(assets: AssetManager, path: String): List<String>? =
        runCatching { assets.open(path).bufferedReader(Charsets.UTF_8).use { it.readLines() } }.getOrNull()
}

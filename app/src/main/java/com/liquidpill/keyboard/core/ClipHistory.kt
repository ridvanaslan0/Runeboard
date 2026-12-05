// Copyright (c) 2026 Rıdvan. MIT License.
package com.liquidpill.keyboard.core

/** Recently copied texts, newest first. Held in memory only, never written to disk. */
class ClipHistory(private val limit: Int = 20) {
    private val entries = ArrayDeque<String>()
    /** Remembered so that clearing is not undone by re-reading the same clipboard. */
    private var dismissed: String? = null

    val items: List<String> get() = entries.toList()

    fun add(text: String) {
        if (text.isBlank() || text == dismissed || text.length > 20_000) return
        dismissed = null
        entries.remove(text)
        entries.addFirst(text)
        while (entries.size > limit) entries.removeLast()
    }

    fun clear(current: String?) {
        entries.clear()
        dismissed = current
    }
}

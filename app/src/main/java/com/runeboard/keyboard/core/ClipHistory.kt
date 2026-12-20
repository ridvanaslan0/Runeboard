// Copyright (c) 2026 Rıdvan. MIT License.
package com.runeboard.keyboard.core

/** Recently copied texts, newest first. Held in memory only, never written to disk. */
class ClipHistory(private val limit: Int = 20) {
    private val entries = ArrayDeque<String>()
    /** Pinned texts stay at the top and survive Clear, until unpinned. */
    private val pins = LinkedHashSet<String>()
    /** Remembered so that clearing is not undone by re-reading the same clipboard. */
    private var dismissed: String? = null

    /** Pinned clips first, then the recent ones, newest first. */
    val items: List<String> get() = pins.toList() + entries.toList()

    fun isPinned(text: String): Boolean = text in pins

    fun add(text: String) {
        if (text.isBlank() || text == dismissed || text.length > 20_000 || text in pins) return
        dismissed = null
        entries.remove(text)
        entries.addFirst(text)
        while (entries.size > limit) entries.removeLast()
    }

    /** Pins or unpins [text]; pinned clips are kept when the history is cleared. */
    fun togglePin(text: String) {
        if (text.isBlank() || text.length > 20_000) return
        if (pins.remove(text)) {
            // Unpinned clips go back to the recent list instead of disappearing.
            entries.remove(text)
            entries.addFirst(text)
            while (entries.size > limit) entries.removeLast()
        } else {
            entries.remove(text)
            dismissed = null
            pins.add(text)
        }
    }

    /** Clears the recent clips; pinned ones stay. */
    fun clear(current: String?) {
        entries.clear()
        dismissed = current
    }
}

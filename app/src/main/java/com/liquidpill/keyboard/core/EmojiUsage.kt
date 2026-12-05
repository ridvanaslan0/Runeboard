// Copyright (c) 2026 Rıdvan. MIT License.
package com.liquidpill.keyboard.core

/**
 * Recently used emoji, listed most used first (ties: newest first).
 * When full, the one unused for longest makes room.
 */
class EmojiUsage(saved: String = "", private val limit: Int = 40) {
    private data class Use(val count: Int, val order: Long)

    private val uses = HashMap<String, Use>()

    init {
        for (line in saved.split('\n')) {
            val parts = line.split('\t')
            if (parts.size != 3) continue
            val count = parts[1].toIntOrNull() ?: continue
            val order = parts[2].toLongOrNull() ?: continue
            uses[parts[0]] = Use(count, order)
        }
    }

    fun record(emoji: String) {
        val next = (uses.values.maxOfOrNull { it.order } ?: 0L) + 1
        uses[emoji] = Use((uses[emoji]?.count ?: 0) + 1, next)
        while (uses.size > limit) uses.remove(uses.entries.minByOrNull { it.value.order }!!.key)
    }

    val items: List<String>
        get() = uses.entries
            .sortedWith(compareByDescending<Map.Entry<String, Use>> { it.value.count }.thenByDescending { it.value.order })
            .map { it.key }

    fun save(): String = uses.entries.joinToString("\n") { "${it.key}\t${it.value.count}\t${it.value.order}" }
}

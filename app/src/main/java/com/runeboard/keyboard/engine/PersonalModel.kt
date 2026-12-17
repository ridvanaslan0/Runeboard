// Copyright (c) 2026 Rıdvan. MIT License.
package com.runeboard.keyboard.engine

import kotlin.math.abs

/**
 * Words the keyboard has learned from this user, their pair counts for next-word
 * prediction, and words the user added by hand. Pure data, so it can be unit tested.
 * All methods are synchronised: the user interface learns while suggestions read.
 */
class PersonalModel(
    wordsSaved: String = "",
    bigramsSaved: String = "",
    private val wordLimit: Int = 4000,
    private val bigramLimit: Int = 5000,
) {
    private class Entry(var count: Int, var pinned: Boolean)

    private val words = HashMap<String, Entry>()
    private val bigrams = HashMap<String, HashMap<String, Int>>()
    private var bigramCount = 0

    init {
        for (line in wordsSaved.lineSequence()) {
            val parts = line.split('\t')
            if (parts.size < 2) continue
            val count = parts[1].toIntOrNull() ?: continue
            val word = parts[0]
            if (count <= 0 || word.isEmpty()) continue
            words[word] = Entry(count, parts.size > 2 && parts[2] == "1")
        }
        for (line in bigramsSaved.lineSequence()) {
            val parts = line.split('\t')
            if (parts.size != 3) continue
            val count = parts[2].toIntOrNull() ?: continue
            if (count <= 0 || parts[0].isEmpty() || parts[1].isEmpty()) continue
            val next = bigrams.getOrPut(parts[0]) { HashMap() }
            if (!next.containsKey(parts[1])) bigramCount++
            next[parts[1]] = (next[parts[1]] ?: 0) + count
        }
    }

    /** A word typed by the user, with the word that came before it. */
    @Synchronized
    fun learn(word: String, previous: String?) {
        if (word.length < 2 || word.length > 32) return
        val entry = words.getOrPut(word) { Entry(0, false) }
        entry.count = minOf(entry.count + 1, 1_000_000)
        if (previous != null && previous.length >= 2 && previous != word) {
            val next = bigrams.getOrPut(previous) { HashMap() }
            if (!next.containsKey(word)) bigramCount++
            next[word] = minOf((next[word] ?: 0) + 1, 1_000_000)
        }
        prune()
    }

    @Synchronized
    fun addUserWord(word: String) {
        if (word.isEmpty() || word.length > 32) return
        val entry = words.getOrPut(word) { Entry(0, false) }
        entry.pinned = true
        entry.count = maxOf(entry.count, 1000)
    }

    @Synchronized
    fun removeUserWord(word: String) {
        words.remove(word)
    }

    @Synchronized
    fun userWords(): List<String> =
        words.entries.filter { it.value.pinned }.sortedBy { it.key }.map { it.key }

    @Synchronized
    fun countOf(word: String): Int = words[word]?.count ?: 0

    @Synchronized
    fun isKnown(word: String): Boolean = words.containsKey(word)

    @Synchronized
    fun completions(prefix: String, limit: Int): List<String> {
        if (prefix.isEmpty()) return emptyList()
        return words.entries.asSequence()
            .filter { it.key.length > prefix.length && it.key.startsWith(prefix) }
            .sortedWith(compareByDescending<Map.Entry<String, Entry>> { it.value.pinned }
                .thenByDescending { it.value.count })
            .map { it.key }
            .take(limit)
            .toList()
    }

    /** Learned words close to [typed]; used to correct names the dictionary does not know. */
    @Synchronized
    fun near(typed: String, maxDistance: Int, limit: Int): List<String> {
        if (typed.length < 3 || limit <= 0) return emptyList()
        return words.entries.asSequence()
            .filter {
                it.value.pinned || it.value.count >= 2
            }
            .filter { it.key != typed && abs(it.key.length - typed.length) <= maxDistance }
            .mapNotNull { entry ->
                val distance = EditDistance.damerau(typed, entry.key, maxDistance)
                if (distance <= maxDistance) Triple(entry.key, distance, entry.value) else null
            }
            .sortedWith(compareByDescending<Triple<String, Int, Entry>> { it.third.pinned }
                .thenBy { it.second }
                .thenByDescending { it.third.count })
            .map { it.first }
            .take(limit)
            .toList()
    }

    /** Words the user typed after [previous], most frequent first. */
    @Synchronized
    fun nextWords(previous: String, limit: Int): List<String> {
        if (previous.isEmpty()) return emptyList()
        val next = bigrams[previous] ?: return emptyList()
        return next.entries.asSequence()
            .sortedByDescending { it.value }
            .map { it.key }
            .take(limit)
            .toList()
    }

    @Synchronized
    fun resetLearned() {
        words.entries.removeAll { !it.value.pinned }
        for (entry in words.values) if (entry.pinned) entry.count = maxOf(entry.count, 1000)
        bigrams.clear()
        bigramCount = 0
    }

    @Synchronized
    fun saveWords(): String =
        words.entries.sortedBy { it.key }.joinToString("\n") {
            "${it.key}\t${it.value.count}\t${if (it.value.pinned) 1 else 0}"
        }

    @Synchronized
    fun saveBigrams(): String {
        val out = StringBuilder()
        for ((previous, next) in bigrams) {
            for ((word, count) in next) {
                if (out.isNotEmpty()) out.append('\n')
                out.append(previous).append('\t').append(word).append('\t').append(count)
            }
        }
        return out.toString()
    }

    private fun prune() {
        if (words.size > wordLimit) {
            val removable = words.entries
                .filter { !it.value.pinned }
                .sortedBy { it.value.count }
            var excess = words.size - wordLimit
            for (entry in removable) {
                if (excess-- <= 0) break
                words.remove(entry.key)
            }
        }
        if (bigramCount > bigramLimit * 5 / 4) {
            val pairs = ArrayList<Triple<String, String, Int>>(bigramCount)
            for ((previous, next) in bigrams) for ((word, count) in next) {
                pairs += Triple(previous, word, count)
            }
            pairs.sortByDescending { it.third }
            bigrams.clear()
            bigramCount = 0
            for ((previous, word, count) in pairs.take(bigramLimit)) {
                val next = bigrams.getOrPut(previous) { HashMap() }
                next[word] = count
                bigramCount++
            }
        }
    }
}

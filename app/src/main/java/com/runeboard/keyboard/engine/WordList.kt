// Copyright (c) 2026 Rıdvan. MIT License.
package com.runeboard.keyboard.engine

import com.runeboard.keyboard.core.Script
import com.runeboard.keyboard.engine.swipe.SwipeTrie
import kotlin.math.abs

/**
 * An in-memory word list with frequencies for suggestions and spelling correction.
 *
 * Correction follows the SymSpell idea (Wolf Garbe, MIT): words are indexed by their
 * "deletes" (the word with up to two letters removed), so candidates within a small edit
 * distance are found without scanning the whole list. Unlike SymSpell, delete strings are
 * stored as packed 64-bit hashes rather than strings, which keeps the index at a few
 * megabytes. Every candidate is checked with a real Damerau-Levenshtein distance, so a
 * hash collision can only cause an extra check, never a wrong correction.
 */
class WordList private constructor(
    private val words: Array<String>,
    private val freqs: IntArray,
    private val keys: Array<String>,
    private val script: Script,
    private val index: LongArray,
    private val common: List<String>,
) {
    class Hit(val word: String, val distance: Int, val frequency: Int)

    /** Built on first use and dropped with the dictionary; it costs a couple of megabytes. */
    @Volatile
    private var trie: SwipeTrie? = null

    companion object {
        /** Queries and index entries share the same edit distance limit. */
        const val MAX_EDIT = 2

        /** Only the start of a word is indexed; long words get no suffix corrections. */
        private const val PREFIX = 12

        /** Hash bits chosen so packed entries stay positive in a sorted LongArray. */
        private const val HASH_BITS = 39
        private const val HASH_MASK = (1L shl HASH_BITS) - 1
        private const val ID_BITS = 64 - HASH_BITS
        private const val ID_MASK = (1L shl ID_BITS) - 1

        /** Number of distance checks per lookup; keeps a pathological query cheap. */
        private const val CHECK_BUDGET = 8000

        /** [entries] may contain duplicates; the highest frequency wins. */
        fun of(
            entries: Collection<Pair<String, Int>>,
            script: Script = Script.LATIN,
            readings: Map<String, String> = emptyMap(),
        ): WordList {
            val best = HashMap<String, Int>(entries.size * 2)
            for ((word, freq) in entries) {
                if (word.isEmpty() || freq <= 0) continue
                val previous = best[word]
                if (previous == null || freq > previous) best[word] = freq
            }
            val sorted = best.entries.sortedBy { it.key }
            val words = Array(sorted.size) { sorted[it].key }
            val freqs = IntArray(sorted.size) { sorted[it].value }
            val keys = Array(sorted.size) { i ->
                val reading = readings[words[i]] ?: words[i]
                val key = Swipe.normalize(reading, script)
                if (key == words[i]) words[i] else key
            }
            val common = words.indices
                .sortedByDescending { freqs[it] }
                .asSequence()
                .map { words[it] }
                .filter { it.length >= 2 }
                .take(48)
                .toList()
            return WordList(words, freqs, keys, script, buildIndex(words), common)
        }

        fun empty() = WordList(emptyArray(), IntArray(0), emptyArray(), Script.LATIN, LongArray(0), emptyList())

        private fun hash(s: String): Long {
            var h = -0x340d631b7bdddcdbL // FNV-1a offset basis
            for (c in s) {
                h = h xor c.code.toLong()
                h *= 0x100000001b3L
            }
            return h and HASH_MASK
        }

        private fun deletes(prefix: String, depth: Int, into: HashSet<String>) {
            into.add(prefix)
            var level: List<String> = listOf(prefix)
            repeat(depth) {
                val next = HashSet<String>()
                for (s in level) {
                    if (s.length <= 1) continue
                    for (i in s.indices) next.add(s.removeRange(i, i + 1))
                }
                into.addAll(next)
                level = next.toList()
            }
        }

        private fun buildIndex(words: Array<String>): LongArray {
            var data = LongArray(1 shl 16)
            var size = 0
            val variants = HashSet<String>(96)
            for (id in words.indices) {
                val word = words[id]
                val prefix = if (word.length > PREFIX) word.substring(0, PREFIX) else word
                variants.clear()
                deletes(prefix, MAX_EDIT, variants)
                for (v in variants) {
                    if (size == data.size) data = data.copyOf(data.size * 2)
                    data[size++] = (hash(v) shl ID_BITS) or id.toLong()
                }
            }
            java.util.Arrays.sort(data, 0, size)
            return data.copyOf(size)
        }
    }

    val size get() = words.size

    fun isWord(word: String) = indexOf(word) >= 0

    fun frequency(word: String): Int {
        val i = indexOf(word)
        return if (i < 0) 0 else freqs[i]
    }

    /** The most frequent words, used as fallback next-word suggestions. */
    fun common(limit: Int): List<String> = common.take(limit)

    /**
     * The word list as a trie the swipe beam search walks. Spellings are the normalized keys
     * built above, so accented, final-form and marked words are reachable on their plain keys.
     */
    fun swipeTrie(): SwipeTrie {
        trie?.let { return it }
        val built = SwipeTrie.build(words, keys, freqs)
        trie = built
        return built
    }

    /**
     * Words that the [pattern] from a glide over the keys spells, best first. Candidates
     * are compared with normalized, folded letters, so a path over plain keys can find
     * accented, final-form or marked spellings. The list is small enough that a full scan
     * stays cheap on the background worker; a folded first-letter check skips most words
     * before the full path comparison.
     */
    fun swipe(pattern: String, limit: Int, extraFold: Map<Char, Char> = emptyMap()): List<String> {
        if (limit <= 0 || words.isEmpty()) return emptyList()
        val query = Swipe.normalize(pattern, script)
        if (query.length < 2) return emptyList()
        fun f(c: Char): Char = Swipe.fold(extraFold[c] ?: c)
        val first = f(query[0])
        val best = ArrayList<Pair<Int, Int>>() // cost to index
        for (i in keys.indices) {
            val key = keys[i]
            if (key.length < 2 || f(key[0]) != first) continue
            val cost = Swipe.cost(query, key, extraFold)
            if (cost >= 0) best += cost to i
        }
        return best.sortedWith(compareBy<Pair<Int, Int>> { it.first }.thenByDescending { freqs[it.second] })
            .asSequence()
            .map { words[it.second] }
            .take(limit)
            .toList()
    }

    /** Words that begin with [prefix], most frequent first; the exact word is skipped. */
    fun completions(prefix: String, limit: Int): List<String> {
        if (prefix.isEmpty() || limit <= 0) return emptyList()
        var lo = 0
        var hi = words.size
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            if (words[mid] < prefix) lo = mid + 1 else hi = mid
        }
        val best = ArrayList<Pair<String, Int>>(limit)
        var i = lo
        while (i < words.size && words[i].startsWith(prefix)) {
            if (words[i].length > prefix.length) {
                val entry = words[i] to freqs[i]
                var pos = 0
                while (pos < best.size && best[pos].second >= entry.second) pos++
                if (pos < limit) {
                    best.add(pos, entry)
                    if (best.size > limit) best.removeAt(best.size - 1)
                }
            }
            i++
        }
        return best.map { it.first }
    }

    /**
     * Candidate corrections no further than [maxDistance] edits away.
     * [minFrequency] filters rare list entries that are usually noise.
     */
    fun corrections(
        typed: String,
        limit: Int,
        minFrequency: Int = 25,
        maxDistance: Int = MAX_EDIT,
    ): List<Hit> {
        if (typed.isEmpty() || limit <= 0 || index.isEmpty()) return emptyList()
        val depth = maxDistance.coerceIn(1, MAX_EDIT)
        val prefix = if (typed.length > PREFIX) typed.substring(0, PREFIX) else typed
        val variants = HashSet<String>(96)
        deletes(prefix, depth, variants)
        val best = HashMap<Int, Int>()
        var budget = CHECK_BUDGET
        outer@ for (variant in variants) {
            val h = hash(variant) shl ID_BITS
            var i = lowerBound(h)
            while (i < index.size && (index[i] ushr ID_BITS) == (h ushr ID_BITS)) {
                val id = (index[i] and ID_MASK).toInt()
                if (best.containsKey(id)) {
                    i++
                    continue
                }
                val word = words[id]
                if (abs(word.length - typed.length) <= depth && word != typed) {
                    if (budget-- <= 0) break@outer
                    val distance = EditDistance.damerau(typed, word, depth)
                    if (distance in 1..depth) best[id] = distance
                }
                i++
            }
        }
        if (best.isEmpty()) return emptyList()
        return best.entries.asSequence()
            .filter { freqs[it.key] >= minFrequency }
            .map { Hit(words[it.key], it.value, freqs[it.key]) }
            .sortedWith(compareBy<Hit> { it.distance }.thenByDescending { it.frequency })
            .take(limit)
            .toList()
    }

    private fun lowerBound(key: Long): Int {
        var lo = 0
        var hi = index.size
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            if (index[mid] < key) lo = mid + 1 else hi = mid
        }
        return lo
    }

    private fun indexOf(word: String) = java.util.Arrays.binarySearch(words, word)
}

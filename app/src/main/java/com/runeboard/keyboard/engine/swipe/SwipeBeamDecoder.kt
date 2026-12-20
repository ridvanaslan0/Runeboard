// Copyright (c) 2026 Rıdvan. MIT License.
package com.runeboard.keyboard.engine.swipe

import kotlin.math.ln

/** One decoded word and its score (higher is better). */
class SwipeCandidate(val word: String, val score: Float)

/** Tuning of the shape cost. The defaults are the ones measured best on the test trails. */
class SwipeWeights(
    /** Cost of a trail step that no letter explains. */
    val stayPenalty: Float = 0.28f,
    /** Extra cost for each step, scaled by the distance to the last matched letter. */
    val stayWeight: Float = 0f,
    /** How much a word's frequency counts against the path score. */
    val freqWeight: Float = 0.12f,
    /** Beams kept per step. */
    val beam: Int = 64,
)

/**
 * Lexicon-constrained beam search over the trie. A beam holds a word prefix and the trie
 * node it ends on, so every extension is still a possible word and a prefix no word can
 * complete is dropped early.
 *
 * Each trail step either advances along a trie edge, which costs the distance from the
 * finger to that letter's key, or stays, which costs a fixed penalty plus a share of the
 * distance to the letter already matched, because that part of the trail has no new letter
 * to explain it. The word therefore has to cover the trail, and the trail has to stay near
 * the word's letters in order.
 *
 * A word is ranked by its alignment cost, plus a frequency term, plus an optional context
 * term.
 */
object SwipeBeamDecoder {
    private const val NEG = -1e9f

    class Hyp(val node: Int, val last: Char) {
        var score = NEG
    }

    fun decode(
        emissions: Array<FloatArray>,
        trie: SwipeTrie,
        keys: List<SwipeKey>,
        limit: Int,
        context: ((String) -> Float)? = null,
        weights: SwipeWeights = SwipeWeights(),
    ): List<SwipeCandidate> {
        if (limit <= 0 || emissions.isEmpty() || keys.isEmpty()) return emptyList()
        val slots = HashMap<Char, Int>(keys.size * 2)
        for (i in keys.indices) slots[keys[i].token] = i
        val steps = emissions.size
        val done = HashMap<Int, Float>()
        val map = HashMap<Long, Hyp>(weights.beam * 6)
        var beams = listOf(Hyp(0, '\u0000').apply { score = 0f })

        for (t in 0 until steps) {
            val step = emissions[t]
            if (step.size < keys.size) break
            map.clear()
            for (h in beams) {
                val slot = if (h.last == '\u0000') -1 else slots[h.last] ?: -1
                // Stay on the same letter: this piece of trail belongs to no new letter.
                // The start of the trail is charged the same way, so a word cannot win by
                // ignoring the letters the finger drew before its first one.
                val stay = merge(map, h.node, h.last)
                val stayCost = -weights.stayPenalty + if (slot < 0) 0f else weights.stayWeight * step[slot]
                stay.score = maxOf(stay.score, h.score + stayCost)
                // Advance along a trie edge. A leaf that is not a word is a dead end.
                var edge = trie.firstEdge(h.node)
                while (edge >= 0) {
                    val c = trie.edgeChar(edge)
                    val child = trie.edgeTo(edge)
                    val next = slots[c]
                    if (next != null && (trie.terminalWord(child) >= 0 || !trie.isLeaf(child))) {
                        val state = merge(map, child, c)
                        state.score = maxOf(state.score, h.score + step[next])
                    }
                    edge = trie.nextEdge(edge)
                }
            }
            if (map.isEmpty()) break
            val ranked = map.values.sortedByDescending { it.score }
            val keep = if (ranked.size > weights.beam) ranked.subList(0, weights.beam) else ranked
            for (h in keep) {
                val word = trie.terminalWord(h.node)
                if (word < 0) continue
                // The rest of the trail after the word ends is unexplained as well.
                val rest = -weights.stayPenalty * (steps - 1 - t)
                val score = h.score + rest
                val previous = done[word]
                if (previous == null || score > previous) done[word] = score
            }
            beams = keep
        }

        if (done.isEmpty()) return emptyList()
        val scored = ArrayList<SwipeCandidate>(done.size)
        for ((id, path) in done) {
            val word = trie.words[id]
            var score = path + weights.freqWeight * ln(trie.freqs[id] + 1f)
            if (context != null) score += context(word)
            scored += SwipeCandidate(word, score)
        }
        scored.sortWith(compareByDescending<SwipeCandidate> { it.score })
        val out = ArrayList<SwipeCandidate>(limit)
        val seen = HashSet<String>(limit * 2)
        for (candidate in scored) {
            if (!seen.add(candidate.word.lowercase())) continue
            out += candidate
            if (out.size >= limit) break
        }
        return out
    }

    private fun merge(map: HashMap<Long, Hyp>, node: Int, last: Char): Hyp {
        val key = (node.toLong() shl 16) or last.code.toLong()
        return map.getOrPut(key) { Hyp(node, last) }
    }
}

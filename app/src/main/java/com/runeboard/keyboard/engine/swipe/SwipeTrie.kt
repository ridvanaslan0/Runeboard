// Copyright (c) 2026 Rıdvan. MIT License.
package com.runeboard.keyboard.engine.swipe

/**
 * A character trie over the dictionary spellings of one language, written with the letters
 * the board can reach. The decoder walks it one character at a time, so a beam only ever
 * holds strings that can still become a real word.
 *
 * Edges of a node form a linked list, which keeps the whole structure to a few integers per
 * letter and lets a 25,000 word list sit in a couple of megabytes. One spelling keeps the
 * most frequent spelling variant, so "été" and "ete" cannot both hold the same path.
 */
class SwipeTrie private constructor(
    val words: Array<String>,
    val freqs: IntArray,
    private val edgeChar: CharArray,
    private val edgeTo: IntArray,
    private val edgeNext: IntArray,
    private val head: IntArray,
    private val terminal: IntArray,
) {
    val nodes get() = head.size

    fun firstEdge(node: Int) = head[node]

    fun edgeChar(edge: Int) = edgeChar[edge]

    fun edgeTo(edge: Int) = edgeTo[edge]

    fun nextEdge(edge: Int) = edgeNext[edge]

    /** The word this node completes, or -1. */
    fun terminalWord(node: Int) = terminal[node]

    fun isLeaf(node: Int) = head[node] < 0

    companion object {
        /** Builds the trie from display words and their normalized spellings. */
        fun build(words: Array<String>, spellings: Array<String>, freqs: IntArray): SwipeTrie {
            require(words.size == spellings.size && words.size == freqs.size)
            var charData = CharArray(1024)
            var toData = IntArray(1024)
            var nextData = IntArray(1024)
            var edges = 0
            var headData = IntArray(256) { -1 }
            var termData = IntArray(256) { -1 }
            var nodes = 1

            fun newNode(): Int {
                if (nodes == headData.size) {
                    headData = headData.copyOf(nodes * 2)
                    termData = termData.copyOf(nodes * 2)
                    java.util.Arrays.fill(headData, nodes, headData.size, -1)
                    java.util.Arrays.fill(termData, nodes, termData.size, -1)
                }
                return nodes++
            }

            fun addEdge(from: Int, c: Char, to: Int) {
                if (edges == charData.size) {
                    charData = charData.copyOf(edges * 2)
                    toData = toData.copyOf(edges * 2)
                    nextData = nextData.copyOf(edges * 2)
                }
                charData[edges] = c
                toData[edges] = to
                nextData[edges] = headData[from]
                headData[from] = edges
                edges++
            }

            for (id in words.indices) {
                val spelling = spellings[id]
                if (spelling.isEmpty()) continue
                var node = 0
                for (c in spelling) {
                    var edge = headData[node]
                    var child = -1
                    while (edge >= 0) {
                        if (charData[edge] == c) {
                            child = toData[edge]
                            break
                        }
                        edge = nextData[edge]
                    }
                    if (child < 0) {
                        child = newNode()
                        addEdge(node, c, child)
                    }
                    node = child
                }
                val current = termData[node]
                if (current < 0 || freqs[id] > freqs[current]) termData[node] = id
            }
            return SwipeTrie(
                words,
                freqs,
                charData.copyOf(edges),
                toData.copyOf(edges),
                nextData.copyOf(edges),
                headData.copyOf(nodes),
                termData.copyOf(nodes),
            )
        }
    }
}

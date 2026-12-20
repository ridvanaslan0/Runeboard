// Copyright (c) 2026 Rıdvan. MIT License.
package com.runeboard.keyboard

import com.runeboard.keyboard.core.Script
import com.runeboard.keyboard.engine.WordList
import com.runeboard.keyboard.engine.swipe.SwipeEngine
import com.runeboard.keyboard.engine.swipe.SwipeFrame
import com.runeboard.keyboard.engine.swipe.TouchKey
import java.io.File
import kotlin.math.sin
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Measures the new engine against the old letter-crossing matcher on the same trails. The
 * trails come from a simple finger model, not from real thumbs, so the numbers compare the
 * two decoders with each other. They are not a claim about Gboard.
 */
class SwipeBenchmarkTest {
    private val rows = listOf("qwertyuiop", "asdfghjkl", "zxcvbnm")

    private fun board(): List<TouchKey> {
        val out = ArrayList<TouchKey>()
        for ((r, row) in rows.withIndex()) {
            val indent = (10 - row.length) / 2
            for ((i, label) in row.withIndex()) {
                out += TouchKey(label.toString(), (60 + (i + indent) * 100).toFloat(), (100 + r * 120).toFloat())
            }
        }
        return out
    }

    private fun trailFor(word: String, noise: Float): FloatArray {
        val keys = board().associateBy { it.label[0] }
        val points = ArrayList<Float>()
        var time = 0f
        var previous: TouchKey? = null
        for ((index, letter) in word.withIndex()) {
            val target = keys[letter] ?: continue
            val from = previous ?: target
            for (i in 1..6) {
                val t = i / 6f
                points += from.x + (target.x - from.x) * t + noise * sin((index * 6 + i) * 1.7f)
                points += from.y + (target.y - from.y) * t + noise * sin((index * 6 + i) * 2.3f)
                points += time
                time += 14f
            }
            previous = target
        }
        return points.toFloatArray()
    }

    /** The letter sequence the old view builds: every key the dense trail crosses. */
    private fun crossed(points: FloatArray): String {
        val keys = board()
        val out = StringBuilder()
        var last: Char? = null
        for (i in 0 until points.size / 3) {
            val x = points[i * 3]
            val y = points[i * 3 + 1]
            for (key in keys) {
                if (kotlin.math.abs(key.x - x) <= 45f && kotlin.math.abs(key.y - y) <= 55f) {
                    val c = key.label[0]
                    if (c != last) {
                        out.append(c)
                        last = c
                    }
                    break
                }
            }
        }
        return out.toString()
    }

    private fun entries(): List<Pair<String, Int>> {
        val file = File("src/main/assets/dict_en.txt")
        require(file.exists()) { "Missing dictionary (working dir ${File(".").absolutePath})" }
        return file.readLines().mapNotNull { line ->
            val tab = line.lastIndexOf('\t')
            if (tab <= 0) return@mapNotNull null
            val freq = line.substring(tab + 1).toIntOrNull() ?: return@mapNotNull null
            val word = line.substring(0, tab)
            if (word.length in 4..9 && word.all { it in 'a'..'z' }) word to freq else null
        }.sortedByDescending { it.second }.take(200)
    }

    private class Score {
        var top1 = 0
        var top3 = 0
        var nanos = 0L
    }

    private fun run(words: List<Pair<String, Int>>, list: WordList, noise: Float): Pair<Score, Score> {
        val old = Score()
        val fresh = Score()
        val frame = SwipeFrame.of(board(), Script.LATIN)!!
        for ((word, _) in words) {
            val trail = trailFor(word, noise)
            val pattern = crossed(trail)
            var start = System.nanoTime()
            val before = if (pattern.length >= 2) list.swipe(pattern, 3) else emptyList()
            old.nanos += System.nanoTime() - start
            if (before.firstOrNull() == word) old.top1++
            if (before.take(3).contains(word)) old.top3++

            start = System.nanoTime()
            val after = SwipeEngine.decodeFrame(frame, frame.normalize(trail), list.swipeTrie(), 3)
            fresh.nanos += System.nanoTime() - start
            if (after.words.firstOrNull() == word) fresh.top1++
            if (after.words.take(3).contains(word)) fresh.top3++
        }
        return old to fresh
    }

    private fun line(name: String, words: Int, score: Score) =
        "$name top1 ${score.top1 * 100 / words}% top3 ${score.top3 * 100 / words}% " +
            "${score.nanos / words / 1000} us/decode"

    @Test fun compareOldAndNewDecoder() {
        val words = entries()
        val list = WordList.of(words)
        val trie = list.swipeTrie()
        assertTrue("trie should be built", trie.nodes > 100)
        for (noise in listOf(12f, 26f)) {
            val (old, fresh) = run(words, list, noise)
            println("swipe benchmark on ${words.size} trails, finger noise ${noise.toInt()}px: " +
                line("old", words.size, old) + " | " + line("new", words.size, fresh) +
                " | trie nodes ${trie.nodes}")
        }
    }
}

// Copyright (c) 2026 Rıdvan. MIT License.
package com.runeboard.keyboard

import com.runeboard.keyboard.core.Script
import com.runeboard.keyboard.engine.WordList
import com.runeboard.keyboard.engine.swipe.SwipeEngine
import com.runeboard.keyboard.engine.swipe.SwipeFrame
import com.runeboard.keyboard.engine.swipe.TouchKey
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The new swipe engine on the JVM: paths are generated from key centres like a finger. */
class SwipeEngineTest {
    private val qwerty = listOf(
        "q", "w", "e", "r", "t", "y", "u", "i", "o", "p",
        "a", "s", "d", "f", "g", "h", "j", "k", "l",
        "z", "x", "c", "v", "b", "n", "m",
    )

    /** A 10/9/7 board in the same frame the view produces. */
    private fun board(): List<TouchKey> {
        val rows = listOf(qwerty.subList(0, 10), qwerty.subList(10, 19), qwerty.subList(19, 26))
        val out = ArrayList<TouchKey>()
        for ((r, row) in rows.withIndex()) {
            for ((i, label) in row.withIndex()) {
                val x = (60 + i * 100).toFloat()
                val y = (100 + r * 120).toFloat()
                out += TouchKey(label, x, y)
            }
        }
        return out
    }

    private fun center(key: Char): Pair<Float, Float> {
        val key0 = board().first { it.label == key.toString() }
        return key0.x to key0.y
    }

    /** A finger trail through the letters of [word], with a little wiggle. */
    private fun trail(word: String, noise: Float = 12f, step: Int = 6): FloatArray {
        val points = ArrayList<Float>()
        var time = 0f
        var previous: Pair<Float, Float>? = null
        for ((index, letter) in word.withIndex()) {
            val target = center(letter)
            val from = previous ?: target
            for (i in 1..step) {
                val t = i.toFloat() / step
                val x = from.first + (target.first - from.first) * t +
                    noise * sin((index * step + i) * 1.7f)
                val y = from.second + (target.second - from.second) * t +
                    noise * sin((index * step + i) * 2.3f)
                points += x
                points += y
                points += time
                time += 14f
            }
            previous = target
        }
        return points.toFloatArray()
    }

    private fun list(vararg words: Pair<String, Int>): WordList = WordList.of(words.toList())

    @Test fun straightGlidePicksTheWord() {
        val list = list(
            "hello" to 9000, "help" to 5000, "hero" to 3000, "halo" to 900,
            "world" to 8000, "word" to 7000, "would" to 6000, "coffee" to 4000,
            "computer" to 3000, "cat" to 3500, "coat" to 1500,
        )
        val result = SwipeEngine.decode(board(), trail("hello"), Script.LATIN, list.swipeTrie(), 5)
        assertEquals(result.words.toString(), "hello", result.words.first())
    }

    @Test fun doubledLetterAndLongWordWork() {
        val list = list("coffee" to 4000, "cofe" to 100, "computer" to 3000, "commuter" to 800)
        assertEquals(
            "coffee",
            SwipeEngine.decode(board(), trail("coffee"), Script.LATIN, list.swipeTrie(), 5)
                .words.first(),
        )
        assertEquals(
            "computer",
            SwipeEngine.decode(board(), trail("computer"), Script.LATIN, list.swipeTrie(), 5)
                .words.first(),
        )
    }

    @Test fun noisyPathStillFindsTheWord() {
        val list = list("world" to 8000, "word" to 7000, "would" to 6000, "weld" to 400)
        val result = SwipeEngine.decode(board(), trail("world", noise = 22f), Script.LATIN, list.swipeTrie(), 5)
        // Heavy noise makes "word" and "world" close, so the word must at least be offered.
        assertTrue(result.words.toString(), result.words.take(3).contains("world"))
    }

    @Test fun contextLiftsAReasonableWord() {
        val list = list("form" to 5000, "farm" to 4000, "firm" to 3600)
        val plain = SwipeEngine.decode(board(), trail("farm"), Script.LATIN, list.swipeTrie(), 3)
        assertTrue(plain.words.isNotEmpty())
        val withContext = SwipeEngine.decode(
            raw = board(),
            points = trail("farm"),
            script = Script.LATIN,
            trie = list.swipeTrie(),
            limit = 3,
            context = { word -> if (word == "farm") 3f else 0f },
        )
        assertEquals("farm", withContext.words.first())
    }

    @Test fun frameSurvivesAnotherLayoutAndScript() {
        // A different arrangement and a non-Latin script: the same code path, no model file.
        val keys = listOf(
            TouchKey("م", 100f, 100f), TouchKey("ر", 200f, 100f), TouchKey("ح", 300f, 100f),
            TouchKey("ب", 200f, 220f), TouchKey("ا", 300f, 220f),
        )
        val list = WordList.of(listOf("مرحبا" to 500), Script.ARABIC)
        val trail = floatArrayOf(
            100f, 100f, 0f, 200f, 100f, 20f, 300f, 100f, 40f,
            200f, 220f, 60f, 300f, 220f, 80f, 300f, 220f, 100f,
        )
        val result = SwipeEngine.decode(keys, trail, Script.ARABIC, list.swipeTrie(), 3)
        assertEquals(result.words.toString(), "مرحبا", result.words.first())
    }

    @Test fun normalizationResamplesAnyLengthToTheModelInput() {
        val frame = SwipeFrame.of(board(), Script.LATIN)!!
        val long = FloatArray(300 * 3) { it.toFloat() }
        val short = floatArrayOf(100f, 100f, 0f, 200f, 200f, 20f)
        assertEquals(SwipeFrame.POINTS * 2, frame.normalize(long).size)
        assertEquals(SwipeFrame.POINTS * 2, frame.normalize(short).size)
    }
}

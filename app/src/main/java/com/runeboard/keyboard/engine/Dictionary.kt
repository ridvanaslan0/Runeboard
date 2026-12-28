// Copyright (c) 2026 Rıdvan. MIT License.
package com.runeboard.keyboard.engine

import com.runeboard.keyboard.core.Script
import com.runeboard.keyboard.engine.swipe.SwipeEngine
import com.runeboard.keyboard.engine.swipe.TouchKey

/** A spelling correction: the word, its edit distance and how common it is. */
data class Correction(val word: String, val distance: Int, val frequency: Int)

/**
 * What the keyboard asks from a dictionary, whatever backs it. The Rust engine and the
 * Kotlin engine both answer these calls, so the typing logic stays in one place.
 */
interface Dictionary {
    val size: Int

    fun frequency(word: String): Int

    fun isWord(word: String): Boolean

    fun common(limit: Int): List<String>

    fun completions(prefix: String, limit: Int): List<String>

    fun corrections(typed: String, limit: Int, minFrequency: Int, maxDistance: Int): List<Correction>

    fun swipe(pattern: String, limit: Int, extraFold: Map<Char, Char>): List<String>

    /** Words a finger trail spells, best first. */
    fun decodeGlide(keys: List<TouchKey>, points: FloatArray, context: List<String>, limit: Int): List<String>
}

/** The original Kotlin word list, used when the native library is not in the APK. */
class KotlinDictionary(private val list: WordList, private val script: Script) : Dictionary {
    override val size: Int get() = list.size

    override fun frequency(word: String): Int = list.frequency(word)

    override fun isWord(word: String): Boolean = list.isWord(word)

    override fun common(limit: Int): List<String> = list.common(limit)

    override fun completions(prefix: String, limit: Int): List<String> = list.completions(prefix, limit)

    override fun corrections(typed: String, limit: Int, minFrequency: Int, maxDistance: Int): List<Correction> =
        list.corrections(typed, limit, minFrequency, maxDistance)
            .map { Correction(it.word, it.distance, it.frequency) }

    override fun swipe(pattern: String, limit: Int, extraFold: Map<Char, Char>): List<String> =
        list.swipe(pattern, limit, extraFold)

    override fun decodeGlide(keys: List<TouchKey>, points: FloatArray, context: List<String>, limit: Int): List<String> {
        val near = context
        return SwipeEngine.decode(
            raw = keys,
            points = points,
            script = script,
            trie = list.swipeTrie(),
            limit = limit,
            context = { word ->
                val index = near.indexOf(word)
                if (index < 0) 0f else 0.9f - 0.03f * index
            },
        ).words
    }
}

/** The Rust dictionary behind a native handle. [close] frees the native memory. */
class RustDictionary private constructor(private val handle: Long) : Dictionary, AutoCloseable {
    companion object {
        fun load(dict: String, glide: String, script: Script): RustDictionary? {
            val handle = RustEngine.load(dict, glide, script)
            return if (handle == 0L) null else RustDictionary(handle)
        }
    }

    override val size: Int get() = RustEngine.size(handle)

    override fun frequency(word: String): Int = RustEngine.frequency(handle, word)

    override fun isWord(word: String): Boolean = RustEngine.frequency(handle, word) > 0

    override fun common(limit: Int): List<String> = RustEngine.common(handle, limit)

    override fun completions(prefix: String, limit: Int): List<String> = RustEngine.completions(handle, prefix, limit)

    override fun corrections(typed: String, limit: Int, minFrequency: Int, maxDistance: Int): List<Correction> =
        RustEngine.corrections(handle, typed, limit, minFrequency, maxDistance)

    override fun swipe(pattern: String, limit: Int, extraFold: Map<Char, Char>): List<String> {
        val folds = StringBuilder()
        for ((from, to) in extraFold) {
            folds.append(from).append(to)
        }
        return RustEngine.swipe(handle, pattern, folds.toString(), limit)
    }

    override fun decodeGlide(keys: List<TouchKey>, points: FloatArray, context: List<String>, limit: Int): List<String> =
        RustEngine.decodeGlide(handle, keys, points, context, limit)

    override fun close() = RustEngine.free(handle)
}

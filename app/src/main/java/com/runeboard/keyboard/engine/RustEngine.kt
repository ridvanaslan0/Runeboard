// Copyright (c) 2026 Rıdvan. MIT License.
package com.runeboard.keyboard.engine

import com.runeboard.keyboard.core.Script
import com.runeboard.keyboard.engine.swipe.TouchKey

/**
 * The Rust typing engine, loaded from `libruneboard_jni.so`.
 *
 * The dictionary lives in native memory behind a handle. Every call is a plain JNI call
 * with no allocation on the Kotlin side beyond the strings it returns. When the library
 * cannot be loaded (a build without the native part), [available] is false and callers
 * fall back to the Kotlin engine.
 */
object RustEngine {
    private val loaded: Boolean = runCatching { System.loadLibrary("runeboard_jni") }.isSuccess

    val available: Boolean get() = loaded

    private external fun nativeLoad(dict: String, glide: String, script: String): Long
    private external fun nativeSuggest(handle: Long, typed: String, previous: String): String
    private external fun nativeSwipe(handle: Long, pattern: String, folds: String, limit: Int): String
    private external fun nativeCorrect(handle: Long, typed: String): String?
    private external fun nativeFrequency(handle: Long, word: String): Int
    private external fun nativeCommon(handle: Long, limit: Int): String
    private external fun nativeCompletions(handle: Long, prefix: String, limit: Int): String
    private external fun nativeCorrections(
        handle: Long,
        typed: String,
        limit: Int,
        minFrequency: Int,
        maxDistance: Int,
    ): String
    private external fun nativeDecodeGlide(
        handle: Long,
        labels: String,
        xs: FloatArray,
        ys: FloatArray,
        points: FloatArray,
        context: String,
        limit: Int,
    ): String
    private external fun nativeSize(handle: Long): Int
    private external fun nativeFree(handle: Long)

    private const val SEP = '\u0001'
    private const val FIELD = '\u0002'

    private fun scriptName(script: Script): String = when (script) {
        Script.HANGUL -> "hangul"
        Script.KANA -> "kana"
        Script.ETHIOPIC -> "ethiopic"
        else -> "latin"
    }

    /** Builds a dictionary from the asset texts; returns 0 when nothing could be loaded. */
    fun load(dict: String, glide: String, script: Script): Long =
        if (loaded) runCatching { nativeLoad(dict, glide, scriptName(script)) }.getOrDefault(0L) else 0L

    fun suggest(handle: Long, typed: String, previous: String): List<String> =
        split(runCatching { nativeSuggest(handle, typed, previous) }.getOrDefault(""))

    fun swipe(handle: Long, pattern: String, folds: String, limit: Int): List<String> =
        split(runCatching { nativeSwipe(handle, pattern, folds, limit) }.getOrDefault(""))

    fun correct(handle: Long, typed: String): String? =
        runCatching { nativeCorrect(handle, typed) }.getOrNull()

    fun frequency(handle: Long, word: String): Int =
        runCatching { nativeFrequency(handle, word) }.getOrDefault(0)

    fun common(handle: Long, limit: Int): List<String> =
        split(runCatching { nativeCommon(handle, limit) }.getOrDefault(""))

    fun completions(handle: Long, prefix: String, limit: Int): List<String> =
        split(runCatching { nativeCompletions(handle, prefix, limit) }.getOrDefault(""))

    /** Corrections as `word`, edit distance and frequency, closest first. */
    fun corrections(handle: Long, typed: String, limit: Int, minFrequency: Int, maxDistance: Int): List<Correction> {
        val reply = runCatching {
            nativeCorrections(handle, typed, limit, minFrequency, maxDistance)
        }.getOrDefault("")
        if (reply.isEmpty()) return emptyList()
        val out = ArrayList<Correction>()
        for (entry in reply.split(SEP)) {
            val parts = entry.split(FIELD)
            if (parts.size != 3) continue
            val distance = parts[1].toIntOrNull() ?: continue
            val frequency = parts[2].toIntOrNull() ?: continue
            out += Correction(parts[0], distance, frequency)
        }
        return out
    }

    /**
     * Decodes a finger trail. `points` holds (x, y, time) triples in view pixels, `context`
     * the words that tend to follow the previous one.
     */
    fun decodeGlide(
        handle: Long,
        keys: List<TouchKey>,
        points: FloatArray,
        context: List<String>,
        limit: Int,
    ): List<String> {
        if (keys.isEmpty()) return emptyList()
        val labels = StringBuilder()
        val xs = FloatArray(keys.size)
        val ys = FloatArray(keys.size)
        for ((i, key) in keys.withIndex()) {
            if (i > 0) labels.append(SEP)
            labels.append(key.label)
            xs[i] = key.x
            ys[i] = key.y
        }
        val reply = runCatching {
            nativeDecodeGlide(handle, labels.toString(), xs, ys, points, context.joinToString(SEP.toString()), limit)
        }.getOrDefault("")
        return split(reply)
    }

    fun size(handle: Long): Int = runCatching { nativeSize(handle) }.getOrDefault(0)

    fun free(handle: Long) {
        if (handle != 0L) runCatching { nativeFree(handle) }
    }

    private fun split(reply: String): List<String> =
        if (reply.isEmpty()) emptyList() else reply.split(SEP)
}

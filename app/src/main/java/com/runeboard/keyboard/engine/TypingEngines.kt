// Copyright (c) 2026 Rıdvan. MIT License.
package com.runeboard.keyboard.engine

import android.content.Context
import com.runeboard.keyboard.core.Languages
import java.util.LinkedHashMap
import java.util.concurrent.Executors

/**
 * Owns the background worker and the dictionaries. Dictionaries are read from the APK
 * assets and are never downloaded, so suggestions work with no network at all. Only the
 * two most recently used languages stay in memory; each index costs several megabytes.
 */
object TypingEngines {
    private const val MAX_CACHED = 2

    private val executor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "typing-engine").apply {
            isDaemon = true
            priority = Thread.NORM_PRIORITY - 1
        }
    }
    private val lock = Any()
    private val dictionaries = object : LinkedHashMap<String, WordList>(4, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, WordList>?) = size > MAX_CACHED
    }

    fun submit(task: () -> Unit) {
        executor.execute(task)
    }

    /** Builds (or returns) the dictionary for a bundled language code. Called on the worker. */
    fun dictionary(context: Context, language: String): WordList {
        synchronized(lock) { dictionaries[language]?.let { return it } }
        val entries = ArrayList<Pair<String, Int>>(26_000)
        // A missing asset must not crash the keyboard; it simply has no dictionary.
        runCatching {
            context.assets.open("dict_$language.txt").bufferedReader(Charsets.UTF_8).useLines { lines ->
                for (line in lines) {
                    val tab = line.lastIndexOf('\t')
                    if (tab <= 0) continue
                    val frequency = line.substring(tab + 1).toIntOrNull() ?: continue
                    val word = line.substring(0, tab).trim()
                    if (word.isEmpty()) continue
                    entries += word to frequency
                }
            }
        }
        val list = WordList.of(entries, Languages.of(language).script, readings(context, language))
        synchronized(lock) { dictionaries[language] = list }
        return list
    }

    /** Optional reading index for scripts whose spelling cannot be swiped directly. */
    private fun readings(context: Context, language: String): Map<String, String> {
        val out = HashMap<String, String>()
        runCatching {
            context.assets.open("glide_$language.txt").bufferedReader(Charsets.UTF_8).useLines { lines ->
                for (line in lines) {
                    val tab = line.indexOf('\t')
                    if (tab <= 0) continue
                    val word = line.substring(0, tab)
                    val reading = line.substring(tab + 1).trim()
                    if (word.isNotEmpty() && reading.isNotEmpty()) out[word] = reading
                }
            }
        }
        return out
    }

    /** Frees the dictionaries when the system needs memory; they are rebuilt on next use. */
    fun trim() {
        synchronized(lock) { dictionaries.clear() }
    }

    /** The dictionary if it is already loaded; never blocks. Safe from the main thread. */
    fun loaded(language: String): WordList? = synchronized(lock) { dictionaries[language] }
}

// Copyright (c) 2026 Rıdvan. MIT License.
package com.runeboard.keyboard.engine

import android.content.Context
import android.os.SystemClock
import java.io.File

/**
 * Loads and saves [PersonalModel] in device-protected storage, so learning survives
 * restarts and is available before the first unlock (when prefs are readable).
 */
object PersonalStore {
    private const val SAVE_INTERVAL_MS = 2500L

    private var model: PersonalModel? = null
    private var lastSave = 0L
    private var lastWords = ""
    private var lastBigrams = ""

    @Synchronized
    fun get(context: Context): PersonalModel {
        model?.let { return it }
        val dir = context.createDeviceProtectedStorageContext().filesDir
        val words = runCatching { File(dir, "personal_words.txt").readText() }.getOrDefault("")
        val bigrams = runCatching { File(dir, "personal_bigrams.txt").readText() }.getOrDefault("")
        return PersonalModel(words, bigrams).also { model = it }
    }

    /** Asked after learning; writes are throttled so fast typing does not churn the disk. */
    fun changed(context: Context) {
        val now = SystemClock.elapsedRealtime()
        synchronized(this) {
            if (now - lastSave < SAVE_INTERVAL_MS) return
            lastSave = now
        }
        persist(context.applicationContext, get(context))
    }

    /** Writes now; called when the keyboard view goes away. */
    fun flush(context: Context) {
        persist(context.applicationContext, get(context))
    }

    fun resetLearned(context: Context) {
        get(context).resetLearned()
        persist(context.applicationContext, get(context))
    }

    private fun persist(context: Context, personal: PersonalModel) {
        val words = personal.saveWords()
        val bigrams = personal.saveBigrams()
        synchronized(this) {
            if (words == lastWords && bigrams == lastBigrams) return
            lastWords = words
            lastBigrams = bigrams
        }
        val dir = context.createDeviceProtectedStorageContext().filesDir
        TypingEngines.submit {
            runCatching {
                File(dir, "personal_words.txt").writeText(words)
                File(dir, "personal_bigrams.txt").writeText(bigrams)
            }
        }
    }
}

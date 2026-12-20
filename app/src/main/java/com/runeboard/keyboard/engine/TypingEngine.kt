// Copyright (c) 2026 Rıdvan. MIT License.
package com.runeboard.keyboard.engine

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.runeboard.keyboard.core.Languages
import com.runeboard.keyboard.core.LayoutBoards
import com.runeboard.keyboard.engine.swipe.SwipeEngine
import com.runeboard.keyboard.engine.swipe.TouchKey
import com.runeboard.keyboard.ui.Prefs
import java.util.Locale

/**
 * Turns the word at the cursor into suggestions. Dictionary work happens on the shared
 * background thread; results are delivered on the main thread and stale replies dropped.
 * Nothing here needs a network connection.
 */
class TypingEngine(private val context: Context, private val prefs: Prefs) {
    private val appContext = context.applicationContext
    private val handler = Handler(Looper.getMainLooper())
    private var request = 0

    private val configured get() = Languages.of(prefs.language)
    private val language get() = configured.code
    private val locale get() = Locale.forLanguageTag(configured.locale)

    /** Starts building the dictionary before the first keystroke. */
    fun preload() {
        if (!configured.dictionary) return
        val language = language
        TypingEngines.submit { TypingEngines.dictionary(appContext, language) }
    }

    fun suggest(typedRaw: String, previousRaw: String, callback: (List<String>) -> Unit) {
        val id = ++request
        val language = language
        val typed = normalizeWord(typedRaw, locale)
        val previous = normalizeWord(previousRaw, locale)
        TypingEngines.submit {
            val result = compute(language, typed, previous)
            handler.post { if (request == id) callback(result) }
        }
    }

    /**
     * Decodes a glide path into candidate words, best first. Pinned personal words win
     * when the path crosses exactly their letters; dictionary hits follow.
     */
    fun swipe(letters: String, callback: (List<String>) -> Unit) {
        val id = ++request
        val language = language
        val configured = configured
        if (!configured.glide) {
            handler.post { if (request == id) callback(emptyList()) }
            return
        }
        // A gliding finger crosses the keys between the intended ones, so the path can be
        // much longer than the word; 96 still bounds the work for long words. The pattern
        // is normalized the same way as the dictionary keys, so marks, jamo and kana line up.
        val pattern = Swipe.normalize(letters, configured.script).take(96)
        if (pattern.length < 2) {
            handler.post { if (request == id) callback(emptyList()) }
            return
        }
        val folds = shiftedFolds(language)
        val script = configured.script
        TypingEngines.submit {
            val dictionary = TypingEngines.dictionary(appContext, language)
            val personal = PersonalStore.get(appContext)
            val out = LinkedHashSet<String>()
            for (word in personal.userWords()) {
                if (Swipe.cost(pattern, Swipe.normalize(word, script), folds) == 0) out += word
            }
            for (word in dictionary.swipe(pattern, 5, folds)) out += word
            val result = out.take(5).toList()
            handler.post { if (request == id) callback(result) }
        }
    }

    /**
     * Decodes a glide path with the swipe engine: board keys and the raw finger trail go in,
     * ranked words come out. Words the user pinned that the trail crosses first, then the
     * beam search. If the engine finds nothing, the letter-crossing matcher still runs, so a
     * swipe is never lost.
     */
    fun swipePath(
        keys: List<TouchKey>,
        points: FloatArray,
        previousRaw: String,
        crossed: String,
        callback: (List<String>) -> Unit,
    ) {
        val id = ++request
        val language = language
        val configured = configured
        if (!configured.glide) {
            handler.post { if (request == id) callback(emptyList()) }
            return
        }
        val script = configured.script
        val previous = normalizeWord(previousRaw, locale)
        TypingEngines.submit {
            val dictionary = TypingEngines.dictionary(appContext, language)
            val personal = PersonalStore.get(appContext)
            val folds = shiftedFolds(language)
            val pattern = Swipe.normalize(crossed, script).take(96)
            val out = LinkedHashSet<String>()
            if (pattern.length >= 2) {
                for (word in personal.userWords()) {
                    if (Swipe.cost(pattern, Swipe.normalize(word, script), folds) == 0) out += word
                }
            }
            if (!prefs.swipeShape) {
                // The old matcher: only the letters the trail crossed, in order.
                if (pattern.length >= 2) {
                    for (word in dictionary.swipe(pattern, 5, folds)) out += word
                }
                val plain = out.take(5).toList()
                handler.post { if (request == id) callback(plain) }
                return@submit
            }
            val near = personal.nextWords(previous, 24)
            val result = SwipeEngine.decode(
                raw = keys,
                points = points,
                script = script,
                trie = dictionary.swipeTrie(),
                limit = 5,
                context = { word ->
                    val index = near.indexOf(word)
                    if (index < 0) 0f else 0.9f - 0.03f * index
                },
            )
            out += result.words
            if (out.isEmpty() && pattern.length >= 2) {
                for (word in dictionary.swipe(pattern, 5, folds)) out += word
            }
            val words = out.take(5).toList()
            handler.post { if (request == id) callback(words) }
        }
    }

    /**
     * Letters that a board puts on its shift layer but a glide can only reach through the
     * base key underneath them. Pairwise rows give the mapping (for example Hindi ख -> क,
     * Japanese っ -> つ). Letters that are themselves a base key stay distinct.
     */
    private fun shiftedFolds(language: String): Map<Char, Char> {
        val board = LayoutBoards.of(prefs.layoutFor(language))
        val bases = HashSet<Char>()
        for (row in board.rows) {
            for (label in row) if (label.length == 1 && label[0].isLetter()) bases += label[0]
        }
        val out = HashMap<Char, Char>()
        for (i in board.shifted.indices) {
            val shiftedRow = board.shifted[i]
            val baseRow = board.rows.getOrNull(i) ?: continue
            for (j in shiftedRow.indices) {
                val base = baseRow.getOrNull(j) ?: continue
                val shifted = shiftedRow[j]
                if (base.length != 1 || shifted.length != 1) continue
                val b = base[0]
                val s = shifted[0]
                if (!b.isLetter() || !s.isLetter() || b == s || s in bases) continue
                val type = Character.getType(s).toInt()
                if (type == Character.NON_SPACING_MARK.toInt() ||
                    type == Character.COMBINING_SPACING_MARK.toInt() ||
                    type == Character.ENCLOSING_MARK.toInt()
                ) continue
                out[s] = b
            }
        }
        return out
    }

    private fun compute(language: String, typed: String, previous: String): List<String> {
        val dictionary = TypingEngines.dictionary(appContext, language)
        val personal = PersonalStore.get(appContext)
        val out = LinkedHashSet<String>()

        // Nothing typed yet: predict the next word from learning, then from the common list.
        if (typed.isEmpty()) {
            for (word in personal.nextWords(previous, 3)) {
                if (word != previous) out += word
            }
            if (out.size < 3) {
                for (word in dictionary.common(12)) {
                    if (out.size >= 3) break
                    if (word != previous) out += word
                }
            }
            return out.take(3).toList()
        }

        val personalKnown = personal.isKnown(typed)
        // Rare dictionary entries (names, noise) are treated like unknown words, so a
        // clearly more common spelling still gets offered. Frequent words are left alone.
        val intentional = personalKnown || dictionary.frequency(typed) >= 1000
        if (!intentional) {
            val distance = if (typed.length >= 5) 2 else 1
            for (word in personal.near(typed, distance, 2)) {
                if (out.size < 3) out += word
            }
            for (hit in dictionary.corrections(typed, limit = 3, minFrequency = 25)) {
                if (out.size >= 3) break
                out += hit.word
            }
        }
        // Word completion fills any remaining places, personal words first.
        for (word in personal.completions(typed, 2)) {
            if (out.size >= 3) break
            out += word
        }
        for (word in dictionary.completions(typed, 4)) {
            if (out.size >= 3) break
            out += word
        }
        out.remove(typed)
        return out.take(3).toList()
    }

    /**
     * The correction to apply when Space is pressed, or null to keep what was typed.
     * Runs on the main thread but only uses an already loaded dictionary, so it stays quick.
     */
    fun correctNow(typedRaw: String): String? {
        if (!prefs.autocorrect || !configured.autocorrect) return null
        val locale = locale
        val typed = normalizeWord(typedRaw, locale)
        if (typed.length < 3 || typed.contains('\'')) return null
        // Leave acronyms and words typed with Caps Lock alone.
        val letters = typedRaw.filter { it.isLetter() }
        if (letters.length >= 2 && letters.all { it.isUpperCase() }) return null

        val dictionary = TypingEngines.loaded(language) ?: return null
        val personal = PersonalStore.get(appContext)
        // A word the user has used deliberately (or added) is never rewritten.
        if (personal.isKnown(typed)) return null
        // Known, reasonably common words are kept; only rare or unknown ones are corrected.
        if (dictionary.frequency(typed) >= 1000) return null

        val distance = if (typed.length >= 5) 2 else 1
        val minFrequency = if (distance == 1) 150 else 700
        val hit = dictionary
            .corrections(typed, limit = 1, minFrequency = minFrequency, maxDistance = distance)
            .firstOrNull() ?: return null
        // Two-edit guesses are only trusted for clearly common words.
        if (hit.distance == 2 && hit.frequency < 2000) return null
        return applyCase(typedRaw, hit.word, locale)
    }

    /** Remembers a word the user committed, plus the word that preceded it. */
    fun learn(word: String, previous: String?) {
        val locale = locale
        val clean = normalizeWord(word, locale)
        if (clean.length < 2) return
        val before = previous?.let { normalizeWord(it, locale) }?.takeIf { it.length >= 2 }
        PersonalStore.get(appContext).learn(clean, before)
        PersonalStore.changed(appContext)
    }

    fun addUserWord(raw: String) {
        val clean = normalizeWord(raw, locale)
        if (clean.isEmpty()) return
        PersonalStore.get(appContext).addUserWord(clean)
        PersonalStore.changed(appContext)
    }

    fun removeUserWord(raw: String) {
        val clean = normalizeWord(raw, locale)
        if (clean.isEmpty()) return
        PersonalStore.get(appContext).removeUserWord(clean)
        PersonalStore.changed(appContext)
    }

    fun userWords(): List<String> = PersonalStore.get(appContext).userWords()

    fun resetLearned() {
        PersonalStore.resetLearned(appContext)
    }

    /** The view is going away; make sure recent learning reaches the disk. */
    fun close() {
        request++
        PersonalStore.flush(appContext)
    }
}

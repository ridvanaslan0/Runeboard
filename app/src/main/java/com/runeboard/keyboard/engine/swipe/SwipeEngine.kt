// Copyright (c) 2026 Rıdvan. MIT License.
package com.runeboard.keyboard.engine.swipe

import com.runeboard.keyboard.core.Script

/**
 * Entry point of the swipe engine: board keys plus a raw finger trail in, ranked words out.
 * Nothing leaves the device and nothing here touches Android, so the whole pipeline can be
 * tested on the JVM.
 *
 * The scoring method is a plug-in ([EmissionSource]). The geometric scorer is always
 * available; a learned model can replace it without changing this class. If the chosen
 * source throws or returns nothing, the geometric scorer runs instead, and if even that
 * fails the caller falls back to the letter-crossing matcher.
 */
object SwipeEngine {
    /** The active scorer. A neural encoder can be assigned here once one is bundled. */
    @Volatile
    var source: EmissionSource = GeometricEmissions()

    class Result(
        val words: List<String>,
        val fallback: Boolean,
        val latencyMs: Long,
        val candidates: List<SwipeCandidate>,
    )

    /** Normalizes the trail for [raw] keys and decodes it against [trie]. */
    fun decode(
        raw: List<TouchKey>,
        points: FloatArray,
        script: Script,
        trie: SwipeTrie,
        limit: Int = 5,
        context: ((String) -> Float)? = null,
        weights: SwipeWeights = SwipeWeights(),
    ): Result {
        val started = System.nanoTime()
        val frame = SwipeFrame.of(raw, script)
            ?: return Result(emptyList(), true, 0, emptyList())
        val path = frame.normalize(points)
        return run(frame, path, trie, limit, context, weights, started)
    }

    /** Same as [decode] but with a path that is already in frame coordinates. */
    fun decodeFrame(
        frame: SwipeFrame,
        path: FloatArray,
        trie: SwipeTrie,
        limit: Int = 5,
        context: ((String) -> Float)? = null,
        weights: SwipeWeights = SwipeWeights(),
    ): Result = run(frame, path, trie, limit, context, weights, System.nanoTime())

    private fun run(
        frame: SwipeFrame,
        path: FloatArray,
        trie: SwipeTrie,
        limit: Int,
        context: ((String) -> Float)?,
        weights: SwipeWeights,
        started: Long,
    ): Result {
        var fallback = false
        var emissions = try {
            source.emissions(path, frame.keys)
        } catch (error: Throwable) {
            null
        }
        if (emissions == null || emissions.isEmpty()) {
            // A model that cannot load, or a device that cannot run it, still gets a decode.
            fallback = true
            emissions = GeometricEmissions().emissions(path, frame.keys)
        }
        if (emissions == null) return Result(emptyList(), true, elapsed(started), emptyList())
        val candidates = try {
            SwipeBeamDecoder.decode(emissions, trie, frame.keys, limit, context, weights)
        } catch (error: Throwable) {
            fallback = true
            emptyList()
        }
        return Result(
            candidates.map { it.word },
            fallback,
            elapsed(started),
            candidates,
        )
    }

    private fun elapsed(started: Long) = (System.nanoTime() - started) / 1_000_000
}

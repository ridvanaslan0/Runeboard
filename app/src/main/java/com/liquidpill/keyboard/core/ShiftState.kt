// Copyright (c) 2026 Rıdvan. MIT License.
package com.liquidpill.keyboard.core

enum class Shift { OFF, ONCE, LOCKED }

/** Shift behaviour, kept free of Android types so it can be unit tested. */
class ShiftState(private val doubleTapMillis: Long = 300) {
    var value = Shift.OFF
        private set
    private var lastTap: Long? = null

    val isUpper get() = value != Shift.OFF

    fun tap(now: Long) {
        val previous = lastTap
        val doubleTap = previous != null && now - previous <= doubleTapMillis
        value = when {
            value == Shift.LOCKED -> Shift.OFF
            doubleTap -> Shift.LOCKED
            value == Shift.OFF -> Shift.ONCE
            else -> Shift.OFF
        }
        lastTap = if (doubleTap) null else now
    }

    /** Called after a letter is typed. */
    fun consume() {
        if (value == Shift.ONCE) value = Shift.OFF
        lastTap = null
    }

    /** Auto-capitalisation never overrides caps lock. */
    fun auto(capitalise: Boolean) {
        if (value != Shift.LOCKED) value = if (capitalise) Shift.ONCE else Shift.OFF
    }

    fun reset() {
        value = Shift.OFF
        lastTap = null
    }
}

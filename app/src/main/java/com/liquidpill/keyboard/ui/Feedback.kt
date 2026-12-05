// Copyright (c) 2026 Rıdvan. MIT License.
package com.liquidpill.keyboard.ui

import android.content.Context
import android.graphics.Typeface
import android.media.AudioManager
import android.os.Build

/** The phone's default font family, bold unless switched off. */
fun keyTypeface(bold: Boolean): Typeface = when {
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.P ->
        Typeface.create(Typeface.DEFAULT, if (bold) 700 else 400, false)
    bold -> Typeface.DEFAULT_BOLD
    else -> Typeface.DEFAULT
}

/** Plays Android's own keyboard click; stays quiet in silent and vibrate modes. */
fun playKeySound(context: Context, effect: Int) {
    val audio = context.getSystemService(AudioManager::class.java) ?: return
    if (audio.ringerMode == AudioManager.RINGER_MODE_NORMAL) audio.playSoundEffect(effect, 0.6f)
}

/** Corner radius in pixels for the chosen key shape. */
fun keyRadius(shape: Int, width: Float, height: Float, density: Float): Float {
    val full = minOf(width, height) / 2f
    return when (shape) {
        1 -> minOf(full, 10 * density)
        2 -> minOf(full, 3 * density)
        else -> full
    }
}

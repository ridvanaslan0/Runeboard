// Copyright (c) 2026 Rıdvan. MIT License.
package com.runeboard.keyboard.ui

import android.content.Context
import android.graphics.Typeface
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.SoundPool
import android.os.Build
import android.util.Log
import com.runeboard.keyboard.R
import java.io.File
import java.io.FileInputStream

/** One key label typeface from the chosen Android font family, weight and slant. */
fun keyTypeface(
    context: Context,
    bold: Boolean,
    family: String = "sans-serif",
    italic: Boolean = false,
): Typeface {
    if (family == CustomFont.KEY) CustomFont.typeface(context, bold, italic)?.let { return it }
    val name = if (family in com.runeboard.keyboard.core.ThemeCodec.fonts) family else "sans-serif"
    val base = Typeface.create(name, if (bold) Typeface.BOLD else Typeface.NORMAL)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        return Typeface.create(base, if (bold) 700 else 400, italic)
    }
    var style = if (bold) Typeface.BOLD else Typeface.NORMAL
    if (italic) style = style or Typeface.ITALIC
    return Typeface.create(name, style)
}

/**
 * A font file picked in settings (TTF or OTF). It is copied into the app's files
 * directory and loaded from there; the stored family name is [KEY].
 */
object CustomFont {
    const val KEY = "custom"
    const val FILE_NAME = "font_custom"
    const val MAX_FILE_BYTES = 8_000_000

    private var cached: Typeface? = null

    private fun fontFile(context: Context) = File(context.filesDir, FILE_NAME)

    fun hasFile(context: Context): Boolean {
        val file = fontFile(context)
        return file.isFile && file.length() in 1..MAX_FILE_BYTES.toLong()
    }

    @Synchronized
    private fun base(context: Context): Typeface? {
        cached?.let { return it }
        val file = fontFile(context)
        if (!file.isFile) return null
        return try {
            Typeface.createFromFile(file).also { cached = it }
        } catch (_: Exception) {
            null
        }
    }

    /** The imported font with the chosen weight and slant, or null when none is usable. */
    fun typeface(context: Context, bold: Boolean, italic: Boolean): Typeface? {
        val base = base(context) ?: return null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            return Typeface.create(base, if (bold) 700 else 400, italic)
        }
        var style = if (bold) Typeface.BOLD else Typeface.NORMAL
        if (italic) style = style or Typeface.ITALIC
        return Typeface.create(base, style)
    }

    /** Saves [bytes] as the key font; false when the data is not a readable font. */
    @Synchronized
    fun save(context: Context, bytes: ByteArray): Boolean {
        if (bytes.isEmpty() || bytes.size > MAX_FILE_BYTES) return false
        val file = fontFile(context)
        val temp = File(context.filesDir, "$FILE_NAME.tmp")
        return try {
            temp.writeBytes(bytes)
            // A broken or unsupported file must not replace a working font.
            Typeface.createFromFile(temp)
            if (!temp.renameTo(file)) return false
            cached = null
            true
        } catch (_: Exception) {
            temp.delete()
            false
        }
    }
}

/**
 * Plays the key sounds. Every key kind has its own choice: letters and other keys, the
 * space bar, backspace and Enter. Each choice may be off, Android's own click, one of the
 * ten built-in presets, or a sound file picked in settings. A small [SoundPool] holds the
 * loaded sounds; Android's click is the fallback when a choice asks for it.
 */
object KeySound {
    const val FILE_NAME = "key_sound"
    const val MAX_FILE_BYTES = 1_000_000
    /** Sound modes: off, system click, imported file, and one mode per built-in preset. */
    const val MODE_OFF = 0
    const val MODE_SYSTEM = 1
    const val MODE_FILE = 2
    const val MODE_PRESET_START = 3
    /** The highest valid mode: the last built-in preset. */
    val MODE_LAST get() = MODE_PRESET_START + presets.size - 1

    /** Key kinds: 0 letters and others, 1 space bar, 2 backspace, 3 Enter. */
    const val SLOT_KEYS = 0
    const val SLOT_SPACE = 1
    const val SLOT_DELETE = 2
    const val SLOT_ENTER = 3
    const val SLOTS = 4

    data class Preset(val name: Int, val res: Int)

    /** Built-in key sounds that ship with the app (generated WAV files in res/raw). */
    val presets = listOf(
        Preset(R.string.sound_pop, R.raw.sound_pop),
        Preset(R.string.sound_tock, R.raw.sound_tock),
        Preset(R.string.sound_blip, R.raw.sound_blip),
        Preset(R.string.sound_tick, R.raw.sound_tick),
        Preset(R.string.sound_drop, R.raw.sound_drop),
        Preset(R.string.sound_soft, R.raw.sound_soft),
        Preset(R.string.sound_chime, R.raw.sound_chime),
        Preset(R.string.sound_type, R.raw.sound_type),
        Preset(R.string.sound_wood, R.raw.sound_wood),
        Preset(R.string.sound_bubble, R.raw.sound_bubble),
    )

    /** One key kind's sound: the mode it resolved to and its decoded sample. */
    private class Slot {
        var mode = -1
        var sample = 0
        var loaded = false
        /** A key played before the sample was ready. */
        var pending = false
        var stream: FileInputStream? = null
    }

    private var pool: SoundPool? = null
    private val slots = Array(SLOTS) { Slot() }

    private fun soundFile(context: Context) = File(context.filesDir, FILE_NAME)

    fun hasFile(context: Context): Boolean {
        val file = soundFile(context)
        return file.isFile && file.length() in 1..MAX_FILE_BYTES.toLong()
    }

    /** Re-reads the four sound choices; call when a keyboard view is built or they change. */
    @Synchronized
    fun refresh(context: Context) {
        val prefs = Prefs(context)
        val wanted = IntArray(SLOTS) { prefs.soundModeFor(it) }
        // The same choices are already loaded: keep them, so no key falls silent while reloading.
        if (pool != null && wanted.indices.all { wanted[it] == slots[it].mode }) return
        release()
        if (wanted.all { it == MODE_OFF || it == MODE_SYSTEM }) return
        val soundPool = SoundPool.Builder().setMaxStreams(4).setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build(),
        ).build()
        // SoundPool decodes in the background; a sound is only playable after this callback.
        soundPool.setOnLoadCompleteListener { _, id, status -> onLoaded(id, status) }
        pool = soundPool
        val file = soundFile(context)
        val fileUsable = file.isFile && file.length() in 1..MAX_FILE_BYTES.toLong()
        for (index in 0 until SLOTS) {
            val mode = wanted[index]
            val slot = slots[index]
            slot.mode = mode
            if (mode == MODE_OFF || mode == MODE_SYSTEM) continue
            val preset = if (mode >= MODE_PRESET_START) presets.getOrNull(mode - MODE_PRESET_START) else null
            if (mode >= MODE_PRESET_START && preset == null) continue
            if (mode == MODE_FILE && !fileUsable) continue
            try {
                slot.sample = if (preset != null) {
                    soundPool.load(context, preset.res, 1)
                } else {
                    val input = FileInputStream(file)
                    slot.stream = input
                    soundPool.load(input.fd, 0, file.length(), 1)
                }
            } catch (_: Exception) {
                slot.sample = 0
            }
        }
    }

    @Synchronized
    private fun onLoaded(id: Int, status: Int) {
        val slot = slots.firstOrNull { it.sample == id } ?: return
        slot.loaded = status == 0
        if (slot.loaded && slot.pending) {
            slot.pending = false
            playSlot(slot)
        }
    }

    private fun playSlot(slot: Slot): Boolean {
        val soundPool = pool ?: return false
        if (slot.sample == 0) return false
        return try {
            soundPool.play(slot.sample, 0.7f, 0.7f, 1, 0, 1f)
            true
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Handles [effect]: true when the sound layer played its own sound or the user chose
     * silence for that key, false when Android's own click should play instead.
     */
    @Synchronized
    fun play(effect: Int): Boolean {
        val slot = slots[slotOf(effect)]
        if (slot.mode == MODE_OFF) return true
        if (slot.mode == MODE_SYSTEM || slot.mode < 0) return false
        if (pool == null || slot.sample == 0) return false
        if (!slot.loaded) {
            // Still decoding: play it when it is ready instead of dropping the first press.
            slot.pending = true
            return true
        }
        return playSlot(slot)
    }

    /** The sound slot that belongs to an AudioManager key effect. */
    fun slotOf(effect: Int): Int = when (effect) {
        AudioManager.FX_KEYPRESS_SPACEBAR -> SLOT_SPACE
        AudioManager.FX_KEYPRESS_DELETE -> SLOT_DELETE
        AudioManager.FX_KEYPRESS_RETURN -> SLOT_ENTER
        else -> SLOT_KEYS
    }

    /** Saves [bytes] as the key sound file; false when the file is empty, too big or unwritable. */
    fun save(context: Context, bytes: ByteArray): Boolean {
        if (bytes.isEmpty() || bytes.size > MAX_FILE_BYTES) return false
        return try {
            soundFile(context).writeBytes(bytes)
            refresh(context)
            true
        } catch (_: Exception) {
            false
        }
    }

    @Synchronized
    private fun release() {
        pool?.release()
        pool = null
        for (slot in slots) {
            slot.mode = -1
            slot.sample = 0
            slot.loaded = false
            slot.pending = false
            try {
                slot.stream?.close()
            } catch (error: Exception) {
                // A stream that will not close is already gone; the other slots still work.
                Log.w("KeySound", "sound stream did not close", error)
            }
            slot.stream = null
        }
    }
}

/** Plays the sound chosen for [effect]; Android's click when that choice asks for it. */
fun playKeySound(context: Context, effect: Int) {
    val audio = context.getSystemService(AudioManager::class.java) ?: return
    if (audio.ringerMode != AudioManager.RINGER_MODE_NORMAL) return
    if (KeySound.play(effect)) return
    audio.playSoundEffect(effect, 0.6f)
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

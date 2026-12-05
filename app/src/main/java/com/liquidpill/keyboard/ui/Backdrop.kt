// Copyright (c) 2026 Rıdvan. MIT License.
package com.liquidpill.keyboard.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.net.Uri
import android.os.Build
import com.liquidpill.keyboard.core.Blur
import java.io.File

/** The blurred picture behind the keys. Only a small copy of a photo is kept. */
object Backdrop {
    const val COLORS = 0
    const val PHOTO = 1
    const val PLAIN = 2

    /** Size of the stored photo; blur is applied when it is loaded. */
    private const val SIZE = 384

    private var cacheKey = ""
    private var cache: Bitmap? = null

    private fun file(context: Context) =
        File(context.createDeviceProtectedStorageContext().filesDir, "backdrop.png")

    fun load(context: Context, mode: Int, level: Int): Bitmap? {
        if (mode == PLAIN) return null
        // The keyboard is rebuilt often, so keep the last blurred result.
        val key = "$mode/$level/${file(context).lastModified()}"
        if (key != cacheKey) {
            val step = level.coerceIn(0, 3)
            val photo = if (mode == PHOTO) BitmapFactory.decodeFile(file(context).path) else null
            cache = if (photo != null) {
                val width = intArrayOf(384, 192, 96, 64)[step]
                val scale = minOf(1f, width.toFloat() / maxOf(photo.width, photo.height))
                val small = Bitmap.createScaledBitmap(
                    photo, maxOf(1, (photo.width * scale).toInt()), maxOf(1, (photo.height * scale).toInt()), true)
                blur(small, intArrayOf(0, 2, 2, 3)[step])
            } else {
                blur(colors(), intArrayOf(0, 3, 8, 12)[step])
            }
            cacheKey = key
        }
        return cache
    }

    /** Returns false if the picture could not be read. */
    fun save(context: Context, uri: Uri): Boolean = runCatching {
        val small = decode(context, uri)
        file(context).outputStream().use { small.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }.getOrDefault(false)

    private fun decode(context: Context, uri: Uri): Bitmap {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val source = ImageDecoder.createSource(context.contentResolver, uri)
            return ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                val scale = SIZE.toFloat() / maxOf(info.size.width, info.size.height)
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                decoder.setTargetSize(
                    maxOf(1, (info.size.width * scale).toInt()),
                    maxOf(1, (info.size.height * scale).toInt()),
                )
            }
        }
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
        options.inSampleSize = maxOf(1, maxOf(options.outWidth, options.outHeight) / SIZE)
        options.inJustDecodeBounds = false
        val full = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
        return requireNotNull(full)
    }

    private fun blur(source: Bitmap, radius: Int): Bitmap {
        val w = source.width
        val h = source.height
        val pixels = IntArray(w * h)
        source.getPixels(pixels, 0, w, 0, 0, w, h)
        return Bitmap.createBitmap(Blur.box(pixels, w, h, radius), w, h, Bitmap.Config.ARGB_8888)
    }

    /** Built-in artwork: soft pools of colour. */
    private fun colors(): Bitmap {
        val bitmap = Bitmap.createBitmap(96, 72, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        canvas.drawColor(0xFF8FA6D8.toInt())
        fun pool(color: Long, x: Float, y: Float, r: Float) {
            paint.color = color.toInt()
            canvas.drawCircle(x * bitmap.width, y * bitmap.height, r * bitmap.width, paint)
        }
        pool(0xFFB78CE0, 0.1f, 0.15f, 0.32f)
        pool(0xFFF2A7B8, 0.85f, 0.2f, 0.3f)
        pool(0xFF6FD0D6, 0.3f, 0.9f, 0.34f)
        pool(0xFFF6C99A, 0.75f, 0.85f, 0.26f)
        pool(0xFF5B7BE8, 0.55f, 0.45f, 0.24f)
        return bitmap
    }
}

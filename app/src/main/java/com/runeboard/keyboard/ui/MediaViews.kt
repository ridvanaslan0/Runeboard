// Copyright (c) 2026 Rıdvan. MIT License.
package com.runeboard.keyboard.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ImageDecoder
import android.graphics.Movie
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.SystemClock
import android.util.LruCache
import android.view.View
import android.widget.ImageView
import java.io.File
import java.nio.ByteBuffer
import java.util.Locale

/**
 * Plays one GIF or shows a sticker. It reads either a bundled APK asset or a file
 * downloaded into the app's private GIPHY cache. API 28+ uses [ImageDecoder] (animated
 * GIF and WebP); Android 8.x falls back to [Movie] for GIFs and [BitmapFactory] for
 * still images. Draws are letterboxed to the source aspect ratio.
 */
class GifView(context: Context) : View(context) {
    private var sourceKey: String? = null
    private var animated: AnimatedImageDrawable? = null
    private var movie: Movie? = null
    private var frameDrawable: Drawable? = null
    private var still: Bitmap? = null
    private var intrinsicWidth = 1
    private var intrinsicHeight = 1
    private val stillPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val bounds = RectF()

    private val callback = object : Drawable.Callback {
        override fun invalidateDrawable(who: Drawable) {
            invalidate()
        }

        override fun scheduleDrawable(who: Drawable, what: Runnable, at: Long) {
            postDelayed(what, (at - SystemClock.uptimeMillis()).coerceAtLeast(0L))
        }

        override fun unscheduleDrawable(who: Drawable, what: Runnable) {
            removeCallbacks(what)
        }
    }

    /** Plays a bundled GIF asset; nothing is fetched. */
    fun setAsset(path: String) {
        val key = "asset:$path"
        if (key == sourceKey) return
        release()
        sourceKey = key
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                bind(ImageDecoder.decodeDrawable(ImageDecoder.createSource(context.assets, path)))
            } else {
                val bytes = context.assets.open(path).use { it.readBytes() }
                decodeLegacy(bytes, "gif")
            }
        }
        invalidate()
    }

    /** Plays a cached GIPHY file backed by the app's private cache directory. */
    fun setFile(file: File, mime: String) {
        val key = "file:${file.absolutePath}:${file.lastModified()}:${file.length()}"
        if (key == sourceKey) return
        release()
        sourceKey = key
        runCatching {
            val bytes = file.readBytes()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                bind(ImageDecoder.decodeDrawable(ImageDecoder.createSource(ByteBuffer.wrap(bytes))))
            } else {
                val extension = when (mime.lowercase(Locale.ROOT)) {
                    "image/gif" -> "gif"
                    "image/png" -> "png"
                    "image/webp" -> "webp"
                    else -> file.extension.lowercase(Locale.ROOT)
                }
                decodeLegacy(bytes, extension)
            }
        }
        invalidate()
    }

    /** Clears the current frame, used when a grid cell is recycled for another result. */
    fun clearSource() {
        if (sourceKey == null && animated == null && movie == null && frameDrawable == null && still == null) return
        release()
        sourceKey = null
        invalidate()
    }

    private fun bind(drawable: Drawable) {
        drawable.setCallback(callback)
        if (drawable is AnimatedImageDrawable) {
            drawable.repeatCount = AnimatedImageDrawable.REPEAT_INFINITE
            animated = drawable
            if (isAttachedToWindow) drawable.start()
        } else {
            frameDrawable = drawable
        }
        intrinsicWidth = drawable.intrinsicWidth.takeIf { it > 0 } ?: 1
        intrinsicHeight = drawable.intrinsicHeight.takeIf { it > 0 } ?: 1
    }

    private fun decodeLegacy(bytes: ByteArray, extension: String) {
        if (extension == "gif") {
            val clip = Movie.decodeByteArray(bytes, 0, bytes.size)
            if (clip != null && clip.width() > 0 && clip.height() > 0) {
                movie = clip
                intrinsicWidth = clip.width()
                intrinsicHeight = clip.height()
                return
            }
        }
        val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return
        still = bitmap
        intrinsicWidth = bitmap.width.coerceAtLeast(1)
        intrinsicHeight = bitmap.height.coerceAtLeast(1)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        animated?.start()
    }

    override fun onDetachedFromWindow() {
        animated?.stop()
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        val left = paddingLeft.toFloat()
        val top = paddingTop.toFloat()
        val right = (width - paddingRight).toFloat()
        val bottom = (height - paddingBottom).toFloat()
        val availableW = right - left
        val availableH = bottom - top
        if (availableW <= 0f || availableH <= 0f) return

        val sourceW = intrinsicWidth.coerceAtLeast(1)
        val sourceH = intrinsicHeight.coerceAtLeast(1)
        val scale = minOf(availableW / sourceW, availableH / sourceH)
        val targetW = sourceW * scale
        val targetH = sourceH * scale
        val targetX = left + (availableW - targetW) / 2f
        val targetY = top + (availableH - targetH) / 2f

        val drawable = animated ?: frameDrawable
        if (drawable != null) {
            drawable.setBounds(
                targetX.toInt(), targetY.toInt(),
                (targetX + targetW).toInt(), (targetY + targetH).toInt(),
            )
            drawable.draw(canvas)
            return
        }
        val bitmap = still
        if (bitmap != null) {
            bounds.set(targetX, targetY, targetX + targetW, targetY + targetH)
            canvas.drawBitmap(bitmap, null, bounds, stillPaint)
            return
        }
        val clip = movie ?: return
        val duration = clip.duration()
        if (duration > 0) clip.setTime((SystemClock.uptimeMillis() % duration).toInt())
        canvas.save()
        canvas.translate(targetX, targetY)
        canvas.scale(targetW / clip.width(), targetH / clip.height())
        clip.draw(canvas, 0f, 0f)
        canvas.restore()
        postInvalidateOnAnimation()
    }

    private fun release() {
        animated?.stop()
        animated?.callback = null
        frameDrawable?.callback = null
        animated = null
        frameDrawable = null
        movie = null
        still = null
        intrinsicWidth = 1
        intrinsicHeight = 1
    }
}

/** Small decoded bitmap cache for the bundled PNG stickers. */
object StickerImages {
    /** Sticker pictures kept decoded; 8 MB is plenty for one panel and is freed on low memory. */
    private val cache = object : LruCache<String, Bitmap>(8 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }

    /** Drops every decoded sticker so the memory can be reused (for example on trim memory). */
    fun trim() {
        cache.evictAll()
    }

    fun load(context: Context, asset: String): Bitmap? {
        // Own sticker packs live in filesDir; bundled stickers come from the APK assets.
        val own = asset.startsWith(StickerPacks.PREFIX)
        val file = if (own) File(context.filesDir, "sticker_packs/" + asset.removePrefix(StickerPacks.PREFIX)) else null
        val key = if (file != null) "$asset:${file.lastModified()}:${file.length()}" else asset
        cache.get(key)?.let { return it }
        val bitmap = runCatching {
            if (file != null) BitmapFactory.decodeFile(file.absolutePath)
            else context.assets.open(asset).use { BitmapFactory.decodeStream(it) }
        }.getOrNull() ?: return null
        cache.put(key, bitmap)
        return bitmap
    }
}

/** A square sticker cell with the same tile surface as the surrounding keys. */
class StickerView(context: Context) : ImageView(context) {
    init {
        scaleType = ScaleType.FIT_CENTER
    }
}

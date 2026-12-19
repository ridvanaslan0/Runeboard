// Copyright (c) 2026 Rıdvan. MIT License.
package com.runeboard.keyboard.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Movie
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.SystemClock
import android.util.LruCache
import android.view.View
import android.widget.ImageView

/**
 * Plays one bundled GIF. API 28+ uses [AnimatedImageDrawable]; older devices fall back
 * to [Movie]. Both paths read only the APK asset, so nothing is fetched at runtime.
 */
class GifView(context: Context) : View(context) {
    private var asset: String? = null
    private var animated: AnimatedImageDrawable? = null
    private var movie: Movie? = null
    private var frameDrawable: Drawable? = null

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

    fun setAsset(path: String) {
        if (path == asset) return
        release()
        asset = path
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val source = android.graphics.ImageDecoder.createSource(context.assets, path)
                val drawable = android.graphics.ImageDecoder.decodeDrawable(source)
                drawable.setCallback(callback)
                if (drawable is AnimatedImageDrawable) {
                    drawable.repeatCount = AnimatedImageDrawable.REPEAT_INFINITE
                    animated = drawable
                    if (isAttachedToWindow) drawable.start()
                } else {
                    frameDrawable = drawable
                }
            } else {
                context.assets.open(path).use { movie = Movie.decodeStream(it) }
            }
        }
        invalidate()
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
        val side = minOf(right - left, bottom - top)
        if (side <= 0f) return

        val drawable = animated ?: frameDrawable
        if (drawable != null) {
            val cx = (left + right) / 2f
            val cy = (top + bottom) / 2f
            drawable.setBounds((cx - side / 2).toInt(), (cy - side / 2).toInt(), (cx + side / 2).toInt(), (cy + side / 2).toInt())
            drawable.draw(canvas)
            return
        }
        val clip = movie ?: return
        val duration = clip.duration()
        if (duration > 0) clip.setTime((SystemClock.uptimeMillis() % duration).toInt())
        canvas.save()
        val scale = side / clip.width()
        canvas.translate((left + right - side) / 2, (top + bottom - side) / 2)
        canvas.scale(scale, side / clip.height())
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
    }
}

/** Small decoded bitmap cache for the bundled PNG stickers. */
object StickerImages {
    private val cache = object : LruCache<String, Bitmap>(24 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }

    fun load(context: Context, asset: String): Bitmap? {
        cache.get(asset)?.let { return it }
        val bitmap = runCatching {
            context.assets.open(asset).use { BitmapFactory.decodeStream(it) }
        }.getOrNull() ?: return null
        cache.put(asset, bitmap)
        return bitmap
    }
}

/** A square sticker cell with the same tile surface as the surrounding keys. */
class StickerView(context: Context) : ImageView(context) {
    init {
        scaleType = ScaleType.FIT_CENTER
    }
}

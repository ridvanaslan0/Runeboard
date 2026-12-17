// Copyright (c) 2026 Rıdvan. MIT License.
package com.runeboard.keyboard.ui

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.text.TextUtils
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView

/** The row of word suggestions above the keys. Always the same height, even when empty. */
class SuggestionStrip(
    context: Context,
    private val palette: Palette,
    private val face: Typeface?,
) : LinearLayout(context) {

    var onPick: ((String) -> Unit)? = null

    private val density = resources.displayMetrics.density

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(4), dp(4), dp(4), dp(4))
    }

    fun setItems(items: List<String>) {
        removeAllViews()
        items.take(3).forEachIndexed { index, word ->
            val best = index == 0
            val shape = GradientDrawable().apply {
                setColor(if (best) palette.highlight else 0x00FFFFFF)
                cornerRadius = dp(12).toFloat()
            }
            val cell = TextView(context).apply {
                text = word
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                gravity = Gravity.CENTER
                textSize = 15.5f
                typeface = if (best) Typeface.create(face, Typeface.BOLD) else face
                setTextColor(if (best) palette.accent else palette.text)
                setPadding(dp(8), 0, dp(8), 0)
                background = RippleDrawable(
                    ColorStateList.valueOf(palette.pressed),
                    shape,
                    GradientDrawable().apply {
                        setColor(0xFFFFFFFF.toInt())
                        cornerRadius = dp(12).toFloat()
                    },
                )
                contentDescription = word
                setOnClickListener { onPick?.invoke(word) }
            }
            val params = LayoutParams(0, LayoutParams.MATCH_PARENT, 1f)
            params.setMargins(dp(2), 0, dp(2), 0)
            addView(cell, params)
        }
    }

    private fun dp(v: Int) = (v * density).toInt()
}

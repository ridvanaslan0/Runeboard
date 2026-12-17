// Copyright (c) 2026 Rıdvan. MIT License.
package com.runeboard.keyboard.core

/** Dakuten and handakuten on a kana board: か + ゛ -> が, は + ゜ -> ぱ. */
object Kana {
    private val voiced = mapOf(
        'か' to 'が', 'き' to 'ぎ', 'く' to 'ぐ', 'け' to 'げ', 'こ' to 'ご',
        'さ' to 'ざ', 'し' to 'じ', 'す' to 'ず', 'せ' to 'ぜ', 'そ' to 'ぞ',
        'た' to 'だ', 'ち' to 'ぢ', 'つ' to 'づ', 'て' to 'で', 'と' to 'ど',
        'は' to 'ば', 'ひ' to 'び', 'ふ' to 'ぶ', 'へ' to 'べ', 'ほ' to 'ぼ',
        'う' to 'ゔ',
        'カ' to 'ガ', 'キ' to 'ギ', 'ク' to 'グ', 'ケ' to 'ゲ', 'コ' to 'ゴ',
        'サ' to 'ザ', 'シ' to 'ジ', 'ス' to 'ズ', 'セ' to 'ゼ', 'ソ' to 'ゾ',
        'タ' to 'ダ', 'チ' to 'ヂ', 'ツ' to 'ヅ', 'テ' to 'デ', 'ト' to 'ド',
        'ハ' to 'バ', 'ヒ' to 'ビ', 'フ' to 'ブ', 'ヘ' to 'ベ', 'ホ' to 'ボ',
        'ウ' to 'ヴ', 'ワ' to 'ヷ', 'ヰ' to 'ヸ', 'ヱ' to 'ヹ', 'ヲ' to 'ヺ',
    )

    private val semiVoiced = mapOf(
        'は' to 'ぱ', 'ひ' to 'ぴ', 'ふ' to 'ぷ', 'へ' to 'ぺ', 'ほ' to 'ぽ',
        'ハ' to 'パ', 'ヒ' to 'ピ', 'フ' to 'プ', 'ヘ' to 'ペ', 'ホ' to 'ポ',
    )

    /** The combined kana, or null when [mark] does not apply to [base]. */
    fun combine(base: Char, mark: Char): Char? = when (mark) {
        '゛', '\u3099' -> voiced[base]
        '゜', '\u309A' -> semiVoiced[base]
        else -> null
    }
}

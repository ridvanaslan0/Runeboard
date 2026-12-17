// Copyright (c) 2026 Rıdvan. MIT License.
package com.runeboard.keyboard.engine

import com.runeboard.keyboard.core.Script

/**
 * Matches a glide path against a word. The path is the sequence of letter keys the finger
 * crossed, so it can contain extra letters from a diagonal move; the word only has to
 * appear in it in order, from the first letter to the last. A repeated letter in the word
 * may be crossed only once, because a fast swipe often skips one of a pair ("helo" -> hello).
 *
 * [fold] makes matching accent- and final-form-insensitive while the dictionary keeps its
 * real spelling: French "ete" finds "été", Greek "σ" finds "ς", Hebrew "כ" finds "ך",
 * Arabic "ا" finds "أ". Turkish dotless ı is deliberately not folded into i.
 *
 * [normalize] removes the parts of a spelling that cannot be swiped: combining vowel signs
 * and viramas, Arabic diacritics, Tibetan tsheg, apostrophes and punctuation. It also
 * decomposes Hangul syllables into jamo, folds kana voicing and small forms, and reduces
 * Ethiopic syllables to their base consonant. The display spelling never changes.
 */
object Swipe {
    private const val MAX_WORD = 64

    private val HANGUL_L = "ㄱㄲㄴㄷㄸㄹㅁㅂㅃㅅㅆㅇㅈㅉㅊㅋㅌㅍㅎ"
    private val HANGUL_V = arrayOf(
        "ㅏ", "ㅐ", "ㅑ", "ㅒ", "ㅓ", "ㅔ", "ㅕ", "ㅖ", "ㅗ", "ㅘ", "ㅙ",
        "ㅚ", "ㅛ", "ㅜ", "ㅝ", "ㅞ", "ㅟ", "ㅠ", "ㅡ", "ㅢ", "ㅣ",
    )
    private val HANGUL_T = arrayOf(
        "", "ㄱ", "ㄲ", "ㄳ", "ㄴ", "ㄵ", "ㄶ", "ㄷ", "ㄹ", "ㄺ", "ㄻ", "ㄼ",
        "ㄽ", "ㄾ", "ㄿ", "ㅀ", "ㅁ", "ㅂ", "ㅄ", "ㅅ", "ㅆ", "ㅇ", "ㅈ", "ㅊ",
        "ㅋ", "ㅌ", "ㅍ", "ㅎ",
    )

    fun fold(c: Char): Char = when (c) {
        'à', 'á', 'â', 'ã', 'ä', 'å', 'ā', 'ă', 'ą', 'ǎ' -> 'a'
        'ç', 'ć', 'č', 'ĉ', 'ċ' -> 'c'
        'ď', 'đ', 'ð' -> 'd'
        'è', 'é', 'ê', 'ë', 'ē', 'ĕ', 'ė', 'ę', 'ě' -> 'e'
        'ğ', 'ĝ', 'ġ', 'ģ' -> 'g'
        'ì', 'í', 'î', 'ï', 'ĩ', 'ī', 'ĭ', 'į' -> 'i'
        'ł', 'ĺ', 'ľ', 'ļ' -> 'l'
        'ñ', 'ń', 'ň', 'ņ' -> 'n'
        'ò', 'ó', 'ô', 'õ', 'ö', 'ø', 'ō', 'ŏ', 'ő', 'œ' -> 'o'
        'ŕ', 'ř', 'ŗ' -> 'r'
        'ś', 'š', 'ş', 'ș', 'ŝ' -> 's'
        'ť', 'ț', 'ţ', 'ŧ' -> 't'
        'ù', 'ú', 'û', 'ü', 'ũ', 'ū', 'ŭ', 'ů', 'ű', 'ų' -> 'u'
        'ý', 'ÿ', 'ŷ' -> 'y'
        'ź', 'ž', 'ż' -> 'z'
        'ß' -> 's'
        'æ' -> 'a'
        'þ' -> 't'
        // Greek tonos and diaeresis; final sigma matches normal sigma.
        'ά' -> 'α'
        'έ' -> 'ε'
        'ή' -> 'η'
        'ί', 'ϊ', 'ΐ' -> 'ι'
        'ό' -> 'ο'
        'ύ', 'ϋ', 'ΰ' -> 'υ'
        'ώ' -> 'ω'
        'ς' -> 'σ'
        // Russian ё is commonly written as е on phones.
        'ё' -> 'е'
        // Hebrew final forms.
        'ך' -> 'כ'
        'ם' -> 'מ'
        'ן' -> 'נ'
        'ף' -> 'פ'
        'ץ' -> 'צ'
        // Arabic and Persian letter variants.
        'أ', 'إ', 'آ', 'ٱ' -> 'ا'
        'ة' -> 'ه'
        'ى' -> 'ي'
        'ؤ' -> 'و'
        'ئ' -> 'ي'
        'ی' -> 'ي'
        'ک' -> 'ك'
        'ۀ' -> 'ه'
        else -> c
    }

    /** The letters a glide can actually cross for [text] in [script]. */
    fun normalize(text: String, script: Script): String {
        val out = StringBuilder(text.length + 4)
        for (raw in text) {
            when (raw) {
                '\u200c', '\u200d', '\u0640', '\u00ad', '\ufeff' -> continue
                '\'', '\u2018', '\u2019', '\u02bb', '\u02bc', '\u055a' -> continue
            }
            val type = Character.getType(raw).toInt()
            if (type == Character.NON_SPACING_MARK.toInt() ||
                type == Character.COMBINING_SPACING_MARK.toInt() ||
                type == Character.ENCLOSING_MARK.toInt()
            ) continue
            when (script) {
                Script.HANGUL -> {
                    if (appendHangul(out, raw)) continue
                }
                Script.KANA -> {
                    val kana = kana(raw)
                    if (kana == null) continue
                    if (kana != raw) {
                        out.append(fold(kana.lowercaseChar()))
                        continue
                    }
                }
                Script.ETHIOPIC -> {
                    val base = ethiopicBase(raw)
                    if (base != raw) {
                        out.append(fold(base.lowercaseChar()))
                        continue
                    }
                }
                else -> Unit
            }
            if (!raw.isLetter()) continue
            out.append(fold(raw.lowercaseChar()))
        }
        return out.toString()
    }

    fun cost(pattern: String, word: String): Int = cost(pattern, word, emptyMap())

    /**
     * [extraFold] maps a letter that lives on a shift layer to the base key the finger
     * actually crosses. Hindi ख, for example, is reached with shift+क, so a swipe over
     * the क key should still find words spelled with ख.
     */
    fun cost(pattern: String, word: String, extraFold: Map<Char, Char>): Int {
        if (pattern.length < 2 || word.length < 2 || word.length > MAX_WORD) return -1
        if (word.length > pattern.length * 3) return -1
        fun f(c: Char): Char {
            val mapped = extraFold[c] ?: c
            return fold(mapped)
        }
        // The first and last keys are the ones the user means most precisely.
        if (f(word.first()) != f(pattern.first())) return -1
        if (f(word.last()) != f(pattern.last())) return -1
        var next = 0
        var matched = 0
        for (i in word.indices) {
            val ch = f(word[i])
            var q = next
            while (q < pattern.length && f(pattern[q]) != ch) q++
            if (q == pattern.length) {
                if (i > 0 && ch == f(word[i - 1])) continue
                return -1
            }
            next = q + 1
            matched++
        }
        // Extra crossed keys are normal: a straight glide between distant letters passes
        // over the keys in between. The first/last anchors and the in-order match already
        // reject most noise, so rank by how much of the path the word covers instead of
        // throwing the swipe away. A word that matches more crossed keys gets a lower cost.
        return pattern.length - matched
    }

    /** Appends Hangul syllables and jamo as the basic jamo a Dubeolsik glide crosses. */
    private fun appendHangul(out: StringBuilder, c: Char): Boolean {
        val code = c.code
        if (code in 0xAC00..0xD7A3) {
            val index = code - 0xAC00
            appendJamo(out, HANGUL_L[index / 588])
            for (v in HANGUL_V[(index % 588) / 28]) appendJamo(out, v)
            for (t in HANGUL_T[index % 28]) appendJamo(out, t)
            return true
        }
        if (code in 0x3131..0x318E) {
            appendJamo(out, c)
            return true
        }
        val compat = when (code) {
            in 0x1100..0x1112 -> HANGUL_L[code - 0x1100]
            in 0x1161..0x1175 -> HANGUL_V[code - 0x1161][0]
            in 0x11A8..0x11C2 -> HANGUL_T[code - 0x11A7].firstOrNull() ?: return true
            else -> return false
        }
        appendJamo(out, compat)
        return true
    }

    private fun appendJamo(out: StringBuilder, c: Char) {
        when (c) {
            // Doubled consonants are on the shift layer; the swipe crosses their base key.
            'ㄲ' -> out.append('ㄱ')
            'ㄸ' -> out.append('ㄷ')
            'ㅃ' -> out.append('ㅂ')
            'ㅆ' -> out.append('ㅅ')
            'ㅉ' -> out.append('ㅈ')
            // Compound vowels and finals decompose into the jamo that are on the board.
            'ㅘ' -> out.append("ㅗㅏ")
            'ㅙ' -> out.append("ㅗㅐ")
            'ㅚ' -> out.append("ㅗㅣ")
            'ㅝ' -> out.append("ㅜㅓ")
            'ㅞ' -> out.append("ㅜㅔ")
            'ㅟ' -> out.append("ㅜㅣ")
            'ㅢ' -> out.append("ㅡㅣ")
            'ㄳ' -> out.append("ㄱㅅ")
            'ㄵ' -> out.append("ㄴㅈ")
            'ㄶ' -> out.append("ㄴㅎ")
            'ㄺ' -> out.append("ㄹㄱ")
            'ㄻ' -> out.append("ㄹㅁ")
            'ㄼ' -> out.append("ㄹㅂ")
            'ㄽ' -> out.append("ㄹㅅ")
            'ㄾ' -> out.append("ㄹㅌ")
            'ㄿ' -> out.append("ㄹㅍ")
            'ㅀ' -> out.append("ㄹㅎ")
            'ㅄ' -> out.append("ㅂㅅ")
            // ㅒ and ㅖ live on the shift layer, so they fold onto the base vowels.
            // The plain y-vowels (ㅑ ㅕ ㅛ ㅠ) are real base keys and stay distinct.
            'ㅒ' -> out.append('ㅐ')
            'ㅖ' -> out.append('ㅔ')
            else -> out.append(c)
        }
    }

    /** Hiragana, with katakana, small kana and voicing folded to the keys on the board. */
    private fun kana(c: Char): Char? {
        var ch = c
        if (ch.code in 0x30A1..0x30F6) ch = (ch.code - 0x60).toChar()
        return when (ch) {
            'ぁ' -> 'あ'
            'ぃ' -> 'い'
            'ぅ' -> 'う'
            'ぇ' -> 'え'
            'ぉ' -> 'お'
            'っ' -> 'つ'
            'ゃ' -> 'や'
            'ゅ' -> 'ゆ'
            'ょ' -> 'よ'
            'ゎ' -> 'わ'
            'ゕ' -> 'か'
            'ゖ' -> 'け'
            'が' -> 'か'
            'ぎ' -> 'き'
            'ぐ' -> 'く'
            'げ' -> 'け'
            'ご' -> 'こ'
            'ざ' -> 'さ'
            'じ' -> 'し'
            'ず' -> 'す'
            'ぜ' -> 'せ'
            'ぞ' -> 'そ'
            'だ' -> 'た'
            'ぢ' -> 'ち'
            'づ' -> 'つ'
            'で' -> 'て'
            'ど' -> 'と'
            'ば', 'ぱ' -> 'は'
            'び', 'ぴ' -> 'ひ'
            'ぶ', 'ぷ' -> 'ふ'
            'べ', 'ぺ' -> 'へ'
            'ぼ', 'ぽ' -> 'ほ'
            'ゔ' -> 'う'
            'ゐ' -> 'い'
            'ゑ' -> 'え'
            'を' -> 'お'
            // Long-vowel, iteration and sound marks are not keys the path can carry.
            'ー', 'ゝ', 'ゞ', '゛', '゜' -> null
            else -> ch
        }
    }

    /**
     * Ethiopic syllables are grouped in vowel orders of eight; order 0 is the base key.
     * A few Amharic base consonants that are absent from the 36-key board (such as ኘ and
     * the labialized series) fold onto the nearest base the finger can reach.
     */
    private fun ethiopicBase(c: Char): Char {
        val code = c.code
        if (code !in 0x1200..0x137F) return c
        val base = (0x1200 + ((code - 0x1200) / 8) * 8).toChar()
        return when (base) {
            'ቈ', 'ቐ', 'ቘ' -> 'ቀ'
            'ቨ' -> 'በ'
            'ቸ' -> 'ጨ'
            'ኈ' -> 'ኀ'
            'ኘ' -> 'ነ'
            'ኰ' -> 'ከ'
            'ኸ', 'ዀ' -> 'ኀ'
            'ዸ' -> 'ደ'
            'ጐ', 'ጘ' -> 'ገ'
            'ፘ' -> 'ረ'
            else -> base
        }
    }
}

// Copyright (c) 2026 Rıdvan. MIT License.
package com.runeboard.keyboard.core

/**
 * Composes Dubeolsik compatibility jamo into Hangul syllables. The keyboard sends the
 * whole jamo run since the last word boundary, so a vowel after a final consonant can move
 * that consonant into the next syllable (가 + ㄴ + ㅏ -> 가나) and clusters such as ㄺ can
 * split correctly (닭 + 아 -> 달가).
 */
object Hangul {
    private const val CHOSEONG = "ㄱㄲㄴㄷㄸㄹㅁㅂㅃㅅㅆㅇㅈㅉㅊㅋㅌㅍㅎ"
    private const val JUNGSEONG = "ㅏㅐㅑㅒㅓㅔㅕㅖㅗㅘㅙㅚㅛㅜㅝㅞㅟㅠㅡㅢㅣ"
    // Index 0 is "no final consonant"; the rest are the 27 jongseong.
    private const val JONGSEONG = " ㄱㄲㄳㄴㄵㄶㄷㄹㄺㄻㄼㄽㄾㄿㅀㅁㅂㅄㅅㅆㅇㅈㅊㅋㅌㅍㅎ"

    private val vowelPairs = mapOf(
        "ㅗㅏ" to "ㅘ", "ㅗㅐ" to "ㅙ", "ㅗㅣ" to "ㅚ",
        "ㅜㅓ" to "ㅝ", "ㅜㅔ" to "ㅞ", "ㅜㅣ" to "ㅟ",
        "ㅡㅣ" to "ㅢ",
    )

    private val finalPairs = mapOf(
        "ㄱㅅ" to "ㄳ", "ㄴㅈ" to "ㄵ", "ㄴㅎ" to "ㄶ",
        "ㄹㄱ" to "ㄺ", "ㄹㅁ" to "ㄻ", "ㄹㅂ" to "ㄼ", "ㄹㅅ" to "ㄽ",
        "ㄹㅌ" to "ㄾ", "ㄹㅍ" to "ㄿ", "ㄹㅎ" to "ㅀ", "ㅂㅅ" to "ㅄ",
    )

    /** Final index -> (final left behind, consonant that starts the next syllable). */
    private val finalSplit = mapOf(
        3 to (1 to 'ㅅ'), 5 to (4 to 'ㅈ'), 6 to (4 to 'ㅎ'),
        9 to (8 to 'ㄱ'), 10 to (8 to 'ㅁ'), 11 to (8 to 'ㅂ'), 12 to (8 to 'ㅅ'),
        13 to (8 to 'ㅌ'), 14 to (8 to 'ㅍ'), 15 to (8 to 'ㅎ'), 18 to (17 to 'ㅅ'),
    )

    fun isJamo(c: Char): Boolean = c in CHOSEONG || c in JUNGSEONG

    fun compose(input: CharSequence): String {
        val out = StringBuilder()
        var initial = -1
        var medial = -1
        var final = 0

        fun flush() {
            if (initial >= 0) {
                if (medial >= 0) {
                    out.append(syllable(initial, medial, final))
                } else {
                    out.append(CHOSEONG[initial])
                }
            } else if (medial >= 0) {
                out.append(JUNGSEONG[medial])
            }
            initial = -1
            medial = -1
            final = 0
        }

        for (ch in input) {
            val consonant = CHOSEONG.indexOf(ch).takeIf { it >= 0 }
            val vowel = JUNGSEONG.indexOf(ch).takeIf { it >= 0 }
            if (consonant != null) {
                when {
                    initial < 0 -> initial = consonant
                    medial < 0 -> {
                        flush()
                        initial = consonant
                    }
                    final == 0 -> {
                        val jong = JONGSEONG.indexOf(ch)
                        if (jong > 0) {
                            final = jong
                        } else {
                            flush()
                            initial = consonant
                        }
                    }
                    else -> {
                        val pair = finalPairs[JONGSEONG[final].toString() + ch]
                        val combined = pair?.let { JONGSEONG.indexOf(it) } ?: -1
                        if (combined > 0) {
                            final = combined
                        } else {
                            flush()
                            initial = consonant
                        }
                    }
                }
            } else if (vowel != null) {
                when {
                    initial < 0 && medial < 0 -> medial = vowel
                    initial < 0 -> {
                        val pair = vowelPairs[JUNGSEONG[medial].toString() + ch]
                        val combined = pair?.let { JUNGSEONG.indexOf(it) } ?: -1
                        if (combined >= 0) {
                            medial = combined
                        } else {
                            flush()
                            medial = vowel
                        }
                    }
                    medial < 0 -> medial = vowel
                    final == 0 -> {
                        val pair = vowelPairs[JUNGSEONG[medial].toString() + ch]
                        val combined = pair?.let { JUNGSEONG.indexOf(it) } ?: -1
                        if (combined >= 0) {
                            medial = combined
                        } else {
                            flush()
                            medial = vowel
                        }
                    }
                    else -> {
                        val last = JONGSEONG[final]
                        val split = finalSplit[final]
                        if (split != null) {
                            out.append(syllable(initial, medial, split.first))
                            initial = CHOSEONG.indexOf(split.second)
                        } else {
                            out.append(syllable(initial, medial, 0))
                            initial = CHOSEONG.indexOf(last)
                            // A jongseong-only jamo cannot begin a syllable; keep it as text.
                            if (initial < 0) out.append(last)
                        }
                        medial = vowel
                        final = 0
                    }
                }
            } else {
                flush()
                out.append(ch)
            }
        }
        flush()
        return out.toString()
    }

    private fun syllable(initial: Int, medial: Int, final: Int): Char =
        (0xAC00 + (initial * 21 + medial) * 28 + final).toChar()
}

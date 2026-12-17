// Copyright (c) 2026 Rıdvan. MIT License.
package com.runeboard.keyboard

import com.runeboard.keyboard.core.Languages
import com.runeboard.keyboard.core.Script
import com.runeboard.keyboard.engine.Swipe
import com.runeboard.keyboard.engine.WordList
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Loads the real APK assets, so a broken dictionary file fails the build. */
class BundledDictionaryTest {
    private fun entries(path: String): List<Pair<String, Int>> {
        val file = File(path)
        require(file.exists()) { "Missing $path (working dir ${File(".").absolutePath})" }
        return file.readLines().mapNotNull { line ->
            val tab = line.lastIndexOf('\t')
            if (tab <= 0) return@mapNotNull null
            val frequency = line.substring(tab + 1).toIntOrNull() ?: return@mapNotNull null
            line.substring(0, tab) to frequency
        }
    }

    private fun load(path: String): WordList = WordList.of(entries(path))

    private fun readings(path: String): Map<String, String> {
        val file = File(path)
        require(file.exists()) { "Missing $path (working dir ${File(".").absolutePath})" }
        return file.readLines().mapNotNull { line ->
            val tab = line.indexOf('\t')
            if (tab <= 0) return@mapNotNull null
            line.substring(0, tab) to line.substring(tab + 1)
        }.toMap()
    }

    @Test fun englishDictionaryLoadsAndCorrects() {
        val start = System.nanoTime()
        val english = load("src/main/assets/dict_en.txt")
        println("English dictionary: ${english.size} words in ${(System.nanoTime() - start) / 1_000_000} ms")
        assertTrue(english.size >= 20_000)
        assertTrue(english.isWord("hello"))
        assertEquals("the", english.corrections("teh", 1, 0).first().word)
        assertTrue(english.corrections("wrold", 2, 0).any { it.word == "world" })
        assertTrue(english.corrections("recieve", 2, 0).any { it.word == "receive" })
    }

    @Test fun turkishDictionaryLoadsAndCorrects() {
        val start = System.nanoTime()
        val turkish = load("src/main/assets/dict_tr.txt")
        println("Turkish dictionary: ${turkish.size} words in ${(System.nanoTime() - start) / 1_000_000} ms")
        assertTrue(turkish.size >= 20_000)
        assertTrue(turkish.isWord("merhaba"))
        assertTrue(turkish.corrections("merhabba", 1, 0).any { it.word == "merhaba" })
        assertTrue(turkish.completions("merha", 3).contains("merhaba"))
    }

    @Test fun everyDictionaryLanguageHasABundledDictionary() {
        for (language in Languages.all) {
            if (!language.dictionary) continue
            val file = File("src/main/assets/dict_${language.code}.txt")
            assertTrue("Missing ${file.path}", file.exists())
            var count = 0
            file.useLines { lines ->
                for (line in lines) {
                    val tab = line.lastIndexOf('\t')
                    if (tab <= 0) continue
                    if (line.substring(tab + 1).toIntOrNull() == null) continue
                    if (line.substring(0, tab).isNotEmpty()) count++
                }
            }
            // FrequencyWords lists range from ~4.7k (Kazakh) to 25k; the added
            // OPUS-built lists cover the remaining scripts.
            assertTrue("${language.code} only has $count entries", count >= 4_000)
        }
        assertEquals(83, Languages.all.count { it.dictionary })
    }

    @Test fun glideTypingStaysInsideTheSelectedLanguage() {
        val turkish = load("src/main/assets/dict_tr.txt")
        assertTrue(turkish.swipe("merhaba", 3).contains("merhaba"))
        assertTrue(turkish.swipe("kız", 3).contains("kız"))
        assertTrue(turkish.swipe("için", 3).contains("için"))
        // A real glide between distant keys crosses intermediate letters; the decoder
        // should still rank the intended word above the noise.
        assertEquals("merhaba", turkish.swipe("mnjhgfrertghgfdsasdxcvbvcxdsa", 3).first())

        val arabic = load("src/main/assets/dict_ar.txt")
        assertTrue(arabic.swipe("مرحبا", 3).contains("مرحبا"))
        assertTrue(arabic.swipe("كتاب", 3).contains("كتاب"))
        // An RTL glide crosses neighbouring keys; extra letters between the intended
        // ones must not stop مرحبا from being offered.
        assertTrue(
            arabic.swipe("\u0645\u0634\u0633\u064A\u0631\u062D\u062E\u0628\u0628\u0627", 3)
                .contains("\u0645\u0631\u062D\u0628\u0627"),
        )

        val urdu = load("src/main/assets/dict_ur.txt")
        assertTrue(urdu.swipe("سلام", 3).contains("سلام"))
        assertTrue(
            urdu.swipe("\u0633\u0634\u0644\u0644\u0627\u06A9\u0645\u0645", 3)
                .contains("\u0633\u0644\u0627\u0645"),
        )

        val russian = load("src/main/assets/dict_ru.txt")
        assertTrue(russian.swipe("привет", 3).contains("привет"))
    }

    @Test fun everyLanguageHasADictionaryAndGlideTyping() {
        assertEquals(83, Languages.all.size)
        assertTrue(Languages.all.all { it.dictionary })
        assertTrue(Languages.all.all { it.glide })
    }

    @Test fun opusDictionariesLoadAndSwipe() {
        val amharic = WordList.of(entries("src/main/assets/dict_am.txt"), Script.ETHIOPIC)
        assertTrue(amharic.swipe("ነወ", 3).contains("ነው"))

        val assamese = WordList.of(entries("src/main/assets/dict_as.txt"), Script.BENGALI)
        assertTrue(assamese.swipe("এই", 3).contains("এই"))

        val azerbaijani = WordList.of(entries("src/main/assets/dict_az.txt"), Script.LATIN)
        assertTrue(azerbaijani.swipe("və", 3).contains("və"))

        val burmese = WordList.of(entries("src/main/assets/dict_my.txt"), Script.MYANMAR)
        assertTrue(burmese.swipe(Swipe.normalize("သည်", Script.MYANMAR), 3).contains("သည်"))

        val khmer = WordList.of(entries("src/main/assets/dict_km.txt"), Script.KHMER)
        assertTrue(khmer.swipe(Swipe.normalize("បាន", Script.KHMER), 3).contains("បាន"))

        val punjabi = WordList.of(entries("src/main/assets/dict_pa.txt"), Script.GURMUKHI)
        assertTrue(punjabi.swipe(Swipe.normalize("ਵਿੱਚ", Script.GURMUKHI), 3).contains("ਵਿੱਚ"))

        val uzbek = WordList.of(entries("src/main/assets/dict_uz.txt"), Script.LATIN)
        assertTrue(uzbek.swipe("va", 3).contains("va"))
    }

    @Test fun readingIndexesMatchPinyinAndKana() {
        val chinese = WordList.of(
            entries("src/main/assets/dict_zh_cn.txt"),
            Script.HAN,
            readings("src/main/assets/glide_zh_cn.txt"),
        )
        assertTrue(chinese.swipe("nihao", 3).contains("你好"))
        assertTrue(chinese.swipe("zhongguo", 3).contains("中国"))
        assertTrue(chinese.swipe("lvse", 3).contains("绿色"))

        val traditional = WordList.of(
            entries("src/main/assets/dict_zh_tw.txt"),
            Script.HAN,
            readings("src/main/assets/glide_zh_tw.txt"),
        )
        assertTrue(traditional.swipe("women", 3).contains("我們"))

        val japanese = WordList.of(
            entries("src/main/assets/dict_ja.txt"),
            Script.KANA,
            readings("src/main/assets/glide_ja.txt"),
        )
        assertTrue(japanese.swipe("にっぽん", 3).contains("日本"))
        assertTrue(japanese.swipe("ありがとう", 3).contains("ありがとう"))
    }

    @Test fun spanishDictionaryLoadsAndCorrects() {
        val spanish = load("src/main/assets/dict_es.txt")
        assertTrue(spanish.size >= 20_000)
        assertTrue(spanish.isWord("hola"))
        assertTrue(spanish.completions("hol", 3).contains("hola"))
        assertTrue(spanish.swipe("hola", 3).contains("hola"))
    }
}

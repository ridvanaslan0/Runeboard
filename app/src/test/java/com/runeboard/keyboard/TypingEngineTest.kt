// Copyright (c) 2026 Rıdvan. MIT License.
package com.runeboard.keyboard

import com.runeboard.keyboard.core.Script
import com.runeboard.keyboard.engine.EditDistance
import com.runeboard.keyboard.engine.PersonalModel
import com.runeboard.keyboard.engine.SmartEdit
import com.runeboard.keyboard.engine.Swipe
import com.runeboard.keyboard.engine.WordContext
import com.runeboard.keyboard.engine.WordList
import com.runeboard.keyboard.engine.applyCase
import com.runeboard.keyboard.engine.normalizeWord
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TypingEngineTest {
    @Test fun transpositionCountsAsOneEdit() {
        assertEquals(1, EditDistance.damerau("teh", "the", 2))
        assertEquals(1, EditDistance.damerau("helo", "hello", 2))
        assertEquals(2, EditDistance.damerau("book", "back", 2))
        assertEquals(3, EditDistance.damerau("abc", "xyz", 2))
    }

    @Test fun contextFindsTheTypedAndPreviousWord() {
        assertEquals("wor", WordContext.currentWord("hello wor"))
        assertEquals("hello", WordContext.previousWord("hello wor"))
        assertEquals("", WordContext.currentWord("hello "))
        assertEquals("hello", WordContext.previousWord("hello "))
        assertEquals("world", WordContext.currentWord("hello, world"))
        assertEquals("hello", WordContext.previousWord("hello, world"))
        assertEquals("don't", WordContext.currentWord("I don't"))
    }

    @Test fun completionsAreRankedByFrequency() {
        val list = WordList.of(listOf(
            "hello" to 5000, "help" to 3000, "hell" to 2000, "the" to 9000,
            "world" to 4000, "merhaba" to 2500, "telefon" to 1800,
        ))
        assertEquals(listOf("hello", "help", "hell"), list.completions("hel", 3))
        assertEquals(9000, list.frequency("the"))
        assertTrue(list.isWord("world"))
        assertFalse(list.isWord("worl"))
    }

    @Test fun correctionsFixTypicalTypos() {
        val list = WordList.of(listOf(
            "hello" to 5000, "help" to 3000, "hell" to 2000, "the" to 9000,
            "world" to 4000,
        ))
        assertEquals("the", list.corrections("teh", 1, 0).first().word)
        assertEquals("hello", list.corrections("helo", 1, 0).first().word)
        assertTrue(list.corrections("wrold", 3, 0).any { it.word == "world" })
    }

    @Test fun glidePathsPickTheCrossedWord() {
        val list = WordList.of(listOf(
            "hello" to 9000, "help" to 5000, "hero" to 3000,
            "world" to 8000, "word" to 7000,
            "coffee" to 4000, "cat" to 3500, "coat" to 1500,
        ))
        assertEquals("hello", list.swipe("helo", 3).first())
        assertEquals("hello", list.swipe("hello", 3).first())
        assertEquals("hello", list.swipe("hxeylxlo", 3).first())
        assertEquals("world", list.swipe("world", 3).first())
        assertEquals("world", list.swipe("wxorld", 3).first())
        assertEquals("coffee", list.swipe("cofe", 3).first())
        assertEquals("cat", list.swipe("cat", 3).first())
        assertTrue(list.swipe("zzz", 3).isEmpty())
        // The first and last keys are trusted; a diagonal graze is not fatal.
        assertEquals(0, Swipe.cost("cofe", "coffee"))
        assertTrue(Swipe.cost("cat", "coat") < 0)
        assertTrue(Swipe.cost("helo", "help") < 0)
    }

    @Test fun glideNormalizationFollowsScriptKeys() {
        // Indic vowel signs and viramas are combining marks, not keys on a glide path.
        assertTrue(
            WordList.of(listOf("हिन्दी" to 100), Script.DEVANAGARI)
                .swipe("हनद", 3).contains("हिन्दी"),
        )
        // A letter on the shift layer is reached through the base key below it.
        assertTrue(
            WordList.of(listOf("खाना" to 100), Script.DEVANAGARI)
                .swipe("काना", 3, mapOf('ख' to 'क')).contains("खाना"),
        )
        assertTrue(
            WordList.of(listOf("مَرْحَبًا" to 100), Script.ARABIC)
                .swipe("مرحبا", 3).contains("مَرْحَبًا"),
        )
        assertTrue(
            WordList.of(listOf("שָׁלוֹם" to 100), Script.HEBREW)
                .swipe("שלום", 3).contains("שָׁלוֹם"),
        )
        assertTrue(
            WordList.of(listOf("ที่นี่" to 100), Script.THAI)
                .swipe("ทน", 3).contains("ที่นี่"),
        )
        assertTrue(
            WordList.of(listOf("ខ្មែរ" to 100), Script.KHMER)
                .swipe("ខមរ", 3).contains("ខ្មែរ"),
        )
        assertTrue(
            WordList.of(listOf("မြန်မာ" to 100), Script.MYANMAR)
                .swipe("မနမ", 3).contains("မြန်မာ"),
        )
        assertTrue(
            WordList.of(listOf("བོད" to 100), Script.TIBETAN)
                .swipe("བད", 3).contains("བོད"),
        )
        assertTrue(
            WordList.of(listOf("සිංහල" to 100), Script.SINHALA)
                .swipe("සහල", 3).contains("සිංහල"),
        )
        assertTrue(
            WordList.of(listOf("தமிழ்" to 100), Script.TAMIL)
                .swipe("தமழ", 3).contains("தமிழ்"),
        )
        assertTrue(
            WordList.of(listOf("বাংলা" to 100), Script.BENGALI)
                .swipe("বল", 3).contains("বাংলা"),
        )
        assertTrue(
            WordList.of(listOf("ગુજરાતી" to 100), Script.GUJARATI)
                .swipe("ગજરત", 3).contains("ગુજરાતી"),
        )
        assertTrue(
            WordList.of(listOf("ਪੰਜਾਬੀ" to 100), Script.GURMUKHI)
                .swipe("ਪਜਬ", 3).contains("ਪੰਜਾਬੀ"),
        )
        assertTrue(
            WordList.of(listOf("తెలుగు" to 100), Script.TELUGU)
                .swipe("తలగ", 3).contains("తెలుగు"),
        )
        assertTrue(
            WordList.of(listOf("ಕನ್ನಡ" to 100), Script.KANNADA)
                .swipe("ಕನನಡ", 3).contains("ಕನ್ನಡ"),
        )
        assertTrue(
            WordList.of(listOf("മലയാളം" to 100), Script.MALAYALAM)
                .swipe("മലയള", 3).contains("മലയാളം"),
        )
        assertTrue(
            WordList.of(listOf("ଓଡ଼ିଆ" to 100), Script.ODIA)
                .swipe("ଓଡଆ", 3).contains("ଓଡ଼ିଆ"),
        )
        assertTrue(
            WordList.of(listOf("ລາວ" to 100), Script.LAO)
                .swipe("ລາວ", 3).contains("ລາວ"),
        )
        // Hangul is decomposed to the jamo the Dubeolsik board actually carries.
        assertTrue(
            WordList.of(listOf("한국어" to 100), Script.HANGUL)
                .swipe("ㅎㅏㄴㄱㅜㄱㅇㅓ", 3).contains("한국어"),
        )
        assertTrue(
            WordList.of(listOf("와" to 100), Script.HANGUL)
                .swipe("ㅇㅗㅏ", 3).contains("와"),
        )
        // Kana readings are indexed separately; voicing and small kana fold onto base keys.
        assertTrue(
            WordList.of(
                listOf("学校" to 100),
                Script.KANA,
                mapOf("学校" to "がっこう"),
            ).swipe("かっこう", 3).contains("学校"),
        )
        // Ethiopic vowel orders fold to the base consonant, including ኛ -> ነ on this board.
        assertTrue(
            WordList.of(listOf("አማርኛ" to 100), Script.ETHIOPIC)
                .swipe("አመረነ", 3).contains("አማርኛ"),
        )
    }

    @Test fun personalLearningRemembersWordsAndPairs() {
        val personal = PersonalModel()
        personal.learn("hello", "say")
        personal.learn("hello", "say")
        personal.learn("world", "hello")
        assertEquals(2, personal.countOf("hello"))
        assertEquals(listOf("hello"), personal.nextWords("say", 3))
        assertEquals(listOf("world"), personal.nextWords("hello", 3))
        assertEquals(listOf("hello"), personal.completions("hel", 3))
        assertEquals(listOf("world"), personal.completions("wor", 3))

        val restored = PersonalModel(personal.saveWords(), personal.saveBigrams())
        assertEquals(2, restored.countOf("hello"))
        assertEquals(listOf("world"), restored.nextWords("hello", 3))
    }

    @Test fun userWordsArePinnedAndSurvivePruning() {
        val personal = PersonalModel(wordLimit = 2)
        personal.addUserWord("ridvan")
        repeat(5) { personal.learn("typing$it", null) }
        assertTrue(personal.userWords().contains("ridvan"))
        assertTrue(personal.countOf("ridvan") > 0)
    }

    @Test fun resetForgetsLearnedWordsButKeepsPersonalDictionary() {
        val personal = PersonalModel()
        personal.addUserWord("ridvan")
        personal.learn("hello", "say")
        personal.learn("hello", "ridvan")
        personal.resetLearned()
        assertEquals(0, personal.countOf("hello"))
        assertEquals(listOf("ridvan"), personal.userWords())
        assertTrue(personal.nextWords("say", 3).isEmpty())
        assertEquals(1000, personal.countOf("ridvan"))
    }

    @Test fun doubleSpaceOnlyAfterAWord() {
        assertTrue(SmartEdit.singleSpacePeriod("hello "))
        assertTrue(SmartEdit.singleSpacePeriod("ok "))
        assertFalse(SmartEdit.singleSpacePeriod("hello, "))
        assertFalse(SmartEdit.singleSpacePeriod("hello  "))
        assertFalse(SmartEdit.singleSpacePeriod(" "))

        assertTrue(SmartEdit.doubleSpacePeriod("hello  "))
        assertTrue(SmartEdit.doubleSpacePeriod("ok  "))
        assertFalse(SmartEdit.doubleSpacePeriod("hello,  "))
        assertFalse(SmartEdit.doubleSpacePeriod("hello "))
        assertFalse(SmartEdit.doubleSpacePeriod("  "))
    }

    @Test fun suggestionCaseFollowsTypedCase() {
        val english = Locale.ENGLISH
        val turkish = Locale.forLanguageTag("tr")
        assertEquals("hello", applyCase("hel", "hello", english))
        assertEquals("Hello", applyCase("Hel", "hello", english))
        assertEquals("HELLO", applyCase("HEL", "hello", english))
        assertEquals("İstanbul", applyCase("İst", "istanbul", turkish))
        assertEquals("istanbul", normalizeWord("İSTANBUL", turkish))
    }
}

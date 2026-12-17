// Copyright (c) 2026 Rıdvan. MIT License.
package com.runeboard.keyboard

import com.runeboard.keyboard.core.*
import com.runeboard.keyboard.engine.Swipe
import com.runeboard.keyboard.engine.WordContext
import com.runeboard.keyboard.engine.normalizeWord
import java.util.Locale
import org.junit.Assert.*
import org.junit.Test

class CoreTest {
    @Test fun shiftAppliesToOneLetter() {
        val s = ShiftState()
        s.tap(1000)
        assertEquals(Shift.ONCE, s.value)
        s.consume()
        assertEquals(Shift.OFF, s.value)
    }

    @Test fun doubleTapLocksAndThirdTapUnlocks() {
        val s = ShiftState()
        s.tap(1000); s.tap(1100)
        assertEquals(Shift.LOCKED, s.value)
        s.consume(); s.auto(false)
        assertEquals(Shift.LOCKED, s.value)
        s.tap(5000)
        assertEquals(Shift.OFF, s.value)
    }

    @Test fun doubleTapFromAutoShiftLocks() {
        val s = ShiftState()
        s.auto(true)
        s.tap(1000); s.tap(1100)
        assertEquals(Shift.LOCKED, s.value)
    }

    @Test fun slowSecondTapTurnsShiftOff() {
        val s = ShiftState()
        s.tap(1000); s.tap(2000)
        assertEquals(Shift.OFF, s.value)
    }

    @Test fun lettersPageHasWholeAlphabetAndRequiredKeys() {
        for (kind in FieldKind.values()) {
            val keys = Layouts.rows(Page.LETTERS, kind).flatten()
            val letters = keys.filter { it.code == Code.TEXT && it.label[0].isLetter() }.map { it.label }
            assertEquals(26, letters.toSet().size)
            val needed = listOf(Code.SHIFT, Code.BACKSPACE, Code.TO_NUMBERS, Code.SPACE, Code.ENTER,
                Code.EMOJI)
            assertTrue(keys.map { it.code }.containsAll(needed))
        }
    }

    @Test fun turkishLettersAreReachable() {
        assertEquals(83, Languages.all.size)
        assertTrue(Languages.of("tr").hold.values.containsAll(listOf("ç", "ğ", "ı", "ö", "ş", "ü")))
        assertTrue(Languages.of("de").hold.values.contains("ß"))
        assertTrue(Languages.of("es").hold.values.contains("ñ"))
        assertEquals("Türkçe", Languages.of("tr").native)
    }

    @Test fun languageTableIsConsistent() {
        assertEquals(83, Languages.all.map { it.code }.toSet().size)
        assertEquals(83, Languages.all.count { it.dictionary })
        assertEquals(0, Languages.all.count { !it.dictionary })
        for (language in Languages.all) {
            assertTrue(language.label, language.defaultLayout in language.layouts)
            assertEquals(language.label, 10, language.digits.length)
            assertTrue(language.label, language.period.isNotEmpty())
            assertTrue(language.label, language.comma.isNotEmpty())
            // Glide typing is available in every language, backed by its own dictionary.
            assertTrue(language.label, language.glide)
        }
        // The generated boards cover every arrangement the settings can offer.
        for (layout in KeyboardLayout.entries) {
            assertTrue("Missing board for ${layout.name}", Layouts.letterRowCount(layout) >= 4)
        }
    }

    @Test fun eachLanguageDefaultsToItsNativeBoard() {
        assertEquals(KeyboardLayout.TURKISH_Q, Languages.of("tr").defaultLayout)
        assertEquals(KeyboardLayout.F, Languages.of("tr").layouts[1])
        assertEquals(KeyboardLayout.AZERTY, Languages.of("fr").defaultLayout)
        assertEquals(KeyboardLayout.QWERTZ, Languages.of("de").defaultLayout)
        assertEquals(KeyboardLayout.QWERTZ, Languages.of("cs").defaultLayout)
        assertEquals(KeyboardLayout.QWERTZ, Languages.of("hu").defaultLayout)
        assertEquals(KeyboardLayout.ARABIC, Languages.of("ar").defaultLayout)
        assertEquals(KeyboardLayout.PERSIAN, Languages.of("fa").defaultLayout)
        assertEquals(KeyboardLayout.URDU, Languages.of("ur").defaultLayout)
        assertEquals(KeyboardLayout.RUSSIAN, Languages.of("ru").defaultLayout)
        assertEquals(KeyboardLayout.UKRAINIAN, Languages.of("uk").defaultLayout)
        assertEquals(KeyboardLayout.GREEK, Languages.of("el").defaultLayout)
        assertEquals(KeyboardLayout.HEBREW, Languages.of("he").defaultLayout)
        assertEquals(KeyboardLayout.HINDI, Languages.of("hi").defaultLayout)
        assertEquals(KeyboardLayout.BENGALI, Languages.of("bn").defaultLayout)
        assertEquals(KeyboardLayout.TAMIL, Languages.of("ta").defaultLayout)
        assertEquals(KeyboardLayout.THAI, Languages.of("th").defaultLayout)
        assertEquals(KeyboardLayout.HANGUL, Languages.of("ko").defaultLayout)
        assertEquals(KeyboardLayout.JAPANESE, Languages.of("ja").defaultLayout)
        assertEquals(KeyboardLayout.PINYIN, Languages.of("zh_cn").defaultLayout)
        assertTrue(Languages.of("ar").rtl)
        assertTrue(Languages.of("fa").rtl)
        assertTrue(Languages.of("ur").rtl)
        assertTrue(Languages.of("he").rtl)
        assertTrue(Languages.of("ckb").rtl)
        assertTrue(Languages.of("sd").rtl)
        assertFalse(Languages.of("ru").rtl)
        assertFalse(Languages.of("hi").rtl)
    }

    @Test fun systemLocalePicksABundledLanguage() {
        assertEquals("tr", Languages.system(Locale.forLanguageTag("tr-TR")).code)
        assertEquals("fr", Languages.system(Locale.forLanguageTag("fr-CA")).code)
        assertEquals("no", Languages.system(Locale.forLanguageTag("nb-NO")).code)
        assertEquals("no", Languages.system(Locale.forLanguageTag("nn-NO")).code)
        assertEquals("pt_br", Languages.system(Locale.forLanguageTag("pt-BR")).code)
        assertEquals("pt", Languages.system(Locale.forLanguageTag("pt-PT")).code)
        assertEquals("zh_tw", Languages.system(Locale.forLanguageTag("zh-TW")).code)
        assertEquals("zh_cn", Languages.system(Locale.forLanguageTag("zh-CN")).code)
        assertEquals("ja", Languages.system(Locale.forLanguageTag("ja-JP")).code)
        assertEquals("ko", Languages.system(Locale.forLanguageTag("ko-KR")).code)
        assertEquals("hi", Languages.system(Locale.forLanguageTag("hi-IN")).code)
        // A language we do not ship still gets a usable keyboard.
        assertEquals("en", Languages.system(Locale.forLanguageTag("xx-YY")).code)
    }

    @Test fun everyLayoutHasDistinctLetterKeys() {
        for (layout in KeyboardLayout.entries) {
            val letters = Layouts.rows(Page.LETTERS, layout = layout).flatten()
                .filter { it.code == Code.TEXT && it.label.any { c -> c.isLetter() } }
                .map { it.label }
            assertTrue(layout.label, letters.isNotEmpty())
            assertEquals(layout.label, letters.size, letters.toSet().size)
        }
        // Spot-check the boards whose alphabet is easiest to count.
        assertEquals(26, Layouts.rows(Page.LETTERS, layout = KeyboardLayout.QWERTY)
            .flatten().count { it.code == Code.TEXT && it.label[0].isLetter() })
        assertEquals(31, Layouts.rows(Page.LETTERS, layout = KeyboardLayout.F)
            .flatten().count { it.code == Code.TEXT && it.label[0].isLetter() })
    }

    @Test fun nativeBoardsExposeTheAlphabetTheyNeed() {
        val arabic = Layouts.rows(Page.LETTERS, layout = KeyboardLayout.ARABIC, language = Languages.of("ar"))
            .flatten().map { it.label }
        assertTrue(arabic.containsAll(listOf("ض", "ص", "ث", "ق", "ف", "غ", "ع", "ه", "خ", "ح", "ج", "د")))
        assertTrue(arabic.contains("لا"))

        val urdu = Layouts.rows(Page.LETTERS, layout = KeyboardLayout.URDU, language = Languages.of("ur"))
        assertEquals(5, urdu.size)
        val letters = urdu.flatten().filter { it.code == Code.TEXT }.map { it.label }
        assertTrue(letters.containsAll(listOf("ا", "ب", "پ", "ت", "ٹ", "ث", "ج", "چ", "ح", "خ", "د", "ڈ",
            "ذ", "ر", "ڑ", "ز", "ژ", "س", "ش", "ص", "ض", "ط", "ظ", "ع", "غ", "ف", "ق", "ک", "گ", "ل",
            "م", "ن", "ں", "و", "ہ", "ھ", "ء", "ی", "ے")))
    }

    @Test fun rtlBoardsMirrorTheirRowsButKeepReadingOrder() {
        // The first letter of the row sits on the right, so the visual row is reversed.
        val arabicTop = Layouts.rows(Page.LETTERS, layout = KeyboardLayout.ARABIC, language = Languages.of("ar"))
            .first().filter { it.code == Code.TEXT }.map { it.label }
        assertEquals("د", arabicTop.first())
        assertEquals("ض", arabicTop.last())
        // A finger moving through the word in reading order still spells it forwards.
        assertEquals(0, Swipe.cost("مرحبا", "مرحبا"))
        assertEquals(Swipe.fold('أ'), Swipe.fold('ا'))
        assertEquals(Swipe.fold('ی'), Swipe.fold('ي'))
    }

    @Test fun azertyAndTurkishFUseTheirOwnRows() {
        val azerty = Layouts.rows(Page.LETTERS, layout = KeyboardLayout.AZERTY).flatten()
            .filter { it.code == Code.TEXT && it.label[0].isLetter() }.map { it.label }.joinToString("")
        assertTrue(azerty.startsWith("azertyuiop"))
        assertTrue(azerty.contains("qsdfghjklm"))
        assertTrue(azerty.contains("wxcvbn"))

        val f = Layouts.rows(Page.LETTERS, layout = KeyboardLayout.F).flatten()
            .filter { it.code == Code.TEXT && it.label[0].isLetter() }.map { it.label }.joinToString("")
        assertEquals("fgğıodrnhpquieaütkmlyşxjövcçzsb", f)
    }

    @Test fun numberRowIsOnTopOfLetters() {
        val rows = Layouts.rows(Page.LETTERS, numberRow = true)
        assertEquals(5, rows.size)
        assertEquals("1234567890", rows[0].joinToString("") { it.label })
    }

    @Test fun numberAndSymbolPagesUseLanguagePunctuation() {
        val arabic = Layouts.rows(Page.NUMBERS, language = Languages.of("ar"))
            .flatten().map { it.label }
        assertTrue(arabic.contains("،"))
        assertTrue(arabic.contains("."))

        val hindi = Layouts.rows(Page.SYMBOLS, language = Languages.of("hi"))
            .flatten().map { it.label }
        assertTrue(hindi.contains("।"))
    }

    @Test fun asciiGroupsHaveNoDuplicates() {
        for (g in EmojiData.asciiGroups) assertEquals(g.name, g.items.size, g.items.toSet().size)
    }

    @Test fun blurSpreadsColourAndKeepsFlatAreas() {
        val flat = IntArray(9) { -1 }
        assertTrue(Blur.box(flat, 3, 3, 1).all { it == -1 })
        val black = 0xFF000000.toInt()
        val dot = IntArray(9) { if (it == 4) -1 else black }
        val out = Blur.box(dot, 3, 3, 1, passes = 1)
        assertTrue(out[0] != black && out[4] != -1)
    }

    @Test fun clipHistoryKeepsNewestFirstAndStaysCleared() {
        val h = ClipHistory(limit = 2)
        h.add("a"); h.add("b"); h.add("a")
        assertEquals(listOf("a", "b"), h.items)
        h.add("c")
        assertEquals(listOf("c", "a"), h.items)
        h.clear("c"); h.add("c")
        assertTrue(h.items.isEmpty())
    }

    @Test fun emojiListHasFlagsAndSkinTones() {
        assertEquals(9, EmojiData.categories.size)
        val all = EmojiData.categories.flatMap { it.items }
        assertTrue(all.size > 1800)
        assertTrue("\uD83C\uDDF9\uD83C\uDDF7" in all)
        val wave = "\uD83D\uDC4B"
        assertTrue("$wave~" in all)
        assertEquals(wave, EmojiData.withTone("$wave~", 0))
        assertEquals(wave + EmojiData.tones[2], EmojiData.withTone("$wave~", 3))
        assertEquals("\u261D\uFE0F", EmojiData.withTone("\u261D^", 0))
    }

    @Test fun emojiUsageListsMostUsedThenNewest() {
        val u = EmojiUsage(limit = 3)
        u.record("a"); u.record("b"); u.record("b"); u.record("c")
        assertEquals(listOf("b", "c", "a"), u.items)
        u.record("d")
        assertEquals(listOf("b", "d", "c"), u.items)
        assertEquals(u.items, EmojiUsage(u.save()).items)
    }

    @Test fun textKeysAreShortPrintableLabels() {
        for (layout in KeyboardLayout.entries) {
            for (page in Page.values()) {
                for (key in Layouts.rows(page, layout = layout).flatten()) {
                    if (key.code != Code.TEXT) continue
                    assertTrue("${layout.name}: empty text key", key.label.isNotEmpty())
                    assertTrue("${layout.name}: key too long", key.label.length <= 8)
                    assertFalse("${layout.name}: whitespace in key", key.label.any { it.isWhitespace() })
                }
            }
        }
    }

    @Test fun hangulComposesDubeolsikJamo() {
        assertEquals("가", Hangul.compose("ㄱㅏ"))
        assertEquals("간", Hangul.compose("ㄱㅏㄴ"))
        assertEquals("가나", Hangul.compose("ㄱㅏㄴㅏ"))
        assertEquals("한글", Hangul.compose("ㅎㅏㄴㄱㅡㄹ"))
        assertEquals("안녕", Hangul.compose("ㅇㅏㄴㄴㅕㅇ"))
        assertEquals("닭", Hangul.compose("ㄷㅏㄹㄱ"))
        assertEquals("달가", Hangul.compose("ㄷㅏㄹㄱㅏ"))
        assertEquals("값", Hangul.compose("ㄱㅏㅂㅅ"))
    }

    @Test fun kanaCombinesSoundMarks() {
        assertEquals('が', Kana.combine('か', '゛'))
        assertEquals('ぱ', Kana.combine('は', '゜'))
        assertEquals('ヴ', Kana.combine('ウ', '゛'))
        assertEquals('ば', Kana.combine('は', '゛'))
        assertNull(Kana.combine('あ', '゛'))
    }

    @Test fun combiningMarksStayInsideTheCurrentWord() {
        assertEquals("कि", normalizeWord("कि", Locale.forLanguageTag("hi")))
        assertEquals("कि", WordContext.currentWord("नमस्ते कि"))
        assertEquals("தமிழ்", normalizeWord("தமிழ்", Locale.forLanguageTag("ta")))
        assertEquals("தமிழ்", WordContext.currentWord("தமிழ்"))
        assertEquals("", WordContext.currentWord("தமிழ் "))
    }

    @Test fun everyPageCanBeLeftAndCanDelete() {
        for (page in Page.values()) {
            val codes = Layouts.rows(page).flatten().map { it.code }
            assertTrue(Code.BACKSPACE in codes)
            assertTrue(Code.ENTER in codes)
        }
        assertTrue(Layouts.rows(Page.NUMPAD).flatten().any { it.code == Code.TO_LETTERS })
    }

    @Test fun requiredEmoticonsArePresentAndEmojiAreUnique() {
        val required = listOf(":)", ":D", ";)", ":(", "¯\\_(ツ)_/¯", "(╯°□°）╯︵ ┻━┻", "(¬_¬)", "(づ｡◕‿‿◕｡)づ")
        assertTrue(EmojiData.ascii.containsAll(required))
        for (c in EmojiData.categories) {
            assertEquals(c.name, c.items.size, c.items.toSet().size)
        }
    }
}

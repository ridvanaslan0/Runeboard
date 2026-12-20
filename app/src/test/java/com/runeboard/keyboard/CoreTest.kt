// Copyright (c) 2026 Rıdvan. MIT License.
package com.runeboard.keyboard

import com.runeboard.keyboard.core.*
import com.runeboard.keyboard.engine.Swipe
import com.runeboard.keyboard.engine.WordContext
import com.runeboard.keyboard.engine.normalizeWord
import java.io.File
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
        assertEquals(KeyboardLayout.QWERTY, Languages.of("tr").layouts[1])
        assertEquals(KeyboardLayout.F, Languages.of("tr").layouts[2])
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

    @Test fun toolbarLayoutKeepsSettingsLastAndRoundTrips() {
        assertEquals(ToolbarLayout.all, ToolbarLayout.decode(""))
        val saved = ToolbarLayout.encode(listOf("emoji", "voice", "emoji"))
        assertEquals("emoji,voice,settings", saved)
        assertEquals(listOf("emoji", "voice", "settings"), ToolbarLayout.decode(saved))
        // Unknown names are ignored and Settings is forced to the end.
        assertEquals(listOf("clipboard", "settings"), ToolbarLayout.decode("settings,clipboard,bogus"))
        assertEquals("settings", ToolbarLayout.encode(emptyList()))
        assertEquals(listOf("settings"), ToolbarLayout.decode("settings"))
    }

    @Test fun editHistoryUndoesAndRedoesTypedRuns() {
        val h = EditHistory()
        h.record("", "a"); h.record("", "b")
        assertEquals("ab", h.takeUndo()!!.inserted)
        assertEquals(TextEdit("", "ab"), h.takeRedo())
        assertTrue(!h.canRedo)
        h.record("x", "y")
        assertEquals(TextEdit("x", "y"), h.takeUndo())
        assertEquals(TextEdit("", "ab"), h.takeUndo())
        h.record("c", "d")
        assertEquals(TextEdit("c", "d"), h.takeUndo())
        assertTrue(!h.canRedo.not())
        assertEquals(TextEdit("c", "d"), h.takeRedo())
        h.clear()
        assertTrue(!h.canUndo && !h.canRedo)
    }

    @Test fun clipPinSurvivesClearAndStaysOnTop() {
        val h = ClipHistory(limit = 2)
        h.add("a"); h.add("b"); h.togglePin("a")
        assertEquals(listOf("a", "b"), h.items)
        h.clear("b")
        assertEquals(listOf("a"), h.items)
        // "b" was just cleared, so the same clipboard text is not readded.
        h.add("b"); h.add("c")
        assertEquals(listOf("a", "c"), h.items)
        h.togglePin("a")
        assertTrue(!h.isPinned("a") && !h.isPinned("c"))
        assertEquals(listOf("a", "c"), h.items)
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

    @Test fun textSearchFoldsCaseDiacriticsAndTurkishLetters() {
        assertEquals("kirmizi ask", TextSearch.fold("Kırmızı AŞK"))
        assertEquals("tesekkurler", TextSearch.fold("Teşekkürler"))
        assertEquals(listOf("kalp", "goz"), TextSearch.tokens("Kalp, göz!"))
        assertEquals("istanbul", TextSearch.fold("İstanbul"))
        assertEquals("strasse", TextSearch.fold("Straße"))
    }

    @Test fun emojiSearchKeyNormalizesVariationSelectorsAndTones() {
        assertEquals("\uD83D\uDC4B", EmojiData.searchKey("\uD83D\uDC4B~"))
        assertEquals("\u261D", EmojiData.searchKey("\u261D^"))
        assertEquals("\u2764", EmojiData.searchKey("\u2764\uFE0F"))
        assertEquals("\uD83D\uDC4D", EmojiData.searchKey("\uD83D\uDC4D\uD83C\uDFFD"))
    }

    @Test fun emojiSearchRanksExactThenPrefixAndKeepsOrderOnTies() {
        val items = listOf("\uD83D\uDC93", "\u2764\uFE0F", "\uD83D\uDE00")
        val keywords = mapOf(
            EmojiData.searchKey("\uD83D\uDC93") to listOf("heartbeat"),
            EmojiData.searchKey("\u2764\uFE0F") to listOf("heart", "love"),
            EmojiData.searchKey("\uD83D\uDE00") to listOf("grin", "smile", "love"),
        )
        assertEquals(listOf("\u2764\uFE0F", "\uD83D\uDC93"), EmojiSearch.filter(items, keywords, "heart"))
        assertEquals(listOf("\u2764\uFE0F", "\uD83D\uDE00"), EmojiSearch.filter(items, keywords, "love"))
        assertEquals(items, EmojiSearch.filter(items, keywords, "  "))
        assertTrue(EmojiSearch.filter(items, keywords, "rocket").isEmpty())
    }

    @Test fun mediaSearchCombinesDirectTagsWithLocalizedEmojiNames() {
        val gif = MediaItem("heart_beat", "gifs/heart_beat.gif", "image/gif", "pulsing heart", "heart love pulse", "\u2764\uFE0F")
        val sticker = MediaItem("cat", "stickers/cat.png", "image/png", "cat face", "cat kitten", "\uD83D\uDC31")
        val keywords = mapOf(
            EmojiData.searchKey("\u2764\uFE0F") to listOf("kalp", "sevgi"),
            EmojiData.searchKey("\uD83D\uDC31") to listOf("kedi"),
        )
        val all = listOf(gif, sticker)
        assertEquals(listOf(gif), MediaSearch.filter(all, "kalp", keywords))
        assertEquals(listOf(gif), MediaSearch.filter(all, "pulse", keywords))
        assertEquals(listOf(sticker), MediaSearch.filter(all, "KEDİ", keywords))
        assertTrue(MediaSearch.filter(all, "roket", keywords).isEmpty())
    }

    @Test fun clipboardSearchFiltersEveryTokenIgnoringCaseAndMarks() {
        val clips = listOf("Hello World", "Merhaba dünya", "İstanbul plan", "second hello")
        assertEquals(listOf("Hello World", "second hello"), TextSearch.filterTexts(clips, "HELLO"))
        assertEquals(listOf("Merhaba dünya"), TextSearch.filterTexts(clips, "DUNYA"))
        assertEquals(listOf("İstanbul plan"), TextSearch.filterTexts(clips, "istanbul"))
        assertEquals(listOf("second hello"), TextSearch.filterTexts(clips, "hello sec"))
        assertTrue(TextSearch.filterTexts(clips, "hello yok").isEmpty())
    }

    private fun assetsDir(name: String): File {
        var dir: File? = File("").absoluteFile
        while (dir != null) {
            for (candidate in listOf(File(dir, "app/src/main/assets/$name"), File(dir, "src/main/assets/$name"))) {
                if (candidate.isDirectory) return candidate
            }
            dir = dir.parentFile
        }
        throw AssertionError("Could not locate assets/$name")
    }

    @Test fun everyLanguageShipsAnEmojiKeywordFileInEmojiOrder() {
        val dir = assetsDir("emoji_search")
        val expected = EmojiData.allItems.size
        for (language in Languages.all) {
            val file = File(dir, "${language.code}.txt")
            assertTrue("missing keyword file for ${language.code}", file.isFile)
            val lines = file.readLines(Charsets.UTF_8)
            assertEquals("line count for ${language.code}", expected, lines.size)
        }
        val english = File(dir, "en.txt").readLines(Charsets.UTF_8)
        val turkish = File(dir, "tr.txt").readLines(Charsets.UTF_8)
        assertTrue(english.any { it.contains("heart") })
        assertTrue(turkish.any { it.contains("kalp") })
        // A language CLDR has no bundle for falls back to the English keywords.
        assertEquals(english, File(dir, "eo.txt").readLines(Charsets.UTF_8))
    }

    @Test fun everyCataloguedGifAndStickerFileIsBundled() {
        val assets = assetsDir("gifs").parentFile!!
        assertEquals(18, GifData.all.size)
        assertEquals(24, StickerData.all.size)
        assertEquals("image/gif", GifData.all.first().mime)
        assertEquals("image/png", StickerData.all.first().mime)
        for (item in GifData.all + StickerData.all) {
            assertTrue("missing ${item.asset}", File(assets, item.asset).isFile)
        }
    }
}

// Copyright (c) 2026 Rıdvan. MIT License.
package com.liquidpill.keyboard

import com.liquidpill.keyboard.core.*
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
        assertTrue(Layouts.turkishHold.values.containsAll(listOf("ç", "ğ", "ı", "ö", "ş", "ü")))
    }

    @Test fun numberRowIsOnTopOfLetters() {
        val rows = Layouts.rows(Page.LETTERS, numberRow = true)
        assertEquals(5, rows.size)
        assertEquals("1234567890", rows[0].joinToString("") { it.label })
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

    @Test fun everyTextKeyIsOneCharacter() {
        for (page in Page.values()) for (key in Layouts.rows(page).flatten()) {
            if (key.code == Code.TEXT) assertEquals(1, key.label.length)
        }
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

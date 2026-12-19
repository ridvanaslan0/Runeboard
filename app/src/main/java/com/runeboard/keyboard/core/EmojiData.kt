// Copyright (c) 2026 Rıdvan. MIT License.
package com.runeboard.keyboard.core

data class EmojiCategory(val icon: String, val name: String, val items: List<String>)

data class AsciiGroup(val name: String, val items: List<String>)

object EmojiData {
    /** Skin tone modifiers, light to dark. */
    val tones = listOf("\uD83C\uDFFB", "\uD83C\uDFFC", "\uD83C\uDFFD", "\uD83C\uDFFE", "\uD83C\uDFFF")

    /**
     * All emoji, from src/main/resources/emoji.txt. In an item, '~' and '^' mark where a
     * skin tone goes; without a tone '^' becomes the emoji-style selector.
     */
    val categories: List<EmojiCategory> by lazy {
        val stream = checkNotNull(EmojiData::class.java.getResourceAsStream("/emoji.txt"))
        stream.bufferedReader(Charsets.UTF_8).use { it.readLines() }.chunked(2).map { (head, items) ->
            val (icon, name) = head.removePrefix("#").split(" ", limit = 2)
            EmojiCategory(icon, name, items.split(" "))
        }
    }

    /** Every token in list order; emoji_search/<language>.txt uses the same order. */
    val allItems: List<String> by lazy { categories.flatMap { it.items } }

    fun hasTones(item: String) = item.any { it == '~' || it == '^' }

    /** [tone] 0 is the default yellow, 1..5 index [tones]. */
    fun withTone(item: String, tone: Int): String =
        if (tone in 1..tones.size) item.replace("~", tones[tone - 1]).replace("^", tones[tone - 1])
        else item.replace("~", "").replace("^", "\uFE0F")

    /**
     * The lookup key used by the bundled CLDR keyword files: the default presentation
     * without variation selectors, skin-tone modifiers or placeholder marks.
     */
    fun searchKey(item: String): String = buildString {
        val plain = withTone(item, 0)
        var i = 0
        while (i < plain.length) {
            val cp = plain.codePointAt(i)
            i += Character.charCount(cp)
            val tone = cp in 0x1F3FB..0x1F3FF
            if (cp != 0xFE0F && cp != 0x0000 && !tone && cp != '~'.code && cp != '^'.code) {
                appendCodePoint(cp)
            }
        }
    }

    val asciiGroups = listOf(
        AsciiGroup("Klasik", listOf(":)", ":-)", ":D", ":-D", "XD", ";)", ";-)", ":(", ":-(", ":'(", ":P", ";P", ":O", ":/", ":\\", ":|", ":*", ":3", ">:(", ">:)", "B)", "8)", "<3", "</3", "^_^", "^^", "-_-", "o_O", "O_o", ">_<", "T_T", "=)", "=D", ":')", "D:", "O:)")),
        AsciiGroup("Mutlu", listOf("(＾▽＾)", "(•‿•)", "(◕‿◕)", "(｡◕‿◕｡)", "(^o^)", "\\(^o^)/", "ヽ(・∀・)ﾉ", "(≧▽≦)", "(*^▽^*)", "(⌒‿⌒)", "(ᵔᴥᵔ)", "(¬‿¬)", "( ͡° ͜ʖ ͡°)", "(☞ﾟヮﾟ)☞", "☜(ﾟヮﾟ☜)", "٩(◕‿◕｡)۶", "(ﾉ◕ヮ◕)ﾉ*:･ﾟ✧", "(•̀ᴗ•́)و", "(⌐■_■)", "(•_•)")),
        AsciiGroup("Sevgi", listOf("(♥‿♥)", "(｡♥‿♥｡)", "(づ｡◕‿‿◕｡)づ", "(っ◔◡◔)っ ♥", "(◍•ᴗ•◍)❤", "( ˘ ³˘)♥", "(づ￣ ³￣)づ", "(*≧ω≦*)", "(/ω＼)", "(⁄ ⁄•⁄ω⁄•⁄ ⁄)", "(｡･ω･｡)ﾉ♡", "♡＾▽＾♡")),
        AsciiGroup("Üzgün", listOf("(╥﹏╥)", "(ಥ_ಥ)", "(ಥ﹏ಥ)", "(T▽T)", "(︶︹︺)", "(´；ω；`)", "(っ˘̩╭╮˘̩)っ", "(｡•́︿•̀｡)", "(◞‸◟)", "(x_x)", "(－‸ლ)", "orz")),
        AsciiGroup("Kızgın", listOf("(╯°□°）╯︵ ┻━┻", "┻━┻ ︵ヽ(`Д´)ﾉ︵ ┻━┻", "┬─┬ ノ( ゜-゜ノ)", "(ಠ_ಠ)", "ಠ_ಠ", "(¬_¬)", "(╬ಠ益ಠ)", "(ง'̀-'́)ง", "(｀皿´)", "ლ(ಠ益ಠლ)", "(눈_눈)", "(>_<)")),
        AsciiGroup("Şaşkın", listOf("(⊙_⊙)", "(O_O;)", "(°ロ°)", "Σ(°△°|||)", "(・_・;)", "(⊙﹏⊙)", "(@_@)", "(゜-゜)", "w(°o°)w", "(・・ ) ?")),
        AsciiGroup("Omuz", listOf("¯\\_(ツ)_/¯", "¯\\(°_o)/¯", "┐(´～`)┌", "╮(╯▽╰)╭", "ヽ(ー_ー)ノ", "(￣ヘ￣)", "乁( •_• )ㄏ", "(－_－) zzZ")),
        AsciiGroup("Hayvan", listOf("ʕ•ᴥ•ʔ", "ʕ ꈍᴥꈍʔ", "(=^･ω･^=)", "(=①ω①=)", "ฅ^•ﻌ•^ฅ", "(・⊝・)", "(•ө•)♡", ">°)))彡", "<コ:彡", "∪･ω･∪", "(ᵔᴥᵔ)ﾉ", "/ᐠ｡ꞈ｡ᐟ\\")),
    )

    val ascii = asciiGroups.flatMap { it.items }.distinct()
}

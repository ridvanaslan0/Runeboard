// Copyright (c) 2026 Rıdvan. MIT License.
package com.runeboard.keyboard

import com.runeboard.keyboard.core.GiphyApi
import com.runeboard.keyboard.core.GiphyItem
import com.runeboard.keyboard.core.GiphyKind
import com.runeboard.keyboard.core.Languages
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GiphyTest {

    private val allowedLangs = setOf(
        "en", "es", "pt", "id", "fr", "ar", "tr", "th", "vi", "de", "it", "ja",
        "zh-CN", "zh-TW", "ru", "ko", "pl", "nl", "ro", "hu", "sv", "cs", "hi",
        "bn", "da", "fa", "tl", "fi", "he", "ms", "no", "uk",
    )

    @Test fun languageMappingUsesSupportedGiphyCodes() {
        assertEquals("tr", GiphyApi.langFor("tr"))
        assertEquals("en", GiphyApi.langFor("en"))
        assertEquals("zh-CN", GiphyApi.langFor("zh_cn"))
        assertEquals("zh-TW", GiphyApi.langFor("zh_tw"))
        assertEquals("pt", GiphyApi.langFor("pt_br"))
        assertEquals("pt", GiphyApi.langFor("pt"))
        assertEquals("tl", GiphyApi.langFor("tl"))
        assertEquals("he", GiphyApi.langFor("he"))
        assertEquals("zh-CN", GiphyApi.langFor("zh-CN"))
        assertEquals("zh-TW", GiphyApi.langFor("zh-tw"))
    }

    @Test fun unsupportedLanguagesFallBackToEnglish() {
        for (code in listOf("am", "as", "bo", "ckb", "eo", "hy", "ka", "km", "my", "sw", "ug", "", "  ", null)) {
            assertEquals("en", GiphyApi.langFor(code))
        }
    }

    @Test fun everyKeyboardLanguageMapsToAllowedGiphyLanguage() {
        val mapped = Languages.all.map { it.code to GiphyApi.langFor(it.code) }
        assertTrue(mapped.size >= 83)
        for ((code, lang) in mapped) {
            assertTrue("$code mapped to $lang", lang in allowedLangs)
        }
        // Turkish and Chinese keep their language; unsupported ones use English.
        assertEquals("tr", GiphyApi.langFor(Languages.all.first { it.code == "tr" }.code))
        assertEquals("zh-CN", GiphyApi.langFor(Languages.all.first { it.code == "zh_cn" }.code))
        assertEquals("en", GiphyApi.langFor(Languages.all.first { it.code == "am" }.code))
    }

    @Test fun trendingUrlsTargetGifsAndStickers() {
        val gif = GiphyApi.trendingUrl("KEY123", GiphyKind.GIF, "tr")
        assertEquals(
            "https://api.giphy.com/v1/gifs/trending?api_key=KEY123&limit=24&offset=0&rating=pg&lang=tr",
            gif,
        )
        val sticker = GiphyApi.trendingUrl("KEY123", GiphyKind.STICKER, "zh_tw", limit = 12, offset = 24)
        assertEquals(
            "https://api.giphy.com/v1/stickers/trending?api_key=KEY123&limit=12&offset=24&rating=pg&lang=zh-TW",
            sticker,
        )
        assertFalse(gif.contains("&q="))
    }

    @Test fun searchUrlKeepsQueryTextAndEncodesIt() {
        val url = GiphyApi.searchUrl("K&Y", GiphyKind.GIF, "  cat dog  ", "tr")
        assertTrue(url.startsWith("https://api.giphy.com/v1/gifs/search?"))
        assertTrue(url.contains("api_key=K%26Y"))
        assertTrue(url.contains("&q=cat%20dog&"))
        assertTrue(url.contains("&limit=24&offset=0&rating=pg&lang=tr"))
        val sticker = GiphyApi.searchUrl("key", GiphyKind.STICKER, "a+b & ü?", "de")
        assertTrue(sticker.startsWith("https://api.giphy.com/v1/stickers/search?"))
        assertTrue(sticker.contains("&q=a%2Bb%20%26%20%C3%BC%3F&"))
        assertTrue(sticker.contains("&lang=de"))
    }

    @Test fun blankSearchFallsBackToTrending() {
        assertEquals(
            GiphyApi.trendingUrl("key", GiphyKind.GIF, "fr"),
            GiphyApi.searchUrl("key", GiphyKind.GIF, "   ", "fr"),
        )
    }

    @Test fun proxyUrlsNeverCarryTheApiKey() {
        val trending = GiphyApi.proxyTrendingUrl(
            "https://runeboard-giphy.example.workers.dev/", GiphyKind.GIF, "tr",
        )
        assertEquals(
            "https://runeboard-giphy.example.workers.dev/gifs/trending?limit=24&offset=0&rating=pg&lang=tr",
            trending,
        )
        assertFalse(trending.contains("api_key"))
        val search = GiphyApi.proxySearchUrl(
            "https://runeboard-giphy.example.workers.dev", GiphyKind.STICKER, "cat dog", "zh_tw",
            limit = 12, offset = 24,
        )
        assertEquals(
            "https://runeboard-giphy.example.workers.dev/stickers/search?q=cat%20dog&limit=12&offset=24&rating=pg&lang=zh-TW",
            search,
        )
        assertFalse(search.contains("api_key"))
        assertEquals(
            trending,
            GiphyApi.proxySearchUrl("https://runeboard-giphy.example.workers.dev/", GiphyKind.GIF, "   ", "tr"),
        )
    }

    @Test fun queryIsCappedAtFiftyCodePoints() {
        val long = "a".repeat(70)
        assertEquals("a".repeat(50), GiphyApi.limitQuery(long))
        val withEmoji = "x".repeat(49) + "\uD83D\uDE00" + "tail"
        val limited = GiphyApi.limitQuery(withEmoji)
        assertEquals(50, limited.codePointCount(0, limited.length))
        assertTrue(limited.endsWith("\uD83D\uDE00"))
        val url = GiphyApi.searchUrl("key", GiphyKind.GIF, long, "en")
        assertTrue(url.contains("&q=${"a".repeat(50)}&"))
    }

    @Test fun parsesGifResultsAndPicksSendRenditionUnderCap() {
        val items = GiphyApi.parse(SAMPLE_GIFS, GiphyKind.GIF)
        assertNotNull(items)
        assertEquals(2, items!!.size)

        val first = items[0]
        assertEquals("abc123", first.id)
        assertEquals("Happy cat", first.title)
        assertEquals(GiphyKind.GIF, first.kind)
        assertEquals("https://media.giphy.com/media/abc123/100w.gif", first.preview.url)
        assertEquals(100, first.preview.width)
        assertEquals(60, first.preview.height)
        assertEquals("https://media.giphy.com/media/abc123/200w.gif", first.send.url)
        assertEquals(200, first.send.width)

        // fixed_width is 3 MB, so the smaller downsized_medium wins for sending.
        val second = items[1]
        assertEquals("def456", second.id)
        assertEquals("Big animation", second.title)
        assertEquals("https://media.giphy.com/media/def456/100w.gif", second.preview.url)
        assertEquals("https://media.giphy.com/media/def456/480w.gif", second.send.url)
        assertEquals(480, second.send.width)
    }

    @Test fun parseFallsBackToAltTextAndSkipsBadEntries() {
        val items = GiphyApi.parse(SAMPLE_STICKERS, GiphyKind.STICKER)
        assertNotNull(items)
        assertEquals(1, items!!.size)
        val only = items[0]
        assertEquals("stk789", only.id)
        assertEquals("Waving sticker", only.title)
        assertEquals(GiphyKind.STICKER, only.kind)
        // No fixed_width_small: preview falls back to fixed_width.
        assertEquals("https://media.giphy.com/media/stk789/giphy.webp", only.preview.url)
        assertEquals("https://media.giphy.com/media/stk789/giphy.webp", only.send.url)
        assertEquals("webp", GiphyApi.extensionFor(only.send.url, GiphyKind.STICKER))
    }

    @Test fun parseRejectsErrorsAndMalformedBodies() {
        assertNull(GiphyApi.parse("not json", GiphyKind.GIF))
        assertNull(GiphyApi.parse("""{"meta":{"status":403,"msg":"BANNED"},"data":[]}""", GiphyKind.GIF))
        assertNull(GiphyApi.parse("""{"meta":{"status":200,"msg":"OK"}}""", GiphyKind.GIF))
        assertNull(GiphyApi.parse("""{"meta":{"status":429},"data":[]}""", GiphyKind.GIF))
        val empty = GiphyApi.parse("""{"meta":{"status":200,"msg":"OK"},"data":[]}""", GiphyKind.GIF)
        assertNotNull(empty)
        assertTrue(empty!!.isEmpty())
    }

    @Test fun requireHttpsRenditionsAndBothPreviewAndSend() {
        val body = """
            {"meta":{"status":200},"data":[
              {"id":"http1","images":{
                "fixed_width_small":{"url":"http://insecure.example/a.gif"},
                "fixed_width":{"url":"http://insecure.example/b.gif"}}},
              {"id":"sendless","images":{
                "fixed_width_small":{"url":"https://media.giphy.com/media/sendless/100w.gif"}}},
              {"id":"dup","images":{
                "fixed_width_small":{"url":"https://media.giphy.com/media/dup/100w.gif"},
                "fixed_width":{"url":"https://media.giphy.com/media/dup/200w.gif"}}},
              {"id":"dup","images":{
                "fixed_width_small":{"url":"https://media.giphy.com/media/dup/100w.gif"},
                "fixed_width":{"url":"https://media.giphy.com/media/dup/200w.gif"}}}
            ]}
        """.trimIndent()
        val items = GiphyApi.parse(body, GiphyKind.GIF)
        assertNotNull(items)
        assertEquals(1, items!!.size)
        assertEquals("dup", items[0].id)
        assertEquals("", items[0].title)
    }

    @Test fun extensionsAndMimeTypesAreRestricted() {
        assertEquals("gif", GiphyApi.extensionFor("https://media.giphy.com/media/x/200w.gif?cid=1&rid=2", GiphyKind.GIF))
        assertEquals("png", GiphyApi.extensionFor("https://media.giphy.com/media/x/giphy.PNG", GiphyKind.STICKER))
        assertEquals("webp", GiphyApi.extensionFor("https://media.giphy.com/media/x/giphy.webp#frag", GiphyKind.STICKER))
        assertEquals("gif", GiphyApi.extensionFor("https://media.giphy.com/media/x/giphy", GiphyKind.GIF))
        assertEquals("png", GiphyApi.extensionFor("https://media.giphy.com/media/x/giphy.mp4", GiphyKind.STICKER))
        assertEquals("image/gif", GiphyApi.mimeForExtension("gif"))
        assertEquals("image/png", GiphyApi.mimeForExtension("png"))
        assertEquals("image/webp", GiphyApi.mimeForExtension("webp"))
        assertTrue(GiphyApi.isAllowedExtension("gif"))
        assertTrue(GiphyApi.isAllowedExtension("WEBP"))
        assertFalse(GiphyApi.isAllowedExtension("svg"))
        assertFalse(GiphyApi.isAllowedExtension("html"))
    }

    @Test fun cacheFileNamesAreSafeAndKeepIdsDistinct() {
        val item = GiphyItem(
            id = "abc123",
            title = "x",
            kind = GiphyKind.GIF,
            preview = com.runeboard.keyboard.core.GiphyRendition("https://media.giphy.com/media/abc123/100w.gif", 100, 100, 0),
            send = com.runeboard.keyboard.core.GiphyRendition("https://media.giphy.com/media/abc123/200w.gif", 200, 200, 0),
        )
        assertEquals("abc123.gif", GiphyApi.fileName(item, preview = true))
        assertEquals("abc123.gif", GiphyApi.fileName(item, preview = false))

        val unsafe = item.copy(id = "../evil/id")
        val safe = GiphyApi.safeId(unsafe.id)
        assertTrue(safe.matches(Regex("[A-Za-z0-9_-]+")))
        assertFalse(safe.contains(".."))
        assertFalse(safe.contains('/'))
        assertTrue(GiphyApi.fileName(unsafe, preview = false).matches(Regex("[A-Za-z0-9_-]+\\.gif")))
        assertFalse(GiphyApi.safeId("../evil/id") == GiphyApi.safeId("../evil/idx"))

        val sticker = item.copy(
            id = "stk",
            kind = GiphyKind.STICKER,
            send = com.runeboard.keyboard.core.GiphyRendition("https://media.giphy.com/media/stk/giphy.webp", 100, 100, 0),
        )
        assertEquals("stk.webp", GiphyApi.fileName(sticker, preview = false))
    }

    private val SAMPLE_GIFS = """
        {
          "data": [
            {
              "type": "gif",
              "id": "abc123",
              "title": "Happy cat",
              "alt_text": "ignored alt",
              "images": {
                "fixed_width_small": {"url": "https://media.giphy.com/media/abc123/100w.gif", "width": "100", "height": "60", "size": "12000"},
                "fixed_width": {"url": "https://media.giphy.com/media/abc123/200w.gif", "width": "200", "height": "120", "size": "450000"},
                "downsized_medium": {"url": "https://media.giphy.com/media/abc123/giphy.mp4", "width": "480", "height": "288", "size": "900000"}
              }
            },
            {
              "type": "gif",
              "id": "def456",
              "title": "Big animation",
              "images": {
                "fixed_width_small": {"url": "https://media.giphy.com/media/def456/100w.gif", "width": "100", "height": "100", "size": "90000"},
                "fixed_width": {"url": "https://media.giphy.com/media/def456/200w.gif", "width": "200", "height": "200", "size": "3145728"},
                "downsized_medium": {"url": "https://media.giphy.com/media/def456/480w.gif", "width": "480", "height": "480", "size": "500000"},
                "downsized": {"url": "https://media.giphy.com/media/def456/giphy.gif", "width": "480", "height": "480", "size": "800000"}
              }
            }
          ],
          "pagination": {"total_count": 100, "count": 2, "offset": 0},
          "meta": {"status": 200, "msg": "OK", "response_id": "test"}
        }
    """.trimIndent()

    private val SAMPLE_STICKERS = """
        {
          "data": [
            {"id": "missing", "title": "No images"},
            {"id": "stk789", "alt_text": "Waving sticker", "images": {
              "fixed_width": {"url": "https://media.giphy.com/media/stk789/giphy.webp", "width": "200", "height": "200", "size": "20000"},
              "original": {"url": "https://media.giphy.com/media/stk789/giphy.gif", "width": "480", "height": "480", "size": "200000"}
            }}
          ],
          "meta": {"status": 200, "msg": "OK"}
        }
    """.trimIndent()
}

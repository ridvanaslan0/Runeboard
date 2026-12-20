// Copyright (c) 2026 Rıdvan. MIT License.
package com.runeboard.keyboard.core

import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.Locale

/** Which GIPHY catalogue a request or result belongs to. */
enum class GiphyKind(val segment: String, val fallbackExtension: String) {
    GIF("gifs", "gif"),
    STICKER("stickers", "png"),
}

/** One GIPHY image rendition: URL, pixel size and, when reported, byte size (0 = unknown). */
data class GiphyRendition(
    val url: String,
    val width: Int,
    val height: Int,
    val bytes: Long,
)

/** One GIPHY result, already resolved to a small preview and a file to send. */
data class GiphyItem(
    val id: String,
    val title: String,
    val kind: GiphyKind,
    val preview: GiphyRendition,
    val send: GiphyRendition,
)

/**
 * Pure GIPHY API helpers shared by the network layer and JVM tests: request URLs,
 * JSON parsing, rendition choice, language mapping and cache-safe file names.
 *
 * The app calls only the trending and search endpoints over HTTPS. GIPHY's optional
 * analytics pingbacks are deliberately not sent.
 */
object GiphyApi {
    const val BASE = "https://api.giphy.com/v1"
    /** Family-friendly content only; GIPHY otherwise returns every rating. */
    const val RATING = "pg"
    const val LIMIT = 24
    const val MAX_QUERY_CHARS = 50
    const val SEND_SOFT_LIMIT_BYTES = 2L * 1024 * 1024
    const val USER_AGENT = "Runeboard/1.9.0"

    /** Keyed by lowercase code; mapped to GIPHY's casing in [langFor]. */
    private val supportedLangs = mapOf(
        "en" to "en", "es" to "es", "pt" to "pt", "id" to "id", "fr" to "fr",
        "ar" to "ar", "tr" to "tr", "th" to "th", "vi" to "vi", "de" to "de",
        "it" to "it", "ja" to "ja", "zh-cn" to "zh-CN", "zh-tw" to "zh-TW",
        "ru" to "ru", "ko" to "ko", "pl" to "pl", "nl" to "nl", "ro" to "ro",
        "hu" to "hu", "sv" to "sv", "cs" to "cs", "hi" to "hi", "bn" to "bn",
        "da" to "da", "fa" to "fa", "tl" to "tl", "fi" to "fi", "he" to "he",
        "ms" to "ms", "no" to "no", "uk" to "uk",
    )

    private val previewOrder = listOf("fixed_width_small", "fixed_width", "downsized_small", "original")
    private val sendOrder = listOf(
        "fixed_width", "downsized_medium", "downsized", "downsized_large", "original",
    )
    private val allowedExtensions = setOf("gif", "png", "webp", "jpg")

    /**
     * Maps a Runeboard language code to a GIPHY `lang` value. Languages GIPHY does
     * not list fall back to English instead of sending an unsupported code.
     */
    fun langFor(languageCode: String?): String {
        val code = languageCode?.trim()?.lowercase(Locale.ROOT).orEmpty()
        return when (code) {
            "zh_cn", "zh-cn" -> "zh-CN"
            "zh_tw", "zh-tw" -> "zh-TW"
            "pt_br" -> "pt"
            else -> supportedLangs[code] ?: "en"
        }
    }

    fun trendingUrl(
        apiKey: String,
        kind: GiphyKind,
        languageCode: String?,
        limit: Int = LIMIT,
        offset: Int = 0,
    ): String = "$BASE/${kind.segment}/trending" +
        "?api_key=${encode(apiKey)}&limit=$limit&offset=$offset" +
        "&rating=$RATING&lang=${encode(langFor(languageCode))}"

    /** A blank query returns the trending URL; longer queries are trimmed to 50 characters. */
    fun searchUrl(
        apiKey: String,
        kind: GiphyKind,
        query: String,
        languageCode: String?,
        limit: Int = LIMIT,
        offset: Int = 0,
    ): String {
        val q = limitQuery(query)
        if (q.isEmpty()) return trendingUrl(apiKey, kind, languageCode, limit, offset)
        return "$BASE/${kind.segment}/search" +
            "?api_key=${encode(apiKey)}&q=${encode(q)}&limit=$limit&offset=$offset" +
            "&rating=$RATING&lang=${encode(langFor(languageCode))}"
    }

    /** Trending URL on a Runeboard proxy that adds the GIPHY key on the server. No key is sent. */
    fun proxyTrendingUrl(
        proxyBase: String,
        kind: GiphyKind,
        languageCode: String?,
        limit: Int = LIMIT,
        offset: Int = 0,
    ): String = "${proxyBase.trimEnd('/')}/${kind.segment}/trending" +
        "?limit=$limit&offset=$offset&rating=$RATING&lang=${encode(langFor(languageCode))}"

    /** Search URL on a Runeboard proxy; a blank query returns the proxy trending URL. */
    fun proxySearchUrl(
        proxyBase: String,
        kind: GiphyKind,
        query: String,
        languageCode: String?,
        limit: Int = LIMIT,
        offset: Int = 0,
    ): String {
        val q = limitQuery(query)
        if (q.isEmpty()) return proxyTrendingUrl(proxyBase, kind, languageCode, limit, offset)
        return "${proxyBase.trimEnd('/')}/${kind.segment}/search" +
            "?q=${encode(q)}&limit=$limit&offset=$offset&rating=$RATING&lang=${encode(langFor(languageCode))}"
    }

    /** Trims and caps [query] at GIPHY's 50-character limit without splitting code points. */
    fun limitQuery(query: String): String {
        val trimmed = query.trim()
        val count = trimmed.codePointCount(0, trimmed.length)
        if (count <= MAX_QUERY_CHARS) return trimmed
        val end = trimmed.offsetByCodePoints(0, MAX_QUERY_CHARS)
        return trimmed.substring(0, end)
    }

    /**
     * Parses a GIPHY response. Returns `null` for an HTTP error, a malformed body or an
     * unexpected meta status, so callers can tell a failed request from an empty result.
     */
    fun parse(body: String, kind: GiphyKind): List<GiphyItem>? {
        return try {
            val root = JSONObject(body)
            val meta = root.optJSONObject("meta")
            if (meta != null && meta.text("status").isNotEmpty() && meta.text("status") != "200") return null
            val data = root.optJSONArray("data") ?: return null
            parseItems(data, kind)
        } catch (_: Exception) {
            null
        }
    }

    private fun parseItems(data: JSONArray, kind: GiphyKind): List<GiphyItem> {
        val seen = HashSet<String>()
        val items = ArrayList<GiphyItem>(data.length())
        for (index in 0 until data.length()) {
            val obj = data.optJSONObject(index) ?: continue
            val id = obj.text("id")
            if (id.isEmpty() || !seen.add(id)) continue
            val images = obj.optJSONObject("images") ?: continue
            val preview = pick(images, previewOrder, null) ?: continue
            val send = pick(images, sendOrder, SEND_SOFT_LIMIT_BYTES) ?: continue
            val title = obj.text("title").ifEmpty { obj.text("alt_text") }
            items += GiphyItem(id, title, kind, preview, send)
        }
        return items
    }

    private fun pick(images: JSONObject, order: List<String>, softCap: Long?): GiphyRendition? {
        val candidates = order.mapNotNull { name ->
            val obj = images.optJSONObject(name) ?: return@mapNotNull null
            val url = obj.text("url")
            if (!url.startsWith("https://")) return@mapNotNull null
            // Some renditions expose a video `url`; only image files can be decoded and sent.
            val pathExt = url.substringBefore('?').substringBefore('#').substringAfterLast('/')
                .substringAfterLast('.', "").lowercase(Locale.ROOT)
            if (pathExt == "mp4" || pathExt == "webm" || pathExt == "mov" || pathExt == "m4v") {
                return@mapNotNull null
            }
            GiphyRendition(
                url = url,
                width = obj.text("width").toIntOrNull() ?: 0,
                height = obj.text("height").toIntOrNull() ?: 0,
                bytes = obj.text("size").toLongOrNull() ?: 0L,
            )
        }
        if (candidates.isEmpty()) return null
        if (softCap != null && softCap > 0) {
            candidates.firstOrNull { it.bytes in 1..softCap }?.let { return it }
            val smallest = candidates.filter { it.bytes > 0 }.minByOrNull { it.bytes }
            if (smallest != null) return smallest
        }
        return candidates.first()
    }

    /** File extension taken from the rendition URL, limited to image types we can decode. */
    fun extensionFor(url: String, kind: GiphyKind): String {
        val path = url.substringBefore('?').substringBefore('#')
        val name = path.substringAfterLast('/')
        val ext = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
        return when (ext) {
            "gif", "png", "webp" -> ext
            "jpg", "jpeg" -> "jpg"
            else -> kind.fallbackExtension
        }
    }

    fun mimeForExtension(extension: String): String = when (extension.lowercase(Locale.ROOT)) {
        "gif" -> "image/gif"
        "png" -> "image/png"
        "webp" -> "image/webp"
        "jpg", "jpeg" -> "image/jpeg"
        else -> "application/octet-stream"
    }

    /** Only image extensions findable in a URL are allowed as cached files. */
    fun isAllowedExtension(extension: String): Boolean =
        extension.lowercase(Locale.ROOT) in allowedExtensions

    /** A file-system and content-provider safe stem for a GIPHY id. */
    fun safeId(id: String): String {
        val cleaned = buildString {
            for (ch in id) append(if (ch in 'a'..'z' || ch in 'A'..'Z' || ch in '0'..'9' || ch == '_' || ch == '-') ch else '_')
        }.trim('_').take(64).ifEmpty { "media" }
        return if (cleaned == id) cleaned else "$cleaned-${Integer.toHexString(id.hashCode())}"
    }

    /** Cache file name for an item's preview or send file (`<id>.<ext>`). */
    fun fileName(item: GiphyItem, preview: Boolean): String {
        val rendition = if (preview) item.preview else item.send
        return "${safeId(item.id)}.${extensionFor(rendition.url, item.kind)}"
    }

    private fun encode(value: String): String =
        URLEncoder.encode(value, "UTF-8").replace("+", "%20")

    private fun JSONObject.text(name: String): String {
        val value = opt(name)
        return if (value == null || value == JSONObject.NULL) "" else value.toString().trim()
    }
}

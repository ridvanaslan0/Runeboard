// Copyright (c) 2026 Rıdvan. MIT License.
package com.runeboard.keyboard.core

import org.json.JSONObject
import java.net.URLEncoder
import java.util.Locale

/** One translation language: MyMemory code and its name in that language. */
data class TranslateLanguage(val code: String, val name: String)

/**
 * Pure MyMemory helpers shared by the network layer and JVM tests: the language list,
 * request URLs, response parsing and splitting long text into API-sized pieces.
 *
 * MyMemory needs no API key. Its free anonymous tier is limited to about 5000 characters
 * a day, and one request may carry at most 500 UTF-8 bytes.
 */
object TranslateApi {
    const val BASE = "https://api.mymemory.translated.net/get"
    const val USER_AGENT = "Runeboard/1.9.0"
    const val MAX_QUERY_BYTES = 500
    const val CHUNK_BYTES = 450
    /** Longest text the panel takes; keeps one tap well inside the daily limit. */
    const val MAX_INPUT_CHARS = 1000

    private val languageList = listOf(
        TranslateLanguage("tr", "Türkçe"),
        TranslateLanguage("en", "English"),
        TranslateLanguage("de", "Deutsch"),
        TranslateLanguage("fr", "Français"),
        TranslateLanguage("es", "Español"),
        TranslateLanguage("it", "Italiano"),
        TranslateLanguage("pt", "Português"),
        TranslateLanguage("nl", "Nederlands"),
        TranslateLanguage("sv", "Svenska"),
        TranslateLanguage("pl", "Polski"),
        TranslateLanguage("ru", "Русский"),
        TranslateLanguage("uk", "Українська"),
        TranslateLanguage("az", "Azərbaycanca"),
        TranslateLanguage("ar", "العربية"),
        TranslateLanguage("fa", "فارسی"),
        TranslateLanguage("hi", "हिन्दी"),
        TranslateLanguage("ja", "日本語"),
        TranslateLanguage("ko", "한국어"),
        TranslateLanguage("zh-CN", "中文"),
        TranslateLanguage("id", "Bahasa Indonesia"),
    )

    val languages: List<TranslateLanguage> get() = languageList

    fun nameFor(code: String): String = languageList.firstOrNull { it.code == code }?.name ?: code

    fun isKnown(code: String): Boolean = languageList.any { it.code == code }

    /**
     * Start languages for the panel: the keyboard language when the list has it,
     * otherwise English; the target is the other one of Turkish and English.
     */
    fun defaultPair(languageCode: String?): Pair<String, String> {
        val code = normalize(languageCode)
        val source = if (isKnown(code)) code else "en"
        val target = if (source == "tr") "en" else "tr"
        return source to target
    }

    /** Maps a Runeboard language code ("tr", "zh_cn", "pt_br") to a MyMemory code. */
    fun normalize(languageCode: String?): String {
        val code = languageCode?.trim()?.lowercase(Locale.ROOT).orEmpty()
        return when {
            code.startsWith("zh") -> "zh-CN"
            code == "pt_br" || code == "pt-br" -> "pt"
            else -> code.substringBefore('_').substringBefore('-')
        }
    }

    fun url(text: String, source: String, target: String): String =
        "$BASE?q=${encode(text)}&langpair=${encode("$source|$target")}"

    fun encode(value: String): String = URLEncoder.encode(value, "UTF-8")

    /**
     * Parses a MyMemory response. Returns null for any failure. MyMemory answers with
     * HTTP 200 even for errors: the status is in `responseStatus` (often as a string)
     * and the error text is put into `translatedText`, so both must be checked.
     */
    fun parse(body: String): String? {
        return try {
            val json = JSONObject(body)
            if (json.optString("responseStatus") != "200") return null
            if (json.optBoolean("quotaFinished", false)) return null
            val data = json.optJSONObject("responseData") ?: return null
            val text = data.optString("translatedText")
            if (text.isBlank() || text.startsWith("MYMEMORY WARNING")) null else text
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Splits one line into pieces of at most [limitBytes] UTF-8 bytes, cutting at
     * spaces where possible. A single word longer than the limit is cut by code point.
     */
    fun splitLine(line: String, limitBytes: Int = CHUNK_BYTES): List<String> {
        if (utf8Length(line) <= limitBytes) return listOf(line)
        val parts = ArrayList<String>()
        val current = StringBuilder()
        var bytes = 0
        for (word in line.split(' ')) {
            val wordBytes = utf8Length(word)
            if (current.isNotEmpty() && bytes + 1 + wordBytes > limitBytes) {
                parts += current.toString()
                current.setLength(0)
                bytes = 0
            }
            if (wordBytes > limitBytes) {
                if (current.isNotEmpty()) {
                    parts += current.toString()
                    current.setLength(0)
                    bytes = 0
                }
                parts += splitWord(word, limitBytes)
                continue
            }
            if (current.isNotEmpty()) {
                current.append(' ')
                bytes++
            }
            current.append(word)
            bytes += wordBytes
        }
        if (current.isNotEmpty()) parts += current.toString()
        return parts
    }

    private fun splitWord(word: String, limitBytes: Int): List<String> {
        val parts = ArrayList<String>()
        val current = StringBuilder()
        var bytes = 0
        var index = 0
        while (index < word.length) {
            val codePoint = word.codePointAt(index)
            val charCount = Character.charCount(codePoint)
            val piece = word.substring(index, index + charCount)
            val pieceBytes = utf8Length(piece)
            if (current.isNotEmpty() && bytes + pieceBytes > limitBytes) {
                parts += current.toString()
                current.setLength(0)
                bytes = 0
            }
            current.append(piece)
            bytes += pieceBytes
            index += charCount
        }
        if (current.isNotEmpty()) parts += current.toString()
        return parts
    }

    private fun utf8Length(value: String) = value.toByteArray(Charsets.UTF_8).size
}

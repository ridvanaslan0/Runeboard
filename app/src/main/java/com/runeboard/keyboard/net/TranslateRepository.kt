// Copyright (c) 2026 Rıdvan. MIT License.
package com.runeboard.keyboard.net

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.runeboard.keyboard.core.TranslateApi
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

/**
 * Calls the free MyMemory translation API. Text is sent one line at a time, split into
 * pieces of at most 450 bytes because one request takes at most 500 bytes. A new request
 * cancels the result of the one before it, and [callback] always runs on the main thread
 * with null when the request failed.
 */
class TranslateRepository private constructor(context: Context) {

    private val main = Handler(Looper.getMainLooper())
    private val lock = Any()
    private var generation = 0
    private val executor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "translate-net").apply { isDaemon = true }
    }

    /** Translates [text] from [source] to [target]; [callback] gets the result or null. */
    fun translate(text: String, source: String, target: String, callback: (String?) -> Unit) {
        val trimmed = text.trim()
        if (trimmed.isEmpty() || source == target) {
            main.post { callback(null) }
            return
        }
        val id = synchronized(lock) { ++generation }
        executor.execute {
            val result = runCatching { fetch(trimmed, source, target) }.getOrNull()
            val current = synchronized(lock) { id == generation }
            if (current) main.post { callback(result) }
        }
    }

    /** Drops the answer of any request that is still running. */
    fun cancel() {
        synchronized(lock) { generation++ }
    }

    private fun fetch(text: String, source: String, target: String): String? {
        val out = ArrayList<String>()
        for (line in text.split('\n')) {
            if (line.isBlank()) {
                out += line
                continue
            }
            val pieces = TranslateApi.splitLine(line)
            val translated = ArrayList<String>(pieces.size)
            for (piece in pieces) {
                if (piece.isBlank()) {
                    translated += piece
                    continue
                }
                val body = httpGet(TranslateApi.url(piece, source, target)) ?: return null
                val value = TranslateApi.parse(body) ?: return null
                translated += value
            }
            out += translated.joinToString(" ")
        }
        return out.joinToString("\n")
    }

    private fun httpGet(url: String): String? {
        if (!url.startsWith("https://")) return null
        val connection = (URL(url).openConnection() as? HttpURLConnection) ?: return null
        try {
            connection.connectTimeout = CONNECT_TIMEOUT_MS
            connection.readTimeout = READ_TIMEOUT_MS
            connection.instanceFollowRedirects = true
            connection.requestMethod = "GET"
            connection.setRequestProperty("User-Agent", TranslateApi.USER_AGENT)
            connection.setRequestProperty("Accept", "application/json")
            val code = connection.responseCode
            if (code != HttpURLConnection.HTTP_OK) {
                connection.errorStream?.close()
                return null
            }
            if (connection.contentLengthLong > MAX_JSON_BYTES) return null
            val out = ByteArrayOutputStream()
            connection.inputStream.use { input ->
                val buffer = ByteArray(8 * 1024)
                var total = 0
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    total += read
                    if (total > MAX_JSON_BYTES) return null
                    out.write(buffer, 0, read)
                }
            }
            return out.toString(Charsets.UTF_8.name())
        } catch (_: Exception) {
            return null
        } finally {
            connection.disconnect()
        }
    }

    companion object {
        private const val CONNECT_TIMEOUT_MS = 8_000
        private const val READ_TIMEOUT_MS = 12_000
        private const val MAX_JSON_BYTES = 256 * 1024

        @Volatile
        private var instance: TranslateRepository? = null

        fun get(context: Context): TranslateRepository =
            instance ?: synchronized(this) {
                instance ?: TranslateRepository(context.applicationContext).also { instance = it }
            }
    }
}

// Copyright (c) 2026 Rıdvan. MIT License.
package com.runeboard.keyboard.net

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import com.runeboard.keyboard.BuildConfig
import com.runeboard.keyboard.core.GiphyApi
import com.runeboard.keyboard.core.GiphyItem
import com.runeboard.keyboard.core.GiphyKind
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

/** A downloaded GIPHY file exposed to editors through [com.runeboard.keyboard.ime.MediaProvider]. */
data class MediaFile(val asset: String, val mime: String, val file: File)

/**
 * Network, memory and disk cache for GIPHY GIF and sticker lists and media files.
 * It is only used when an API key was compiled in; without a key no request is made.
 * Lists are cached for a few minutes and failed requests enter a short cooldown so
 * the keyboard can fall back to its bundled catalogue without retrying every keystroke.
 */
class GiphyRepository private constructor(private val app: Context) {

    private data class ListKey(val kind: GiphyKind, val query: String, val lang: String)
    private data class CacheEntry(val items: List<GiphyItem>, val at: Long)
    private data class DownloadKey(val dir: String, val name: String)

    private val lock = Any()
    private val listCache = HashMap<ListKey, CacheEntry>()
    private val listCallbacks = HashMap<ListKey, MutableList<(List<GiphyItem>?, Boolean) -> Unit>>()
    private val downloadCallbacks = HashMap<DownloadKey, MutableList<(File?) -> Unit>>()
    private val failedDownloads = ConcurrentHashMap<String, Long>()

    /**
     * Loads trending GIFs/stickers (blank query) or search results. [callback] runs on the
     * main thread with `(items, failed)`; `items` is null exactly when the request failed.
     * A successful response with no matches yields an empty list with `failed = false`.
     */
    fun load(
        kind: GiphyKind,
        query: String,
        languageCode: String?,
        callback: (List<GiphyItem>?, Boolean) -> Unit,
    ) {
        if (!configured) {
            main.post { callback(null, true) }
            return
        }
        val key = ListKey(kind, GiphyApi.limitQuery(query), GiphyApi.langFor(languageCode))
        val now = SystemClock.elapsedRealtime()
        synchronized(lock) {
            listCache[key]?.let { entry ->
                if (now - entry.at in 0 until LIST_TTL_MS) {
                    main.post { callback(entry.items, false) }
                    return
                }
                listCache.remove(key)
            }
            val waiting = listCallbacks[key]
            if (waiting != null) {
                waiting += callback
                return
            }
            listCallbacks[key] = mutableListOf(callback)
        }
        executor.execute {
            val items = runCatching { fetchList(key) }.getOrNull()
            val callbacks: List<(List<GiphyItem>?, Boolean) -> Unit>
            synchronized(lock) {
                callbacks = listCallbacks.remove(key).orEmpty()
                if (items != null) {
                    listCache[key] = CacheEntry(items, SystemClock.elapsedRealtime())
                    if (listCache.size > MAX_CACHED_LISTS) {
                        listCache.entries.minByOrNull { it.value.at }?.let { listCache.remove(it.key) }
                    }
                }
            }
            if (items == null) enterCooldown()
            main.post { callbacks.forEach { it(items, items == null) } }
        }
    }

    /** Downloads (or reuses) the small preview file for [item]. [callback] runs on the main thread. */
    fun previewFile(item: GiphyItem, callback: (File?, String) -> Unit) {
        val name = GiphyApi.fileName(item, preview = true)
        val mime = GiphyApi.mimeForExtension(name.substringAfterLast('.', ""))
        requestDownload(PREVIEW_DIR, name, item.preview.url, MAX_PREVIEW_BYTES) { file ->
            callback(file, mime)
        }
    }

    /**
     * Downloads (or reuses) the file to insert for [item]. The result's asset path is
     * `giphy/<id>.<ext>`, which [com.runeboard.keyboard.ime.MediaProvider] serves from
     * the private cache directory. [callback] runs on the main thread.
     */
    fun sendFile(item: GiphyItem, callback: (MediaFile?) -> Unit) {
        val name = GiphyApi.fileName(item, preview = false)
        val mime = GiphyApi.mimeForExtension(name.substringAfterLast('.', ""))
        requestDownload(SEND_DIR, name, item.send.url, MAX_SEND_BYTES) { file ->
            if (file == null) callback(null) else callback(MediaFile("$SEND_DIR/$name", mime, file))
        }
    }

    private fun requestDownload(dir: String, name: String, url: String, maxBytes: Int, callback: (File?) -> Unit) {
        val extension = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
        if (name.contains('/') || name.contains('\\') || name.startsWith('.') || !GiphyApi.isAllowedExtension(extension)) {
            main.post { callback(null) }
            return
        }
        val folder = File(app.cacheDir, dir)
        val dest = File(folder, name)
        if (dest.isFile && dest.length() in 1..maxBytes.toLong()) {
            main.post { callback(dest) }
            return
        }
        val failKey = "$dir/$name"
        val now = SystemClock.elapsedRealtime()
        if ((failedDownloads[failKey] ?: 0L) > now) {
            main.post { callback(null) }
            return
        }
        val key = DownloadKey(dir, name)
        synchronized(lock) {
            val waiting = downloadCallbacks[key]
            if (waiting != null) {
                waiting += callback
                return
            }
            downloadCallbacks[key] = mutableListOf(callback)
        }
        executor.execute {
            val file = if (url.isBlank()) null else runCatching { download(url, dest, folder, maxBytes) }.getOrNull()
            val callbacks: List<(File?) -> Unit>
            synchronized(lock) {
                callbacks = downloadCallbacks.remove(key).orEmpty()
            }
            if (file == null) failedDownloads[failKey] = SystemClock.elapsedRealtime() + DOWNLOAD_RETRY_MS
            else failedDownloads.remove(failKey)
            main.post { callbacks.forEach { it(file) } }
        }
    }

    private fun fetchList(key: ListKey): List<GiphyItem>? {
        val proxy = PROXY_URL
        val url = when {
            proxy.isNotEmpty() && key.query.isEmpty() -> GiphyApi.proxyTrendingUrl(proxy, key.kind, key.lang)
            proxy.isNotEmpty() -> GiphyApi.proxySearchUrl(proxy, key.kind, key.query, key.lang)
            key.query.isEmpty() -> GiphyApi.trendingUrl(API_KEY, key.kind, key.lang)
            else -> GiphyApi.searchUrl(API_KEY, key.kind, key.query, key.lang)
        }
        val body = httpGet(url, MAX_JSON_BYTES)?.toString(Charsets.UTF_8) ?: return null
        return GiphyApi.parse(body, key.kind)
    }

    private fun httpGet(url: String, maxBytes: Int): ByteArray? {
        if (!url.startsWith("https://")) return null
        val connection = (URL(url).openConnection() as? HttpURLConnection) ?: return null
        try {
            connection.connectTimeout = CONNECT_TIMEOUT_MS
            connection.readTimeout = READ_TIMEOUT_MS
            connection.instanceFollowRedirects = true
            connection.requestMethod = "GET"
            connection.setRequestProperty("User-Agent", GiphyApi.USER_AGENT)
            connection.setRequestProperty("Accept", "application/json")
            val code = connection.responseCode
            if (code != HttpURLConnection.HTTP_OK) {
                connection.errorStream?.close()
                return null
            }
            if (connection.contentLengthLong > maxBytes) return null
            val out = ByteArrayOutputStream()
            connection.inputStream.use { input ->
                val buffer = ByteArray(16 * 1024)
                var total = 0
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    total += read
                    if (total > maxBytes) return null
                    out.write(buffer, 0, read)
                }
            }
            return out.toByteArray()
        } catch (_: Exception) {
            return null
        } finally {
            connection.disconnect()
        }
    }

    private fun download(url: String, dest: File, folder: File, maxBytes: Int): File? {
        if (!url.startsWith("https://")) return null
        if (!folder.isDirectory && !folder.mkdirs()) return null
        val temp = File(folder, dest.name + ".part")
        val connection = (URL(url).openConnection() as? HttpURLConnection) ?: return null
        var done = false
        try {
            connection.connectTimeout = CONNECT_TIMEOUT_MS
            connection.readTimeout = READ_TIMEOUT_MS
            connection.instanceFollowRedirects = true
            connection.requestMethod = "GET"
            connection.setRequestProperty("User-Agent", GiphyApi.USER_AGENT)
            connection.setRequestProperty("Accept", "image/*,*/*;q=0.5")
            val code = connection.responseCode
            if (code !in 200..299) {
                connection.errorStream?.close()
                return null
            }
            if (connection.contentLengthLong > maxBytes) return null
            var total = 0
            connection.inputStream.use { input ->
                FileOutputStream(temp).use { out ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        total += read
                        if (total > maxBytes) return null
                        out.write(buffer, 0, read)
                    }
                }
            }
            if (total <= 0 || !matchesImage(temp, dest.extension.lowercase(Locale.ROOT))) return null
            if (dest.exists()) dest.delete()
            if (!temp.renameTo(dest)) return null
            done = true
            prune(folder)
            return dest
        } catch (_: Exception) {
            return null
        } finally {
            connection.disconnect()
            if (!done) temp.delete()
        }
    }

    private fun matchesImage(file: File, extension: String): Boolean {
        val head = ByteArray(16)
        val read = FileInputStream(file).use { it.read(head) }
        if (read < 2) return false
        return when (extension) {
            "gif" -> read >= 6 && head[0] == 'G'.code.toByte() && head[1] == 'I'.code.toByte() &&
                head[2] == 'F'.code.toByte() && head[3] == '8'.code.toByte()
            "png" -> read >= 8 && head[0] == 0x89.toByte() && head[1] == 'P'.code.toByte() &&
                head[2] == 'N'.code.toByte() && head[3] == 'G'.code.toByte()
            "webp" -> read >= 12 && String(head, 0, 4, Charsets.US_ASCII) == "RIFF" &&
                String(head, 8, 4, Charsets.US_ASCII) == "WEBP"
            "jpg" -> read >= 3 && head[0] == 0xFF.toByte() && head[1] == 0xD8.toByte()
            else -> false
        }
    }

    /** Keeps the private cache bounded by deleting the least recently used files first. */
    private fun prune(folder: File) {
        val files = folder.listFiles()?.filter { it.isFile && !it.name.endsWith(".part") } ?: return
        var total = files.sumOf { it.length() }
        if (total <= CACHE_LIMIT_BYTES) return
        for (file in files.sortedBy { it.lastModified() }) {
            if (total <= CACHE_LIMIT_BYTES) break
            val size = file.length()
            if (file.delete()) total -= size
        }
    }

    /** Drops cached lists from memory; downloaded files stay on disk. */
    fun trimMemory() {
        synchronized(lock) { listCache.clear() }
    }

    companion object {
        const val SEND_DIR = "giphy"
        const val PREVIEW_DIR = "giphy_preview"
        private const val LIST_TTL_MS = 5 * 60 * 1000L
        private const val FAIL_COOLDOWN_MS = 60 * 1000L
        private const val DOWNLOAD_RETRY_MS = 60 * 1000L
        private const val CONNECT_TIMEOUT_MS = 8_000
        private const val READ_TIMEOUT_MS = 8_000
        private const val MAX_JSON_BYTES = 2 * 1024 * 1024
        private const val MAX_PREVIEW_BYTES = 3 * 1024 * 1024
        private const val MAX_SEND_BYTES = 8 * 1024 * 1024
        private const val CACHE_LIMIT_BYTES = 24L * 1024 * 1024
        private const val MAX_CACHED_LISTS = 32

        private val API_KEY: String get() = BuildConfig.GIPHY_API_KEY.trim()

        /** Base URL of a proxy that holds the GIPHY key on the server; preferred over a bundled key. */
        private val PROXY_URL: String get() = BuildConfig.GIPHY_PROXY_URL.trim().trimEnd('/')

        /** True when this build has a GIPHY proxy URL or, for local development, a bundled key. */
        val configured: Boolean get() = PROXY_URL.isNotEmpty() || API_KEY.isNotEmpty()

        @Volatile
        private var cooldownUntil = 0L

        @Volatile
        private var instance: GiphyRepository? = null

        private val main = Handler(Looper.getMainLooper())
        private val executor = Executors.newFixedThreadPool(3) { runnable ->
            Thread(runnable, "giphy-net").apply { isDaemon = true }
        }

        fun get(context: Context): GiphyRepository = instance ?: synchronized(this) {
            instance ?: GiphyRepository(context.applicationContext).also { instance = it }
        }

        /** True while a recent list request failed and the bundled catalogue is shown instead. */
        fun inCooldown(): Boolean = SystemClock.elapsedRealtime() < cooldownUntil

        /** Called on a failed list request; reopening the panel or search clears it. */
        fun enterCooldown() {
            cooldownUntil = SystemClock.elapsedRealtime() + FAIL_COOLDOWN_MS
        }

        fun resetCooldown() {
            cooldownUntil = 0L
        }
    }
}

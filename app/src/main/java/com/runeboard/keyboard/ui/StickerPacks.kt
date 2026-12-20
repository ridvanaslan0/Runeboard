// Copyright (c) 2026 Rıdvan. MIT License.
package com.runeboard.keyboard.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.runeboard.keyboard.core.MediaItem
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** A sticker pack the user made: a name and PNG files kept in the app's files folder. */
data class StickerPack(val id: String, val name: String, val files: List<String>)

/**
 * Own sticker packs, like a chat app: create a named pack, add pictures from the
 * gallery (they are re-saved as PNG, at most 512 px) and remove them again. The pack
 * index and files live in `filesDir/sticker_packs`, never leave the phone, and are
 * served to other apps only through the app's own read-only media provider.
 */
object StickerPacks {
    const val PREFIX = "mystickers/"
    const val MAX_STICKERS = 120
    const val MAX_PACKS = 20
    const val MAX_IMAGE_BYTES = 6_000_000
    private const val DIR = "sticker_packs"
    private const val INDEX = "index.json"
    private val ID = Regex("^[a-z0-9]{1,16}$")
    private val FILE = Regex("^[A-Za-z0-9_-]{1,32}\\.png$")

    private fun root(context: Context) = File(context.filesDir, DIR)
    private fun indexFile(context: Context) = File(root(context), INDEX)

    /** All packs in creation order; unreadable or missing parts are skipped quietly. */
    fun load(context: Context): List<StickerPack> {
        return try {
            val file = indexFile(context)
            if (!file.isFile) return emptyList()
            val array = JSONArray(file.readText())
            val out = ArrayList<StickerPack>()
            for (i in 0 until array.length()) {
                val o = array.optJSONObject(i) ?: continue
                val id = o.optString("id", "").takeIf { ID.matches(it) } ?: continue
                val name = o.optString("name", "").trim().take(24).ifEmpty { "Stickers" }
                val arr = o.optJSONArray("files") ?: JSONArray()
                val files = ArrayList<String>()
                for (j in 0 until arr.length()) {
                    val f = arr.optString(j, "")
                    if (FILE.matches(f) && File(File(root(context), id), f).isFile) files += f
                }
                out += StickerPack(id, name, files)
            }
            out
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun save(context: Context, packs: List<StickerPack>): Boolean {
        return try {
            root(context).mkdirs()
            val array = JSONArray()
            for (p in packs) {
                array.put(
                    JSONObject()
                        .put("id", p.id)
                        .put("name", p.name)
                        .put("files", JSONArray(p.files)),
                )
            }
            indexFile(context).writeText(array.toString())
            true
        } catch (_: Exception) {
            false
        }
    }

    /** Creates an empty pack; null for a blank name or when there are already too many. */
    fun create(context: Context, name: String): StickerPack? {
        val clean = name.trim().take(24)
        if (clean.isEmpty()) return null
        val packs = load(context).toMutableList()
        if (packs.size >= MAX_PACKS) return null
        val id = "p" + System.currentTimeMillis().toString(36)
        if (!save(context, packs + StickerPack(id, clean, emptyList()))) return null
        File(root(context), id).mkdirs()
        return StickerPack(id, clean, emptyList())
    }

    fun rename(context: Context, id: String, name: String): Boolean {
        val clean = name.trim().take(24)
        if (clean.isEmpty()) return false
        return save(context, load(context).map { if (it.id == id) it.copy(name = clean) else it })
    }

    fun delete(context: Context, id: String): Boolean {
        if (!ID.matches(id)) return false
        File(root(context), id).deleteRecursively()
        return save(context, load(context).filter { it.id != id })
    }

    /** Adds a picked picture as a new PNG sticker to pack [id]. */
    fun addSticker(context: Context, id: String, bytes: ByteArray): Boolean {
        if (bytes.isEmpty() || bytes.size > MAX_IMAGE_BYTES) return false
        val packs = load(context).toMutableList()
        val index = packs.indexOfFirst { it.id == id }
        if (index < 0 || packs[index].files.size >= MAX_STICKERS) return false
        val bitmap = decodeScaled(bytes) ?: return false
        val folder = File(root(context), id).apply { mkdirs() }
        var n = 1
        while (File(folder, "s$n.png").exists()) n++
        val fileName = "s$n.png"
        val ok = try {
            File(folder, fileName).outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        } catch (_: Exception) {
            false
        }
        bitmap.recycle()
        if (!ok) return false
        packs[index] = packs[index].copy(files = packs[index].files + fileName)
        return save(context, packs)
    }

    fun deleteSticker(context: Context, id: String, file: String): Boolean {
        if (!ID.matches(id) || !FILE.matches(file)) return false
        File(File(root(context), id), file).delete()
        return save(context, load(context).map { if (it.id == id) it.copy(files = it.files - file) else it })
    }

    /** Decodes [bytes] and scales the picture down so no side is longer than 512 px. */
    private fun decodeScaled(bytes: ByteArray): Bitmap? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            var sample = 1
            while (bounds.outWidth / sample > 1024 || bounds.outHeight / sample > 1024) sample *= 2
            val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
                ?: return null
            val max = 512
            val scale = minOf(1f, max.toFloat() / maxOf(decoded.width, decoded.height))
            if (scale >= 1f) {
                decoded
            } else {
                val scaled = Bitmap.createScaledBitmap(
                    decoded,
                    (decoded.width * scale).toInt().coerceAtLeast(1),
                    (decoded.height * scale).toInt().coerceAtLeast(1),
                    true,
                )
                if (scaled !== decoded) decoded.recycle()
                scaled
            }
        } catch (_: Exception) {
            null
        }
    }

    /** Panel items for one pack; the asset path is served by the app's media provider. */
    fun items(pack: StickerPack): List<MediaItem> = pack.files.map { file ->
        MediaItem(
            id = "mysticker_${pack.id}_${file.substringBefore('.')}",
            asset = "$PREFIX${pack.id}/$file",
            mime = "image/png",
            label = pack.name,
            tags = "",
            emojiTags = "",
        )
    }
}

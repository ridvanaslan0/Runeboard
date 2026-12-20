// Copyright (c) 2026 Rıdvan. MIT License.
package com.runeboard.keyboard.ime

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.res.AssetFileDescriptor
import android.database.Cursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import java.io.File

/**
 * Read-only access to the bundled GIF and sticker assets, and to GIPHY files the
 * keyboard downloaded into its private `cacheDir/giphy` folder, for
 * [android.view.inputmethod.InputConnection.commitContent] and clipboard paste.
 * Nothing outside those folders can be requested, and the provider is not exported.
 */
class MediaProvider : ContentProvider() {
    override fun onCreate() = true

    override fun getType(uri: Uri): String? {
        val path = pathOf(uri) ?: return null
        return when {
            path.startsWith("gifs/") -> "image/gif"
            path.startsWith("stickers/") -> "image/png"
            path.startsWith(OWN_DIR + "/") -> "image/png"
            path.startsWith("giphy/") -> mimeFor(path.substringAfterLast('.', ""))
            else -> null
        }
    }

    override fun openAssetFile(uri: Uri, mode: String): AssetFileDescriptor? {
        if (mode != "r") return null
        val path = pathOf(uri) ?: return null
        if (path.startsWith("$GIPHY_DIR/") || path.startsWith("$OWN_DIR/")) {
            val file = if (path.startsWith("$GIPHY_DIR/")) giphyFile(path) else ownStickerFile(path)
            file ?: return null
            return try {
                val descriptor = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
                AssetFileDescriptor(descriptor, 0L, file.length())
            } catch (_: Exception) {
                null
            }
        }
        return try {
            context?.assets?.openFd(path)
        } catch (_: Exception) {
            null
        }
    }

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor? =
        openAssetFile(uri, mode)?.parcelFileDescriptor

    override fun query(
        uri: Uri, projection: Array<out String>?, selection: String?,
        selectionArgs: Array<out String>?, sortOrder: String?,
    ): Cursor? = null

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?) = 0
    override fun update(
        uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?,
    ) = 0

    private fun pathOf(uri: Uri): String? {
        val path = uri.path?.removePrefix("/") ?: return null
        if (path.isEmpty() || path.contains("..") || path.contains("\\") || path.startsWith("/")) return null
        val name = path.substringAfter('/', "")
        return when {
            path.startsWith("gifs/") && path.endsWith(".gif") -> path
            path.startsWith("stickers/") && path.endsWith(".png") -> path
            path.startsWith("$GIPHY_DIR/") && !name.contains('/') && GIPHY_NAME.matches(name) -> path
            path.startsWith("$OWN_DIR/") && OWN_NAME.matches(path) -> path
            else -> null
        }
    }

    /** A sticker from one of the user's own packs, kept in filesDir/sticker_packs. */
    private fun ownStickerFile(path: String): File? {
        val root = context?.filesDir ?: return null
        return try {
            val folder = File(root, "sticker_packs").canonicalFile
            val file = File(folder, path.removePrefix("$OWN_DIR/")).canonicalFile
            // Must sit exactly in filesDir/sticker_packs/<pack>/<file>.png.
            if (file.parentFile?.parentFile != folder) return null
            if (!file.isFile || file.length() <= 0L) return null
            file
        } catch (_: Exception) {
            null
        }
    }

    private fun giphyFile(path: String): File? {
        val name = path.removePrefix("$GIPHY_DIR/")
        if (name.contains('/') || name.contains('\\') || name.startsWith('.') || !GIPHY_NAME.matches(name)) return null
        val root = context?.cacheDir ?: return null
        val folder = File(root, GIPHY_DIR)
        return try {
            val directory = folder.canonicalFile
            val file = File(folder, name).canonicalFile
            if (file.parentFile != directory) return null
            if (!file.isFile || file.length() <= 0L) return null
            file
        } catch (_: Exception) {
            null
        }
    }

    private fun mimeFor(extension: String): String? = when (extension.lowercase()) {
        "gif" -> "image/gif"
        "png" -> "image/png"
        "webp" -> "image/webp"
        "jpg" -> "image/jpeg"
        else -> null
    }

    companion object {
        private const val GIPHY_DIR = "giphy"
        private const val OWN_DIR = "mystickers"
        private val GIPHY_NAME = Regex("^[A-Za-z0-9_-]{1,96}\\.(gif|png|webp|jpg)$")
        private val OWN_NAME = Regex("^mystickers/[a-z0-9]{1,16}/[A-Za-z0-9_-]{1,32}\\.png$")

        fun uriFor(context: Context, asset: String): Uri =
            Uri.Builder().scheme("content").authority("${context.packageName}.media")
                .appendEncodedPath(asset).build()
    }
}

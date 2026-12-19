// Copyright (c) 2026 Rıdvan. MIT License.
package com.runeboard.keyboard.ime

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.res.AssetFileDescriptor
import android.database.Cursor
import android.net.Uri
import android.os.ParcelFileDescriptor

/**
 * Read-only access to the bundled GIF and sticker assets for
 * [android.view.inputmethod.InputConnection.commitContent] and clipboard paste.
 * Nothing outside the two generated asset folders can be requested.
 */
class MediaProvider : ContentProvider() {
    override fun onCreate() = true

    override fun getType(uri: Uri): String? = when (pathOf(uri)?.substringBefore('/')) {
        "gifs" -> "image/gif"
        "stickers" -> "image/png"
        else -> null
    }

    override fun openAssetFile(uri: Uri, mode: String): AssetFileDescriptor? {
        if (mode != "r") return null
        val path = pathOf(uri) ?: return null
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
        if (path.isEmpty() || path.contains("..") || path.startsWith("/")) return null
        return when {
            path.startsWith("gifs/") && path.endsWith(".gif") -> path
            path.startsWith("stickers/") && path.endsWith(".png") -> path
            else -> null
        }
    }

    companion object {
        fun uriFor(context: Context, asset: String): Uri =
            Uri.Builder().scheme("content").authority("${context.packageName}.media")
                .appendEncodedPath(asset).build()
    }
}

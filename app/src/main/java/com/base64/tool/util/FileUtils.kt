package com.base64.tool.util

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.documentfile.provider.DocumentFile
import java.io.IOException

object FileUtils {

    fun readText(context: Context, uri: Uri): String =
        context.contentResolver.openInputStream(uri)?.use {
            it.readBytes().toString(Charsets.UTF_8)
        } ?: throw IOException("Cannot read")

    fun readBytes(context: Context, uri: Uri): ByteArray =
        context.contentResolver.openInputStream(uri)?.use {
            it.readBytes()
        } ?: throw IOException("Cannot read")

    fun writeText(context: Context, uri: Uri, text: String) {
        context.contentResolver.openOutputStream(uri)?.use {
            it.write(text.toByteArray(Charsets.UTF_8))
        } ?: throw IOException("Cannot write")
    }

    fun writeBytes(context: Context, uri: Uri, bytes: ByteArray) {
        context.contentResolver.openOutputStream(uri)?.use {
            it.write(bytes)
        } ?: throw IOException("Cannot write")
    }

    /** List all files (not directories) inside a tree URI - for batch. */
    fun listFilesInTree(context: Context, treeUri: Uri): List<DocumentFile> {
        val docFile = DocumentFile.fromTreeUri(context, treeUri) ?: return emptyList()
        return docFile.listFiles().filter { it.isFile }
    }

    fun getDisplayName(context: Context, uri: Uri): String? {
        context.contentResolver.query(
            uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null
        )?.use {
            if (it.moveToFirst()) return it.getString(0)
        }
        return null
    }

    fun getSize(context: Context, uri: Uri): Long {
        context.contentResolver.query(
            uri, arrayOf(OpenableColumns.SIZE), null, null, null
        )?.use {
            if (it.moveToFirst() && !it.isNull(0)) return it.getLong(0)
        }
        return 0L
    }

    /** Create a temp file in app's cache dir, return its Uri */
    fun createCacheFile(context: Context, name: String): Uri {
        val file = java.io.File(context.cacheDir, name)
        file.parentFile?.mkdirs()
        file.createNewFile()
        return android.net.Uri.fromFile(file)
    }

    /** Human-readable file size. */
    fun formatSize(bytes: Long): String {
        if (bytes <= 0) return "0 B"
        val units = arrayOf("B", "KB", "MB", "GB")
        var size = bytes.toDouble()
        var unitIndex = 0
        while (size >= 1024 && unitIndex < units.lastIndex) {
            size /= 1024
            unitIndex++
        }
        return if (unitIndex == 0) "${bytes} B"
        else String.format("%.1f %s", size, units[unitIndex])
    }
}

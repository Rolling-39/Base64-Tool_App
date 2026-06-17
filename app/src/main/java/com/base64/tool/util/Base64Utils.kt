package com.base64.tool.util

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException

object Base64Utils {

    // MUST be a multiple of 3: Base64 encodes 3 bytes -> 4 chars.
    // A non-multiple-of-3 chunk produces mid-stream padding which corrupts
    // the concatenated output. 24576 = 8192*3 is safe.
    private const val CHUNK_SIZE = 24576

    /** Encode a plain text string to Base64. */
    fun encodeText(input: String): String =
        java.util.Base64.getEncoder().encodeToString(input.toByteArray(Charsets.UTF_8))

    /**
     * Encode a file (via SAF Uri) to a Base64 STRING held fully in memory.
     * Used by single Encode screen (result is displayed + copied).
     * Caller MUST check file size first (large-file warning).
     *
     * NOTE: We read the entire file into memory before encoding because
     * InputStream.read() is NOT guaranteed to fill the buffer, and encoding
     * partial chunks (not multiples of 3 bytes) independently produces
     * corrupted Base64 with mid-stream padding. Since the large-file threshold
     * is 10MB, holding the file in memory is safe.
     */
    suspend fun encodeFileToString(context: Context, uri: Uri): String =
        withContext(Dispatchers.IO) {
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: throw IOException("Cannot open input stream")
            java.util.Base64.getEncoder().encodeToString(bytes)
        }

    /**
     * Stream-encode inputUri -> outputUri (Base64 written to file, NOT held in memory).
     * Used by batch encrypt to avoid OOM on many/large files.
     */
    suspend fun encodeStream(context: Context, inputUri: Uri, outputUri: Uri) =
        withContext(Dispatchers.IO) {
            context.contentResolver.openInputStream(inputUri)?.use { input ->
                context.contentResolver.openOutputStream(outputUri)?.use { rawOut ->
                    java.util.Base64.getEncoder().wrap(rawOut).use { encOut ->
                        input.copyTo(encOut)
                    }
                } ?: throw IOException("Cannot open output stream")
            } ?: throw IOException("Cannot open input stream")
        }

    /**
     * Decode a Base64 STRING to bytes (held in memory). Pre-cleans whitespace first.
     * Used by single Decode screen.
     */
    suspend fun decode(base64: String): ByteArray = withContext(Dispatchers.IO) {
        val cleaned = cleanBase64(base64)
        try {
            java.util.Base64.getDecoder().decode(cleaned)
        } catch (e: IllegalArgumentException) {
            // Fallback: URL-safe alphabet (- and _ instead of + and /)
            java.util.Base64.getUrlDecoder().decode(cleaned)
        }
    }

    /**
     * Stream-decode a Base64 .txt file -> output binary file (NOT held in memory).
     * Used by batch decrypt.
     */
    suspend fun decodeStream(context: Context, inputUri: Uri, outputUri: Uri) =
        withContext(Dispatchers.IO) {
            context.contentResolver.openInputStream(inputUri)?.use { input ->
                context.contentResolver.openOutputStream(outputUri)?.use { rawOut ->
                    java.util.Base64.getDecoder().wrap(input).use { decIn ->
                        decIn.copyTo(rawOut)
                    }
                } ?: throw IOException("Cannot open output stream")
            } ?: throw IOException("Cannot open input stream")
        }

    /** Remove whitespace/newlines that users may paste in. */
    fun cleanBase64(input: String): String =
        input.trim().replace(Regex("[\\s\\r\\n]+"), "")

    /** Validate Base64 (basic - check charset + length multiple of 4). */
    fun isValidBase64(input: String): Boolean {
        val cleaned = cleanBase64(input)
        if (cleaned.isEmpty() || cleaned.length % 4 != 0) return false
        return Regex("^[A-Za-z0-9+/]+={0,2}$").matches(cleaned) ||
            Regex("^[A-Za-z0-9\\-_]+={0,2}$").matches(cleaned)
    }
}

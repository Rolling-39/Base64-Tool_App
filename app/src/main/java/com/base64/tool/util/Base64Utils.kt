package com.base64.tool.util

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException

/** Progress callback: current bytes processed, total bytes, percentage (0-100) */
typealias ProgressCallback = (done: Long, total: Long, percent: Int) -> Unit

object Base64Utils {

    private const val CHUNK_SIZE = 524288 // 512KB — balance speed vs progress granularity

    /** Encode a plain text string to Base64. */
    fun encodeText(input: String): String =
        java.util.Base64.getEncoder().encodeToString(input.toByteArray(Charsets.UTF_8))

    /**
     * Stream-encode inputUri -> outputUri with progress callback.
     * Reads in chunks, writes through Base64 encoder wrapper, reports progress.
     */
    suspend fun encodeStream(
        context: Context,
        inputUri: Uri,
        outputUri: Uri,
        totalBytes: Long = 0,  // 0 = auto from available()
        onProgress: ProgressCallback? = null
    ) = withContext(Dispatchers.IO) {
        val inputStream = context.contentResolver.openInputStream(inputUri)
            ?: throw IOException("Cannot open input stream")
        val rawOut = context.contentResolver.openOutputStream(outputUri)
            ?: throw IOException("Cannot open output stream")

        val total = if (totalBytes > 0) totalBytes
            else inputStream.available().coerceAtLeast(0).toLong()

        var carry = ByteArray(0)
        var inputDone = 0L
        var lastPct = 0
        val encoder = java.util.Base64.getEncoder()
        val readBuf = ByteArray(CHUNK_SIZE)

        inputStream.use { input ->
            rawOut.use { out ->
                var n: Int
                while (input.read(readBuf).also { n = it } != -1) {
                    val combined = if (carry.isNotEmpty()) {
                        val c = ByteArray(carry.size + n)
                        System.arraycopy(carry, 0, c, 0, carry.size)
                        System.arraycopy(readBuf, 0, c, carry.size, n)
                        c
                    } else readBuf.copyOf(n)
                    val blockSize = (combined.size / 3) * 3
                    if (blockSize > 0) {
                        out.write(encoder.encodeToString(combined.copyOf(blockSize)).toByteArray())
                    }
                    carry = if (blockSize < combined.size)
                        combined.copyOfRange(blockSize, combined.size)
                    else ByteArray(0)
                    inputDone += n
                    val pct = if (total > 0) ((inputDone * 100) / total).toInt() else 100
                    if (pct > lastPct) { lastPct = pct; onProgress?.invoke(inputDone, total, pct) }
                }
                if (carry.isNotEmpty()) out.write(encoder.encodeToString(carry).toByteArray())
            }
        }
    }

    /**
     * Stream-decode Base64 inputUri -> binary outputUri with progress callback.
     * Uses manual chunked decode (much faster than wrap() on Android).
     */
    suspend fun decodeStream(
        context: Context,
        inputUri: Uri,
        outputUri: Uri,
        totalBytes: Long = 0,
        onProgress: ProgressCallback? = null
    ) = withContext(Dispatchers.IO) {
        val inputStream = context.contentResolver.openInputStream(inputUri)
            ?: throw IOException("Cannot open input stream")
        val rawOut = context.contentResolver.openOutputStream(outputUri)
            ?: throw IOException("Cannot open output stream")

        val total = if (totalBytes > 0) totalBytes
            else inputStream.available().coerceAtLeast(0).toLong()

        var remainder = ByteArray(0)
        var inputDone = 0L
        var lastPct = 0
        val decoder = java.util.Base64.getDecoder()
        val readBuf = ByteArray(CHUNK_SIZE)

        inputStream.use { input ->
            rawOut.use { out ->
                var n: Int
                while (input.read(readBuf).also { n = it } != -1) {
                    // Combine previous remainder with new data
                    val combined = if (remainder.isNotEmpty()) {
                        val c = ByteArray(remainder.size + n)
                        System.arraycopy(remainder, 0, c, 0, remainder.size)
                        System.arraycopy(readBuf, 0, c, remainder.size, n)
                        c
                    } else {
                        readBuf.copyOf(n)
                    }
                    // Decode in multi-block chunks (Base64 block = 4 chars)
                    val blockSize = (combined.size / 4) * 4
                    if (blockSize > 0) {
                        val toDecode = combined.copyOf(blockSize)
                        val decoded = decoder.decode(toDecode)
                        out.write(decoded)
                    }
                    // Save unaligned bytes for next chunk
                    remainder = if (blockSize < combined.size) {
                        combined.copyOfRange(blockSize, combined.size)
                    } else ByteArray(0)

                    inputDone += n
                    val pct = if (total > 0) ((inputDone * 100) / total).toInt() else 100
                    if (pct > lastPct) {
                        lastPct = pct
                        onProgress?.invoke(inputDone, total, pct)
                    }
                }
                // Decode final remainder
                if (remainder.isNotEmpty()) {
                    out.write(decoder.decode(remainder))
                }
            }
        }
    }

    /**
     * Encode a file to Base64 String (small files only, for text display).
     */
    suspend fun encodeFileToString(context: Context, uri: Uri): String =
        withContext(Dispatchers.IO) {
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: throw IOException("Cannot open input stream")
            java.util.Base64.getEncoder().encodeToString(bytes)
        }

    /**
     * Decode a Base64 STRING to bytes (held in memory).
     * Used by single Decode screen for text mode.
     */
    suspend fun decode(base64: String): ByteArray = withContext(Dispatchers.IO) {
        val cleaned = cleanBase64(base64)
        try {
            java.util.Base64.getDecoder().decode(cleaned)
        } catch (e: IllegalArgumentException) {
            java.util.Base64.getUrlDecoder().decode(cleaned)
        }
    }

    /** Remove whitespace/newlines that users may paste in. */
    fun cleanBase64(input: String): String =
        input.trim().replace(Regex("[\\s\\r\\n]+"), "")

    /** Validate Base64 format. */
    fun isValidBase64(input: String): Boolean {
        val cleaned = cleanBase64(input)
        if (cleaned.isEmpty() || cleaned.length % 4 != 0) return false
        return Regex("^[A-Za-z0-9+/]+={0,2}$").matches(cleaned) ||
            Regex("^[A-Za-z0-9\\-_]+={0,2}$").matches(cleaned)
    }
}

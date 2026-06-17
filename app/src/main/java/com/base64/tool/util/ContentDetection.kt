package com.base64.tool.util

object ContentDetection {

    private const val SAMPLE_SIZE = 8192

    enum class Type { TEXT, BINARY }

    /**
     * Heuristic: detect whether the given bytes represent readable text or binary data.
     * Algorithm:
     * 1. If any null byte in sample -> binary
     * 2. Try UTF-8 decode; if it throws -> binary
     * 3. Count control characters (excluding \t \n \r); if >5% -> binary
     */
    fun detect(bytes: ByteArray): Type {
        if (bytes.isEmpty()) return Type.TEXT
        val sampleSize = minOf(bytes.size, SAMPLE_SIZE)

        // 1. Null byte check
        for (i in 0 until sampleSize) {
            if (bytes[i] == 0.toByte()) return Type.BINARY
        }

        // 2. Try UTF-8 decode
        val sample = bytes.copyOfRange(0, sampleSize)
        val decoded: String = try {
            String(sample, Charsets.UTF_8)
        } catch (e: Exception) {
            return Type.BINARY
        }

        // 3. Count control characters
        var controlCount = 0
        for (c in decoded) {
            val code = c.code
            if (code < 0x20 && c != '\t' && c != '\n' && c != '\r') {
                controlCount++
            } else if (code == 0x7F) {
                controlCount++
            }
        }

        return if (controlCount.toFloat() / sampleSize > 0.05f) Type.BINARY else Type.TEXT
    }
}

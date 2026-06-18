package com.base64.tool.util

object ContentDetection {

    private const val SAMPLE_SIZE = 8192

    enum class Type { TEXT, BINARY }

    /**
     * Heuristic: detect whether bytes represent readable text or binary data.
     */
    fun detect(bytes: ByteArray): Type {
        if (bytes.isEmpty()) return Type.TEXT
        val sampleSize = minOf(bytes.size, SAMPLE_SIZE)

        for (i in 0 until sampleSize) {
            if (bytes[i] == 0.toByte()) return Type.BINARY
        }

        val sample = bytes.copyOfRange(0, sampleSize)
        try {
            String(sample, Charsets.UTF_8)
        } catch (e: Exception) {
            return Type.BINARY
        }

        var controlCount = 0
        for (c in String(sample, Charsets.UTF_8)) {
            val code = c.code
            if (code < 0x20 && c != '\t' && c != '\n' && c != '\r') controlCount++
            else if (code == 0x7F) controlCount++
        }
        return if (controlCount.toFloat() / sampleSize > 0.05f) Type.BINARY else Type.TEXT
    }

    /**
     * Detect file extension from magic bytes. Returns "" if unknown.
     * Supports 30+ formats: images, documents, archives, audio, video, executables.
     */
    fun detectExtension(bytes: ByteArray): String {
        if (bytes.size < 4) return ""

        // ── Images ──
        if (bytes.size >= 3 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte()) return "jpg"
        if (bytes.size >= 4 && bytes[0] == 0x89.toByte() && bytes[1] == 0x50.toByte() && bytes[2] == 0x4E.toByte() && bytes[3] == 0x47.toByte()) return "png"
        if (bytes.size >= 4 && bytes[0] == 0x47.toByte() && bytes[1] == 0x49.toByte() && bytes[2] == 0x46.toByte() && bytes[3] == 0x38.toByte()) return "gif"
        if (bytes.size >= 4 && bytes[0] == 0x52.toByte() && bytes[1] == 0x49.toByte() && bytes[2] == 0x46.toByte() && bytes[3] == 0x46.toByte()) return "webp"
        if (bytes.size >= 2 && bytes[0] == 0x42.toByte() && bytes[1] == 0x4D.toByte()) return "bmp"
        if (bytes.size >= 4 && bytes[0] == 0x00.toByte() && bytes[1] == 0x00.toByte() && bytes[2] == 0x01.toByte() && bytes[3] == 0x00.toByte()) return "ico"
        if (bytes.size >= 4 && bytes[0] == 0x49.toByte() && bytes[1] == 0x49.toByte() && bytes[2] == 0x2A.toByte() && bytes[3] == 0x00.toByte()) return "tiff"
        if (bytes.size >= 4 && bytes[0] == 0x4D.toByte() && bytes[1] == 0x4D.toByte() && bytes[2] == 0x00.toByte() && bytes[3] == 0x2A.toByte()) return "tiff"

        // ── Documents ──
        if (bytes[0] == 0x25.toByte() && bytes[1] == 0x50.toByte() && bytes[2] == 0x44.toByte() && bytes[3] == 0x46.toByte()) return "pdf"
        if (bytes.size >= 4 && bytes[0] == 0x50.toByte() && bytes[1] == 0x4B.toByte() && bytes[2] == 0x03.toByte() && bytes[3] == 0x04.toByte()) {
            // PKZIP — check for Office sub-signatures
            if (bytes.size > 30) {
                val slice = bytes.copyOfRange(30, minOf(bytes.size, 50))
                val s = String(slice, Charsets.ISO_8859_1)
                if (s.contains("xl/workbook") || s.contains("xl/worksheets")) return "xlsx"
                if (s.contains("word/document")) return "docx"
                if (s.contains("ppt/slides")) return "pptx"
            }
            return "zip"
        }
        if (bytes.size >= 3 && bytes[0] == 0xD0.toByte() && bytes[1] == 0xCF.toByte() && bytes[2] == 0x11.toByte()) return "doc" // OLE
        if (bytes.size >= 8 && bytes[0] == 0xD0.toByte() && bytes[1] == 0xCF.toByte() && bytes[2] == 0x11.toByte() && bytes[3] == 0xE0.toByte()) return "xls"

        // ── Audio ──
        if (bytes.size >= 4 && bytes[0] == 0x66.toByte() && bytes[1] == 0x4C.toByte() && bytes[2] == 0x61.toByte() && bytes[3] == 0x43.toByte()) return "flac"
        if (bytes.size >= 4 && bytes[0] == 0x4F.toByte() && bytes[1] == 0x67.toByte() && bytes[2] == 0x67.toByte() && bytes[3] == 0x53.toByte()) return "ogg"
        if (bytes.size >= 3 && bytes[0] == 0x49.toByte() && bytes[1] == 0x44.toByte() && bytes[2] == 0x33.toByte()) return "mp3"
        if (bytes.size >= 2 && bytes[0] == 0xFF.toByte() && (bytes[1].toInt() and 0xE0) == 0xE0) return "mp3"
        if (bytes.size >= 4 && bytes[0] == 0x52.toByte() && bytes[1] == 0x49.toByte() && bytes[2] == 0x46.toByte() && bytes[3] == 0x46.toByte()) {
            // RIFF — could be WAV, AVI, or WEBP (handled above)
            if (bytes.size >= 12) {
                val sub = String(bytes, 8, 4, Charsets.ISO_8859_1)
                if (sub == "WAVE") return "wav"
                if (sub == "AVI ") return "avi"
            }
        }

        // ── Video ──
        if (bytes.size >= 4 && bytes[0] == 0x00.toByte() && bytes[1] == 0x00.toByte() && bytes[2] == 0x00.toByte() && (bytes.size < 5 || bytes[4] == 0x66.toByte())) {
            if (bytes.size >= 8 && bytes[4] == 0x66.toByte() && bytes[5] == 0x74.toByte() && bytes[6] == 0x79.toByte() && bytes[7] == 0x70.toByte()) {
                val ftyp = String(bytes, 8, 4, Charsets.ISO_8859_1)
                return when (ftyp) {
                    "mp42", "isom" -> "mp4"
                    "qt  " -> "mov"
                    "M4A " -> "m4a"
                    else -> "mp4"
                }
            }
        }
        if (bytes.size >= 4 && bytes[0] == 0x1A.toByte() && bytes[1] == 0x45.toByte() && bytes[2] == 0xDF.toByte() && bytes[3] == 0xA3.toByte()) return "webm"
        if (bytes.size >= 4 && bytes[0] == 0x46.toByte() && bytes[1] == 0x4C.toByte() && bytes[2] == 0x56.toByte() && bytes[3] == 0x01.toByte()) return "flv"

        // ── Archives ──
        if (bytes.size >= 2 && bytes[0] == 0x1F.toByte() && bytes[1] == 0x8B.toByte()) return "gz"
        if (bytes.size >= 5 && bytes[0] == 0x42.toByte() && bytes[1] == 0x5A.toByte() && bytes[2] == 0x68.toByte()) return "bz2"
        if (bytes.size >= 6 && bytes[0] == 0x37.toByte() && bytes[1] == 0x7A.toByte() && bytes[2] == 0xBC.toByte()) return "7z"
        if (bytes.size >= 5 && bytes[0] == 0x52.toByte() && bytes[1] == 0x61.toByte() && bytes[2] == 0x72.toByte() && bytes[3] == 0x21.toByte()) return "rar"
        if (bytes.size >= 5 && bytes[0] == 0xFD.toByte() && bytes[1] == 0x37.toByte() && bytes[2] == 0x7A.toByte() && bytes[3] == 0x58.toByte()) return "xz"

        // ── Executables ──
        if (bytes[0] == 0x4D.toByte() && bytes[1] == 0x5A.toByte()) return "exe"
        if (bytes.size >= 4 && bytes[0] == 0x7F.toByte() && bytes[1] == 0x45.toByte() && bytes[2] == 0x4C.toByte() && bytes[3] == 0x46.toByte()) return "elf"

        // ── Fonts ──
        if (bytes.size >= 4 && bytes[0] == 0x00.toByte() && bytes[1] == 0x01.toByte() && bytes[2] == 0x00.toByte() && bytes[3] == 0x00.toByte()) return "ttf"
        if (bytes.size >= 4 && String(bytes, 0, 4, Charsets.ISO_8859_1) == "OTTO") return "otf"

        // ── Code / Data ──
        if (bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()) return "txt"
        if (bytes[0] == 0x3C.toByte() && (bytes[1] == 0x3F.toByte() || bytes[1] == 0x21.toByte())) return "xml"
        if (bytes.size >= 5 && bytes[0] == 0x3C.toByte() && bytes[1] == 0x68.toByte() && bytes[2] == 0x74.toByte() && bytes[3] == 0x6D.toByte() && bytes[4] == 0x6C.toByte()) return "html"
        if (bytes.size >= 4 && bytes[0] == 0x3C.toByte() && bytes[1] == 0x21.toByte() && bytes[2] == 0x44.toByte() && bytes[3] == 0x4F.toByte()) return "html"
        if (bytes.size >= 5 && bytes[0] == 0x53.toByte() && bytes[1] == 0x51.toByte() && bytes[2] == 0x4C.toByte() && bytes[3] == 0x69.toByte() && bytes[4] == 0x74.toByte()) return "db"
        if (bytes.size >= 4 && bytes[0] == 0x53.toByte() && bytes[1] == 0x51.toByte() && bytes[2] == 0x4C.toByte() && bytes[3] == 0x69.toByte()) return "db"

        // ── JSON (common) ──
        if (bytes[0] == 0x7B.toByte() && (bytes[1] == 0x22.toByte() || bytes[1] == 0x0A.toByte() || bytes[1] == 0x0D.toByte())) return "json"
        if (bytes[0] == 0x5B.toByte() && (bytes[1] == 0x7B.toByte() || bytes[1] == 0x22.toByte())) return "json"

        // ── SVG ──
        if (bytes.size >= 4 && bytes[0] == 0x3C.toByte() && bytes[1] == 0x73.toByte() && bytes[2] == 0x76.toByte() && bytes[3] == 0x67.toByte()) return "svg"

        return ""
    }

    /** Strip .txt suffix to recover original filename */
    fun stripTxtSuffix(filename: String): String {
        return if (filename.lowercase().endsWith(".txt"))
            filename.substring(0, filename.length - 4)
        else filename
    }
}

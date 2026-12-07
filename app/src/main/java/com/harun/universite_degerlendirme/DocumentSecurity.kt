package com.harun.universite_degerlendirme

object DocumentSecurity {
    const val MAX_TRANSCRIPT_BYTES = 250 * 1024
    const val MAX_STUDENT_DOCUMENT_BYTES = 250 * 1024

    val allowedMimeTypes = setOf(
        "application/pdf",
        "image/jpeg",
        "image/png"
    )

    fun fileNameMatchesMime(fileName: String, mimeType: String): Boolean {
        val extension = fileName.substringAfterLast('.', "").lowercase()
        return when (mimeType) {
            "application/pdf" -> extension == "pdf"
            "image/jpeg" -> extension == "jpg" || extension == "jpeg"
            "image/png" -> extension == "png"
            else -> false
        }
    }

    fun hasValidSignature(bytes: ByteArray, mimeType: String): Boolean = when (mimeType) {
        "application/pdf" -> isPdf(bytes)
        "image/jpeg" -> isJpeg(bytes)
        "image/png" -> isPng(bytes)
        else -> false
    }

    private fun isPdf(bytes: ByteArray): Boolean {
        if (bytes.size < 10 || !bytes.copyOfRange(0, 5)
                .contentEquals("%PDF-".toByteArray(Charsets.US_ASCII))) return false
        val tailStart = (bytes.size - 4096).coerceAtLeast(0)
        return bytes.copyOfRange(tailStart, bytes.size)
            .toString(Charsets.ISO_8859_1)
            .contains("%%EOF")
    }

    private fun isJpeg(bytes: ByteArray): Boolean =
        bytes.size >= 4 &&
            bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte() &&
            bytes[bytes.lastIndex - 1] == 0xFF.toByte() && bytes.last() == 0xD9.toByte()

    private fun isPng(bytes: ByteArray): Boolean {
        val header = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
        val trailer = byteArrayOf(
            0x00, 0x00, 0x00, 0x00, 0x49, 0x45, 0x4E, 0x44,
            0xAE.toByte(), 0x42, 0x60, 0x82.toByte()
        )
        return bytes.size >= header.size + trailer.size &&
            bytes.copyOfRange(0, header.size).contentEquals(header) &&
            bytes.copyOfRange(bytes.size - trailer.size, bytes.size).contentEquals(trailer)
    }
}

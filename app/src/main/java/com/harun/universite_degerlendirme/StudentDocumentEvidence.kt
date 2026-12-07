package com.harun.universite_degerlendirme

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import java.io.ByteArrayOutputStream

object StudentDocumentEvidence {
    data class Prepared(
        val bytes: ByteArray,
        val contentType: String,
    )

    fun prepare(context: Context, uri: Uri): Prepared? {
        val resolver = context.contentResolver
        val contentType = resolver.getType(uri).orEmpty().ifBlank {
            if (uri.toString().endsWith(".pdf", ignoreCase = true)) "application/pdf"
            else "image/jpeg"
        }
        if (contentType !in DocumentSecurity.allowedMimeTypes) return null

        if (contentType == "application/pdf") {
            val bytes = readWithinLimit(context, uri) ?: return null
            return bytes.takeIf { DocumentSecurity.hasValidSignature(it, contentType) }
                ?.let { Prepared(it, contentType) }
        }

        val bitmap = resolver.openInputStream(uri)?.use(BitmapFactory::decodeStream) ?: return null
        val oriented = rotateIfNeeded(context, uri, bitmap)
        val scaled = scaleToFit(oriented, 1800)
        if (oriented !== bitmap) bitmap.recycle()
        if (scaled !== oriented) oriented.recycle()

        var quality = 90
        var bytes: ByteArray
        do {
            bytes = ByteArrayOutputStream().use { output ->
                scaled.compress(Bitmap.CompressFormat.JPEG, quality, output)
                output.toByteArray()
            }
            quality -= 8
        } while (bytes.size > DocumentSecurity.MAX_STUDENT_DOCUMENT_BYTES && quality >= 50)
        scaled.recycle()

        return bytes
            .takeIf { it.isNotEmpty() && it.size <= DocumentSecurity.MAX_STUDENT_DOCUMENT_BYTES }
            ?.let { Prepared(it, "image/jpeg") }
    }

    private fun readWithinLimit(context: Context, uri: Uri): ByteArray? = runCatching {
        context.contentResolver.openInputStream(uri)?.use { input ->
            val output = ByteArrayOutputStream()
            val buffer = ByteArray(8 * 1024)
            var total = 0
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                total += count
                if (total > DocumentSecurity.MAX_STUDENT_DOCUMENT_BYTES) return null
                output.write(buffer, 0, count)
            }
            output.toByteArray()
        }
    }.getOrNull()

    private fun rotateIfNeeded(context: Context, uri: Uri, bitmap: Bitmap): Bitmap {
        val rotation = runCatching {
            context.contentResolver.openFileDescriptor(uri, "r")?.use { descriptor ->
                when (ExifInterface(descriptor.fileDescriptor).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL,
                )) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                    else -> 0f
                }
            } ?: 0f
        }.getOrDefault(0f)
        if (rotation == 0f) return bitmap
        return Bitmap.createBitmap(
            bitmap,
            0,
            0,
            bitmap.width,
            bitmap.height,
            Matrix().apply { postRotate(rotation) },
            true,
        )
    }

    private fun scaleToFit(bitmap: Bitmap, maxDimension: Int): Bitmap {
        val largest = maxOf(bitmap.width, bitmap.height)
        if (largest <= maxDimension) return bitmap
        val ratio = maxDimension.toFloat() / largest
        return Bitmap.createScaledBitmap(
            bitmap,
            (bitmap.width * ratio).toInt().coerceAtLeast(1),
            (bitmap.height * ratio).toInt().coerceAtLeast(1),
            true,
        )
    }
}

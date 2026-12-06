package com.harun.universite_degerlendirme

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlin.math.max

object StudentDocumentBarcodeReader {
    fun scan(
        context: Context,
        uri: Uri,
        onSuccess: (String) -> Unit,
        onFailure: () -> Unit,
    ) {
        val bitmap = runCatching { loadBitmap(context, uri) }.getOrNull()
        if (bitmap == null) {
            onFailure()
            return
        }

        val options = BarcodeScannerOptions.Builder()
            .setBarcodeFormats(Barcode.FORMAT_ALL_FORMATS)
            .build()
        val scanner = BarcodeScanning.getClient(options)
        val inputImage = InputImage.fromBitmap(bitmap, 0)
        scanner.process(inputImage)
            .addOnSuccessListener { barcodes ->
                val code = barcodes.asSequence()
                    .mapNotNull { BarcodeValueParser.extract(it.rawValue.orEmpty()) }
                    .sortedWith(
                        compareByDescending<String> { it.startsWith("YOK") }
                            .thenByDescending { it.length }
                    )
                    .firstOrNull()
                if (code == null) {
                    scanner.close()
                    scanPrintedText(inputImage, bitmap, onSuccess, onFailure)
                } else {
                    onSuccess(code)
                    scanner.close()
                    bitmap.recycle()
                }
            }
            .addOnFailureListener {
                scanner.close()
                scanPrintedText(inputImage, bitmap, onSuccess, onFailure)
            }
    }

    private fun scanPrintedText(
        image: InputImage,
        bitmap: Bitmap,
        onSuccess: (String) -> Unit,
        onFailure: () -> Unit,
    ) {
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        recognizer.process(image)
            .addOnSuccessListener { result ->
                val code = BarcodeValueParser.extract(result.text)
                if (code == null) onFailure() else onSuccess(code)
            }
            .addOnFailureListener { onFailure() }
            .addOnCompleteListener {
                recognizer.close()
                bitmap.recycle()
            }
    }

    private fun loadBitmap(context: Context, uri: Uri): Bitmap {
        val mimeType = context.contentResolver.getType(uri).orEmpty()
        return if (mimeType == "application/pdf") {
            renderPdfFirstPage(context, uri)
        } else {
            val source = ImageDecoder.createSource(context.contentResolver, uri)
            ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val width = info.size.width
                val height = info.size.height
                val longest = max(width, height)
                if (longest > MAX_SCAN_DIMENSION) {
                    val ratio = MAX_SCAN_DIMENSION.toFloat() / longest
                    decoder.setTargetSize((width * ratio).toInt(), (height * ratio).toInt())
                }
            }
        }
    }

    private fun renderPdfFirstPage(context: Context, uri: Uri): Bitmap {
        val descriptor = requireNotNull(
            context.contentResolver.openFileDescriptor(uri, "r")
        )
        descriptor.use { file ->
            PdfRenderer(file).use { renderer ->
                require(renderer.pageCount > 0)
                renderer.openPage(0).use { page ->
                    val scale = minOf(
                        MAX_SCAN_DIMENSION.toFloat() / page.width,
                        MAX_SCAN_DIMENSION.toFloat() / page.height,
                        2f,
                    )
                    val bitmap = Bitmap.createBitmap(
                        (page.width * scale).toInt(),
                        (page.height * scale).toInt(),
                        Bitmap.Config.ARGB_8888,
                    )
                    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    return bitmap
                }
            }
        }
    }

    private const val MAX_SCAN_DIMENSION = 2560
}

object BarcodeValueParser {
    private val yokDocumentCode = Regex("(?i)YOK[A-Z0-9]{4,61}")
    private val digitGroup = Regex("\\d{4,64}")

    fun extract(rawValue: String): String? {
        val trimmed = rawValue.trim()
        yokDocumentCode.find(trimmed)?.value?.let { return it.uppercase() }
        if (SecurityValidators.isValidBarcode(trimmed)) {
            return trimmed.uppercase()
        }
        return digitGroup.findAll(trimmed)
            .map { it.value }
            .maxByOrNull { it.length }
    }
}

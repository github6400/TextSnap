package com.textsnap.app.pdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.pdf.PdfDocument
import com.textsnap.app.ocr.ImageUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PdfGenerator @Inject constructor() {

    /**
     * Generates a multi-page A4-proportioned PDF from scanned image paths using native PdfDocument.
     */
    suspend fun createPdfFromImagePaths(
        context: Context,
        imagePaths: List<String>,
        fileNamePrefix: String = "TextSnap_Scan"
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            require(imagePaths.isNotEmpty()) { "At least one scanned page is required" }

            val pdfDir = File(context.filesDir, "pdfs").apply { if (!exists()) mkdirs() }
            val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val outputFile = File(pdfDir, "${fileNamePrefix}_$timestamp.pdf")

            val pdfDocument = PdfDocument()
            val pageWidth = 1240 // 150 DPI A4 width
            val pageHeight = 1754 // 150 DPI A4 height
            val margin = 36

            try {
                imagePaths.forEachIndexed { index, path ->
                    val bitmap = ImageUtils.loadCorrectedBitmapFromFile(path) ?: return@forEachIndexed
                    val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, index + 1).create()
                    val page = pdfDocument.startPage(pageInfo)
                    val canvas: Canvas = page.canvas
                    canvas.drawColor(Color.WHITE)

                    val availW = pageWidth - margin * 2
                    val availH = pageHeight - margin * 2
                    val scale = minOf(
                        availW.toFloat() / bitmap.width.coerceAtLeast(1),
                        availH.toFloat() / bitmap.height.coerceAtLeast(1)
                    )
                    val drawW = (bitmap.width * scale).toInt()
                    val drawH = (bitmap.height * scale).toInt()
                    val left = (pageWidth - drawW) / 2
                    val top = (pageHeight - drawH) / 2

                    val destRect = Rect(left, top, left + drawW, top + drawH)
                    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
                    canvas.drawBitmap(bitmap, null, destRect, paint)
                    bitmap.recycle()
                    pdfDocument.finishPage(page)
                }

                FileOutputStream(outputFile).use { out ->
                    pdfDocument.writeTo(out)
                }
            } finally {
                pdfDocument.close()
            }
            outputFile
        }
    }
}

package com.textsnap.app.ocr

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PointF
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt

enum class DocumentFilter(val label: String) {
    ORIGINAL("Original"),
    MAGIC_COLOR("Enhanced"),
    GRAYSCALE("Grayscale"),
    HIGH_CONTRAST_BW("B&W Crisp")
}

object ImageProcessor {

    suspend fun rotate90(bitmap: Bitmap): Bitmap = withContext(Dispatchers.Default) {
        val matrix = Matrix().apply { postRotate(90f) }
        Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    suspend fun cropNormalized(
        bitmap: Bitmap,
        leftNorm: Float,
        topNorm: Float,
        rightNorm: Float,
        bottomNorm: Float
    ): Bitmap = withContext(Dispatchers.Default) {
        val x = (leftNorm.coerceIn(0f, 0.95f) * bitmap.width).roundToInt()
        val y = (topNorm.coerceIn(0f, 0.95f) * bitmap.height).roundToInt()
        val r = (rightNorm.coerceIn(leftNorm + 0.05f, 1f) * bitmap.width).roundToInt()
        val b = (bottomNorm.coerceIn(topNorm + 0.05f, 1f) * bitmap.height).roundToInt()
        val w = (r - x).coerceAtLeast(16)
        val h = (b - y).coerceAtLeast(16)
        Bitmap.createBitmap(bitmap, x, y, w.coerceAtMost(bitmap.width - x), h.coerceAtMost(bitmap.height - y))
    }

    /**
     * Applies 4-point perspective correction using Android's Matrix.setPolyToPoly.
     * Corners order: Top-Left, Top-Right, Bottom-Right, Bottom-Left (normalized 0..1).
     */
    suspend fun perspectiveWarp(
        bitmap: Bitmap,
        cornersNormalized: List<PointF>
    ): Bitmap = withContext(Dispatchers.Default) {
        if (cornersNormalized.size != 4) return@withContext bitmap
        val w = bitmap.width.toFloat()
        val h = bitmap.height.toFloat()
        val tl = PointF(cornersNormalized[0].x * w, cornersNormalized[0].y * h)
        val tr = PointF(cornersNormalized[1].x * w, cornersNormalized[1].y * h)
        val br = PointF(cornersNormalized[2].x * w, cornersNormalized[2].y * h)
        val bl = PointF(cornersNormalized[3].x * w, cornersNormalized[3].y * h)

        val outW = max(hypot(tr.x - tl.x, tr.y - tl.y), hypot(br.x - bl.x, br.y - bl.y))
            .roundToInt().coerceIn(64, 2400)
        val outH = max(hypot(bl.x - tl.x, bl.y - tl.y), hypot(br.x - tr.x, br.y - tr.y))
            .roundToInt().coerceIn(64, 3200)

        val src = floatArrayOf(tl.x, tl.y, tr.x, tr.y, br.x, br.y, bl.x, bl.y)
        val dst = floatArrayOf(0f, 0f, outW.toFloat(), 0f, outW.toFloat(), outH.toFloat(), 0f, outH.toFloat())

        val matrix = Matrix()
        matrix.setPolyToPoly(src, 0, dst, 0, 4)

        val output = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(bitmap, matrix, paint)
        output
    }

    suspend fun applyFilter(bitmap: Bitmap, filter: DocumentFilter): Bitmap =
        withContext(Dispatchers.Default) {
            if (filter == DocumentFilter.ORIGINAL) return@withContext bitmap

            val output = Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(output)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)

            val cm = when (filter) {
                DocumentFilter.ORIGINAL -> ColorMatrix()
                DocumentFilter.MAGIC_COLOR -> {
                    // Boost contrast & slight brightness for crisp document text
                    val contrast = 1.35f
                    val translate = (-0.5f * contrast + 0.5f) * 255f + 12f
                    ColorMatrix(
                        floatArrayOf(
                            contrast, 0f, 0f, 0f, translate,
                            0f, contrast, 0f, 0f, translate,
                            0f, 0f, contrast, 0f, translate,
                            0f, 0f, 0f, 1f, 0f
                        )
                    )
                }
                DocumentFilter.GRAYSCALE -> {
                    ColorMatrix().apply { setSaturation(0f) }
                }
                DocumentFilter.HIGH_CONTRAST_BW -> {
                    val gray = ColorMatrix().apply { setSaturation(0f) }
                    val contrast = 2.2f
                    val translate = (-0.5f * contrast + 0.5f) * 255f + 20f
                    val boost = ColorMatrix(
                        floatArrayOf(
                            contrast, 0f, 0f, 0f, translate,
                            0f, contrast, 0f, 0f, translate,
                            0f, 0f, contrast, 0f, translate,
                            0f, 0f, 0f, 1f, 0f
                        )
                    )
                    gray.postConcat(boost)
                    gray
                }
            }

            paint.colorFilter = ColorMatrixColorFilter(cm)
            canvas.drawBitmap(bitmap, 0f, 0f, paint)
            output
        }

    /**
     * Lightweight document boundary detection using luminance gradient scanning on a downsampled thumbnail.
     * Returns 4 normalized corners (TL, TR, BR, BL) defaulting to a clean 6% margin inset if no sharp edge found.
     */
    suspend fun detectDocumentBounds(bitmap: Bitmap): List<PointF> = withContext(Dispatchers.Default) {
        val thumbW = 120
        val thumbH = ((bitmap.height.toFloat() / bitmap.width.coerceAtLeast(1)) * thumbW)
            .roundToInt().coerceIn(60, 200)
        val thumb = Bitmap.createScaledBitmap(bitmap, thumbW, thumbH, true)

        var minX = thumbW
        var minY = thumbH
        var maxX = 0
        var maxY = 0
        var edgeHits = 0

        for (y in 4 until thumbH - 4) {
            for (x in 4 until thumbW - 4) {
                val c = thumb.getPixel(x, y)
                val r = thumb.getPixel(x + 1, y)
                val b = thumb.getPixel(x, y + 1)
                val lumC = ((c shr 16 and 0xFF) * 3 + (c shr 8 and 0xFF) * 6 + (c and 0xFF)) / 10
                val lumR = ((r shr 16 and 0xFF) * 3 + (r shr 8 and 0xFF) * 6 + (r and 0xFF)) / 10
                val lumB = ((b shr 16 and 0xFF) * 3 + (b shr 8 and 0xFF) * 6 + (b and 0xFF)) / 10
                if (kotlin.math.abs(lumC - lumR) > 38 || kotlin.math.abs(lumC - lumB) > 38) {
                    if (x < minX) minX = x
                    if (y < minY) minY = y
                    if (x > maxX) maxX = x
                    if (y > maxY) maxY = y
                    edgeHits++
                }
            }
        }
        thumb.recycle()

        if (edgeHits < 40 || maxX - minX < thumbW * 0.35f || maxY - minY < thumbH * 0.35f) {
            return@withContext listOf(
                PointF(0.06f, 0.06f),
                PointF(0.94f, 0.06f),
                PointF(0.94f, 0.94f),
                PointF(0.06f, 0.94f)
            )
        }

        val left = (minX.toFloat() / thumbW).coerceIn(0.02f, 0.35f)
        val top = (minY.toFloat() / thumbH).coerceIn(0.02f, 0.35f)
        val right = (maxX.toFloat() / thumbW).coerceIn(0.65f, 0.98f)
        val bottom = (maxY.toFloat() / thumbH).coerceIn(0.65f, 0.98f)

        listOf(
            PointF(left, top),
            PointF(right, top),
            PointF(right, bottom),
            PointF(left, bottom)
        )
    }

    suspend fun saveBitmapToFile(bitmap: Bitmap, filePath: String): Boolean =
        withContext(Dispatchers.IO) {
            runCatching {
                FileOutputStream(File(filePath)).use { out ->
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 92, out)
                }
            }.isSuccess
        }
}

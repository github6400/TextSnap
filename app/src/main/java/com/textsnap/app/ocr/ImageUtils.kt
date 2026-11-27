package com.textsnap.app.ocr

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

object ImageUtils {

    private const val SCANS_DIR = "scans"
    private const val MAX_DIMENSION = 2048

    suspend fun loadCorrectedBitmapFromFile(filePath: String): Bitmap? = withContext(Dispatchers.IO) {
        val file = File(filePath)
        if (!file.exists()) return@withContext null

        val boundsOptions = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(filePath, boundsOptions)

        val sampleSize = calculateInSampleSize(
            boundsOptions.outWidth,
            boundsOptions.outHeight,
            MAX_DIMENSION,
            MAX_DIMENSION
        )

        val decodeOptions = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val bitmap = BitmapFactory.decodeFile(filePath, decodeOptions) ?: return@withContext null

        val exif = runCatching { ExifInterface(filePath) }.getOrNull()
        val orientation = exif?.getAttributeInt(
            ExifInterface.TAG_ORIENTATION,
            ExifInterface.ORIENTATION_NORMAL
        ) ?: ExifInterface.ORIENTATION_NORMAL

        rotateBitmapIfNeeded(bitmap, orientation)
    }

    suspend fun copyUriToInternalScanFile(context: Context, uri: Uri): String? = withContext(Dispatchers.IO) {
        val scansDir = File(context.filesDir, SCANS_DIR).apply { if (!exists()) mkdirs() }
        val targetFile = File(scansDir, "scan_${UUID.randomUUID()}.jpg")

        val rawBitmap = context.contentResolver.openInputStream(uri)?.use { input ->
            val bytes = input.readBytes()
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            val sampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, MAX_DIMENSION, MAX_DIMENSION)
            val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
        } ?: return@withContext null

        val orientation = context.contentResolver.openInputStream(uri)?.use { input ->
            runCatching {
                ExifInterface(input).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            }.getOrNull()
        } ?: ExifInterface.ORIENTATION_NORMAL

        val corrected = rotateBitmapIfNeeded(rawBitmap, orientation)
        FileOutputStream(targetFile).use { out ->
            corrected.compress(Bitmap.CompressFormat.JPEG, 92, out)
        }
        if (corrected !== rawBitmap) {
            rawBitmap.recycle()
        }
        corrected.recycle()
        targetFile.absolutePath
    }

    fun createNewScanFile(context: Context): File {
        val scansDir = File(context.filesDir, SCANS_DIR).apply { if (!exists()) mkdirs() }
        return File(scansDir, "scan_${UUID.randomUUID()}.jpg")
    }

    suspend fun cleanupOrphanedScans(context: Context, referencedPaths: Set<String>): Int =
        withContext(Dispatchers.IO) {
            val scansDir = File(context.filesDir, SCANS_DIR)
            if (!scansDir.exists()) return@withContext 0
            var deletedCount = 0
            scansDir.listFiles()?.forEach { file ->
                if (file.absolutePath !in referencedPaths) {
                    if (file.delete()) deletedCount++
                }
            }
            deletedCount
        }

    suspend fun getScansStorageInfo(context: Context): Pair<Int, Long> = withContext(Dispatchers.IO) {
        val scansDir = File(context.filesDir, SCANS_DIR)
        if (!scansDir.exists()) return@withContext 0 to 0L
        val files = scansDir.listFiles() ?: return@withContext 0 to 0L
        files.size to files.sumOf { it.length() }
    }

    private fun rotateBitmapIfNeeded(bitmap: Bitmap, orientation: Int): Bitmap {
        val degrees = when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
        if (degrees == 0f) return bitmap
        val matrix = Matrix().apply { postRotate(degrees) }
        val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        if (rotated !== bitmap) {
            bitmap.recycle()
        }
        return rotated
    }

    private fun calculateInSampleSize(
        width: Int,
        height: Int,
        reqWidth: Int,
        reqHeight: Int
    ): Int {
        var inSampleSize = 1
        if (height > reqHeight || width > reqWidth) {
            val halfHeight = height / 2
            val halfWidth = width / 2
            while ((halfHeight / inSampleSize) >= reqHeight && (halfWidth / inSampleSize) >= reqWidth) {
                inSampleSize *= 2
            }
        }
        return inSampleSize
    }
}

package com.textsnap.app.ocr

import android.content.Context
import android.net.Uri
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import javax.inject.Inject
import javax.inject.Singleton

data class TessDataStatus(
    val hasBangla: Boolean,
    val hasEnglish: Boolean,
    val tessDataDirPath: String
)

@Singleton
class TessDataManager @Inject constructor(
    @ApplicationContext private val context: Context
) {
    val rootDir: File
        get() = context.filesDir

    private val tessDataDir: File
        get() = File(context.filesDir, "tessdata").apply { if (!exists()) mkdirs() }

    suspend fun ensureBundledTessDataCopied() = withContext(Dispatchers.IO) {
        val assetFiles = runCatching { context.assets.list("tessdata").orEmpty() }.getOrDefault(emptyArray())
        for (fileName in assetFiles) {
            if (!fileName.endsWith(".traineddata")) continue
            val destFile = File(tessDataDir, fileName)
            if (!destFile.exists() || destFile.length() == 0L) {
                runCatching {
                    context.assets.open("tessdata/$fileName").use { input ->
                        FileOutputStream(destFile).use { output ->
                            input.copyTo(output)
                        }
                    }
                }
            }
        }
    }

    suspend fun getStatus(): TessDataStatus = withContext(Dispatchers.IO) {
        ensureBundledTessDataCopied()
        val ben = File(tessDataDir, "ben.traineddata")
        val eng = File(tessDataDir, "eng.traineddata")
        TessDataStatus(
            hasBangla = ben.exists() && ben.length() > 1024L,
            hasEnglish = eng.exists() && eng.length() > 1024L,
            tessDataDirPath = tessDataDir.absolutePath
        )
    }

    suspend fun importTrainedData(uri: Uri, targetFileName: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                require(targetFileName.endsWith(".traineddata")) {
                    "File must be a .traineddata Tesseract model"
                }
                val destFile = File(tessDataDir, targetFileName)
                context.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(destFile).use { output ->
                        input.copyTo(output)
                    }
                } ?: error("Unable to open selected traineddata file")
                Unit
            }
        }
}

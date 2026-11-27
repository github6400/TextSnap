package com.textsnap.app.ocr

import android.graphics.Bitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.textsnap.app.data.local.OcrLanguageMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class TextRecognitionEngine @Inject constructor(
    private val tesseractOcrEngine: TesseractOcrEngine,
    private val tessDataManager: TessDataManager
) {
    private val mlKitRecognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

    suspend fun recognizeFromBitmap(
        bitmap: Bitmap,
        languageMode: OcrLanguageMode = OcrLanguageMode.MIXED_BANGLA_ENGLISH
    ): Result<OcrResult> = withContext(Dispatchers.Default) {
        val status = tessDataManager.getStatus()
        when (languageMode) {
            OcrLanguageMode.ENGLISH -> {
                recognizeWithMlKit(bitmap)
            }
            OcrLanguageMode.BANGLA -> {
                if (status.hasBangla) {
                    tesseractOcrEngine.recognize(bitmap, "ben")
                } else {
                    Result.failure(
                        IllegalStateException(
                            "Bangla OCR model (ben.traineddata) not found. Import it in Settings -> OCR Language Models."
                        )
                    )
                }
            }
            OcrLanguageMode.MIXED_BANGLA_ENGLISH -> {
                when {
                    status.hasBangla && status.hasEnglish -> {
                        tesseractOcrEngine.recognize(bitmap, "ben+eng")
                    }
                    status.hasBangla -> {
                        tesseractOcrEngine.recognize(bitmap, "ben")
                    }
                    else -> {
                        recognizeWithMlKit(bitmap).map { result ->
                            result.copy(
                                warningMessage = "Bangla model (ben.traineddata) not installed; used English OCR only."
                            )
                        }
                    }
                }
            }
        }
    }

    /**
     * Fast, battery-conscious recognition for live CameraX preview frames.
     */
    suspend fun recognizeLiveFrame(image: InputImage): Result<OcrResult> = withContext(Dispatchers.Default) {
        runCatching {
            val visionText = mlKitRecognizer.process(image).await()
            mapMlKitText(
                visionText = visionText,
                imageWidth = image.width,
                imageHeight = image.height
            )
        }
    }

    private suspend fun recognizeWithMlKit(bitmap: Bitmap): Result<OcrResult> = runCatching {
        val inputImage = InputImage.fromBitmap(bitmap, 0)
        val visionText = mlKitRecognizer.process(inputImage).await()
        mapMlKitText(
            visionText = visionText,
            imageWidth = bitmap.width,
            imageHeight = bitmap.height
        )
    }

    private fun mapMlKitText(
        visionText: Text,
        imageWidth: Int,
        imageHeight: Int
    ): OcrResult {
        val blocks = visionText.textBlocks.mapIndexed { blockIndex, textBlock ->
            val lines = textBlock.lines.mapIndexed { lineIndex, line ->
                val words = line.elements.mapIndexed { wordIndex, element ->
                    OcrWord(
                        id = "b${blockIndex}_l${lineIndex}_w${wordIndex}",
                        text = element.text,
                        boundingBox = OcrRect.fromAndroidRect(element.boundingBox),
                        confidence = element.confidence
                    )
                }
                OcrLine(
                    id = "b${blockIndex}_l${lineIndex}",
                    text = line.text,
                    boundingBox = OcrRect.fromAndroidRect(line.boundingBox),
                    words = words,
                    confidence = line.confidence
                )
            }
            OcrBlock(
                id = "b$blockIndex",
                text = OcrPostProcessor.cleanPreservingParagraphs(textBlock.text),
                boundingBox = OcrRect.fromAndroidRect(textBlock.boundingBox),
                lines = lines
            )
        }
        return OcrResult(
            fullText = OcrPostProcessor.cleanPreservingParagraphs(visionText.text),
            blocks = blocks,
            imageWidth = imageWidth,
            imageHeight = imageHeight,
            engineUsed = "ML Kit (English/Latin)"
        )
    }
}

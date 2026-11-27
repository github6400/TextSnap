package com.textsnap.app.ocr

import android.graphics.Bitmap
import com.googlecode.tesseract.android.TessBaseAPI
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class TesseractOcrEngine @Inject constructor(
    private val tessDataManager: TessDataManager
) {
    private val mutex = Mutex()

    suspend fun recognize(
        bitmap: Bitmap,
        languageCode: String
    ): Result<OcrResult> = withContext(Dispatchers.Default) {
        mutex.withLock {
            runCatching {
                tessDataManager.ensureBundledTessDataCopied()
                val tessApi = TessBaseAPI()
                try {
                    val initialized = tessApi.init(
                        tessDataManager.rootDir.absolutePath,
                        languageCode
                    )
                    if (!initialized) {
                        error("Tesseract failed to initialize for language '$languageCode'")
                    }
                    tessApi.pageSegMode = TessBaseAPI.PageSegMode.PSM_AUTO
                    tessApi.setImage(bitmap)

                    val rawFullText = tessApi.utF8Text.orEmpty()
                    val cleanedFullText = OcrPostProcessor.cleanPreservingParagraphs(rawFullText)
                    val blocks = extractHierarchicalBlocks(tessApi)

                    OcrResult(
                        fullText = cleanedFullText,
                        blocks = blocks,
                        imageWidth = bitmap.width,
                        imageHeight = bitmap.height,
                        engineUsed = "Tesseract ($languageCode)"
                    )
                } finally {
                    tessApi.recycle()
                }
            }
        }
    }

    private fun extractHierarchicalBlocks(tessApi: TessBaseAPI): List<OcrBlock> {
        val blocks = mutableListOf<OcrBlock>()
        val iterator = tessApi.resultIterator ?: return emptyList()
        iterator.begin()

        var blockIdx = 0
        do {
            val blockRect = iterator.getBoundingRect(TessBaseAPI.PageIteratorLevel.RIL_BLOCK)
            val blockText = iterator.getUTF8Text(TessBaseAPI.PageIteratorLevel.RIL_BLOCK).orEmpty().trim()
            val lines = mutableListOf<OcrLine>()

            var lineIdx = 0
            // Iterate lines inside current block
            do {
                val lineRect = iterator.getBoundingRect(TessBaseAPI.PageIteratorLevel.RIL_TEXTLINE)
                val lineText = iterator.getUTF8Text(TessBaseAPI.PageIteratorLevel.RIL_TEXTLINE).orEmpty().trim()
                val words = mutableListOf<OcrWord>()

                var wordIdx = 0
                do {
                    val wordRect = iterator.getBoundingRect(TessBaseAPI.PageIteratorLevel.RIL_WORD)
                    val wordText = iterator.getUTF8Text(TessBaseAPI.PageIteratorLevel.RIL_WORD).orEmpty().trim()
                    val wordConf = iterator.confidence(TessBaseAPI.PageIteratorLevel.RIL_WORD)
                    if (wordText.isNotEmpty() && wordRect != null) {
                        words.add(
                            OcrWord(
                                id = "b${blockIdx}_l${lineIdx}_w${wordIdx}",
                                text = wordText,
                                boundingBox = OcrRect.fromAndroidRect(wordRect),
                                confidence = wordConf
                            )
                        )
                        wordIdx++
                    }
                    val atLineEnd = iterator.isAtFinalElement(
                        TessBaseAPI.PageIteratorLevel.RIL_TEXTLINE,
                        TessBaseAPI.PageIteratorLevel.RIL_WORD
                    )
                    if (atLineEnd) break
                } while (iterator.next(TessBaseAPI.PageIteratorLevel.RIL_WORD))

                if (lineText.isNotEmpty() && lineRect != null) {
                    lines.add(
                        OcrLine(
                            id = "b${blockIdx}_l${lineIdx}",
                            text = lineText,
                            boundingBox = OcrRect.fromAndroidRect(lineRect),
                            words = words,
                            confidence = iterator.confidence(TessBaseAPI.PageIteratorLevel.RIL_TEXTLINE)
                        )
                    )
                    lineIdx++
                }

                val atBlockEnd = iterator.isAtFinalElement(
                    TessBaseAPI.PageIteratorLevel.RIL_BLOCK,
                    TessBaseAPI.PageIteratorLevel.RIL_TEXTLINE
                )
                if (atBlockEnd) break
            } while (iterator.next(TessBaseAPI.PageIteratorLevel.RIL_TEXTLINE))

            if (blockText.isNotEmpty() && blockRect != null) {
                blocks.add(
                    OcrBlock(
                        id = "b$blockIdx",
                        text = OcrPostProcessor.cleanPreservingParagraphs(blockText),
                        boundingBox = OcrRect.fromAndroidRect(blockRect),
                        lines = lines
                    )
                )
                blockIdx++
            }
        } while (iterator.next(TessBaseAPI.PageIteratorLevel.RIL_BLOCK))

        return blocks
    }
}

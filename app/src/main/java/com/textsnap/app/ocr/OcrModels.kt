package com.textsnap.app.ocr

import android.graphics.Rect

data class OcrRect(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int
) {
    val width: Int get() = (right - left).coerceAtLeast(0)
    val height: Int get() = (bottom - top).coerceAtLeast(0)
    val centerX: Int get() = (left + right) / 2
    val centerY: Int get() = (top + bottom) / 2

    fun contains(x: Float, y: Float, paddingPx: Float = 8f): Boolean {
        return x >= (left - paddingPx) &&
            x <= (right + paddingPx) &&
            y >= (top - paddingPx) &&
            y <= (bottom + paddingPx)
    }

    companion object {
        fun fromAndroidRect(rect: Rect?): OcrRect {
            if (rect == null) return OcrRect(0, 0, 0, 0)
            return OcrRect(rect.left, rect.top, rect.right, rect.bottom)
        }
    }
}

data class OcrWord(
    val id: String,
    val text: String,
    val boundingBox: OcrRect,
    val confidence: Float? = null
)

data class OcrLine(
    val id: String,
    val text: String,
    val boundingBox: OcrRect,
    val words: List<OcrWord> = emptyList(),
    val confidence: Float? = null
)

data class OcrBlock(
    val id: String,
    val text: String,
    val boundingBox: OcrRect,
    val lines: List<OcrLine>
)

data class OcrResult(
    val fullText: String,
    val blocks: List<OcrBlock>,
    val imageWidth: Int,
    val imageHeight: Int,
    val engineUsed: String = "ML Kit",
    val warningMessage: String? = null
) {
    val allLines: List<OcrLine>
        get() = blocks.flatMap { it.lines }

    val allWords: List<OcrWord>
        get() = blocks.flatMap { it.lines }.flatMap { it.words }
}

enum class SelectionGranularity(val label: String) {
    BLOCK("Paragraphs"),
    LINE("Lines"),
    WORD("Words")
}

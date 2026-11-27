package com.textsnap.app.ocr

import kotlin.math.abs

/**
 * Pure Kotlin helper that orders detected OCR blocks, lines, or words in natural reading order
 * (top-to-bottom, left-to-right within the same visual row) and assembles selected items.
 */
object OcrTextAssembler {

    fun assembleSelectedBlocks(
        blocks: List<OcrBlock>,
        selectedBlockIds: Set<String>
    ): String {
        if (selectedBlockIds.isEmpty()) return ""
        return blocks
            .filter { it.id in selectedBlockIds }
            .sortedWith(compareBy<OcrBlock> { it.boundingBox.top / 24 }.thenBy { it.boundingBox.left })
            .joinToString(separator = "\n\n") { it.text.trim() }
            .trim()
    }

    fun assembleSelectedLines(
        lines: List<OcrLine>,
        selectedLineIds: Set<String>
    ): String {
        if (selectedLineIds.isEmpty()) return ""
        val ordered = lines
            .filter { it.id in selectedLineIds }
            .sortedWith(compareBy<OcrLine> { it.boundingBox.top / 16 }.thenBy { it.boundingBox.left })

        if (ordered.isEmpty()) return ""

        val sb = StringBuilder()
        var previousLine: OcrLine? = null
        for (line in ordered) {
            if (previousLine != null) {
                val sameRow = abs(line.boundingBox.centerY - previousLine.boundingBox.centerY) <
                    (previousLine.boundingBox.height.coerceAtLeast(16) * 0.6f)
                sb.append(if (sameRow) " " else "\n")
            }
            sb.append(line.text.trim())
            previousLine = line
        }
        return sb.toString().trim()
    }

    fun assembleSelectedWords(
        words: List<OcrWord>,
        selectedWordIds: Set<String>
    ): String {
        if (selectedWordIds.isEmpty()) return ""
        val ordered = words
            .filter { it.id in selectedWordIds }
            .sortedWith(compareBy<OcrWord> { it.boundingBox.top / 14 }.thenBy { it.boundingBox.left })

        if (ordered.isEmpty()) return ""

        val sb = StringBuilder()
        var previousWord: OcrWord? = null
        for (word in ordered) {
            if (previousWord != null) {
                val sameRow = abs(word.boundingBox.centerY - previousWord.boundingBox.centerY) <
                    (previousWord.boundingBox.height.coerceAtLeast(14) * 0.65f)
                sb.append(if (sameRow) " " else "\n")
            }
            sb.append(word.text.trim())
            previousWord = word
        }
        return sb.toString().trim()
    }
}

package com.textsnap.app.ocr

import java.text.Normalizer

/**
 * Preserves Bangla & English Unicode, paragraph breaks, and original wording.
 * Never translates extracted text; only cleans extraneous OCR control artifacts.
 */
object OcrPostProcessor {

    fun cleanPreservingParagraphs(raw: String): String {
        if (raw.isBlank()) return ""
        val normalized = Normalizer.normalize(raw, Normalizer.Form.NFC)
        val lines = normalized
            .replace("\r\n", "\n")
            .replace("\r", "\n")
            .lines()
            .map { line ->
                line.replace(Regex("[ \\t\\x0B\\f]+"), " ").trim()
            }

        val sb = StringBuilder()
        var consecutiveBlank = 0
        for (line in lines) {
            if (line.isEmpty()) {
                consecutiveBlank++
                if (consecutiveBlank == 1 && sb.isNotEmpty()) {
                    sb.append("\n\n")
                }
            } else {
                if (sb.isNotEmpty() && consecutiveBlank == 0) {
                    sb.append("\n")
                }
                sb.append(line)
                consecutiveBlank = 0
            }
        }
        return sb.toString().trim()
    }

    fun containsBangla(text: String): Boolean =
        text.any { ch -> ch in '\u0980'..'\u09FF' }
}

package com.textsnap.app.table

import com.textsnap.app.ocr.OcrResult
import com.textsnap.app.ocr.OcrWord
import kotlin.math.abs

data class TableData(
    val rows: List<List<String>>
) {
    val rowCount: Int get() = rows.size
    val columnCount: Int get() = rows.maxOfOrNull { it.size } ?: 0

    fun normalizedRows(): List<List<String>> {
        val cols = columnCount
        return rows.map { row ->
            if (row.size < cols) row + List(cols - row.size) { "" } else row
        }
    }
}

object TableExtractor {

    /**
     * Reconstructs a 2D table grid from OCR word/line bounding boxes by clustering Y-coordinates
     * into rows and X-coordinates into column buckets.
     */
    fun extractTable(ocrResult: OcrResult): TableData {
        val words = ocrResult.allWords.ifEmpty {
            // Fallback to line-level tokens if word boxes are unavailable
            ocrResult.allLines.map { line ->
                OcrWord(line.id, line.text, line.boundingBox, line.confidence)
            }
        }

        if (words.isEmpty()) return TableData(emptyList())

        val sortedByY = words.sortedBy { it.boundingBox.centerY }
        val rowClusters = mutableListOf<MutableList<OcrWord>>()

        for (word in sortedByY) {
            val lastCluster = rowClusters.lastOrNull()
            if (lastCluster == null) {
                rowClusters.add(mutableListOf(word))
            } else {
                val avgY = lastCluster.map { it.boundingBox.centerY }.average()
                val avgH = lastCluster.map { it.boundingBox.height.coerceAtLeast(14) }.average()
                if (abs(word.boundingBox.centerY - avgY) <= avgH * 0.65) {
                    lastCluster.add(word)
                } else {
                    rowClusters.add(mutableListOf(word))
                }
            }
        }

        // Determine column anchor X positions across all words
        val sortedByX = words.sortedBy { it.boundingBox.left }
        val columnAnchors = mutableListOf<Int>()
        val colTolerance = (ocrResult.imageWidth * 0.045f).toInt().coerceAtLeast(28)

        for (word in sortedByX) {
            val existingCol = columnAnchors.indexOfFirst { anchor ->
                abs(word.boundingBox.left - anchor) <= colTolerance
            }
            if (existingCol == -1) {
                columnAnchors.add(word.boundingBox.left)
                columnAnchors.sort()
            }
        }

        if (columnAnchors.isEmpty()) return TableData(emptyList())

        val gridRows = rowClusters.map { rowWords ->
            val cells = MutableList(columnAnchors.size) { StringBuilder() }
            for (word in rowWords.sortedBy { it.boundingBox.left }) {
                val colIdx = columnAnchors.indices.minByOrNull { idx ->
                    abs(word.boundingBox.left - columnAnchors[idx])
                } ?: 0
                if (cells[colIdx].isNotEmpty()) cells[colIdx].append(" ")
                cells[colIdx].append(word.text.trim())
            }
            cells.map { it.toString().trim() }
        }.filter { row -> row.any { it.isNotBlank() } }

        return TableData(gridRows).let { TableData(it.normalizedRows()) }
    }
}

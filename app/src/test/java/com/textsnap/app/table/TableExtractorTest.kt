package com.textsnap.app.table

import com.textsnap.app.ocr.OcrBlock
import com.textsnap.app.ocr.OcrLine
import com.textsnap.app.ocr.OcrRect
import com.textsnap.app.ocr.OcrResult
import com.textsnap.app.ocr.OcrWord
import org.junit.Assert.assertEquals
import org.junit.Test

class TableExtractorTest {

    @Test
    fun `extracts 2x2 table from bounding boxes and exports csv`() {
        val words = listOf(
            OcrWord("w1", "Item", OcrRect(20, 20, 100, 50)),
            OcrWord("w2", "Price", OcrRect(320, 22, 400, 52)),
            OcrWord("w3", "Notebook", OcrRect(22, 90, 140, 120)),
            OcrWord("w4", "120", OcrRect(322, 92, 380, 122))
        )
        val line1 = OcrLine("l1", "Item Price", OcrRect(20, 20, 400, 52), words.subList(0, 2))
        val line2 = OcrLine("l2", "Notebook 120", OcrRect(22, 90, 380, 122), words.subList(2, 4))
        val block = OcrBlock("b0", "Item Price\nNotebook 120", OcrRect(20, 20, 400, 122), listOf(line1, line2))
        val ocrResult = OcrResult("Item Price\nNotebook 120", listOf(block), imageWidth = 600, imageHeight = 400)

        val table = TableExtractor.extractTable(ocrResult)

        assertEquals(2, table.rowCount)
        assertEquals(2, table.columnCount)
        assertEquals(listOf("Item", "Price"), table.rows[0])
        assertEquals(listOf("Notebook", "120"), table.rows[1])

        val csv = TableExporter.toCsv(table)
        assertEquals("Item,Price\nNotebook,120", csv)
    }
}

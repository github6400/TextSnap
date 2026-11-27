package com.textsnap.app.ocr

import org.junit.Assert.assertEquals
import org.junit.Test

class OcrTextAssemblerTest {

    @Test
    fun `assembleSelectedBlocks orders blocks top-to-bottom then left-to-right`() {
        val blockBottom = OcrBlock(
            id = "b2",
            text = "Second paragraph",
            boundingBox = OcrRect(left = 20, top = 220, right = 400, bottom = 280),
            lines = emptyList()
        )
        val blockTopRight = OcrBlock(
            id = "b1",
            text = "Top right",
            boundingBox = OcrRect(left = 300, top = 20, right = 500, bottom = 60),
            lines = emptyList()
        )
        val blockTopLeft = OcrBlock(
            id = "b0",
            text = "Top left",
            boundingBox = OcrRect(left = 20, top = 22, right = 250, bottom = 62),
            lines = emptyList()
        )

        val assembled = OcrTextAssembler.assembleSelectedBlocks(
            blocks = listOf(blockBottom, blockTopRight, blockTopLeft),
            selectedBlockIds = setOf("b0", "b1", "b2")
        )

        assertEquals("Top left\n\nTop right\n\nSecond paragraph", assembled)
    }

    @Test
    fun `assembleSelectedLines joins same-row lines with space and different rows with newline`() {
        val line1 = OcrLine("l1", "Hello", OcrRect(10, 10, 100, 40))
        val line2 = OcrLine("l2", "World", OcrRect(120, 12, 220, 42))
        val line3 = OcrLine("l3", "Next line", OcrRect(10, 80, 180, 110))

        val assembled = OcrTextAssembler.assembleSelectedLines(
            lines = listOf(line3, line2, line1),
            selectedLineIds = setOf("l1", "l2", "l3")
        )

        assertEquals("Hello World\nNext line", assembled)
    }

    @Test
    fun `assembleSelectedWords joins words in reading order`() {
        val w1 = OcrWord("w1", "বাংলা", OcrRect(10, 10, 80, 40))
        val w2 = OcrWord("w2", "Text", OcrRect(100, 12, 170, 42))
        val w3 = OcrWord("w3", "2026", OcrRect(10, 70, 80, 100))

        val assembled = OcrTextAssembler.assembleSelectedWords(
            words = listOf(w3, w2, w1),
            selectedWordIds = setOf("w1", "w2", "w3")
        )

        assertEquals("বাংলা Text\n2026", assembled)
    }
}

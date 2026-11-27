package com.textsnap.app.ocr

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OcrPostProcessorTest {

    @Test
    fun `preserves bangla and mixed bangla-english text without translation`() {
        val raw = "বাংলাদেশ ও  English   Text\n\nনতুন   অনুচ্ছেদ  2026"
        val cleaned = OcrPostProcessor.cleanPreservingParagraphs(raw)

        assertEquals("বাংলাদেশ ও English Text\n\nনতুন অনুচ্ছেদ 2026", cleaned)
        assertTrue(OcrPostProcessor.containsBangla(cleaned))
    }

    @Test
    fun `containsBangla returns false for pure english text`() {
        assertFalse(OcrPostProcessor.containsBangla("Hello World 123"))
    }
}

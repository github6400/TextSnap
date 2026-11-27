package com.textsnap.app.data.repository

import org.junit.Assert.assertEquals
import org.junit.Test

class NoteRepositoryHelpersTest {

    @Test
    fun `deriveTitleFromContent uses first non-empty line`() {
        val content = "\n   \nMeeting Agenda\nDiscuss Q4 roadmap"
        assertEquals("Meeting Agenda", NoteRepository.deriveTitleFromContent(content))
    }

    @Test
    fun `deriveTitleFromContent truncates long lines cleanly`() {
        val longLine = "This is a very long first line that exceeds forty eight characters in total"
        val title = NoteRepository.deriveTitleFromContent(longLine)
        assertEquals(48, title.length)
        assert(title.endsWith("..."))
    }

    @Test
    fun `deriveTitleFromContent returns Untitled Note for blank content`() {
        assertEquals("Untitled Note", NoteRepository.deriveTitleFromContent("   \n  "))
    }

    @Test
    fun `countWords counts whitespace-separated tokens accurately`() {
        assertEquals(0, NoteRepository.countWords(""))
        assertEquals(0, NoteRepository.countWords("   \n\t "))
        assertEquals(4, NoteRepository.countWords("One  two\nthree\tfour"))
    }
}

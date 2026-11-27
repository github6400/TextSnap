package com.textsnap.app.card

import org.junit.Assert.assertEquals
import org.junit.Test

class BusinessCardParserTest {

    @Test
    fun `parses english business card fields accurately`() {
        val raw = """
            Rafiqul Islam
            Senior Software Engineer
            Dhaka Tech Solutions Ltd.
            +880 1711-000123
            rafiq@dhakatech.com
            www.dhakatech.com
            House 12, Road 5, Banani, Dhaka
        """.trimIndent()

        val parsed = BusinessCardParser.parse(raw)

        assertEquals("Rafiqul Islam", parsed.fullName)
        assertEquals("Senior Software Engineer", parsed.jobTitle)
        assertEquals("Dhaka Tech Solutions Ltd.", parsed.company)
        assertEquals("+880 1711-000123", parsed.phone)
        assertEquals("rafiq@dhakatech.com", parsed.email)
        assertEquals("www.dhakatech.com", parsed.website)
        assertEquals("House 12, Road 5, Banani, Dhaka", parsed.address)
    }
}

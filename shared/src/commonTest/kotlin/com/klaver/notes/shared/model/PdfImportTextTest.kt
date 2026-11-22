package com.klaver.notes.shared.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The text of an imported PDF, written the same by both apps (D36). */
class PdfImportTextTest {

    @Test
    fun aPageWithoutTextIsLeftToThePhoneAndTheTextIsPartial() {
        val text = pdfImportText(listOf("Article 1", "  ", "Article 3"), pageCount = 3, 42)
        assertEquals(PDF_TEXT_ENGINE, text.file.engine)
        assertEquals(42, text.file.timestamp)
        assertEquals(
            listOf(PageTextOrigin.PDF, PageTextOrigin.NONE, PageTextOrigin.PDF),
            text.file.pages.map { it.origin },
        )
        assertEquals(listOf("Article 1", "", "Article 3"), text.file.pages.map { it.text })
        assertTrue(text.partial)
    }

    @Test
    fun everyPageWithTextIsNotPartial() {
        val text = pdfImportText(listOf("a", "b"), pageCount = 2, 0)
        assertFalse(text.partial)
    }

    @Test
    fun missingTextsArePagesWithoutText() {
        // The text could not be taken out of the last pages: one entry a page all the same
        val text = pdfImportText(listOf("a"), pageCount = 3, 0)
        assertEquals(3, text.file.pages.size)
        assertEquals(PageTextOrigin.NONE, text.file.pages[2].origin)
        assertTrue(text.partial)
    }
}

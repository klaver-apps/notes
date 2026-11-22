package com.klaver.notes.shared.model

import com.klaver.notes.shared.sync.AttachmentKind
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * What the PDF of a document is made of (sous-étape 14): the same rules on both apps, which make
 * the PDF with the same writer.
 */
class DocumentPdfPlanTest {

    private val quad =
        PageQuad(PagePoint(0.1, 0.1), PagePoint(0.9, 0.1), PagePoint(0.9, 0.9), PagePoint(0.1, 0.9))

    private fun scanned(
        number: Int,
        settings: PageSettings = PageSettings(quad = quad, autoColorMode = PageColorMode.COLOR),
        textSource: String? = "processed$number.jpg",
    ) =
        NotePage(
            id = "page$number".padEnd(32, '0'),
            original = NoteFile("photo$number.jpg", "", "image/jpeg"),
            processed = "processed$number.jpg",
            settings = settings,
            text = textSource?.let { PageTextRef("text$number.json", it) },
        )

    private val pdf =
        NotePage(
            id = "pdf".padEnd(32, '0'),
            kind = NotePageKind.PDF,
            original = NoteFile("contract.pdf", "contrat.pdf", "application/pdf"),
            pageCount = 3,
            text = PageTextRef("contract.json", "contract.pdf", partial = true),
        )

    @Test
    fun theEntriesAreThoseOfTheDocumentInItsOrderAPdfInOneBlock() {
        val plan = listOf(scanned(1), pdf, scanned(2)).pdfPlan()
        assertEquals(listOf(scanned(1).id, pdf.id, scanned(2).id), plan.entries.map { it.pageId })
        assertEquals(PdfEntry.ImportedPdf(pdf.id, "contract.pdf", 3), plan.entries[1])
        assertEquals(5, plan.pageCount)
        assertNull(plan.wholePdf)
        assertEquals(
            listOf(
                AttachmentKind.IMAGE to "processed1.jpg",
                AttachmentKind.FILE to "contract.pdf",
                AttachmentKind.IMAGE to "processed2.jpg",
            ),
            plan.files,
        )
    }

    @Test
    fun aDocumentThatIsOneImportedPdfIsThatPdf() {
        assertEquals("contract.pdf", listOf(pdf).pdfPlan().wholePdf)
        assertNull(listOf(pdf, pdf.copy(id = "other".padEnd(32, '0'))).pdfPlan().wholePdf)
        assertNull(listOf(scanned(1)).pdfPlan().wholePdf)
        assertEquals(emptyList(), emptyList<NotePage>().pdfPlan().entries)
    }

    @Test
    fun aScannedPageIsItsProcessedFileWithItsTextInPlace() {
        val entry = listOf(scanned(1)).pdfPlan().entries.single() as PdfEntry.Image
        assertEquals("processed1.jpg", entry.file)
        assertTrue(entry.processed)
        assertEquals(0, entry.rotation)
        assertFalse(entry.bitonal)
        assertEquals(scanned(1).settings, entry.settings)
        assertEquals("text1.json", entry.text)
        assertTrue(entry.textPlaced)
    }

    @Test
    fun aPageWorkedAgainSinceItsTextWasReadKeepsItsTextWithoutPlaces() {
        // D25: the text was read on the image of before, its places are not on this one
        val entry =
            listOf(scanned(1, textSource = "processed0.jpg")).pdfPlan().entries.single()
                as PdfEntry.Image
        assertEquals("text1.json", entry.text)
        assertFalse(entry.textPlaced)
        // A text to read again by hand ("" as its source): its places are not trusted either
        val stale = listOf(scanned(1, textSource = "")).pdfPlan().entries.single() as PdfEntry.Image
        assertFalse(stale.textPlaced)
        val none =
            listOf(scanned(1, textSource = null)).pdfPlan().entries.single() as PdfEntry.Image
        assertNull(none.text)
        assertFalse(none.textPlaced)
    }

    @Test
    fun aPageInBlackAndWhiteIsBitonalAsItsProcessedFileWasMade() {
        fun bitonal(settings: PageSettings) =
            (listOf(scanned(1, settings)).pdfPlan().entries.single() as PdfEntry.Image).bitonal
        assertTrue(
            bitonal(PageSettings(quad = quad, autoColorMode = PageColorMode.BLACK_AND_WHITE))
        )
        assertTrue(
            bitonal(
                PageSettings(
                    colorMode = PageColorMode.BLACK_AND_WHITE,
                    autoColorMode = PageColorMode.COLOR,
                )
            )
        )
        assertFalse(
            bitonal(
                PageSettings(
                    quad = quad,
                    colorMode = PageColorMode.GRAYSCALE,
                    autoColorMode = PageColorMode.BLACK_AND_WHITE,
                )
            )
        )
        // Without a frame nor a mode chosen, the page is the whole photo in colour (reworkPage)
        assertFalse(bitonal(PageSettings(autoColorMode = PageColorMode.BLACK_AND_WHITE)))
        assertEquals(PageColorMode.COLOR, PageSettings().colorModeOfPage())
    }

    @Test
    fun aPhotoThatWaitsForItsProcessingIsItsOriginalTurnedNeverBitonal() {
        val waiting =
            NotePage(
                id = "wait".padEnd(32, '0'),
                original = NoteFile("photo.jpg", "", "image/jpeg"),
                settings = PageSettings(rotation = 450, colorMode = PageColorMode.BLACK_AND_WHITE),
            )
        val entry = listOf(waiting).pdfPlan().entries.single() as PdfEntry.Image
        assertEquals("photo.jpg", entry.file)
        assertFalse(entry.processed)
        assertEquals(90, entry.rotation)
        assertFalse(entry.bitonal)
        assertNull(entry.settings)
        assertEquals(
            270,
            (listOf(waiting.copy(settings = PageSettings(rotation = -90)))
                    .pdfPlan()
                    .entries
                    .single() as PdfEntry.Image)
                .rotation,
        )
    }

    @Test
    fun anImageKeptAsItIsGoesAsItsPixelsAre() {
        val kept =
            NotePage(
                id = "kept".padEnd(32, '0'),
                original = NoteFile("image.png", "capture.png", "image/png"),
                text = PageTextRef("kept.json", "image.png"),
            )
        val entry = listOf(kept).pdfPlan().entries.single() as PdfEntry.Image
        assertEquals("image.png", entry.file)
        assertEquals(0, entry.rotation)
        assertTrue(entry.textPlaced)
    }

    @Test
    fun anEntryWithoutAnyFileIsLeftOut() {
        val empty = NotePage(id = "empty".padEnd(32, '0'))
        val emptyPdf = pdf.copy(original = null)
        assertEquals(
            listOf(scanned(1).id),
            listOf(empty, emptyPdf, scanned(1)).pdfPlan().entries.map { it.pageId },
        )
    }
}

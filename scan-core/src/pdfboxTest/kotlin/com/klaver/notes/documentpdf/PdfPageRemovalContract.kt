package com.klaver.notes.documentpdf

import java.io.ByteArrayOutputStream
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test

/**
 * "Delete" on a page of an imported PDF (P9 of 21c of `archive/document-scanning`): the PDF written
 * again without that page ([PdfPageRemoval]), the same tests on both apps, as
 * [DocumentPdfWriterContract] (`scan-core/src/pdfboxTest/`, compiled by :android over
 * pdfbox-android and by :desktop over Apache PDFBox; each app runs it by a class of its own).
 */
abstract class PdfPageRemovalContract {

    /** Prepares PDFBox, if the app asks for it (pdfbox-android: its resources). */
    open fun preparePdfBox() {}

    @Before
    fun prepare() {
        preparePdfBox()
    }

    /** The folder of the fixtures: in the sources (JVM). */
    protected open val fixtures: File = File("../scan-core/src/pdfboxTest/assets/documentpdf")

    /** The contract of the fixtures: two pages, a text and links on each. */
    private val contract: ByteArray
        get() = File(fixtures, "contract.pdf").readBytes()

    private fun without(source: ByteArray, index: Int): ByteArray =
        ByteArrayOutputStream()
            .also { PdfPageRemoval.write(source.inputStream(), index, it) }
            .toByteArray()

    private fun <T> read(bytes: ByteArray, block: (PDDocument) -> T): T =
        PDDocument.load(bytes).use(block)

    private fun PDDocument.texts(): List<String> =
        (1..numberOfPages).map { number ->
            PDFTextStripper()
                .apply {
                    startPage = number
                    endPage = number
                }
                .getText(this)
                .trim()
        }

    @Test
    fun theOtherPagesStayAsTheyWereInTheirOrder() {
        val texts = read(contract) { it.texts() }

        read(without(contract, 0)) { pdf ->
            assertEquals(listOf(texts[1]), pdf.texts())
            // Its size and its links are those of before
            read(contract) { source ->
                assertEquals(source.getPage(1).mediaBox.width, pdf.getPage(0).mediaBox.width)
                assertEquals(
                    source.getPage(1).annotations.size,
                    pdf.getPage(0).annotations.size,
                )
            }
        }
        read(without(contract, 1)) { pdf -> assertEquals(listOf(texts[0]), pdf.texts()) }
    }

    /**
     * A bookmark and a link that name the page taken out don't keep its drawing in the file: what
     * only it held is not written (its content written plain here, so that it can be looked for).
     */
    @Test
    fun whatOnlyThePageTakenOutHeldIsNotInTheFile() {
        val source =
            PDDocument().use { pdf ->
                val pages = List(3) { PDPage(PDRectangle.A4).also(pdf::addPage) }
                pages.forEachIndexed { index, page ->
                    PDPageContentStream(pdf, page, AppendMode.OVERWRITE, false).use {
                        it.addComment("marker-of-page-${index + 1}")
                    }
                }
                // A bookmark and a link of the first page to the second one
                val outline = PDDocumentOutline()
                pdf.documentCatalog.documentOutline = outline
                outline.addLast(
                    PDOutlineItem().apply {
                        title = "Second"
                        destination = PDPageFitDestination().apply { page = pages[1] }
                    }
                )
                pages[0].annotations =
                    listOf(
                        PDAnnotationLink().apply {
                            rectangle = PDRectangle(10f, 10f, 100f, 20f)
                            destination = PDPageFitDestination().apply { page = pages[1] }
                        }
                    )
                ByteArrayOutputStream().also { pdf.save(it) }.toByteArray()
            }
        assertTrue(String(source, Charsets.ISO_8859_1).contains("marker-of-page-2"))

        val written = without(source, 1)

        val plain = String(written, Charsets.ISO_8859_1)
        assertFalse("the page taken out is in the file", plain.contains("marker-of-page-2"))
        assertTrue(plain.contains("marker-of-page-1"))
        assertTrue(plain.contains("marker-of-page-3"))
        read(written) { pdf ->
            assertEquals(2, pdf.numberOfPages)
            // The bookmark is still there, it leads nowhere
            assertEquals("Second", pdf.documentCatalog.documentOutline.firstChild.title)
        }
    }

    @Test
    fun aPdfProtectedByItsOwnerIsWrittenInClear() {
        val encrypted =
            PDDocument.load(contract).use { document ->
                document.protect(StandardProtectionPolicy("owner", "", AccessPermission()))
                ByteArrayOutputStream().also { document.save(it) }.toByteArray()
            }
        val texts = read(contract) { it.texts() }

        read(without(encrypted, 0)) { pdf ->
            assertFalse(pdf.isEncrypted)
            assertEquals(listOf(texts[1]), pdf.texts())
        }
    }

    @Test
    fun theOnlyPageNorAPageThatIsNotThereIsEverTakenOut() {
        val single = without(contract, 0)
        for ((bytes, index) in listOf(single to 0, contract to 2, contract to -1)) {
            try {
                without(bytes, index)
                fail("page $index taken out")
            } catch (_: IllegalArgumentException) {
                // Nothing written
            }
        }
    }
}

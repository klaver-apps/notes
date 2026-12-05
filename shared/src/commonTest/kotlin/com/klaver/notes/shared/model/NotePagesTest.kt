package com.klaver.notes.shared.model

import com.klaver.notes.shared.sync.AttachmentKind
import com.klaver.notes.shared.sync.SyncFormat
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** The pages of a document ([NotePage]) and the rules both apps apply to them. */
class NotePagesTest {

    private fun image(number: Int, processed: Boolean = true, text: Boolean = true): NotePage {
        val shown = if (processed) "processed$number.jpg" else "original$number.jpg"
        return NotePage(
            id = "page$number".padEnd(32, '0'),
            original = NoteFile("original$number.jpg", "IMG_$number.jpg", "image/jpeg"),
            processed = if (processed) "processed$number.jpg" else null,
            settings = PageSettings(rotation = 90, colorMode = PageColorMode.GRAYSCALE),
            text = if (text) PageTextRef("text$number.json", shown) else null,
        )
    }

    private val pdf =
        NotePage(
            id = "pdf".padEnd(32, '0'),
            kind = NotePageKind.PDF,
            original = NoteFile("contract.pdf", "contrat-assurance.pdf", "application/pdf"),
            pageCount = 12,
            text = PageTextRef("contract.json", "contract.pdf"),
        )

    @Test
    fun aNoteWithoutPagesIsWrittenAsBefore() {
        val note = Note(title = "Trip", body = "Book the train")

        assertFalse("pages" in SyncFormat.encodeNote(note))
        assertEquals(note, SyncFormat.decodeNote("""{"title":"Trip","body":"Book the train"}"""))
    }

    @Test
    fun aDocumentIsReadBackAsItWasWritten() {
        val document =
            Note(type = NoteType.DOCUMENT, title = "Insurance", pages = listOf(image(1), pdf))

        assertEquals(document, SyncFormat.decodeNote(SyncFormat.encodeNote(document)))
    }

    @Test
    fun thePagesOfAPdfCountEach() {
        val document = Note(type = NoteType.DOCUMENT, pages = listOf(image(1), pdf, image(2)))

        assertEquals(14, document.pageCount)
        assertTrue(document.hasPdf)
        assertFalse(Note(pages = listOf(image(1))).hasPdf)
    }

    @Test
    fun theFilesOfThePagesAreFilesOfTheNote() {
        val document =
            Note(
                type = NoteType.DOCUMENT,
                images = listOf(NoteFile("photo.jpg")),
                pages = listOf(image(1), pdf),
            )

        assertEquals(
            setOf(
                AttachmentKind.IMAGE to "photo.jpg",
                AttachmentKind.IMAGE to "original1.jpg",
                AttachmentKind.IMAGE to "processed1.jpg",
                AttachmentKind.FILE to "text1.json",
                AttachmentKind.FILE to "contract.pdf",
                AttachmentKind.FILE to "contract.json",
            ),
            document.attachmentKeys().toSet(),
        )
    }

    @Test
    fun theFingerprintIsTheFileShown() {
        assertEquals("processed1.jpg", image(1).fingerprint)
        assertEquals("original1.jpg", image(1, processed = false).fingerprint)
        assertEquals("contract.pdf", pdf.fingerprint)
    }

    @Test
    fun aPageNeedsItsTextWhenItHasNoneOrWhenItChanged() {
        assertFalse(image(1).needsText)
        assertTrue(image(1, text = false).needsText)
        // Worked again (on the computer): another processed file, the text is the one of before
        val reworked = listOf(image(1)).withProcessed(image(1).id, "again.jpg", PageSettings())!!
        assertEquals("text1.json", reworked.single().text?.file)
        assertTrue(reworked.single().needsText)
        // A PDF with pages without text
        assertTrue(pdf.copy(text = pdf.text!!.copy(partial = true)).needsText)
        assertFalse(pdf.needsText)
    }

    @Test
    fun aTextIsOnlyWrittenForThePageItWasReadFrom() {
        val pages = listOf(image(1, text = false), image(2))
        val id = pages[0].id

        val written = pages.withText(id, "processed1.jpg", PageTextRef("new.json"))!!
        assertEquals(PageTextRef("new.json", "processed1.jpg"), written[0].text)
        assertFalse(written[0].needsText)
        assertSame(pages[1], written[1])

        // The page changed while the text was read: thrown away
        val changed = pages.withProcessed(id, "again.jpg", null)!!
        assertNull(changed.withText(id, "processed1.jpg", PageTextRef("new.json")))
        // The page is gone
        assertNull(
            pages.withPagesRemoved(listOf(id)).withText(id, "processed1.jpg", PageTextRef("x"))
        )
    }

    @Test
    fun aPageOfAPdfIsTakenOutAndTheEntryNamesThePdfWrittenWithoutIt() {
        // P9 of 21c: "Delete" on a page of an imported PDF takes out that page only
        val pages = listOf(image(1), pdf, image(2))
        val text = PageTextRef("contract-11.json", "contract-11.pdf")

        val removed = pages.withPdfPageRemoved(pdf, 3, "contract-11.pdf", text)!!

        val entry = removed[1]
        assertEquals(pdf.id, entry.id)
        assertEquals(NotePageKind.PDF, entry.kind)
        assertEquals(11, entry.pageCount)
        // The file of the PDF written again; the name shown stays the one imported
        assertEquals(
            NoteFile("contract-11.pdf", "contrat-assurance.pdf", "application/pdf"),
            entry.original,
        )
        assertEquals(text, entry.text)
        assertEquals("contract-11.pdf", entry.fingerprint)
        assertFalse(entry.needsText)
        assertSame(pages[0], removed[0])
        assertSame(pages[2], removed[2])
        assertEquals(13, Note(pages = removed).pageCount)
    }

    @Test
    fun theOnlyPageOfAPdfTakesTheEntryWithIt() {
        val single = pdf.copy(pageCount = 1)
        val pages = listOf(image(1), single)

        assertEquals(listOf(image(1)), pages.withPdfPageRemoved(single, 0, null, null))
        // The last page of a document: a document without pages, still a document
        assertEquals(emptyList(), listOf(single).withPdfPageRemoved(single, 0, null, null))
    }

    @Test
    fun aPageOfAPdfIsOnlyTakenOutOfThePdfItWasAskedFor() {
        val pages = listOf(pdf)
        val text = PageTextRef("new.json", "new.pdf")
        // Changed meanwhile: a page taken out already, a text written, the entry removed
        val shorter =
            pdf.copy(original = pdf.original!!.copy(localName = "other.pdf"), pageCount = 11)
        assertNull(listOf(shorter).withPdfPageRemoved(pdf, 0, "new.pdf", text))
        val read = pdf.copy(text = PageTextRef("read.json", "contract.pdf"))
        assertNull(listOf(read).withPdfPageRemoved(pdf, 0, "new.pdf", text))
        assertNull(emptyList<NotePage>().withPdfPageRemoved(pdf, 0, "new.pdf", text))
        // Not a page of the PDF, not a PDF, no file written
        assertNull(pages.withPdfPageRemoved(pdf, 12, "new.pdf", text))
        assertNull(pages.withPdfPageRemoved(pdf, -1, "new.pdf", text))
        assertNull(listOf(image(1)).withPdfPageRemoved(image(1), 0, "new.pdf", text))
        assertNull(pages.withPdfPageRemoved(pdf, 0, null, text))
    }

    @Test
    fun theTextOfAPdfLosesThePageTakenOut() {
        val file =
            PageTextFile(
                source = "contract.pdf",
                engine = PDF_TEXT_ENGINE,
                pages =
                    listOf(
                        PageTextContent("Article 1", PageTextOrigin.PDF),
                        PageTextContent("", PageTextOrigin.NONE),
                        PageTextContent("Signed", PageTextOrigin.OCR),
                    ),
            )

        val without = file.withoutPage(1)

        assertEquals(listOf("Article 1", "Signed"), without.pages.map { it.text })
        assertTrue(file.isPartial)
        assertFalse(without.isPartial)
        assertEquals(file.engine, without.engine)
        assertEquals(listOf("Article 1", ""), file.withoutPage(2).pages.map { it.text })
    }

    @Test
    fun theMarkCanBeSetAndRemovedByHand() {
        val pages = listOf(image(1))
        val id = pages[0].id

        val stale = pages.withTextStale(id, stale = true)!!
        assertTrue(stale.single().needsText)
        assertEquals("text1.json", stale.single().text?.file)
        assertFalse(stale.withTextStale(id, stale = false)!!.single().needsText)
        assertNull(listOf(image(1, text = false)).withTextStale(id, stale = true))
    }

    @Test
    fun pagesAreAddedRemovedAndMoved() {
        val pages = listOf(image(1), image(2))

        assertEquals(
            listOf(image(1), pdf, image(2)),
            pages.withPagesAdded(listOf(pdf, image(1)), index = 1),
        )
        assertEquals(listOf(image(1), image(2), image(3)), pages.withPagesAdded(listOf(image(3))))
        assertEquals(listOf(image(2)), pages.withPagesRemoved(listOf(image(1).id)))
        assertSame(pages, pages.withPagesRemoved(listOf("unknown")))
        assertEquals(listOf(image(2), image(1)), pages.withPageMoved(image(1).id, 1))
        assertEquals(listOf(image(2), image(1)), pages.withPageMoved(image(2).id, 0))
        assertSame(pages, pages.withPageMoved(image(1).id, 0))
        assertSame(pages, pages.withPageMoved("unknown", 1))
    }

    @Test
    fun pagesWhoseFilesKeepTheirNamesAreUnchanged() {
        val stale = image(2).let { it.copy(text = it.text!!.copy(source = "older.jpg")) }
        val pages = listOf(image(1), stale, image(3, processed = false), pdf)
        val asked = ArrayList<Pair<AttachmentKind, String>>()

        val restored = pages.withFilesRenamed { kind, name ->
            asked.add(kind to name)
            name
        }

        // A note restored under its identity is the note the other devices have, to the letter
        assertEquals(pages, restored)
        // Every file of the pages is asked for, once, under its kind
        assertEquals(pages.attachmentKeys(), asked)
    }

    @Test
    fun aTextStaysTheTextOfItsPageWhenTheFilesGetNewNames() {
        val stale = image(2).let { it.copy(text = it.text!!.copy(source = "older.jpg")) }
        val pages = listOf(image(1), stale, image(3, processed = false), pdf)

        val restored = pages.withFilesRenamed { _, name -> "new-$name" }

        assertEquals(pages.map { it.id }, restored.map { it.id })
        assertEquals("new-original1.jpg", restored[0].original?.localName)
        assertEquals("IMG_1.jpg", restored[0].original?.originalName)
        assertEquals("new-processed1.jpg", restored[0].processed)
        assertEquals(PageTextRef("new-text1.json", "new-processed1.jpg"), restored[0].text)
        assertEquals(pages[0].settings, restored[0].settings)
        // Read from the image shown: still so. To read again: still so
        assertEquals(listOf(false, true, false, false), restored.map { it.needsText })
        assertEquals(PageTextRef("new-text2.json", "older.jpg"), restored[1].text)
        assertEquals("new-original3.jpg", restored[2].text?.source)
        assertEquals("new-contract.pdf", restored[3].original?.localName)
        assertEquals(PageTextRef("new-contract.json", "new-contract.pdf"), restored[3].text)
        assertEquals(12, restored[3].pageCount)
    }

    @Test
    fun aFileNamedByTwoPagesIsRestoredOnce() {
        // A page worked again on two devices: two entries made from the same photo
        val first = image(1)
        val second =
            first.copy(id = "other".padEnd(32, '0'), processed = "turned1.jpg", text = null)
        val asked = ArrayList<String>()
        var count = 0

        val restored =
            listOf(first, second).withFilesRenamed { _, name ->
                asked.add(name)
                "new${count++}-$name"
            }

        assertEquals(1, asked.count { it == "original1.jpg" })
        assertEquals(restored[0].original, restored[1].original)
        assertEquals("new0-original1.jpg", restored[0].original?.localName)
        // A file that is lost is lost for both, and asked for once too
        val lost = ArrayList<String>()
        val without =
            listOf(first, second).withFilesRenamed { _, name ->
                lost.add(name)
                name.takeIf { it != "original1.jpg" }
            }
        assertEquals(listOf(null, null), without.map { it.original })
        assertEquals(1, lost.count { it == "original1.jpg" })
    }

    @Test
    fun aPageKeepsWhatIsLeftOfItsFilesAndGoesOnlyWithoutAny() {
        val pages = listOf(image(1), image(2), image(3), image(4), pdf, image(5))
        val lost =
            setOf(
                // Page 1 loses its photo: the page shown stays
                "original1.jpg",
                // Page 2 loses the page made from its photo: the photo is shown, the text read
                // from the page made is to read again
                "processed2.jpg",
                // Page 3 loses the file of its text
                "text3.json",
                // Page 4 loses both images, the PDF its file: nothing to show
                "original4.jpg",
                "processed4.jpg",
                "contract.pdf",
            )
        val asked = ArrayList<String>()

        val restored = pages.withFilesRenamed { _, name ->
            asked.add(name)
            name.takeIf { it !in lost }
        }

        assertEquals(listOf(1, 2, 3, 5).map { image(it).id }, restored.map { it.id })
        assertNull(restored[0].original)
        assertEquals("processed1.jpg", restored[0].fingerprint)
        assertFalse(restored[0].needsText)
        assertNull(restored[1].processed)
        assertEquals("original2.jpg", restored[1].fingerprint)
        assertEquals(image(2).settings, restored[1].settings)
        assertEquals(PageTextRef("text2.json", "processed2.jpg"), restored[1].text)
        assertTrue(restored[1].needsText)
        assertNull(restored[2].text)
        assertTrue(restored[2].needsText)
        assertEquals(image(5), restored[3])
        // The file of the text of an entry that goes is not asked for: nothing would name it
        assertFalse("text4.json" in asked)
        assertFalse("contract.json" in asked)
    }

    @Test
    fun theFileOfATextIsReadBackAsItWasWritten() {
        val file =
            PageTextFile(
                source = "processed1.jpg",
                engine = "tesseract",
                languages = "fra+eng",
                timestamp = 42,
                pages =
                    listOf(
                        PageTextContent(
                            text = "Bonjour\nle monde",
                            width = 1200,
                            height = 1600,
                            words = listOf(PageWord("Bonjour", 10, 20, 110, 50, 34, 52)),
                        )
                    ),
            )

        assertEquals(file, PageTextFile.decode(file.encode()))
        assertNull(PageTextFile.decode("not a text"))
        // A file of a later version: what is not known is left out
        assertEquals(
            "x",
            PageTextFile.decode("""{"version":2,"new":1,"pages":[{"text":"x","origin":"LATER"}]}""")
                ?.pages
                ?.single()
                ?.text,
        )
    }
}

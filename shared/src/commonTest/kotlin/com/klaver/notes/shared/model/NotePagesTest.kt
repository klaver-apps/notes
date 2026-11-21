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

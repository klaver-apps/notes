package com.klaver.notes.desktop.data

import com.klaver.notes.shared.model.Note
import com.klaver.notes.shared.model.NoteFile
import com.klaver.notes.shared.model.NotePage
import com.klaver.notes.shared.model.NotePageKind
import com.klaver.notes.shared.model.NoteType
import com.klaver.notes.shared.model.PageSettings
import com.klaver.notes.shared.model.PageTextContent
import com.klaver.notes.shared.model.PageTextFile
import com.klaver.notes.shared.model.PageTextRef
import com.klaver.notes.shared.model.PageTextWrite
import com.klaver.notes.shared.sync.AttachmentKind
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The pages of the documents over the database and the files of the computer ([DocumentPages],
 * [PageTexts]): the same functions and the same rules as on Android (`DocumentPagesTest` there).
 */
class DocumentPagesTest {
    private val data = TestDataDir()
    private val storage = data.open()
    private val database = storage.database
    private val store = storage.attachments
    private val documents = storage.documents
    private val made = HashSet<Int>()

    @After
    fun cleanUp() {
        storage.close()
        data.delete()
    }

    /** An image page; its two files are put in the store the first time it is asked for. */
    private fun page(number: Int): NotePage {
        if (made.add(number)) {
            store.add(
                AttachmentKind.IMAGE,
                "original$number.jpg",
                "photo $number".byteInputStream(),
            )
            store.add(
                AttachmentKind.IMAGE,
                "processed$number.jpg",
                "page $number".byteInputStream(),
            )
        }
        return NotePage(
            id = "page$number".padEnd(32, '0'),
            original = NoteFile("original$number.jpg", "IMG_$number.jpg", "image/jpeg"),
            processed = "processed$number.jpg",
            settings = PageSettings(rotation = 90),
        )
    }

    private fun text(words: String) =
        PageTextFile(engine = "test", pages = listOf(PageTextContent(text = words)))

    private fun stored(id: String) = database.readBlocking { note(id) }!!

    private fun search(keyword: String, hidden: Boolean = false) =
        database
            .readBlocking { notes(NoteQuery(keyword = keyword, hidden = hidden)) }
            .map { it.note.title }

    private fun exists(name: String) = store.exists(AttachmentKind.IMAGE, name)

    @Test
    fun pagesAreAddedMovedAndRemovedAndTheDocumentIsDated() {
        val id = documents.create(Note(title = "Insurance", modifiedTimestamp = 5)).id
        assertEquals(NoteType.DOCUMENT, stored(id).note.type)
        assertEquals(emptyList<NotePage>(), documents.pages(id))

        data.now = 2_000_000
        val before = stored(id).revision
        assertTrue(documents.add(id, listOf(page(1), page(2))))
        assertTrue(documents.add(id, listOf(page(3)), index = 0))
        assertEquals(listOf(page(3), page(1), page(2)), documents.pages(id))
        assertEquals(2_000_000, stored(id).note.modifiedTimestamp)
        assertEquals(before + 2, stored(id).revision)

        assertTrue(documents.move(id, page(3).id, 2))
        assertEquals(listOf(page(1), page(2), page(3)), documents.pages(id))

        assertTrue(documents.remove(id, listOf(page(2).id)))
        assertEquals(listOf(page(1), page(3)), documents.pages(id))
        assertFalse(exists("original2.jpg"))
        assertFalse(exists("processed2.jpg"))
        assertTrue(exists("original1.jpg"))
        assertTrue(exists("processed3.jpg"))

        // Not a document, or no such note
        val plain = database.writeBlocking { createNote(Note(title = "Plain")) }.id
        assertFalse(documents.add(plain, listOf(page(4))))
        assertNull(documents.pages(plain))
        assertFalse(documents.add("f".repeat(32), listOf(page(4))))
    }

    @Test
    fun aTextIsWrittenForThePageItWasReadFromAndFoundByTheSearch() {
        val id = documents.create(Note(title = "Insurance", pages = listOf(page(1), page(2)))).id
        val source = page(1).fingerprint
        val before = stored(id)

        val written = documents.writeText(id, page(1).id, source, text("Contrat d'assurance École"))

        assertEquals(PageTextWrite.WRITTEN, written)
        val read = stored(id).note.pages[0]
        assertFalse(read.needsText)
        assertTrue(stored(id).note.pages[1].needsText)
        // The file of the text is an attachment among the files, encrypted as the others
        val file = storage.pageTexts.read(read.text!!.file)!!
        assertEquals("Contrat d'assurance École", file.pages[0].text)
        assertEquals(source, file.source)
        assertFalse(containsPlainText(data.dir, "assurance"))
        // A change for the other devices, not a modification by the user
        assertEquals(before.revision + 1, stored(id).revision)
        assertEquals(before.note.modifiedTimestamp, stored(id).note.modifiedTimestamp)
        assertEquals(listOf("Insurance"), search("école"))
        assertEquals(listOf("Insurance"), search("ASSURANCE"))
        assertEquals(emptyList<String>(), search("facture"))
        assertEquals(
            listOf("Contrat d'assurance École", ""),
            storage.pageTexts.of(stored(id).note.pages),
        )
    }

    @Test
    fun aPageWorkedAgainKeepsItsTextAndIsToReadAgain() {
        val id = documents.create(Note(title = "Insurance", pages = listOf(page(1)))).id
        val source = page(1).fingerprint
        documents.writeText(id, page(1).id, source, text("Ancien texte"))
        val old = stored(id).note.pages[0].text!!

        // Cropped on the computer: another file of the page, nothing to mark
        store.add(AttachmentKind.IMAGE, "again.jpg", "page 1 cropped".byteInputStream())
        assertTrue(
            documents.replaceProcessed(id, page(1).id, "again.jpg", PageSettings(rotation = 180))
        )

        val now = stored(id).note.pages[0]
        assertEquals("again.jpg", now.processed)
        assertFalse(exists("processed1.jpg"))
        assertTrue(exists("original1.jpg"))
        assertEquals(old, now.text)
        assertTrue(now.needsText)
        assertEquals(listOf("Insurance"), search("ancien"))

        // A text read from the page of before is thrown away, and leaves no file
        val files = database.readBlocking { attachments() }.size
        assertEquals(
            PageTextWrite.CHANGED,
            documents.writeText(id, page(1).id, source, text("Nouveau texte")),
        )
        assertEquals(old, stored(id).note.pages[0].text)
        assertEquals(files, database.readBlocking { attachments() }.size)
        assertEquals(emptyList<String>(), search("nouveau"))
        assertEquals(
            PageTextWrite.MISSING,
            documents.writeText("f".repeat(32), page(1).id, source, text("x")),
        )

        // Read again from the page as it is: the text of before goes
        assertEquals(
            PageTextWrite.WRITTEN,
            documents.writeText(id, page(1).id, "again.jpg", text("Nouveau texte")),
        )
        assertFalse(stored(id).note.pages[0].needsText)
        assertEquals(listOf("Insurance"), search("nouveau"))
        assertEquals(emptyList<String>(), search("ancien"))
        assertFalse(store.exists(AttachmentKind.FILE, old.file))

        // The mark set and removed by hand
        assertTrue(documents.markTextStale(id, page(1).id))
        assertTrue(stored(id).note.pages[0].needsText)
        assertTrue(documents.markTextStale(id, page(1).id, stale = false))
        assertFalse(stored(id).note.pages[0].needsText)
    }

    @Test
    fun aWriterInTheBackgroundWaitsForTheEditorThatHoldsTheNote() {
        val id = documents.create(Note(title = "Insurance", pages = listOf(page(1)))).id
        database.editing.begin(id)

        val held = documents.writeText(id, page(1).id, page(1).fingerprint, text("Texte reconnu"))

        assertEquals(PageTextWrite.HELD, held)
        assertNull(stored(id).note.pages[0].text)
        assertEquals(emptySet<String>(), database.readBlocking { pageTextNames() })
        // The editor itself writes while it holds its note
        assertEquals(
            PageTextWrite.WRITTEN,
            documents.writeText(
                id,
                page(1).id,
                page(1).fingerprint,
                text("Texte"),
                byEditor = true,
            ),
        )

        // Given back: the writer tries again
        database.editing.end(id)
        assertEquals(
            PageTextWrite.WRITTEN,
            documents.writeText(id, page(1).id, page(1).fingerprint, text("Texte reconnu")),
        )
        assertEquals(listOf("Insurance"), search("reconnu"))
    }

    @Test
    fun theTextOfAHiddenDocumentNeverBringsItOutOfTheHiddenNotes() {
        val id = documents.create(Note(title = "Secret", hidden = true, pages = listOf(page(1)))).id
        documents.writeText(id, page(1).id, page(1).fingerprint, text("Bulletin de salaire"))

        assertEquals(emptyList<String>(), search("salaire"))
        assertEquals(listOf("Secret"), search("salaire", hidden = true))
    }

    @Test
    fun theFilesOfThePagesAreKeptWhileAPageNamesThemAndGoWithTheDocument() {
        store.add(AttachmentKind.FILE, "contract.pdf", "%PDF".byteInputStream())
        val pdf =
            NotePage(
                id = "c".repeat(32),
                kind = NotePageKind.PDF,
                original = NoteFile("contract.pdf", "Contrat.pdf", "application/pdf"),
                pageCount = 3,
            )
        val id = documents.create(Note(title = "Insurance", pages = listOf(page(1), pdf))).id
        documents.writeText(id, pdf.id, pdf.fingerprint, text("Conditions générales"))
        val textFile = stored(id).note.pages[1].text!!.file
        // Another document names the processed file of the first page
        documents.create(
            Note(
                title = "Other",
                pages = listOf(NotePage(id = "b".repeat(32), processed = "processed1.jpg")),
            )
        )
        val later = data.now + 2 * AttachmentStore.UNUSED_AFTER_MILLIS

        // Named by pages: never taken for files without a note
        assertEquals(0, store.deleteUnused(now = later))
        assertTrue(store.exists(AttachmentKind.FILE, "contract.pdf"))
        assertTrue(store.exists(AttachmentKind.FILE, textFile))
        assertEquals(
            setOf(
                AttachmentKind.IMAGE to "original1.jpg",
                AttachmentKind.IMAGE to "processed1.jpg",
                AttachmentKind.FILE to "contract.pdf",
                AttachmentKind.FILE to textFile,
            ),
            database.readBlocking { referencedAttachments() },
        )

        // Deleted for good: its files go, but the one another page names
        database.writeBlocking { deleteNote(id) }
        assertEquals(3, store.deleteUnused(now = System.currentTimeMillis() + later))
        assertFalse(exists("original1.jpg"))
        assertFalse(store.exists(AttachmentKind.FILE, "contract.pdf"))
        assertFalse(store.exists(AttachmentKind.FILE, textFile))
        assertTrue(exists("processed1.jpg"))
        // The search forgets the text of the pages that are gone
        assertEquals(setOf(textFile), database.readBlocking { pageTextNames() })
        storage.pageTexts.refresh()
        assertEquals(emptySet<String>(), database.readBlocking { pageTextNames() })
    }

    @Test
    fun theIndexIsMadeAgainFromTheFilesOfTheTexts() {
        // A document received from another device, then the file of its text
        val received = page(1).copy(text = PageTextRef("received.json", page(1).fingerprint))
        documents.create(Note(title = "Invoice", pages = listOf(received)))
        assertEquals(emptyList<String>(), search("facture"))

        store.add(
            AttachmentKind.FILE,
            "received.json",
            text("Facture du garage").encode().byteInputStream(),
        )
        assertEquals(1, storage.pageTexts.refresh())

        assertEquals(listOf("Invoice"), search("facture"))
        assertEquals(0, storage.pageTexts.refresh())
    }

    @Test
    fun theImagesOfThePagesOfAHiddenDocumentAreToldAsHidden() {
        val written = ArrayList<String>()
        database.writeBlocking {
            putNote(
                "a".repeat(32),
                Note(type = NoteType.DOCUMENT, hidden = true, pages = listOf(page(1))),
            )
            written += hiddenImages
        }

        assertEquals(setOf("original1.jpg", "processed1.jpg"), written.toSet())
    }
}

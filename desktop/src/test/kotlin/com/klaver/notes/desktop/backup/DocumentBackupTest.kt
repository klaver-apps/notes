package com.klaver.notes.desktop.backup

import com.klaver.notes.desktop.data.NoteQuery
import com.klaver.notes.desktop.data.NotesStorage
import com.klaver.notes.desktop.data.attachmentNames
import com.klaver.notes.shared.model.Note
import com.klaver.notes.shared.model.NoteFile
import com.klaver.notes.shared.model.NotePage
import com.klaver.notes.shared.model.NotePageKind
import com.klaver.notes.shared.model.NoteType
import com.klaver.notes.shared.model.PageColorMode
import com.klaver.notes.shared.model.PagePoint
import com.klaver.notes.shared.model.PageQuad
import com.klaver.notes.shared.model.PageSettings
import com.klaver.notes.shared.model.PageTextContent
import com.klaver.notes.shared.model.PageTextFile
import com.klaver.notes.shared.model.PageTextOrigin
import com.klaver.notes.shared.model.PageTextWrite
import com.klaver.notes.shared.model.PageWord
import com.klaver.notes.shared.model.pageCount
import com.klaver.notes.shared.sync.AttachmentKind
import java.io.File
import net.lingala.zip4j.ZipFile
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The documents in the backups of this computer (`archive/document-scanning`, sous-étape 07): a
 * document goes whole into a backup (the photos, the pages made from them, their settings, the
 * imported PDF, the text read) and comes back whole; a restore adds, and never changes a document
 * this computer has.
 */
class DocumentBackupTest {
    private val dirs = BackupTestDirs()

    @After fun close() = dirs.close()

    private fun bytes(seed: Int, size: Int) = ByteArray(size) { (it * 31 + seed * 7).toByte() }

    private fun NotesStorage.image(name: String, seed: Int, size: Int = 2_000): String {
        attachments.add(AttachmentKind.IMAGE, name, bytes(seed, size).inputStream())
        return name
    }

    private fun words(text: String) =
        PageTextContent(
            text = text,
            width = 1_000,
            height = 1_400,
            words =
                text.split(" ").mapIndexed { index, word ->
                    PageWord(word, 10 + 90 * index, 20, 90 + 90 * index, 60, 40, 62)
                },
        )

    /**
     * A document with every kind of entry: a page scanned and read, a page worked again since its
     * text was read (to read again), an image kept as it is and never read, and an imported PDF of
     * three pages whose last page has no text yet. Returns its identity.
     */
    private fun NotesStorage.makeDocument(
        title: String = "Assurance",
        hidden: Boolean = false,
    ): String {
        val scanned =
            NotePage(
                id = "a".repeat(32),
                original = NoteFile(image("photo1.jpg", 1, 9_000), "IMG_0001.jpg", "image/jpeg"),
                processed = image("page1.jpg", 2),
                settings =
                    PageSettings(
                        quad =
                            PageQuad(
                                PagePoint(0.1, 0.1),
                                PagePoint(0.9, 0.12),
                                PagePoint(0.88, 0.95),
                                PagePoint(0.08, 0.9),
                            ),
                        rotation = 90,
                        colorMode = PageColorMode.GRAYSCALE,
                        autoColorMode = PageColorMode.COLOR,
                        sourceWidth = 4_000,
                        sourceHeight = 3_000,
                        focalLength = 6.8f,
                    ),
            )
        val reworked =
            NotePage(
                id = "b".repeat(32),
                original = NoteFile(image("photo2.jpg", 3, 9_000), "IMG_0002.jpg", "image/jpeg"),
                processed = image("page2.jpg", 4),
                settings = PageSettings(rotation = 0),
            )
        val kept =
            NotePage(
                id = "c".repeat(32),
                original = NoteFile(image("imported.png", 5), "reçu.png", "image/png"),
            )
        attachments.add(AttachmentKind.FILE, "contract.pdf", bytes(6, 30_000).inputStream())
        val pdf =
            NotePage(
                id = "d".repeat(32),
                kind = NotePageKind.PDF,
                original = NoteFile("contract.pdf", "Contrat d'assurance.pdf", "application/pdf"),
                pageCount = 3,
            )
        val id =
            documents
                .create(
                    Note(
                        title = title,
                        body = "Contrat de la maison",
                        labels = listOf("Papiers"),
                        hidden = hidden,
                        timestamp = 1_790_000_000_000,
                        modifiedTimestamp = 1_790_000_100_000,
                        pages = listOf(scanned, reworked, kept, pdf),
                    )
                )
                .id
        fun read(page: NotePage, text: PageTextFile, partial: Boolean = false) =
            assertEquals(
                PageTextWrite.WRITTEN,
                documents.writeText(id, page.id, page.fingerprint, text, partial),
            )
        read(
            scanned,
            PageTextFile(
                engine = "tesseract",
                languages = "fra",
                pages = listOf(words("Police habitation Dupont")),
            ),
        )
        read(
            reworked,
            PageTextFile(engine = "tesseract", pages = listOf(words("Garantie incendie"))),
        )
        // Worked again since: its text stays, read from the page of before
        assertTrue(
            documents.replaceProcessed(
                id,
                reworked.id,
                image("page2-turned.jpg", 7),
                PageSettings(rotation = 180),
            )
        )
        read(
            pdf,
            PageTextFile(
                engine = "pdf",
                pages =
                    listOf(
                        PageTextContent("Conditions générales", PageTextOrigin.PDF),
                        PageTextContent("Franchise et plafonds", PageTextOrigin.PDF),
                        PageTextContent("", PageTextOrigin.NONE),
                    ),
            ),
            partial = true,
        )
        return id
    }

    private fun NotesStorage.search(keyword: String, hidden: Boolean = false) =
        database
            .readBlocking { notes(NoteQuery(keyword = keyword, hidden = hidden)) }
            .map { it.note.title }

    private fun backupOf(storage: NotesStorage, password: String = ""): File =
        File(dirs.out, "backup-${dirs.out.list().orEmpty().size}.zip").also {
            dirs.archive(storage).export(it, password)
        }

    private fun entries(zip: File) = ZipFile(zip).use { it.fileHeaders.map { h -> h.fileName } }

    @Test
    fun aDocumentIsBackedUpWholeAndRestoredWholeOnAnotherComputer() {
        val source = dirs.storage("a")
        val id = source.makeDocument()
        val document = source.notesById().getValue(id)
        assertEquals(6, document.pageCount)
        assertEquals(listOf(false, true, true, true), document.pages.map { it.needsText })

        val zip = backupOf(source)

        // Every file of the pages is in the backup, in the folders of the attachments of Android:
        // 3 photos, 2 pages made from them and the PDF, and the 3 files of the texts
        val names = entries(zip)
        for ((kind, name) in document.attachmentNames()) {
            assertTrue("$kind $name", "${kind.backupFolder}/$name" in names)
        }
        assertEquals(5, names.count { it.startsWith("Images/") })
        assertEquals(4, names.count { it.startsWith("Files/") })
        // (the page made before the page was worked again is not a file of the document any more)
        assertFalse("Images/page2.jpg" in names)

        val target = dirs.storage("b")
        val (result, _) = dirs.archive(target).restore(zip)
        assertEquals(NotesImportResult(inserted = 1, duplicates = 0, corrupted = 0), result)
        // The same document under the same identity: the same pages to the letter (identities,
        // settings, names of the files, texts and what they were read from), the same files
        assertEquals(source.notesById(), target.notesById())
        assertEquals(NoteType.DOCUMENT, target.notesById().getValue(id).type)
        assertEquals(source.fileContents(), target.fileContents())
        assertEquals(9, target.fileContents().size)
        // The text of its pages is searched at once, read again or not
        assertEquals(listOf("Assurance"), target.search("Dupont"))
        assertEquals(listOf("Assurance"), target.search("incendie"))
        assertEquals(listOf("Assurance"), target.search("Franchise"))
        // The text of each page with the place of its words came with its file
        val text = target.pageTexts.read(document.pages[0].text!!.file)!!
        assertEquals("Police habitation Dupont", text.pages.single().text)
        assertEquals(3, text.pages.single().words.size)
        // Nothing of the backup is left in clear
        assertEquals(emptyList<File>(), dirs.temp.directory.listFiles().orEmpty().toList())
    }

    @Test
    fun aHiddenDocumentInAProtectedBackupComesBackHidden() {
        val source = dirs.storage("a")
        val id = source.makeDocument(hidden = true)
        val zip = backupOf(source, password = "s3cret")
        // Nothing of the document in clear in the file
        val bytes = String(zip.readBytes(), Charsets.ISO_8859_1)
        assertFalse("Dupont" in bytes)
        assertFalse("Contrat" in bytes)

        val target = dirs.storage("b")
        dirs.archive(target).restore(zip, password = "s3cret")
        assertEquals(source.notesById(), target.notesById())
        assertTrue(target.notesById().getValue(id).hidden)
        assertEquals(emptyList<String>(), target.search("Dupont"))
        assertEquals(listOf("Assurance"), target.search("Dupont", hidden = true))
    }

    @Test
    fun restoredNextToTheDocumentItWasMadeFromTheBackupAddsNothing() {
        val storage = dirs.storage("a")
        storage.makeDocument()
        val zip = backupOf(storage)
        val before = storage.notesById()
        val files = storage.fileContents()

        val (result, _) = dirs.archive(storage).restore(zip)

        assertEquals(NotesImportResult(inserted = 0, duplicates = 1, corrupted = 0), result)
        assertEquals(before, storage.notesById())
        assertEquals(files, storage.fileContents())
        // No file of the restore left behind
        assertEquals(
            files.keys,
            storage.database.readBlocking { attachments() }.map { "${it.kind}/${it.name}" }.toSet(),
        )
    }

    @Test
    fun aDocumentThisComputerKnowsIsRestoredAsAnotherDocumentWithItsOwnFiles() {
        val storage = dirs.storage("a")
        val id = storage.makeDocument()
        val zip = backupOf(storage)
        val before = storage.notesById()
        val files = storage.fileContents()

        val (result, _) = dirs.archive(storage).restore(zip, checkDuplicates = false)

        assertEquals(1, result.inserted)
        val after = storage.notesById()
        assertEquals(2, after.size)
        // The document there was is untouched: its pages, its files
        assertEquals(before, after.filterKeys { it == id })
        assertEquals(files, storage.fileContents().filterKeys { it in files })
        val original = before.getValue(id)
        val copy = after.filterKeys { it != id }.values.single()
        // The other one is the same document, with files of its own
        assertEquals(NoteType.DOCUMENT, copy.type)
        assertEquals(original.pages.map { it.id }, copy.pages.map { it.id })
        assertEquals(original.pages.map { it.settings }, copy.pages.map { it.settings })
        assertEquals(original.pages.map { it.pageCount }, copy.pages.map { it.pageCount })
        assertEquals(original.pages.map { it.needsText }, copy.pages.map { it.needsText })
        assertEquals(original.pages.map { it.text?.partial }, copy.pages.map { it.text?.partial })
        val names =
            storage.database.readBlocking { allNotes() }.flatMap { it.note.attachmentNames() }
        assertEquals(18, names.size)
        assertEquals(names.size, names.toSet().size)
        assertEquals(
            files.values.sortedBy { it.hashCode() },
            storage.fileContents().filterKeys { it !in files }.values.sortedBy { it.hashCode() },
        )
        // Both are found by the text of their pages
        assertEquals(2, storage.search("Dupont").size)
        assertEquals(2, storage.search("Franchise").size)
    }

    @Test
    fun aDocumentChangedSinceTheBackupIsNeverWrittenOver() {
        val storage = dirs.storage("a")
        val id = storage.makeDocument()
        val zip = backupOf(storage)
        // Since the backup: a page removed (its files are deleted), another one read again
        val backedUp = storage.notesById().getValue(id)
        assertTrue(storage.documents.remove(id, listOf(backedUp.pages[0].id)))
        assertEquals(
            PageTextWrite.WRITTEN,
            storage.documents.writeText(
                id,
                backedUp.pages[1].id,
                backedUp.pages[1].fingerprint,
                PageTextFile(pages = listOf(words("Relu après la sauvegarde"))),
            ),
        )
        assertFalse(storage.attachments.exists(AttachmentKind.IMAGE, "photo1.jpg"))
        val current = storage.notesById().getValue(id)
        val files = storage.fileContents()

        val (result, _) = dirs.archive(storage).restore(zip)

        assertEquals(NotesImportResult(inserted = 1, duplicates = 0, corrupted = 0), result)
        val after = storage.notesById()
        // The document of this computer keeps its three pages and the text read since
        assertEquals(current, after.getValue(id))
        assertEquals(files, storage.fileContents().filterKeys { it in files })
        // The document of the backup is next to it, whole: its four pages, the page removed with
        // its files (under their names of the backup or not: nothing is written over)
        val restored = after.filterKeys { it != id }.values.single()
        assertEquals(backedUp.pages.map { it.id }, restored.pages.map { it.id })
        assertEquals(backedUp.pages.map { it.needsText }, restored.pages.map { it.needsText })
        assertEquals(
            bytes(1, 9_000).toList(),
            storage.attachments
                .readBytes(AttachmentKind.IMAGE, restored.pages[0].original!!.localName)
                .toList(),
        )
        assertEquals(listOf("Assurance"), storage.search("Relu"))
        assertEquals(1, storage.search("Dupont").size)
        assertEquals(2, storage.search("Franchise").size)
        val names =
            storage.database.readBlocking { allNotes() }.flatMap { it.note.attachmentNames() }
        assertEquals(names.size, names.toSet().size)
    }

    @Test
    fun aDocumentDeletedHereComesBackAsAnotherDocument() {
        val storage = dirs.storage("a")
        val id = storage.makeDocument()
        val zip = backupOf(storage)
        val backedUp = storage.notesById().getValue(id)
        storage.database.writeBlocking { deleteNote(id) }
        assertEquals(9, storage.attachments.deleteUnused(olderThanMillis = 0))

        val (result, _) = dirs.archive(storage).restore(zip)

        assertEquals(1, result.inserted)
        val after = storage.notesById()
        // Never under the identity the devices agreed to delete
        assertFalse(id in after)
        assertTrue(storage.database.readBlocking { deletedNote(id) } != null)
        val restored = after.values.single()
        assertEquals(backedUp.pages.map { it.id }, restored.pages.map { it.id })
        assertEquals(backedUp.pages.map { it.needsText }, restored.pages.map { it.needsText })
        assertEquals(9, storage.fileContents().size)
        assertEquals(listOf("Assurance"), storage.search("Dupont"))
    }

    @Test
    fun aPageKeepsWhatTheBackupStillHasOfItsFiles() {
        val source = dirs.storage("a")
        val id = source.makeDocument()
        val zip = backupOf(source)
        val backedUp = source.notesById().getValue(id)
        // A backup someone took files out of: the page made from the first photo, the file of the
        // text of the second page, the image of the third page, and the PDF
        ZipFile(zip).use {
            it.removeFile("Images/page1.jpg")
            it.removeFile("Files/${backedUp.pages[1].text!!.file}")
            it.removeFile("Images/imported.png")
            it.removeFile("Files/contract.pdf")
        }

        val target = dirs.storage("b")
        val (result, _) = dirs.archive(target).restore(zip)

        assertEquals(1, result.inserted)
        val restored = target.notesById().getValue(id)
        // The pages without anything left to show are gone, the others stay
        assertEquals(backedUp.pages.take(2).map { it.id }, restored.pages.map { it.id })
        // The first page shows its photo; its text, read from the page made, is to read again
        assertNull(restored.pages[0].processed)
        assertEquals("photo1.jpg", restored.pages[0].fingerprint)
        assertEquals(backedUp.pages[0].settings, restored.pages[0].settings)
        assertEquals(backedUp.pages[0].text, restored.pages[0].text)
        assertTrue(restored.pages[0].needsText)
        assertEquals(listOf("Assurance"), target.search("Dupont"))
        // The second page has no text any more
        assertEquals(backedUp.pages[1].copy(text = null), restored.pages[1])
        assertEquals(emptyList<String>(), target.search("incendie"))
        // No name without its file, and nothing of the PDF (its text neither)
        val names = restored.attachmentNames()
        assertEquals(4, names.size)
        assertTrue(names.all { (kind, name) -> target.attachments.exists(kind, name) })
        assertEquals(
            names.map { (kind, name) -> "$kind/$name" }.toSet(),
            target.database.readBlocking { attachments() }.map { "${it.kind}/${it.name}" }.toSet(),
        )
        assertEquals(emptyList<String>(), target.search("Franchise"))
        assertNotEquals(backedUp, restored)
    }

    /**
     * A page worked again on two devices is two entries made from the same photo (`mergePages`):
     * the photo is one file in the backup, and one file once restored, also when the document is
     * restored as another one.
     */
    @Test
    fun aPhotoNamedByTwoPagesIsOneFileInTheBackupAndOnceRestored() {
        val source = dirs.storage("a")
        val photo = NoteFile(source.image("photo.jpg", 1, 9_000), "IMG_0001.jpg", "image/jpeg")
        val pages =
            listOf(
                NotePage(
                    id = "a".repeat(32),
                    original = photo,
                    processed = source.image("a.jpg", 2),
                ),
                NotePage(
                    id = "b".repeat(32),
                    original = photo,
                    processed = source.image("b.jpg", 3),
                ),
            )
        val id = source.documents.create(Note(title = "Deux images", pages = pages)).id
        val zip = backupOf(source)
        assertEquals(3, entries(zip).count { it.startsWith("Images/") })

        val target = dirs.storage("b")
        dirs.archive(target).restore(zip)
        assertEquals(source.notesById(), target.notesById())
        assertEquals(3, target.database.readBlocking { attachments() }.size)

        // Next to itself, as another document: one copy of the photo for its two pages
        dirs.archive(source).restore(zip, checkDuplicates = false)
        val copy = source.notesById().filterKeys { it != id }.values.single()
        assertEquals(copy.pages[0].original, copy.pages[1].original)
        assertNotEquals("photo.jpg", copy.pages[0].original?.localName)
        assertEquals(6, source.database.readBlocking { attachments() }.size)
    }

    @Test
    fun aBareDatabaseGivesTheDocumentWithoutThePagesWhoseFilesAreNotHere() {
        val source = dirs.storage("a")
        val id = source.makeDocument()
        val zip = backupOf(source)
        ZipFile(zip).use { it.extractFile(AndroidDatabase.FILE_NAME, dirs.out.path) }

        val target = dirs.storage("b")
        val result = dirs.archive(target).restoreDatabase(File(dirs.out, AndroidDatabase.FILE_NAME))

        assertEquals(1, result.inserted)
        val restored = target.notesById().getValue(id)
        assertEquals(NoteType.DOCUMENT, restored.type)
        assertEquals("Contrat de la maison", restored.body)
        assertEquals(emptyList<NotePage>(), restored.pages)
    }
}

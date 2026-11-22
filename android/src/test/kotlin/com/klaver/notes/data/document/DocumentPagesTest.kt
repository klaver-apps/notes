package com.klaver.notes.data.document

import android.app.Application
import android.content.ContextWrapper
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.klaver.notes.data.NotesDatabase
import com.klaver.notes.data.ShadowContextImplMedia
import com.klaver.notes.data.model.BaseNote
import com.klaver.notes.data.model.Converters
import com.klaver.notes.data.model.FileAttachment
import com.klaver.notes.data.model.Folder
import com.klaver.notes.data.model.NoteViewMode
import com.klaver.notes.data.model.Type
import com.klaver.notes.data.sync.AndroidSyncStore
import com.klaver.notes.data.sync.AttachmentHashes
import com.klaver.notes.data.sync.NotesBeingEdited
import com.klaver.notes.presentation.viewmodel.edit.EditActivityViewModel
import com.klaver.notes.presentation.viewmodel.preference.NotesPreferences
import com.klaver.notes.shared.model.NoteFile
import com.klaver.notes.shared.model.NotePage
import com.klaver.notes.shared.model.NotePageKind
import com.klaver.notes.shared.model.PageSettings
import com.klaver.notes.shared.model.PageTextContent
import com.klaver.notes.shared.model.PageTextFile
import com.klaver.notes.shared.model.PageTextRef
import com.klaver.notes.shared.model.PageTextWrite
import com.klaver.notes.shared.sync.AttachmentKind
import com.klaver.notes.shared.sync.engine.SyncPeerState
import com.klaver.notes.test.FakeAndroidKeyStore
import com.klaver.notes.utils.backup.readBaseNotes
import com.klaver.notes.utils.deleteAttachments
import com.klaver.notes.utils.getCurrentFilesDirectory
import com.klaver.notes.utils.getCurrentImagesDirectory
import com.klaver.notes.utils.withCopiedAttachmentFiles
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.SQLiteMode

/**
 * The pages of the documents over the database and the files of the app ([DocumentPages],
 * [PageTexts]): what the screens, the imports and the OCR write, the search in the text of the
 * pages, the files that go with the pages.
 */
@RunWith(AndroidJUnit4::class)
@Config(manifest = Config.NONE, sdk = [36], shadows = [ShadowContextImplMedia::class])
@SQLiteMode(SQLiteMode.Mode.NATIVE)
class DocumentPagesTest {

    companion object {
        @JvmStatic
        @BeforeClass
        fun beforeClass() {
            FakeAndroidKeyStore.setup
        }
    }

    private lateinit var application: Application
    private lateinit var database: NotesDatabase
    private lateinit var documents: DocumentPages
    private var clock = 10_000L
    private val made = HashSet<Int>()

    private val notes
        get() = database.getBaseNoteDao()

    private val images
        get() = application.getCurrentImagesDirectory()

    private val files
        get() = application.getCurrentFilesDirectory()

    @Before
    fun setUp() {
        application = ApplicationProvider.getApplicationContext()
        NotesPreferences.clearInstance()
        NotesDatabase.clearInstance()
        NotesBeingEdited.clear()
        database =
            Room.inMemoryDatabaseBuilder(application, NotesDatabase::class.java)
                .allowMainThreadQueries()
                .build()
                .also { NotesDatabase.postInstance(it) }
        documents = DocumentPages(application, database) { clock }
    }

    @After
    fun tearDown() {
        NotesBeingEdited.clear()
        NotesDatabase.clearInstance()
        NotesPreferences.clearInstance()
        listOf(images, files).forEach { folder -> folder.listFiles()?.forEach { it.delete() } }
    }

    private fun note(title: String, type: Type = Type.DOCUMENT, hidden: Boolean = false) =
        BaseNote(
            id = 0,
            type = type,
            folder = Folder.NOTES,
            color = BaseNote.COLOR_DEFAULT,
            title = title,
            pinned = false,
            timestamp = 1_000,
            modifiedTimestamp = 2_000,
            labels = emptyList(),
            body = "",
            spans = emptyList(),
            items = emptyList(),
            images = emptyList(),
            files = emptyList(),
            audios = emptyList(),
            reminders = emptyList(),
            viewMode = NoteViewMode.EDIT,
            isPinnedToStatus = false,
            hidden = hidden,
        )

    /** An image page; its two files are put on the disk the first time it is asked for. */
    private fun page(number: Int): NotePage {
        if (made.add(number)) {
            File(images, "original$number.jpg").writeText("photo $number")
            File(images, "processed$number.jpg").writeText("page $number")
        }
        return NotePage(
            id = "page$number".padEnd(32, '0'),
            original = NoteFile("original$number.jpg", "IMG_$number.jpg", "image/jpeg"),
            processed = "processed$number.jpg",
            settings = PageSettings(rotation = 90),
        )
    }

    private fun text(words: String) =
        PageTextFile(
            engine = "test",
            languages = "fra",
            timestamp = 5,
            pages = listOf(PageTextContent(text = words, width = 100, height = 200)),
        )

    private fun stored(id: Long) = notes.get(id)!!

    private fun revision() = runBlocking { database.getSyncDao().getRevision() }

    private fun search(keyword: String, hidden: Boolean = false) = runBlocking {
        notes.getByKeyword(keyword, Folder.NOTES, "", hidden).first().map { it.title }
    }

    @Test
    fun `pages are added, moved and removed, and the document is dated`() =
        runBlocking<Unit> {
            val id = documents.create(note("Insurance", type = Type.NOTE))
            assertEquals(Type.DOCUMENT, stored(id).type)
            assertEquals(emptyList<NotePage>(), documents.pages(id))

            clock = 20_000
            val before = revision()
            assertTrue(documents.add(id, listOf(page(1), page(2))))
            assertTrue(documents.add(id, listOf(page(3)), index = 0))
            assertEquals(listOf(page(3), page(1), page(2)), documents.pages(id))
            assertEquals(20_000, stored(id).modifiedTimestamp)
            assertEquals(before + 2, revision())

            assertTrue(documents.move(id, page(3).id, 2))
            assertEquals(listOf(page(1), page(2), page(3)), documents.pages(id))

            assertTrue(documents.remove(id, listOf(page(2).id)))
            assertEquals(listOf(page(1), page(3)), documents.pages(id))
            // Its files go with it, the others stay
            assertFalse(File(images, "original2.jpg").exists())
            assertFalse(File(images, "processed2.jpg").exists())
            assertTrue(File(images, "original1.jpg").exists())
            assertTrue(File(images, "processed3.jpg").exists())

            // Not a document, or no such note
            val plain = notes.insert(note("Plain", type = Type.NOTE))
            assertFalse(documents.add(plain, listOf(page(4))))
            assertNull(documents.pages(plain))
            assertFalse(documents.add(999, listOf(page(4))))
        }

    @Test
    fun `a text is written for the page it was read from, and found by the search`() =
        runBlocking<Unit> {
            val id = documents.create(note("Insurance").copy(pages = listOf(page(1), page(2))))
            val source = page(1).fingerprint
            val dated = stored(id).modifiedTimestamp
            val before = revision()

            val written =
                documents.writeText(id, page(1).id, source, text("Contrat d'assurance École"))

            assertEquals(PageTextWrite.WRITTEN, written)
            val read = stored(id).pages[0]
            assertFalse(read.needsText)
            assertTrue(stored(id).pages[1].needsText)
            assertEquals(source, read.text!!.source)
            // The file of the text is an attachment among the files
            val file = File(files, read.text!!.file)
            assertEquals(
                "Contrat d'assurance École",
                PageTextFile.decode(file.readText())!!.pages[0].text,
            )
            assertEquals(source, PageTexts.read(application, file.name)!!.source)
            // A change for the other devices, not a modification by the user
            assertEquals(before + 1, revision())
            assertEquals(dated, stored(id).modifiedTimestamp)
            // Found whatever the case of its letters, as the text of a note
            assertEquals(listOf("Insurance"), search("école"))
            assertEquals(listOf("Insurance"), search("ASSURANCE"))
            assertEquals(emptyList<String>(), search("facture"))
            assertEquals(
                listOf("Contrat d'assurance École", ""),
                PageTexts.of(application, stored(id).pages),
            )
        }

    @Test
    fun `a text read from a page that changed meanwhile is thrown away`() =
        runBlocking<Unit> {
            val id = documents.create(note("Insurance").copy(pages = listOf(page(1))))
            val source = page(1).fingerprint
            assertEquals(
                PageTextWrite.WRITTEN,
                documents.writeText(id, page(1).id, source, text("Ancien texte")),
            )
            val old = stored(id).pages[0].text!!

            // Worked again while the OCR reads it (another device, or the editor)
            File(images, "again.jpg").writeText("page 1 cropped")
            assertTrue(
                documents.replaceProcessed(
                    id,
                    page(1).id,
                    "again.jpg",
                    PageSettings(rotation = 180),
                )
            )
            val result = documents.writeText(id, page(1).id, source, text("Nouveau texte"))

            assertEquals(PageTextWrite.CHANGED, result)
            val now = stored(id).pages[0]
            assertEquals("again.jpg", now.processed)
            assertEquals(180, now.settings!!.rotation)
            // The former file of the page is gone, its original stays
            assertFalse(File(images, "processed1.jpg").exists())
            assertTrue(File(images, "original1.jpg").exists())
            // The text of before stays, still found, and the page is to read again
            assertEquals(old, now.text)
            assertTrue(now.needsText)
            assertEquals(listOf("Insurance"), search("ancien"))
            assertEquals(emptyList<String>(), search("nouveau"))
            // Nothing is left of the text thrown away
            assertEquals(listOf(old.file), files.listFiles()!!.map { it.name })

            // Read again from the page as it is now
            assertEquals(
                PageTextWrite.WRITTEN,
                documents.writeText(id, page(1).id, "again.jpg", text("Nouveau texte")),
            )
            assertFalse(stored(id).pages[0].needsText)
            assertEquals(listOf("Insurance"), search("nouveau"))
            assertEquals(emptyList<String>(), search("ancien"))
            assertFalse(File(files, old.file).exists())

            // The page or the document gone meanwhile
            assertEquals(
                PageTextWrite.CHANGED,
                documents.writeText(id, "unknown".padEnd(32, '0'), "again.jpg", text("x")),
            )
            assertEquals(
                PageTextWrite.MISSING,
                documents.writeText(999, page(1).id, "again.jpg", text("x")),
            )
            assertEquals(1, files.listFiles()!!.size)
        }

    @Test
    fun `the mark is set and removed by hand`() =
        runBlocking<Unit> {
            val id = documents.create(note("Insurance").copy(pages = listOf(page(1))))
            assertFalse(documents.markTextStale(id, page(1).id))
            documents.writeText(id, page(1).id, page(1).fingerprint, text("Texte"))

            assertTrue(documents.markTextStale(id, page(1).id))
            assertTrue(stored(id).pages[0].needsText)
            assertEquals(listOf("Insurance"), search("texte"))
            assertTrue(documents.markTextStale(id, page(1).id, stale = false))
            assertFalse(stored(id).pages[0].needsText)
        }

    @Test
    fun `a writer in the background waits for the editor that holds the note`() =
        runBlocking<Unit> {
            val id = documents.create(note("Insurance").copy(pages = listOf(page(1))))
            val editor =
                EditActivityViewModel(application, NotesPreferences.getInstance(application))
            editor.type = Type.NOTE
            editor.setState(id)
            assertTrue(id in NotesBeingEdited)
            editor.title = "Home insurance"

            // The OCR ends while the editor has a change not saved yet: nothing is written
            val held =
                documents.writeText(id, page(1).id, page(1).fingerprint, text("Texte reconnu"))
            assertEquals(PageTextWrite.HELD, held)
            assertNull(stored(id).pages[0].text)
            assertEquals("Insurance", stored(id).title)
            assertEquals(0, files.listFiles()!!.size)

            // The editor saves: the document it is, with its pages, though the editor of the notes
            editor.saveNote(checkBackupOnSave = false)
            assertEquals("Home insurance", stored(id).title)
            assertEquals(Type.DOCUMENT, stored(id).type)
            assertEquals(listOf(page(1)), stored(id).pages)

            // Given back: the writer tries again, and the change of the editor is still there
            NotesBeingEdited.clear()
            val written =
                documents.writeText(id, page(1).id, page(1).fingerprint, text("Texte reconnu"))
            assertEquals(PageTextWrite.WRITTEN, written)
            assertEquals("Home insurance", stored(id).title)
            assertFalse(stored(id).pages[0].needsText)
        }

    @Test
    fun `a save of the editor keeps a text written since it read the note`() =
        runBlocking<Unit> {
            val id = documents.create(note("Insurance").copy(pages = listOf(page(1))))
            val editor =
                EditActivityViewModel(application, NotesPreferences.getInstance(application))
            editor.type = Type.NOTE
            editor.setState(id)
            editor.title = "Home insurance"
            // Written by the editor itself (its own gesture), while it holds the note
            val written =
                documents.writeText(
                    id,
                    page(1).id,
                    page(1).fingerprint,
                    text("Texte reconnu"),
                    byEditor = true,
                )
            assertEquals(PageTextWrite.WRITTEN, written)
            // And a page added meanwhile (a photo just taken)
            assertTrue(documents.add(id, listOf(page(2))))

            // The model still shows the pages it read: its save merges, it writes over nothing
            editor.saveNote(checkBackupOnSave = false)

            val saved = stored(id)
            assertEquals("Home insurance", saved.title)
            assertEquals(listOf(page(1).id, page(2).id), saved.pages.map { it.id })
            assertFalse(saved.pages[0].needsText)
            assertEquals(listOf("Home insurance"), search("reconnu"))
        }

    @Test
    fun `a document deleted for good takes its files, but those another note names`() =
        runBlocking<Unit> {
            val id = documents.create(note("Insurance").copy(pages = listOf(page(1), page(2))))
            documents.writeText(id, page(1).id, page(1).fingerprint, text("Texte"))
            val textFile = stored(id).pages[0].text!!.file
            // Another note names the original of the second page (notes duplicated by versions
            // of before share their files), another document its processed file
            notes.insert(
                note("Photo", type = Type.NOTE)
                    .copy(images = listOf(FileAttachment("original2.jpg", "x", "image/jpeg")))
            )
            documents.create(
                note("Other")
                    .copy(
                        pages = listOf(NotePage(id = "b".repeat(32), processed = "processed2.jpg"))
                    )
            )

            val deleted = stored(id)
            notes.delete(id)
            application.deleteAttachments(listOf(deleted))

            assertFalse(File(images, "original1.jpg").exists())
            assertFalse(File(images, "processed1.jpg").exists())
            assertFalse(File(files, textFile).exists())
            assertTrue(File(images, "original2.jpg").exists())
            assertTrue(File(images, "processed2.jpg").exists())
            // The search forgets the text of the pages that are gone
            assertEquals(listOf(textFile), notes.getPageTextNames())
            PageTexts.refresh(application)
            assertEquals(emptyList<String>(), notes.getPageTextNames())
        }

    @Test
    fun `the index is made again from the files of the texts`() =
        runBlocking<Unit> {
            // A document received from another device, then the file of its text
            val name = "received.json"
            val received = page(1).copy(text = PageTextRef(name, page(1).fingerprint))
            val id = documents.create(note("Invoice").copy(pages = listOf(received)))
            assertEquals(emptyList<String>(), search("facture"))

            File(files, name).writeText(text("Facture du garage").encode())
            assertEquals(1, PageTexts.refresh(application))

            assertEquals(listOf("Invoice"), search("facture"))
            assertEquals(0, PageTexts.refresh(application))
            // A text without any word is known as read: not read again at each start
            File(files, "blank.json").writeText(text("").encode())
            documents.add(
                id,
                listOf(page(2).copy(text = PageTextRef("blank.json", page(2).fingerprint))),
            )
            assertEquals(1, PageTexts.refresh(application))
            assertEquals(0, PageTexts.refresh(application))
        }

    @Test
    fun `the text of a hidden document never brings it out of the hidden notes`() =
        runBlocking<Unit> {
            val id = documents.create(note("Secret", hidden = true).copy(pages = listOf(page(1))))
            documents.writeText(id, page(1).id, page(1).fingerprint, text("Bulletin de salaire"))

            assertEquals(emptyList<String>(), search("salaire"))
            assertEquals(listOf("Secret"), search("salaire", hidden = true))
        }

    @Test
    fun `the files of the pages are attachments for the fingerprints and the synchronisation`() =
        runBlocking<Unit> {
            File(files, "contract.pdf").writeText("%PDF")
            val pdf =
                NotePage(
                    id = "c".repeat(32),
                    kind = NotePageKind.PDF,
                    original = NoteFile("contract.pdf", "Contrat.pdf", "application/pdf"),
                    pageCount = 3,
                )
            val id = documents.create(note("Insurance").copy(pages = listOf(page(1), pdf)))
            documents.writeText(id, page(1).id, page(1).fingerprint, text("Texte"))
            val textFile = stored(id).pages[0].text!!.file

            assertEquals(4, AttachmentHashes.refresh(application))
            val hashed =
                database.getSyncDao().getAttachmentHashes().mapTo(HashSet()) {
                    it.subfolder to it.name
                }
            assertEquals(
                setOf(
                    "Images" to "original1.jpg",
                    "Images" to "processed1.jpg",
                    "Files" to "contract.pdf",
                    "Files" to textFile,
                ),
                hashed,
            )
            // Still known after a second pass: the files of the pages are not taken for files
            // that no note names
            assertEquals(0, AttachmentHashes.refresh(application))
            assertEquals(4, database.getSyncDao().getAttachmentHashes().size)

            val store = AndroidSyncStore(application, database)
            val sync = database.getSyncDao().getNoteSync(id)!!
            val local = store.localNote(sync.syncId)!!
            assertEquals(stored(id).pages, local.note.pages)
            assertEquals(
                setOf(
                    AttachmentKind.IMAGE to "original1.jpg",
                    AttachmentKind.IMAGE to "processed1.jpg",
                    AttachmentKind.FILE to "contract.pdf",
                    AttachmentKind.FILE to textFile,
                ),
                local.attachments.mapTo(HashSet()) { it.kind to it.name },
            )
            assertEquals(emptyList<Any>(), store.unknownAttachments())
            File(images, "processed1.jpg").delete()
            assertEquals(
                listOf(AttachmentKind.IMAGE to "processed1.jpg"),
                store.unknownAttachments().map { it.kind to it.name },
            )
        }

    @Test
    fun `the copy of a document has pages and files of its own`() =
        runBlocking<Unit> {
            val id = documents.create(note("Insurance").copy(pages = listOf(page(1))))
            documents.writeText(id, page(1).id, page(1).fingerprint, text("Texte"))
            val original = stored(id)

            val copy = application.withCopiedAttachmentFiles(original)

            val page = copy.pages.single()
            val before = original.pages.single()
            assertNotEquals(before.id, page.id)
            assertNotEquals(before.original!!.localName, page.original!!.localName)
            assertNotEquals(before.processed, page.processed)
            assertNotEquals(before.text!!.file, page.text!!.file)
            assertEquals("page 1", File(images, page.processed!!).readText())
            assertTrue(File(files, page.text!!.file).isFile)
            // Its text is still the text of its page
            assertFalse(page.needsText)
        }

    @Test
    fun `a page that can not be read does not make the others lost`() {
        val json =
            """[{"id":"${"a".repeat(32)}","processed":"a.jpg"},{"no":"id"},7,""" +
                """{"id":"${"b".repeat(32)}","kind":"LATER","pageCount":2}]"""

        val pages = Converters.jsonToPages(json)

        assertEquals(listOf("a".repeat(32), "b".repeat(32)), pages.map { it.id })
        // A kind of a later version is read as the default: the page is kept
        assertEquals(NotePageKind.IMAGE, pages[1].kind)
        assertEquals(pages, Converters.jsonToPages(Converters.pagesToJson(pages)))
        assertEquals("[]", Converters.pagesToJson(emptyList()))
        assertEquals(emptyList<NotePage>(), Converters.jsonToPages("not json"))
    }

    @Test
    fun `the phone keeps how far it sent and how far it saw of a device`() =
        runBlocking<Unit> {
            val store = AndroidSyncStore(application, database)
            val peer = "computer000000000000000000000002"
            assertNull(store.peerState(peer))

            withContext(Dispatchers.IO) {
                store.sent(peer, 7)
                // Never goes back
                store.sent(peer, 3)
            }
            assertEquals(
                SyncPeerState(sentRevision = 7),
                withContext(Dispatchers.IO) { store.peerState(peer) },
            )

            withContext(Dispatchers.IO) {
                store.putPeerState(
                    peer,
                    SyncPeerState("base", 4, 5, 6, sentRevision = 9, seenRevision = 8),
                )
            }
            assertEquals(
                SyncPeerState("base", 4, 5, 6, sentRevision = 9, seenRevision = 8),
                withContext(Dispatchers.IO) { store.peerState(peer) },
            )
        }

    @Test
    fun `the documents of the database of a backup are read with their pages`() =
        runBlocking<Unit> {
            val file = File(application.cacheDir, "backup-with-documents")
            file.delete()
            val backup =
                Room.databaseBuilder(application, NotesDatabase::class.java, file.path)
                    .allowMainThreadQueries()
                    .build()
            backup.getBaseNoteDao().insert(note("A note", type = Type.NOTE))
            backup.getBaseNoteDao().insert(note("A document").copy(pages = listOf(page(1))))
            backup.getBaseNoteDao().insert(note("A list", type = Type.LIST))
            backup.checkpoint()
            backup.close()

            val read = (application as ContextWrapper).readBaseNotes(file)

            assertEquals(listOf("A note", "A document", "A list"), read.baseNotes.map { it.title })
            assertEquals(listOf(1L, 2L, 3L), read.originalIds)
            assertEquals(3, read.syncIds.size)
            assertEquals(Type.DOCUMENT, read.baseNotes[1].type)
            assertEquals(listOf(page(1)), read.baseNotes[1].pages)
            assertEquals(emptyList<NotePage>(), read.baseNotes[0].pages)
            application.deleteDatabase(file.name)
            file.delete()
        }
}

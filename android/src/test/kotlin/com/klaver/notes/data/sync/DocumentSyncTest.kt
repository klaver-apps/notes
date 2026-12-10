package com.klaver.notes.data.sync

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.klaver.notes.data.NotesDatabase
import com.klaver.notes.data.ShadowContextImplMedia
import com.klaver.notes.data.document.DocumentPages
import com.klaver.notes.data.model.BaseNote
import com.klaver.notes.data.model.Folder
import com.klaver.notes.data.model.NoteViewMode
import com.klaver.notes.data.model.Type
import com.klaver.notes.presentation.viewmodel.preference.NotesPreferences
import com.klaver.notes.shared.model.Note
import com.klaver.notes.shared.model.NoteFile
import com.klaver.notes.shared.model.NoteFolder
import com.klaver.notes.shared.model.NotePage
import com.klaver.notes.shared.model.NotePageKind
import com.klaver.notes.shared.model.NoteType
import com.klaver.notes.shared.model.PageSettings
import com.klaver.notes.shared.model.PageTextContent
import com.klaver.notes.shared.model.PageTextFile
import com.klaver.notes.shared.model.PageTextRef
import com.klaver.notes.shared.model.PageTextWrite
import com.klaver.notes.shared.model.withPagesRemoved
import com.klaver.notes.shared.model.withProcessed
import com.klaver.notes.shared.sync.AttachmentKind
import com.klaver.notes.shared.sync.engine.MemorySyncStore
import com.klaver.notes.shared.sync.engine.Outgoing
import com.klaver.notes.shared.sync.engine.SyncSession
import com.klaver.notes.test.FakeAndroidKeyStore
import com.klaver.notes.utils.getCurrentFilesDirectory
import com.klaver.notes.utils.getCurrentImagesDirectory
import java.io.File
import java.security.MessageDigest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.SQLiteMode

/**
 * The documents synchronised over the database and the files of the app ([AndroidSyncStore],
 * [DocumentPages]): the phone is the real database and the real files, the computer a device in
 * memory, and the two sessions talk as on a channel. The files of the pages go by their
 * fingerprint, the text read by the phone goes to the computer, and what the computer changes of a
 * page is followed on the phone (its files, the search, "OCR to do again").
 */
@RunWith(AndroidJUnit4::class)
@Config(manifest = Config.NONE, sdk = [36], shadows = [ShadowContextImplMedia::class])
@SQLiteMode(SQLiteMode.Mode.NATIVE)
class DocumentSyncTest {

    companion object {
        @JvmStatic
        @BeforeClass
        fun beforeClass() {
            FakeAndroidKeyStore.setup
        }

        private const val PHONE = "phone000000000000000000000000001"
        private const val COMPUTER = "computer000000000000000000000002"
        private const val COMPUTER_NOTE = "computernote00000000000000000001"

        private fun sha256(content: ByteArray): String =
            MessageDigest.getInstance("SHA-256").digest(content).joinToString("") {
                "%02x".format(it)
            }
    }

    private lateinit var application: Application
    private lateinit var database: NotesDatabase
    private lateinit var phone: AndroidSyncStore
    private lateinit var documents: DocumentPages
    private val computer = MemorySyncStore("computer-database", ::sha256)
    private lateinit var onPhone: SyncSession
    private lateinit var onComputer: SyncSession
    private val toComputer = ArrayDeque<Outgoing>()
    private val toPhone = ArrayDeque<Outgoing>()

    private val notes
        get() = database.getBaseNoteDao()

    private val sync
        get() = database.getSyncDao()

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
        phone = AndroidSyncStore(application, database)
        documents = DocumentPages(application, database) { 20_000 }
        connect()
    }

    @After
    fun tearDown() {
        NotesBeingEdited.clear()
        NotesDatabase.clearInstance()
        NotesPreferences.clearInstance()
        listOf(images, files).forEach { folder -> folder.listFiles()?.forEach { it.delete() } }
        File(application.filesDir, "sync").deleteRecursively()
    }

    private fun connect() {
        toComputer.clear()
        toPhone.clear()
        phone.prepare()
        onPhone = SyncSession(phone, PHONE, COMPUTER, { 5_000L })
        onComputer = SyncSession(computer, COMPUTER, PHONE, { 5_000L })
    }

    private fun deliver(queue: ArrayDeque<Outgoing>, session: SyncSession): Boolean {
        val outgoing = queue.removeFirstOrNull() ?: return false
        session.receive(outgoing.text)
        outgoing.bytes?.let(session::receive)
        return true
    }

    /** Both devices say something changed, then talk until neither has anything to say. */
    private fun synchronise() {
        onPhone.localChanged()
        onComputer.localChanged()
        var steps = 0
        while (true) {
            var moved = false
            while (true) toComputer.addLast(onPhone.nextOutgoing() ?: break).also { moved = true }
            while (deliver(toComputer, onComputer)) moved = true
            while (true) toPhone.addLast(onComputer.nextOutgoing() ?: break).also { moved = true }
            while (deliver(toPhone, onPhone)) moved = true
            if (!moved) break
            check(++steps < 10_000) { "The devices never stop talking" }
        }
        assertNull(onPhone.failure)
        assertNull(onComputer.failure)
        assertTrue("the phone is not settled", onPhone.isSettled)
        assertTrue("the computer is not settled", onComputer.isSettled)
    }

    private fun document(title: String, pages: List<NotePage>) =
        BaseNote(
            id = 0,
            type = Type.DOCUMENT,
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
            hidden = false,
            pages = pages,
        )

    private fun photo(number: Int) = ByteArray(300_000) { (it * number).toByte() }

    private fun processed(number: Int) = ByteArray(120_000) { (it + number).toByte() }

    /** A page scanned on the phone: its photo and the page made from it, among the images. */
    private fun scan(number: Int): NotePage {
        File(images, "original$number.jpg").writeBytes(photo(number))
        File(images, "processed$number.jpg").writeBytes(processed(number))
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

    private fun identityOf(id: Long): String = runBlocking { sync.getNoteSync(id)!!.syncId }

    private fun stored(identity: String): BaseNote? = runBlocking { sync.getNoteBySyncId(identity) }

    private fun search(keyword: String) = runBlocking {
        notes.getByKeyword(keyword, Folder.NOTES, "", false).first().map { it.title }
    }

    @Test
    fun `a document scanned on the phone goes to the computer with the files of its pages`() =
        runBlocking<Unit> {
            val id = documents.create(document("Assurance", listOf(scan(1), scan(2))))
            val written =
                documents.writeText(id, scan(1).id, "processed1.jpg", text("Contrat d'assurance"))
            assertEquals(PageTextWrite.WRITTEN, written)
            val identity = identityOf(id)

            synchronise()

            val received = computer.note(identity)!!
            assertEquals(NoteType.DOCUMENT, received.type)
            assertEquals(notes.get(id)!!.pages, received.pages)
            assertEquals(2, received.pages.size)
            // The photo, the page made from it, and the text read: every file went
            assertArrayEquals(photo(1), computer.attachment(AttachmentKind.IMAGE, "original1.jpg"))
            assertArrayEquals(
                processed(2),
                computer.attachment(AttachmentKind.IMAGE, "processed2.jpg"),
            )
            val textFile = received.pages[0].text!!.file
            assertEquals(
                "Contrat d'assurance",
                PageTextFile.decode(
                        computer.attachment(AttachmentKind.FILE, textFile)!!.decodeToString()
                    )!!
                    .pages[0]
                    .text,
            )
            assertFalse(received.pages[0].needsText)
            assertTrue(received.pages[1].needsText)
        }

    @Test
    fun `a document of the computer is received with its files and found by the text of its pages`() {
        val pdf = ByteArray(400_000) { (it * 3).toByte() }
        computer.addAttachment(AttachmentKind.FILE, "contrat.pdf", pdf)
        computer.addAttachment(
            AttachmentKind.FILE,
            "contrat.json",
            text("Clause de résiliation").encode().encodeToByteArray(),
        )
        computer.put(
            COMPUTER_NOTE,
            Note(
                type = NoteType.DOCUMENT,
                title = "Facture",
                body = "Reçue en mai",
                pages =
                    listOf(
                        NotePage(
                            id = "pdf".padEnd(32, '0'),
                            kind = NotePageKind.PDF,
                            original = NoteFile("contrat.pdf", "Contrat.pdf", "application/pdf"),
                            pageCount = 3,
                            text = PageTextRef("contrat.json", "contrat.pdf", partial = true),
                        )
                    ),
            ),
        )

        synchronise()

        val received = stored(COMPUTER_NOTE)!!
        assertEquals(Type.DOCUMENT, received.type)
        assertEquals("Reçue en mai", received.body)
        assertEquals(computer.note(COMPUTER_NOTE)!!.pages, received.pages)
        assertArrayEquals(pdf, File(files, "contrat.pdf").readBytes())
        assertTrue(File(files, "contrat.json").isFile)
        runBlocking { assertEquals(emptyList<PendingAttachment>(), sync.getPendingAttachments()) }
        // The text taken from the PDF on the computer is searched on the phone
        assertEquals(listOf("Facture"), search("résiliation"))
        // Pages of the PDF have no text: to read by the phone (D36)
        assertTrue(received.pages[0].needsText)
    }

    /**
     * D25: a page worked again on the computer keeps its text on the phone (still searched) and is
     * to read again; the file of the page of before is gone from the phone; the text the phone
     * reads then goes to the computer, and one read from the image of before is thrown away.
     */
    @Test
    fun `a page worked again on the computer is followed on the phone and read again`() =
        runBlocking<Unit> {
            val id = documents.create(document("Assurance", listOf(scan(1), scan(2))))
            documents.writeText(id, scan(1).id, "processed1.jpg", text("Contrat d'assurance"))
            val identity = identityOf(id)
            synchronise()
            val oldText = notes.get(id)!!.pages[0].text!!.file

            // The computer crops the first page: a new file, other settings
            val held = computer.note(identity)!!
            val cropped = ByteArray(90_000) { (it * 11).toByte() }
            computer.addAttachment(AttachmentKind.IMAGE, "cropped.jpg", cropped)
            computer.put(
                identity,
                held.copy(
                    pages =
                        held.pages.withProcessed(
                            scan(1).id,
                            "cropped.jpg",
                            PageSettings(rotation = 180),
                        )!!,
                    modifiedTimestamp = 30_000,
                ),
            )
            synchronise()

            val page = notes.get(id)!!.pages[0]
            assertEquals("cropped.jpg", page.processed)
            assertEquals(PageSettings(rotation = 180), page.settings)
            assertArrayEquals(cropped, File(images, "cropped.jpg").readBytes())
            // The page of before is not named any more: its file is gone, the photo stays
            assertFalse(File(images, "processed1.jpg").exists())
            assertTrue(File(images, "original1.jpg").exists())
            assertTrue(File(images, "processed2.jpg").exists())
            // Its text of before stays, still searched, and the page is to read again
            assertEquals(PageTextRef(oldText, "processed1.jpg"), page.text)
            assertTrue(page.needsText)
            assertEquals(listOf("Assurance"), search("contrat"))

            // An OCR started on the image of before ends now: thrown away
            assertEquals(
                PageTextWrite.CHANGED,
                documents.writeText(id, page.id, "processed1.jpg", text("Trop tard")),
            )
            assertTrue(notes.get(id)!!.pages[0].needsText)
            // The phone reads the page as it is now
            assertEquals(
                PageTextWrite.WRITTEN,
                documents.writeText(id, page.id, page.fingerprint, text("Contrat recadré")),
            )
            synchronise()

            val onComputer = computer.note(identity)!!.pages[0]
            assertEquals("cropped.jpg", onComputer.text!!.source)
            assertFalse(onComputer.needsText)
            assertEquals(
                "Contrat recadré",
                PageTextFile.decode(
                        computer
                            .attachment(AttachmentKind.FILE, onComputer.text!!.file)!!
                            .decodeToString()
                    )!!
                    .pages[0]
                    .text,
            )
            assertFalse(File(files, oldText).exists())
            assertEquals(listOf("Assurance"), search("recadré"))
            assertEquals(emptyList<String>(), search("contrat d'assurance"))
        }

    @Test
    fun `a page removed on the computer takes its files and its text away on the phone`() =
        runBlocking<Unit> {
            val id = documents.create(document("Assurance", listOf(scan(1), scan(2))))
            documents.writeText(id, scan(2).id, "processed2.jpg", text("Annexe"))
            // A note beside names the photo of the second page too: that file is kept
            notes.insert(
                document("Autre", emptyList())
                    .copy(
                        type = Type.NOTE,
                        images =
                            listOf(
                                com.klaver.notes.data.model.FileAttachment(
                                    "original2.jpg",
                                    "IMG_2.jpg",
                                    "image/jpeg",
                                )
                            ),
                    )
            )
            val identity = identityOf(id)
            synchronise()
            val textFile = notes.get(id)!!.pages[1].text!!.file
            assertEquals(listOf("Assurance"), search("annexe"))

            val held = computer.note(identity)!!
            computer.put(
                identity,
                held.copy(
                    pages = held.pages.withPagesRemoved(listOf(scan(2).id)),
                    modifiedTimestamp = 30_000,
                ),
            )
            synchronise()

            assertEquals(listOf(scan(1).id), notes.get(id)!!.pages.map { it.id })
            assertFalse(File(images, "processed2.jpg").exists())
            assertFalse(File(files, textFile).exists())
            assertTrue("named by another note", File(images, "original2.jpg").exists())
            assertTrue(File(images, "original1.jpg").exists())
            assertEquals(emptyList<String>(), search("annexe"))
            assertEquals(emptyList<String>(), notes.getPageTextNames())
        }

    /**
     * C1 of 21e of `archive/document-scanning` (06.1, the choice of the user): a page worked again
     * on both devices before they synchronise keeps the most recent image only, on both devices;
     * the files of the other one go, the photo they share stays.
     */
    @Test
    fun `a page worked again on both devices keeps the most recent image, the other one's files go`() =
        runBlocking<Unit> {
            val id = documents.create(document("Assurance", listOf(scan(1))))
            val identity = identityOf(id)
            synchronise()

            // Away from each other: the phone turns the page (dated 20 000), then the computer
            // crops it (dated 30 000, the most recent)
            File(images, "turned.jpg").writeBytes(ByteArray(50_000) { (it * 5).toByte() })
            documents.replaceProcessed(id, scan(1).id, "turned.jpg", PageSettings(rotation = 270))
            val held = computer.note(identity)!!
            computer.addAttachment(
                AttachmentKind.IMAGE,
                "cropped.jpg",
                ByteArray(60_000) { (it * 7).toByte() },
            )
            computer.put(
                identity,
                held.copy(
                    pages =
                        held.pages.withProcessed(
                            scan(1).id,
                            "cropped.jpg",
                            PageSettings(rotation = 180),
                        )!!,
                    modifiedTimestamp = 30_000,
                ),
            )
            connect()
            synchronise()

            val pages = notes.get(id)!!.pages
            assertEquals(computer.note(identity)!!.pages, pages)
            assertEquals(listOf("cropped.jpg"), pages.map { it.processed })
            assertEquals(listOf("original1.jpg"), pages.map { it.original?.localName })
            assertTrue(File(images, "cropped.jpg").isFile)
            assertTrue(File(images, "original1.jpg").isFile)
            assertFalse("the image left out is deleted", File(images, "turned.jpg").exists())
        }

    /**
     * C2 of 21e (06.7, the choice of the user): a document in the bin here that the user changes on
     * the other device leaves the bin; the text read by the OCR alone doesn't take it out.
     */
    @Test
    fun `a document in the bin leaves it when the user changes it on the other device, not for a text read`() =
        runBlocking<Unit> {
            val id = documents.create(document("Assurance", listOf(scan(1))))
            val identity = identityOf(id)
            synchronise()

            // The computer puts it in the bin while the phone reads its page in the background
            val held = computer.note(identity)!!
            computer.put(
                identity,
                held.copy(folder = NoteFolder.DELETED, modifiedTimestamp = 30_000),
            )
            assertEquals(
                PageTextWrite.WRITTEN,
                documents.writeText(id, scan(1).id, "processed1.jpg", text("Contrat")),
            )
            connect()
            synchronise()

            assertEquals(Folder.DELETED, notes.get(id)!!.folder)
            assertEquals(NoteFolder.DELETED, computer.note(identity)!!.folder)
            assertNotNull("the text read is kept", notes.get(id)!!.pages.single().text)

            // The user changes it on the computer before it got the bin from the phone: its
            // title, its text, its pages
            computer.addAttachment(AttachmentKind.IMAGE, "added.jpg", photo(9))
            val added = NotePage(id = "added".padEnd(32, '0'), original = NoteFile("added.jpg"))
            val changes =
                listOf<Pair<String, (Note) -> Note>>(
                    "title" to { it.copy(title = "Assurance habitation") },
                    "text" to { it.copy(body = "Signée en mai") },
                    "pages" to { it.copy(pages = it.pages + added) },
                )
            var date = 40_000L
            for ((what, change) in changes) {
                notes.move(longArrayOf(id), Folder.NOTES, date++)
                synchronise()
                assertEquals(NoteFolder.NOTES, computer.note(identity)!!.folder)

                notes.move(longArrayOf(id), Folder.DELETED, date++)
                computer.put(
                    identity,
                    change(computer.note(identity)!!).copy(modifiedTimestamp = date++),
                )
                connect()
                synchronise()

                assertEquals(what, Folder.NOTES, notes.get(id)!!.folder)
                assertEquals(what, NoteFolder.NOTES, computer.note(identity)!!.folder)
            }
        }
}

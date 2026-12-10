package com.klaver.notes.utils.backup

import android.app.Application
import android.content.ContextWrapper
import android.database.sqlite.SQLiteDatabase
import android.os.Environment
import androidx.core.net.toUri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.klaver.notes.data.NotesDatabase
import com.klaver.notes.data.ShadowContextImplMedia
import com.klaver.notes.data.dao.BaseNoteDao.Companion.MAX_BODY_CHAR_LENGTH
import com.klaver.notes.data.document.DocumentPages
import com.klaver.notes.data.document.PageTexts
import com.klaver.notes.data.model.BaseNote
import com.klaver.notes.data.model.Folder
import com.klaver.notes.data.model.NoteViewMode
import com.klaver.notes.data.model.SpanRepresentation
import com.klaver.notes.data.model.Type
import com.klaver.notes.data.sync.NotesBeingEdited
import com.klaver.notes.presentation.viewmodel.preference.NotesPreferences
import com.klaver.notes.shared.model.NoteFile
import com.klaver.notes.shared.model.NotePage
import com.klaver.notes.shared.model.NotePageKind
import com.klaver.notes.shared.model.PageColorMode
import com.klaver.notes.shared.model.PagePoint
import com.klaver.notes.shared.model.PageQuad
import com.klaver.notes.shared.model.PageSettings
import com.klaver.notes.shared.model.PageTextContent
import com.klaver.notes.shared.model.PageTextFile
import com.klaver.notes.shared.model.PageTextOrigin
import com.klaver.notes.shared.model.PageTextRef
import com.klaver.notes.shared.model.PageTextWrite
import com.klaver.notes.shared.model.PageWord
import com.klaver.notes.shared.model.attachmentKeys
import com.klaver.notes.shared.sync.AttachmentKind
import com.klaver.notes.test.FakeAndroidKeyStore
import com.klaver.notes.utils.SUBFOLDER_FILES
import com.klaver.notes.utils.SUBFOLDER_IMAGES
import com.klaver.notes.utils.deleteAttachments
import com.klaver.notes.utils.getBackupDir
import com.klaver.notes.utils.getCurrentAudioDirectory
import com.klaver.notes.utils.getCurrentFilesDirectory
import com.klaver.notes.utils.getCurrentImagesDirectory
import com.klaver.notes.utils.getExternalBackupsDirectory
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import net.lingala.zip4j.ZipFile
import net.lingala.zip4j.model.ZipParameters
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.SQLiteMode
import org.robolectric.shadows.ShadowEnvironment

/**
 * The documents in the backups of the phone (`archive/document-scanning`, sous-étape 07): a
 * document goes whole into a backup (the photos, the pages made from them, their settings, the
 * imported PDF, the text read) and comes back whole; a restore adds, and never changes a document
 * the phone has. The same tests as `DocumentBackupTest` of the Linux app.
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [36], shadows = [ShadowContextImplMedia::class])
@SQLiteMode(SQLiteMode.Mode.NATIVE)
class DocumentBackupTest {

    private lateinit var application: Application
    private lateinit var database: NotesDatabase
    private lateinit var workDir: File

    private val dao
        get() = database.getBaseNoteDao()

    private val images
        get() = application.getCurrentImagesDirectory()!!

    private val files
        get() = application.getCurrentFilesDirectory()!!

    @Before
    fun setUp() {
        FakeAndroidKeyStore.setup
        application = ApplicationProvider.getApplicationContext()
        androidx.preference.PreferenceManager.getDefaultSharedPreferences(application)
            .edit()
            .clear()
            .commit()
        NotesPreferences.clearInstance()
        NotesDatabase.clearInstance()
        // An editor of a test before (its model never cleared) may still hold a note of the same
        // id: the text read in the background would wait for it (HELD) instead of being written
        NotesBeingEdited.clear()
        ShadowEnvironment.setExternalStorageState(Environment.MEDIA_MOUNTED)
        database =
            Room.databaseBuilder(
                    application,
                    NotesDatabase::class.java,
                    NotesDatabase.DATABASE_NAME,
                )
                .allowMainThreadQueries()
                .build()
                .also { NotesDatabase.postInstance(it) }
        workDir = File(application.cacheDir, "document-backup").apply { mkdirs() }
    }

    @After
    fun tearDown() {
        database.close()
        NotesDatabase.clearInstance()
        NotesPreferences.clearInstance()
        application.deleteDatabase(NotesDatabase.DATABASE_NAME)
        application.getExternalBackupsDirectory().listFiles()?.forEach { it.deleteRecursively() }
        clearAttachments()
        File(application.filesDir, "tessdata").deleteRecursively()
        workDir.deleteRecursively()
    }

    private fun clearAttachments() =
        listOfNotNull(images, files, application.getCurrentAudioDirectory()).forEach { folder ->
            folder.listFiles()?.forEach(File::delete)
        }

    private fun bytes(seed: Int, size: Int) = ByteArray(size) { (it * 31 + seed * 7).toByte() }

    private fun image(name: String, seed: Int, size: Int = 2_000): String {
        File(images, name).writeBytes(bytes(seed, size))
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

    /** The file of a text, read from [source]; returns what a page keeps of it. */
    private fun text(name: String, source: String, text: PageTextFile, partial: Boolean = false) =
        PageTextRef(name, source, partial).also {
            File(files, name).writeText(text.copy(source = source).encode())
        }

    private fun note(title: String, pages: List<NotePage>, hidden: Boolean = false) =
        BaseNote(
            id = 0,
            type = Type.DOCUMENT,
            folder = Folder.NOTES,
            color = "#D3E4EC",
            title = title,
            pinned = true,
            timestamp = 1_790_000_000_000,
            modifiedTimestamp = 1_790_000_100_000,
            labels = listOf("Papiers"),
            body = "Contrat de la maison",
            spans = listOf(SpanRepresentation(0, 7, bold = true)),
            items = emptyList(),
            images = emptyList(),
            files = emptyList(),
            audios = emptyList(),
            reminders = emptyList(),
            viewMode = NoteViewMode.EDIT,
            isPinnedToStatus = false,
            hidden = hidden,
            pages = pages,
        )

    /**
     * A document with every kind of entry: a page scanned and read, a page worked again since its
     * text was read (to read again), an image kept as it is and never read, and an imported PDF of
     * three pages whose last page has no text yet. Its files are written. Returns its id.
     */
    private fun makeDocument(title: String = "Assurance", hidden: Boolean = false): Long {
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
                text =
                    text(
                        "text1.json",
                        "page1.jpg",
                        PageTextFile(
                            engine = "tesseract",
                            languages = "fra",
                            pages = listOf(words("Police habitation Dupont")),
                        ),
                    ),
            )
        val reworked =
            NotePage(
                id = "b".repeat(32),
                original = NoteFile(image("photo2.jpg", 3, 9_000), "IMG_0002.jpg", "image/jpeg"),
                processed = image("page2-turned.jpg", 7),
                settings = PageSettings(rotation = 180),
                // Read from the page as it was before it was worked again
                text =
                    text(
                        "text2.json",
                        "page2.jpg",
                        PageTextFile(pages = listOf(words("Garantie incendie"))),
                    ),
            )
        val kept =
            NotePage(
                id = "c".repeat(32),
                original = NoteFile(image("imported.png", 5), "reçu.png", "image/png"),
            )
        File(files, "contract.pdf").writeBytes(bytes(6, 30_000))
        val pdf =
            NotePage(
                id = "d".repeat(32),
                kind = NotePageKind.PDF,
                original = NoteFile("contract.pdf", "Contrat d'assurance.pdf", "application/pdf"),
                pageCount = 3,
                text =
                    text(
                        "contract.json",
                        "contract.pdf",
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
                    ),
            )
        return runBlocking {
            val id =
                DocumentPages(application, database)
                    .create(note(title, listOf(scanned, reworked, kept, pdf), hidden))
            PageTexts.refresh(application)
            id
        }
    }

    private fun search(keyword: String, hidden: Boolean = false) = runBlocking {
        dao.getByKeyword(keyword, Folder.NOTES, "", hidden).first().map { it.title }
    }

    private fun identity(id: Long) = runBlocking { database.getSyncDao().getNoteSync(id)!!.syncId }

    private fun export(password: String = ""): File {
        val zip = File(workDir, "backup-${workDir.list().orEmpty().size}.zip")
        runBlocking { application.exportAsZip(zip.toUri(), password = password) }
        return zip
    }

    private fun restore(zip: File, checkDuplicates: Boolean = true, password: String = "") =
        runBlocking {
            application.importZip(
                zip.toUri(),
                application.getBackupDir(),
                password,
                checkDuplicates,
            )
        }

    /** A phone made anew: no note, no file, nothing known of what was deleted. */
    private fun reset() {
        database.clearAllTables()
        clearAttachments()
    }

    private fun folder(kind: AttachmentKind) = if (kind == AttachmentKind.IMAGE) images else files

    /** The content of every file the pages of [note] name, by the name of the file. */
    private fun fileContents(note: BaseNote): Map<String, List<Byte>> =
        note.pages.attachmentKeys().associate { (kind, name) ->
            name to File(folder(kind), name).readBytes().toList()
        }

    private fun allFiles() =
        (images.list().orEmpty().map { "Images/$it" } + files.list().orEmpty().map { "Files/$it" })
            .toSet()

    private fun entries(zip: File) = ZipFile(zip).use { it.fileHeaders.map { h -> h.fileName } }

    @Test
    fun `a document is backed up whole and restored whole on a phone made anew`() {
        val id = makeDocument()
        val document = dao.get(id)!!
        val syncId = identity(id)
        val contents = fileContents(document)
        assertEquals(9, contents.size)
        assertEquals(listOf(false, true, true, true), document.pages.map { it.needsText })

        // A language of the OCR downloaded (sous-étape 16), in the files of the app or even among
        // the files of the attachments: no note names it, it never goes into a backup
        File(application.filesDir, "tessdata").mkdirs()
        File(application.filesDir, "tessdata/deu.traineddata").writeText("a language")
        File(files, "deu.traineddata").writeText("a language")

        val zip = export()

        // Every file of the pages is in the backup, in the folders of the attachments: 3 photos
        // and 2 pages made from them, the PDF and the 3 files of the texts
        val names = entries(zip)
        assertEquals(
            setOf(
                "Images/photo1.jpg",
                "Images/page1.jpg",
                "Images/photo2.jpg",
                "Images/page2-turned.jpg",
                "Images/imported.png",
                "Files/contract.pdf",
                "Files/text1.json",
                "Files/text2.json",
                "Files/contract.json",
            ),
            names.filter { "/" in it }.toSet(),
        )
        assertEquals(names.size, names.toSet().size)
        assertTrue(names.none { "traineddata" in it })

        reset()
        restore(zip)

        // The same document under the same identity: the same pages to the letter (identities,
        // settings, names of the files, texts and what they were read from), the same files
        val restored = dao.getAll().single()
        assertEquals(document.copy(id = 0), restored.copy(id = 0))
        assertEquals(Type.DOCUMENT, restored.type)
        assertEquals(syncId, identity(restored.id))
        assertEquals(contents, fileContents(restored))
        assertEquals(names.filter { "/" in it }.toSet(), allFiles())
        // The text of its pages is searched at once, read again or not
        assertEquals(listOf("Assurance"), search("Dupont"))
        assertEquals(listOf("Assurance"), search("incendie"))
        assertEquals(listOf("Assurance"), search("Franchise"))
        // The text of each page with the place of its words came with its file
        val text = PageTexts.read(application, "text1.json")!!
        assertEquals("Police habitation Dupont", text.pages.single().text)
        assertEquals(3, text.pages.single().words.size)
    }

    @Test
    fun `a hidden document in a protected backup comes back hidden`() {
        makeDocument(hidden = true)
        val document = dao.getAll().single()
        val zip = export(password = "s3cret")
        // Nothing of the document in clear in the file
        val bytes = String(zip.readBytes(), Charsets.ISO_8859_1)
        assertFalse("Dupont" in bytes)
        assertFalse("Contrat" in bytes)

        reset()
        restore(zip, password = "s3cret")

        val restored = dao.getAll().single()
        assertEquals(document.copy(id = 0), restored.copy(id = 0))
        assertTrue(restored.hidden)
        assertEquals(emptyList<String>(), search("Dupont"))
        assertEquals(listOf("Assurance"), search("Dupont", hidden = true))
    }

    @Test
    fun `restored next to the document it was made from, the backup adds nothing`() {
        val id = makeDocument()
        val zip = export()
        val before = dao.getAll()
        val syncId = identity(id)
        val contents = fileContents(before.single())
        val filesBefore = allFiles()

        restore(zip)

        assertEquals(before, dao.getAll())
        assertEquals(syncId, identity(id))
        assertEquals(contents, fileContents(dao.get(id)!!))
        // No file of the restore left behind
        assertEquals(filesBefore, allFiles())
    }

    @Test
    fun `a document the phone knows is restored as another document with its own files`() {
        val id = makeDocument()
        val zip = export()
        val original = dao.get(id)!!
        val syncId = identity(id)
        val contents = fileContents(original)

        restore(zip, checkDuplicates = false)

        val all = dao.getAll()
        assertEquals(2, all.size)
        // The document there was is untouched: its pages, its files, its identity
        assertEquals(original, dao.get(id))
        assertEquals(syncId, identity(id))
        assertEquals(contents, fileContents(original))
        // The other one is the same document under another identity, with files of its own
        val copy = all.single { it.id != id }
        assertEquals(Type.DOCUMENT, copy.type)
        assertNotEquals(syncId, identity(copy.id))
        assertEquals(original.pages.map { it.id }, copy.pages.map { it.id })
        assertEquals(original.pages.map { it.settings }, copy.pages.map { it.settings })
        assertEquals(original.pages.map { it.pageCount }, copy.pages.map { it.pageCount })
        assertEquals(original.pages.map { it.needsText }, copy.pages.map { it.needsText })
        assertEquals(original.pages.map { it.text?.partial }, copy.pages.map { it.text?.partial })
        val names = all.flatMap { it.pages.attachmentKeys() }.map { it.second }
        assertEquals(18, names.size)
        assertEquals(names.size, names.toSet().size)
        assertEquals(
            contents.values.sortedBy { it.hashCode() },
            fileContents(copy).values.sortedBy { it.hashCode() },
        )
        // Both are found by the text of their pages
        assertEquals(2, search("Dupont").size)
        assertEquals(2, search("Franchise").size)
    }

    @Test
    fun `a document changed since the backup is never written over`() = runBlocking {
        val id = makeDocument()
        val zip = export()
        val backedUp = dao.get(id)!!
        val syncId = identity(id)
        // Since the backup: a page removed (its files are deleted)
        assertTrue(DocumentPages(application, database).remove(id, listOf(backedUp.pages[0].id)))
        assertFalse(File(images, "photo1.jpg").exists())
        val current = dao.get(id)!!
        val contents = fileContents(current)

        restore(zip)

        val all = dao.getAll()
        assertEquals(2, all.size)
        // The document of the phone keeps its three pages, under its identity
        assertEquals(current, dao.get(id))
        assertEquals(syncId, identity(id))
        assertEquals(contents, fileContents(current))
        // The document of the backup is next to it, whole: its four pages, the page removed with
        // its files
        val restored = all.single { it.id != id }
        assertNotEquals(syncId, identity(restored.id))
        assertEquals(backedUp.pages.map { it.id }, restored.pages.map { it.id })
        assertEquals(backedUp.pages.map { it.needsText }, restored.pages.map { it.needsText })
        assertEquals(
            bytes(1, 9_000).toList(),
            File(images, restored.pages[0].original!!.localName).readBytes().toList(),
        )
        // No file shared by the two documents
        val names = all.flatMap { it.pages.attachmentKeys() }.map { it.second }
        assertEquals(names.size, names.toSet().size)
        assertEquals(1, search("Dupont").size)
        assertEquals(2, search("Franchise").size)
    }

    @Test
    fun `a document deleted on the phone comes back as another document`() = runBlocking {
        val id = makeDocument()
        val zip = export()
        val backedUp = dao.get(id)!!
        val syncId = identity(id)
        dao.delete(id)
        (application as ContextWrapper).deleteAttachments(listOf(backedUp))
        assertEquals(emptySet<String>(), allFiles())

        restore(zip)

        val restored = dao.getAll().single()
        // Never under the identity the devices agreed to delete
        assertNotEquals(syncId, identity(restored.id))
        assertNotNull(database.getSyncDao().getDeletedNote(syncId))
        assertEquals(backedUp.pages.map { it.id }, restored.pages.map { it.id })
        assertEquals(backedUp.pages.map { it.needsText }, restored.pages.map { it.needsText })
        assertEquals(9, fileContents(restored).size)
        assertEquals(listOf("Assurance"), search("Dupont"))
    }

    @Test
    fun `a page keeps what the backup still has of its files`() {
        val id = makeDocument()
        val zip = export()
        val backedUp = dao.get(id)!!
        // A backup someone took files out of: the page made from the first photo, the file of the
        // text of the second page, the image of the third page, and the PDF
        ZipFile(zip).use {
            it.removeFile("Images/page1.jpg")
            it.removeFile("Files/text2.json")
            it.removeFile("Images/imported.png")
            it.removeFile("Files/contract.pdf")
        }

        reset()
        restore(zip)

        val restored = dao.getAll().single()
        // The pages without anything left to show are gone, the others stay
        assertEquals(backedUp.pages.take(2).map { it.id }, restored.pages.map { it.id })
        // The first page shows its photo; its text, read from the page made, is to read again
        assertNull(restored.pages[0].processed)
        assertEquals("photo1.jpg", restored.pages[0].fingerprint)
        assertEquals(backedUp.pages[0].settings, restored.pages[0].settings)
        assertEquals(backedUp.pages[0].text, restored.pages[0].text)
        assertTrue(restored.pages[0].needsText)
        assertEquals(listOf("Assurance"), search("Dupont"))
        // The second page has no text any more
        assertEquals(backedUp.pages[1].copy(text = null), restored.pages[1])
        assertEquals(emptyList<String>(), search("incendie"))
        // No name without its file, and nothing of the PDF (its text neither)
        assertEquals(
            setOf(
                "Images/photo1.jpg",
                "Files/text1.json",
                "Images/photo2.jpg",
                "Images/page2-turned.jpg",
            ),
            allFiles(),
        )
        assertEquals(
            allFiles(),
            restored.pages
                .attachmentKeys()
                .map { (kind, name) ->
                    (if (kind == AttachmentKind.IMAGE) SUBFOLDER_IMAGES else SUBFOLDER_FILES) +
                        "/$name"
                }
                .toSet(),
        )
        assertEquals(emptyList<String>(), search("Franchise"))
    }

    /**
     * P18 of 21c (`backup-e2e.sh`): the OCR of the phone, run after a restore, writes the text of a
     * page while a backup is made, between the copy of the database and the copy of the files. The
     * backup is the database as it was copied, with every file it names: never the files of the
     * database as it is later (the new text), without the text the copy names (deleted by the OCR
     * once it was replaced).
     */
    @Test
    fun `a text read while the backup is made is never lost from it`() = runBlocking {
        val id = makeDocument()
        val pdf = dao.get(id)!!.pages.last()
        val complete =
            PageTextFile(
                engine = "tesseract",
                pages =
                    listOf(
                        PageTextContent("Conditions générales", PageTextOrigin.PDF),
                        PageTextContent("Franchise et plafonds", PageTextOrigin.PDF),
                        PageTextContent("Exclusions", PageTextOrigin.OCR),
                    ),
            )
        val zip = File(workDir, "during-ocr.zip")
        application.exportAsZip(
            zip.toUri(),
            afterDatabaseCopy = {
                assertEquals(
                    PageTextWrite.WRITTEN,
                    DocumentPages(application, database).writeReadText(id, pdf, complete),
                )
            },
        )
        // The text the phone read is written, the text it replaced is gone (once the backup is
        // made)
        val read = dao.get(id)!!.pages.last().text!!
        assertNotEquals("contract.json", read.file)
        assertFalse(File(files, "contract.json").exists())

        reset()
        restore(zip)

        // The document as the backup copied it: the text of its PDF, partial, with its file
        val restored = dao.getAll().single()
        assertEquals(pdf.text, restored.pages.last().text)
        assertTrue(File(files, "contract.json").isFile)
        assertEquals(listOf("Assurance"), search("Franchise"))
    }

    @Test
    fun `a file of a page named in the backup is never looked for outside of the attachments`() {
        val id = makeDocument()
        val zip = export()
        // A backup whose database names, as the photo of a page, a file of the app
        val extracted = File(workDir, "edited").apply { mkdirs() }
        ZipFile(zip).use { it.extractFile(NotesDatabase.DATABASE_NAME, extracted.path) }
        val copy = File(extracted, NotesDatabase.DATABASE_NAME)
        SQLiteDatabase.openDatabase(copy.path, null, SQLiteDatabase.OPEN_READWRITE).use {
            it.execSQL(
                "UPDATE BaseNote SET pages = replace(pages, 'photo1.jpg', '../../databases/NotallyDatabase')"
            )
        }
        ZipFile(zip).use {
            it.removeFile(NotesDatabase.DATABASE_NAME)
            it.addFile(copy)
        }
        val backedUp = dao.get(id)!!

        reset()
        restore(zip)

        val restored = dao.getAll().single()
        assertEquals(backedUp.pages.map { it.id }, restored.pages.map { it.id })
        // The page stays, shown by the page made from the photo; it names no such file
        assertNull(restored.pages[0].original)
        assertEquals("page1.jpg", restored.pages[0].processed)
        assertTrue(restored.pages.attachmentKeys().none { "/" in it.second })
    }

    /**
     * A page worked again on two devices is two entries made from the same photo (`mergePages`):
     * the photo is one file in the backup, and one file once restored, also when the document is
     * restored as another one.
     */
    @Test
    fun `a photo named by two pages is one file in the backup and once restored`() {
        val photo = NoteFile(image("photo.jpg", 1, 9_000), "IMG_0001.jpg", "image/jpeg")
        val pages =
            listOf(
                NotePage(id = "a".repeat(32), original = photo, processed = image("a.jpg", 2)),
                NotePage(id = "b".repeat(32), original = photo, processed = image("b.jpg", 3)),
            )
        val id = runBlocking {
            DocumentPages(application, database).create(note("Deux images", pages))
        }
        val document = dao.get(id)!!
        val zip = export()
        assertEquals(3, entries(zip).count { it.startsWith("Images/") })

        reset()
        restore(zip)
        assertEquals(document.copy(id = 0), dao.getAll().single().copy(id = 0))
        assertEquals(setOf("Images/photo.jpg", "Images/a.jpg", "Images/b.jpg"), allFiles())

        // Next to itself, as another document: one copy of the photo for its two pages
        val first = dao.getAll().single().id
        restore(zip, checkDuplicates = false)
        val copy = dao.getAll().single { it.id != first }
        assertEquals(copy.pages[0].original, copy.pages[1].original)
        assertNotEquals("photo.jpg", copy.pages[0].original?.localName)
        assertEquals(6, allFiles().size)
    }

    @Test
    fun `the backup on save takes the files of the pages`() {
        val folder = NotesPreferences.getInstance(application).backupsFolder.value
        // (a partial backup has entries for its folders too)
        fun entries() =
            entries(File(application.getExternalBackupsDirectory(), "$ON_SAVE_BACKUP_FILE.zip"))
                .filterNot { it.endsWith("/") }
        runBlocking { application.autoBackupOnSave(folder, "", null) }
        // A document made and saved: a partial backup, the previous one with the database and
        // the files of the note written over it
        val id = makeDocument()
        val document = dao.get(id)!!
        // (the previous backup has a damaged copy of one of its files: written over)
        val onSave = File(application.getExternalBackupsDirectory(), "$ON_SAVE_BACKUP_FILE.zip")
        val damaged = File(workDir, "photo1.jpg").apply { writeText("damaged") }
        ZipFile(onSave).use {
            it.addFile(damaged, ZipParameters().apply { fileNameInZip = "Images/photo1.jpg" })
        }
        runBlocking { application.autoBackupOnSave(folder, "", document) }
        assertEquals(
            bytes(1, 9_000).toList(),
            ZipFile(onSave).use { zip ->
                zip.getInputStream(zip.getFileHeader("Images/photo1.jpg")).use {
                    it.readBytes().toList()
                }
            },
        )
        val expected =
            setOf(
                "Images/photo1.jpg",
                "Images/page1.jpg",
                "Images/photo2.jpg",
                "Images/page2-turned.jpg",
                "Images/imported.png",
                "Files/contract.pdf",
                "Files/text1.json",
                "Files/text2.json",
                "Files/contract.json",
            )
        assertEquals(expected, entries().filter { "/" in it }.toSet())

        // A page added outside of any editor (a scan, the OCR), then another note saved: the
        // partial backup takes the files it doesn't have yet
        val added =
            NotePage(
                id = "e".repeat(32),
                original = NoteFile(image("photo5.jpg", 8), "IMG_0005.jpg", "image/jpeg"),
                processed = image("page5.jpg", 9),
            )
        val other = runBlocking {
            assertTrue(DocumentPages(application, database).add(id, listOf(added)))
            val note = note("Une note", emptyList()).copy(type = Type.NOTE)
            note.copy(id = dao.insert(note))
        }
        runBlocking { application.autoBackupOnSave(folder, "", other) }
        assertEquals(
            expected + setOf("Images/photo5.jpg", "Images/page5.jpg"),
            entries().filter { "/" in it }.toSet(),
        )
    }

    @Test
    fun `a backup made before the documents is restored as before`() {
        val id = makeDocument()
        runBlocking { dao.insert(note("Une note", emptyList()).copy(type = Type.NOTE)) }
        val zip = export()
        // The database of a backup of before: no column for the pages
        val extracted = File(workDir, "older").apply { mkdirs() }
        ZipFile(zip).use { it.extractFile(NotesDatabase.DATABASE_NAME, extracted.path) }
        val copy = File(extracted, NotesDatabase.DATABASE_NAME)
        SQLiteDatabase.openDatabase(copy.path, null, SQLiteDatabase.OPEN_READWRITE).use {
            it.execSQL("DELETE FROM BaseNote WHERE id = $id")
            it.execSQL("ALTER TABLE BaseNote DROP COLUMN pages")
        }

        val read = (application as ContextWrapper).readBaseNotes(copy)

        assertEquals(listOf("Une note"), read.baseNotes.map { it.title })
        assertEquals(emptyList<NotePage>(), read.baseNotes.single().pages)
        assertEquals(0, read.corruptedNotes)
    }

    @Test
    fun `the text of a document that is too long is cut, the document is never split`() =
        runBlocking {
            val page =
                NotePage(
                    id = "a".repeat(32),
                    original = NoteFile(image("photo1.jpg", 1), "IMG_0001.jpg", "image/jpeg"),
                )
            val long = note("Long", listOf(page)).copy(body = "é".repeat(MAX_BODY_CHAR_LENGTH + 50))

            val result =
                database.getCommonDao().importBackup(listOf(long), listOf(1L), emptyList(), 0, null)

            assertEquals(1, result.inserted)
            val restored = dao.getAll().single()
            assertEquals(Type.DOCUMENT, restored.type)
            assertEquals(MAX_BODY_CHAR_LENGTH, restored.body.length)
            assertEquals(listOf(page), restored.pages)
            assertEquals(long.spans, restored.spans)
        }
}

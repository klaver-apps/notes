package com.klaver.notes.data.document

import android.app.Application
import androidx.core.app.NotificationCompat
import androidx.documentfile.provider.DocumentFile
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.klaver.notes.data.NotesDatabase
import com.klaver.notes.data.ShadowContextImplMedia
import com.klaver.notes.data.imports.duplicateNotes
import com.klaver.notes.data.model.BaseNote
import com.klaver.notes.data.model.Folder
import com.klaver.notes.data.model.NoteViewMode
import com.klaver.notes.data.model.Type
import com.klaver.notes.data.model.toBaseNote
import com.klaver.notes.data.sync.NotesBeingEdited
import com.klaver.notes.presentation.activity.note.PickNoteActivity
import com.klaver.notes.presentation.activity.note.reminders.createNotification
import com.klaver.notes.presentation.view.note.action.MoreNoteBottomSheet
import com.klaver.notes.presentation.viewmodel.ExportMimeType
import com.klaver.notes.presentation.viewmodel.edit.EditActivityViewModel
import com.klaver.notes.presentation.viewmodel.preference.EditAction
import com.klaver.notes.presentation.viewmodel.preference.NotesPreferences
import com.klaver.notes.presentation.widget.WidgetProvider
import com.klaver.notes.shared.model.NoteFile
import com.klaver.notes.shared.model.NotePage
import com.klaver.notes.shared.model.NotePageKind
import com.klaver.notes.shared.model.PageSettings
import com.klaver.notes.shared.model.PageTextContent
import com.klaver.notes.shared.model.PageTextFile
import com.klaver.notes.test.FakeAndroidKeyStore
import com.klaver.notes.utils.backup.exportPlainTextFile
import com.klaver.notes.utils.getCurrentFilesDirectory
import com.klaver.notes.utils.getCurrentImagesDirectory
import com.klaver.notes.utils.withCopiedAttachmentFiles
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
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
 * What a document does where the app treats the notes by their type (sous-étape 05): exports with
 * the text of its pages (D29), to a folder for its PDF beside, no conversion (D27), no widget
 * (D28), the check for duplicates, the copy, the notification of a reminder.
 */
@RunWith(AndroidJUnit4::class)
@Config(manifest = Config.NONE, sdk = [36], shadows = [ShadowContextImplMedia::class])
@SQLiteMode(SQLiteMode.Mode.NATIVE)
class DocumentBehavioursTest {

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
        documents = DocumentPages(application, database)
    }

    @After
    fun tearDown() {
        NotesBeingEdited.clear()
        NotesDatabase.clearInstance()
        NotesPreferences.clearInstance()
        listOf(images, files).forEach { folder -> folder.listFiles()?.forEach { it.delete() } }
    }

    private fun note(
        title: String,
        type: Type = Type.DOCUMENT,
        body: String = "",
        hidden: Boolean = false,
    ) =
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
            body = body,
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

    private fun text(vararg pages: String) =
        PageTextFile(engine = "test", pages = pages.map { PageTextContent(text = it) })

    /** A document "Facture" of a text, two pages and an imported PDF of two pages, all read. */
    private fun invoice(): Long = runBlocking {
        File(files, "contract.pdf").writeText("%PDF contract")
        val pdf =
            NotePage(
                id = "pdf".padEnd(32, '0'),
                kind = NotePageKind.PDF,
                original = NoteFile("contract.pdf", "contrat.pdf", "application/pdf"),
                pageCount = 2,
            )
        val id =
            documents.create(
                note("Facture", body = "À payer avant le 30")
                    .copy(pages = listOf(page(1), page(2), pdf))
            )
        documents.writeText(id, page(1).id, page(1).fingerprint, text("EDF\nMars 2026"))
        documents.writeText(id, pdf.id, pdf.fingerprint, text("Article 1", "Article 2"))
        id
    }

    private fun export(note: BaseNote, format: ExportMimeType): String {
        val file = File(application.cacheDir, "export-${format.name}.${format.fileExtension}")
        exportPlainTextFile(application, note, DocumentFile.fromFile(file), format)
        return file.readText().also { file.delete() }
    }

    @Test
    fun `the exports of a document hold its text and the text read from its pages`() {
        val document = notes.get(invoice())!!

        assertEquals(
            "À payer avant le 30\n\n--- Page 1 ---\nEDF\nMars 2026\n\n" +
                "--- Page 3 ---\nArticle 1\n\n--- Page 4 ---\nArticle 2",
            export(document, ExportMimeType.TXT),
        )
        val markdown = export(document, ExportMimeType.MD)
        assertTrue(
            markdown,
            markdown.startsWith("À payer avant le 30\n\n## Page 1\n\nEDF\nMars 2026"),
        )
        assertTrue(markdown, "## Page 4\n\nArticle 2" in markdown)
        val html = export(document, ExportMimeType.HTML)
        assertTrue(html, "<h3>Page 1</h3><p>EDF<br>\nMars 2026</p>" in html)
        assertTrue(html, "<h3>Page 4</h3><p>Article 2</p>" in html)
        assertFalse(html, "Page 2" in html)

        val json = JSONObject(export(document, ExportMimeType.JSON))
        assertEquals("DOCUMENT", json.getString("type"))
        assertEquals("À payer avant le 30", json.getString("body"))
        val pageTexts = json.getJSONArray("pageTexts")
        assertEquals(
            listOf("EDF\nMars 2026", "", "Article 1", "Article 2"),
            List(pageTexts.length()) { pageTexts.getString(it) },
        )
        // A note is exported as before
        val plain = note("Courses", type = Type.NOTE, body = "Pain")
        assertEquals("Pain", export(plain, ExportMimeType.TXT))
        assertFalse(JSONObject(export(plain, ExportMimeType.JSON)).has("pageTexts"))
    }

    @Test
    fun `the JSON of a document is imported back as a note that keeps all its text`() {
        val document = notes.get(invoice())!!
        val imported = export(document, ExportMimeType.JSON).toBaseNote()

        assertEquals(Type.NOTE, imported.type)
        assertEquals(
            "À payer avant le 30\n\n--- Page 1 ---\nEDF\nMars 2026\n\n" +
                "--- Page 3 ---\nArticle 1\n\n--- Page 4 ---\nArticle 2",
            imported.body,
        )
        assertTrue(imported.pages.isEmpty())
        assertEquals("Facture", imported.title)
    }

    @Test
    fun `a document exported in a text format goes to a folder, for its PDF beside its file`() {
        val document = note("Facture")
        val plain = note("Courses", type = Type.NOTE)
        // D29 (sous-étape 15): the PDF of the document beside its file, in the folder chosen
        assertTrue(ExportMimeType.MD.needsFolder(listOf(document)))
        assertTrue(ExportMimeType.TXT.needsFolder(listOf(document)))
        // Its PDF alone is a file, as the PDF of a note (the PDF of the document, sous-étape 15)
        assertFalse(ExportMimeType.PDF.needsFolder(listOf(document)))
        assertFalse(ExportMimeType.MD.needsFolder(listOf(plain)))
        assertTrue(ExportMimeType.PDF.needsFolder(listOf(plain, document)))
    }

    @Test
    fun `a document has no conversion, a note and a list keep theirs`() {
        fun actions(type: Type) =
            MoreNoteBottomSheet.actionGroups(Folder.NOTES, type = type).flatten()
        assertFalse(EditAction.CONVERT in actions(Type.DOCUMENT))
        assertTrue(EditAction.LABELS in actions(Type.DOCUMENT))
        assertTrue(EditAction.EXPORT in actions(Type.DOCUMENT))
        assertTrue(EditAction.CONVERT in actions(Type.NOTE))
        assertTrue(EditAction.CONVERT in actions(Type.LIST))
    }

    @Test
    fun `a widget never offers nor shows a document, a link can point to one`() {
        val document = note("Facture").copy(id = 1)
        val plain = note("Courses", type = Type.NOTE).copy(id = 2)
        val list = note("Liste", type = Type.LIST).copy(id = 3)

        // The widget: notes and lists only
        assertFalse(PickNoteActivity.canPick(document, -1, documents = false))
        assertTrue(PickNoteActivity.canPick(plain, -1, documents = false))
        assertTrue(PickNoteActivity.canPick(list, -1, documents = false))
        // A link from a note: a document too, but never the note itself nor a hidden note
        assertTrue(PickNoteActivity.canPick(document, -1, documents = true))
        assertFalse(PickNoteActivity.canPick(plain, 2, documents = true))
        assertFalse(PickNoteActivity.canPick(plain.copy(hidden = true), -1, documents = true))

        assertFalse(WidgetProvider.canShow(Type.DOCUMENT))
        assertTrue(WidgetProvider.canShow(Type.NOTE))
        assertTrue(WidgetProvider.canShow(Type.LIST))
        // What a widget that would name it reads: a document, as a note that is gone
        val id = invoice()
        assertEquals(Type.DOCUMENT, notes.getTypeOfNote(id))
        assertNull(notes.getTypeOfNote(999))
    }

    @Test
    fun `a document restored again is a duplicate, one with another page is not`() = runBlocking {
        val id = invoice()
        val original = notes.get(id)!!
        // A restore: the same contents under other names
        val restored = application.withCopiedAttachmentFiles(original).copy(id = 0)
        val check = application.duplicateNotes(notes).apply { load() }

        assertEquals(id, check.claim(restored))
        // Claimed once: a second copy is restored
        assertNull(check.claim(restored))

        val again = application.duplicateNotes(notes).apply { load() }
        // Another processed file of the same size
        val reworked = File(images, "reworked.jpg").apply { writeText("page 9") }
        assertNull(
            again.claim(
                restored.copy(
                    pages =
                        restored.pages.mapIndexed { index, page ->
                            if (index == 0) {
                                page.copy(
                                    processed = reworked.name,
                                    text = page.text!!.copy(source = reworked.name),
                                )
                            } else page
                        }
                )
            )
        )
        // Another text read from a page
        val text = File(files, "other-text.json").apply { writeText(text("EDF\nAvril").encode()) }
        assertNull(
            again.claim(
                restored.copy(
                    pages =
                        restored.pages.mapIndexed { index, page ->
                            if (index == 0) page.copy(text = page.text!!.copy(file = text.name))
                            else page
                        }
                )
            )
        )
        // A page less
        assertNull(again.claim(restored.copy(pages = restored.pages.drop(1))))
        // And the same document is still found
        assertEquals(id, again.claim(restored))
    }

    @Test
    fun `the copy of a document is found by the text of its pages`() = runBlocking {
        val id = invoice()
        val preferences = NotesPreferences.getInstance(application)

        val copies =
            EditActivityViewModel(application, preferences).duplicateNotes(listOf(notes.get(id)!!))

        val found = notes.getByKeyword("Mars", Folder.NOTES, "", false).first().map { it.id }
        assertEquals(setOf(id, copies.single()), found.toSet())
    }

    @Test
    fun `the reminder of a document shows its text, nothing of it when hidden`() {
        val document = note("Facture", body = "À payer")
        val (shown, _) = application.createNotification(document, 1, "channel", "group", "Rappel")
        assertEquals("Facture", NotificationCompat.getContentTitle(shown))
        assertEquals("À payer", NotificationCompat.getContentText(shown))

        val (hidden, _) =
            application.createNotification(
                document.copy(hidden = true),
                1,
                "channel",
                "group",
                "Rappel",
            )
        val title = NotificationCompat.getContentTitle(hidden).toString()
        val content = NotificationCompat.getContentText(hidden).toString()
        assertNotNull(title)
        assertFalse(title, "Facture" in title || "payer" in title)
        assertFalse(content, "Facture" in content || "payer" in content)
    }
}

package com.klaver.notes.data.imports

import android.app.Application
import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.klaver.notes.data.NotesDatabase
import com.klaver.notes.data.ShadowContextImplMedia
import com.klaver.notes.data.model.Audio
import com.klaver.notes.data.model.BaseNote
import com.klaver.notes.data.model.FileAttachment
import com.klaver.notes.data.model.Folder
import com.klaver.notes.data.model.NoteViewMode
import com.klaver.notes.data.model.Type
import com.klaver.notes.presentation.viewmodel.edit.EditActivityViewModel
import com.klaver.notes.presentation.viewmodel.preference.NotesPreferences
import com.klaver.notes.test.FakeAndroidKeyStore
import com.klaver.notes.utils.MIME_TYPE_JSON
import com.klaver.notes.utils.SUBFOLDER_AUDIOS
import com.klaver.notes.utils.SUBFOLDER_FILES
import com.klaver.notes.utils.SUBFOLDER_IMAGES
import com.klaver.notes.utils.getCurrentImagesDirectory
import com.klaver.notes.utils.resolveAttachmentFile
import com.klaver.notes.utils.withCopiedAttachmentFiles
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The import of JSON notes whose attachments name files: the JSON importer has no folder of data,
 * its attachments are kept as they are written in the JSON.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], shadows = [ShadowContextImplMedia::class])
class JsonImportAttachmentTest {

    /** A document provider serving one JSON file, as a file picked in the documents UI. */
    class JsonDocumentProvider : ContentProvider() {
        override fun onCreate() = true

        override fun query(
            uri: Uri,
            projection: Array<out String>?,
            selection: String?,
            selectionArgs: Array<out String>?,
            sortOrder: String?,
        ): Cursor {
            val columns =
                projection
                    ?: arrayOf(
                        DocumentsContract.Document.COLUMN_MIME_TYPE,
                        DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                    )
            return MatrixCursor(columns).apply {
                addRow(
                    columns.map {
                        when (it) {
                            DocumentsContract.Document.COLUMN_MIME_TYPE -> MIME_TYPE_JSON
                            DocumentsContract.Document.COLUMN_DISPLAY_NAME -> "Imported.json"
                            DocumentsContract.Document.COLUMN_FLAGS -> 0
                            DocumentsContract.Document.COLUMN_SIZE -> served!!.length()
                            else -> null
                        }
                    }
                )
            }
        }

        override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor =
            ParcelFileDescriptor.open(served!!, ParcelFileDescriptor.MODE_READ_ONLY)

        override fun getType(uri: Uri) = MIME_TYPE_JSON

        override fun insert(uri: Uri, values: ContentValues?): Uri? = null

        override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?) = 0

        override fun update(
            uri: Uri,
            values: ContentValues?,
            selection: String?,
            selectionArgs: Array<out String>?,
        ) = 0

        companion object {
            var served: File? = null
        }
    }

    private lateinit var application: Application
    private lateinit var preferences: NotesPreferences
    private lateinit var database: NotesDatabase

    @Before
    fun setUp() {
        FakeAndroidKeyStore.setup
        application = ApplicationProvider.getApplicationContext()
        NotesPreferences.clearInstance()
        preferences = NotesPreferences.getInstance(application)
        NotesDatabase.clearInstance()
        database =
            Room.inMemoryDatabaseBuilder(application, NotesDatabase::class.java)
                .allowMainThreadQueries()
                .build()
                .also { NotesDatabase.postInstance(it) }
        Robolectric.setupContentProvider(JsonDocumentProvider::class.java, AUTHORITY)
    }

    @After
    fun tearDown() {
        NotesDatabase.clearInstance()
        NotesPreferences.clearInstance()
        JsonDocumentProvider.served = null
    }

    private fun importJson(json: String) = runBlocking {
        val file = File(application.cacheDir, "served.json").apply { writeText(json) }
        JsonDocumentProvider.served = file
        NotesImporter(application, database)
            .import(Uri.parse("content://$AUTHORITY/document/Imported.json"), ImportSource.JSON)
    }

    private fun jsonNote(vararg images: String) =
        JSONObject()
            .put("type", "NOTE")
            .put("title", "Imported")
            .put("body", "Body")
            .put(
                "images",
                JSONArray(
                    images.map {
                        JSONObject()
                            .put("localName", it)
                            .put("originalName", "photo.png")
                            .put("mimeType", "image/png")
                    }
                ),
            )
            .toString()

    @Test
    fun `a JSON note is imported`() {
        val result = importJson(jsonNote())

        assertEquals(1, result.inserted)
        assertEquals("Body", database.getBaseNoteDao().getAll().single().body)
    }

    // BUG-3-01

    @Test
    fun `deleting a JSON note whose attachment path leaves the folder keeps the files of the app`() {
        // The images of the private storage are in files/attachments/Images
        val secret = File(application.filesDir, "secret.txt").apply { writeText("private") }
        importJson(jsonNote("../../secret.txt"))
        val note = database.getBaseNoteDao().getAll().single()

        // Deleted forever from its editor
        runBlocking {
            val model = EditActivityViewModel(application, preferences)
            model.setState(note.id)
            model.deleteBaseNote(checkAutoSave = false)
        }

        assertTrue("the private file of the app is deleted", secret.exists())
    }

    @Test
    fun `the attachments of a JSON note are not imported, their files don't come with it`() {
        File(application.getCurrentImagesDirectory(), "plain.png").writeText("image")
        importJson(jsonNote("../../secret.txt", "plain.png", "/data/data/x/databases/y"))

        val note = database.getBaseNoteDao().getAll().single()
        assertEquals(listOf<FileAttachment>(), note.images)
    }

    /**
     * A note imported by an older version keeps the attachment paths of its JSON: none of them
     * reaches a file of the app, to read, copy or delete it.
     */
    @Test
    fun `an attachment path already in the database never reaches a file of the app`() {
        val secret = File(application.filesDir, "secret.txt").apply { writeText("private") }
        // The databases are next to files/: Images is files/attachments/Images
        val databaseFile =
            File(application.filesDir.parentFile, "databases/Victim").apply {
                parentFile!!.mkdirs()
                writeText("database")
            }
        val link =
            File(application.getCurrentImagesDirectory(), "link.png").also {
                Files.createSymbolicLink(it.toPath(), secret.toPath())
            }
        val names =
            listOf("../../secret.txt", "../../../databases/Victim", secret.absolutePath, "..", "")
        val hostile = names.map { FileAttachment(it, "photo.png", "image/png") }
        val note =
            BaseNote(
                0,
                Type.NOTE,
                Folder.NOTES,
                BaseNote.COLOR_DEFAULT,
                "Imported",
                false,
                0L,
                0L,
                listOf(),
                "Body",
                listOf(),
                listOf(),
                images = hostile + FileAttachment("link.png", "photo.png", "image/png"),
                files = hostile,
                audios = names.map { Audio(it, 1000L, 0L) },
                listOf(),
                NoteViewMode.EDIT,
                false,
            )
        val id = runBlocking { database.getBaseNoteDao().insert(note) }

        (names + "link.png").forEach { name ->
            listOf(SUBFOLDER_IMAGES, SUBFOLDER_FILES, SUBFOLDER_AUDIOS).forEach { subfolder ->
                val resolved = application.resolveAttachmentFile(subfolder, name)
                assertFalse("$subfolder '$name': $resolved", resolved?.exists() == true)
            }
        }
        // Duplicated: nothing copied, the names are kept
        val copy = application.withCopiedAttachmentFiles(note)
        assertEquals(note.images, copy.images)
        assertEquals(note.audios, copy.audios)
        // Deleted forever from its editor
        runBlocking {
            val model = EditActivityViewModel(application, preferences)
            model.setState(id)
            model.deleteBaseNote(checkAutoSave = false)
        }

        assertEquals("private", secret.readText())
        assertEquals("database", databaseFile.readText())
        assertTrue(Files.isSymbolicLink(link.toPath()))
    }

    companion object {
        private const val AUTHORITY = "com.klaver.notes.test.json"
    }
}

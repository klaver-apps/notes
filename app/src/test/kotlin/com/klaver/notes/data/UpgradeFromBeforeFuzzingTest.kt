package com.klaver.notes.data

import android.app.Application
import android.content.ContentValues
import android.content.ContextWrapper
import android.database.sqlite.SQLiteDatabase
import android.os.Environment
import androidx.test.core.app.ApplicationProvider
import com.klaver.notes.data.model.Audio
import com.klaver.notes.data.model.BaseNote
import com.klaver.notes.data.model.Converters
import com.klaver.notes.data.model.FileAttachment
import com.klaver.notes.data.model.Folder
import com.klaver.notes.data.model.ListItem
import com.klaver.notes.data.model.NoteViewMode
import com.klaver.notes.data.model.Reminder
import com.klaver.notes.data.model.Repetition
import com.klaver.notes.data.model.RepetitionTimeUnit
import com.klaver.notes.data.model.SpanRepresentation
import com.klaver.notes.data.model.Type
import com.klaver.notes.presentation.activity.note.EditTextPlainActivity
import com.klaver.notes.presentation.viewmodel.preference.NotesPreferences
import com.klaver.notes.test.FakeAndroidKeyStore
import com.klaver.notes.utils.deleteOrphanTemporaryFiles
import com.klaver.notes.utils.getCurrentAudioDirectory
import com.klaver.notes.utils.getCurrentFilesDirectory
import com.klaver.notes.utils.getCurrentImagesDirectory
import java.io.File
import java.util.Date
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowEnvironment

/**
 * The update from the version installed before the fuzzing (database version 11, files with the
 * names of that version), as on the phone of a user:
 * - the startup cleanups ([NotesDatabase.removeLeftoverCopies], [deleteOrphanTemporaryFiles],
 *   [EditTextPlainActivity.deleteOrphanDrafts]) delete no attachment and no file of the database,
 *   even old ones;
 * - the database, opened as the app opens it (BackupOpenHelperFactory, so
 *   [TextBindingOpenHelperFactory] over the framework), migrates to version 12 (Migration12) with
 *   every value of every note kept, only the dates of modification left at 0 repaired;
 * - it is then written and read again as before, closed and opened again.
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [36], shadows = [ShadowContextImplMedia::class])
class UpgradeFromBeforeFuzzingTest {

    private val application = ApplicationProvider.getApplicationContext<Application>()
    private val context = ContextWrapper(application)
    private val longAgo = System.currentTimeMillis() - 400L * 24 * 60 * 60 * 1000
    private var opened: NotesDatabase? = null

    @Before
    fun setUp() {
        FakeAndroidKeyStore.setup
        NotesPreferences.clearInstance()
        ShadowEnvironment.setExternalStorageState(Environment.MEDIA_MOUNTED)
    }

    @After
    fun tearDown() {
        opened?.close()
        application.deleteDatabase(NotesDatabase.DATABASE_NAME)
        application.cacheDir.listFiles()?.forEach { it.deleteRecursively() }
        listOf(
                context.getCurrentImagesDirectory(),
                context.getCurrentFilesDirectory(),
                context.getCurrentAudioDirectory(),
            )
            .forEach { folder -> folder.listFiles()?.forEach { it.delete() } }
        NotesPreferences.clearInstance()
    }

    private fun note(
        type: Type,
        folder: Folder,
        title: String,
        body: String = "",
        modifiedTimestamp: Long = 1_700_000_100_000,
        labels: List<String> = listOf(),
        spans: List<SpanRepresentation> = listOf(),
        items: List<ListItem> = listOf(),
        images: List<FileAttachment> = listOf(),
        files: List<FileAttachment> = listOf(),
        audios: List<Audio> = listOf(),
        reminders: List<Reminder> = listOf(),
        pinned: Boolean = false,
        color: String = BaseNote.COLOR_DEFAULT,
    ) =
        BaseNote(
            0,
            type,
            folder,
            color,
            title,
            pinned,
            1_700_000_000_000,
            modifiedTimestamp,
            labels,
            body,
            spans,
            items,
            images,
            files,
            audios,
            reminders,
            NoteViewMode.EDIT,
            false,
        )

    private val notes =
        listOf(
            note(
                Type.NOTE,
                Folder.NOTES,
                "Courses à faire",
                "Lait, œufs\npain complet 🥖",
                labels = listOf("Maison", "Achats/Été"),
                spans =
                    listOf(
                        SpanRepresentation(0, 4, bold = true),
                        SpanRepresentation(6, 10, link = true, linkData = "https://example.org"),
                    ),
                images = listOf(FileAttachment("1b6d0c1e-photo.jpg", "IMG_0001.jpg", "image/jpeg")),
                files =
                    listOf(FileAttachment("2c7e1d2f-devis.pdf", "devis.pdf", "application/pdf")),
                audios = listOf(Audio("3d8f2e3a-memo.m4a", 4_200, 1_700_000_050_000)),
                reminders =
                    listOf(
                        Reminder(
                            1,
                            Date(1_900_000_000_000),
                            Repetition(1, RepetitionTimeUnit.WEEKS),
                        )
                    ),
                pinned = true,
                color = "#FFAA00",
            ),
            note(
                Type.LIST,
                Folder.ARCHIVED,
                "Valise",
                labels = listOf("Voyage"),
                items =
                    listOf(
                        ListItem("Vêtements", false, false, 0, mutableListOf()),
                        ListItem(
                            "Chaussettes",
                            true,
                            true,
                            1,
                            mutableListOf(),
                            0,
                            1_700_000_060_000,
                        ),
                        ListItem("Pulls", false, true, 2, mutableListOf()),
                        ListItem(
                            "Passeport",
                            true,
                            false,
                            3,
                            mutableListOf(),
                            0,
                            1_700_000_070_000,
                        ),
                    ),
            ),
            // Its date of modification left at 0 by the former Migration6: repaired
            note(Type.NOTE, Folder.DELETED, "Ancienne", "Supprimée", modifiedTimestamp = 0),
            note(Type.NOTE, Folder.NOTES, "", "Sans titre"),
        )

    /** The database the version before the fuzzing left: version 11, written by that version. */
    private fun createVersion11() {
        val file = application.getDatabasePath(NotesDatabase.DATABASE_NAME)
        file.parentFile!!.mkdirs()
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `BaseNote` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `type` TEXT NOT NULL, `folder` TEXT NOT NULL, `color` TEXT NOT NULL, `title` TEXT NOT NULL, `pinned` INTEGER NOT NULL, `timestamp` INTEGER NOT NULL, `modifiedTimestamp` INTEGER NOT NULL, `labels` TEXT NOT NULL, `body` TEXT NOT NULL, `spans` TEXT NOT NULL, `items` TEXT NOT NULL, `images` TEXT NOT NULL, `files` TEXT NOT NULL, `audios` TEXT NOT NULL, `reminders` TEXT NOT NULL, `viewMode` TEXT NOT NULL, `isPinnedToStatus` INTEGER NOT NULL)"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_BaseNote_id_folder_pinned_timestamp_labels` ON `BaseNote` (`id`, `folder`, `pinned`, `timestamp`, `labels`)"
            )
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `Label` (`value` TEXT NOT NULL, `order` INTEGER NOT NULL, PRIMARY KEY(`value`))"
            )
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)"
            )
            db.execSQL(
                "INSERT OR REPLACE INTO room_master_table (id,identity_hash) VALUES(42, '80a04d33cf13bc8ca45396f5a5d85e61')"
            )
            notes.forEach { note ->
                db.insertOrThrow(
                    "BaseNote",
                    null,
                    ContentValues().apply {
                        put("type", note.type.name)
                        put("folder", note.folder.name)
                        put("color", note.color)
                        put("title", note.title)
                        put("pinned", if (note.pinned) 1 else 0)
                        put("timestamp", note.timestamp)
                        put("modifiedTimestamp", note.modifiedTimestamp)
                        // The labels as that version wrote them
                        put("labels", JSONArray(note.labels).toString())
                        put("body", note.body)
                        put("spans", Converters.spansToJson(note.spans))
                        put("items", Converters.itemsToJson(note.items))
                        put("images", Converters.filesToJson(note.images))
                        put("files", Converters.filesToJson(note.files))
                        put("audios", Converters.audiosToJson(note.audios))
                        put("reminders", Converters.remindersToJson(note.reminders))
                        put("viewMode", note.viewMode.name)
                        put("isPinnedToStatus", 0)
                    },
                )
            }
            listOf("Maison", "Achats/Été", "Voyage").forEachIndexed { order, value ->
                db.execSQL(
                    "INSERT INTO `Label` (`value`, `order`) VALUES (?, ?)",
                    arrayOf<Any>(value, order),
                )
            }
            db.version = 11
        }
    }

    /** The attachments of the notes, and the other files of that version. */
    private fun createFiles(): List<File> {
        val attachments =
            listOf(
                    File(context.getCurrentImagesDirectory(), "1b6d0c1e-photo.jpg"),
                    File(context.getCurrentFilesDirectory(), "2c7e1d2f-devis.pdf"),
                    File(context.getCurrentAudioDirectory(), "3d8f2e3a-memo.m4a"),
                    // Attachments of notes deleted for good, or named as some imports name them
                    File(context.getCurrentImagesDirectory(), "4e9a3f4b.png"),
                    File(context.getCurrentFilesDirectory(), "notes.tmp.txt"),
                    File(context.getCurrentFilesDirectory(), "tmp-export.zip"),
                )
                .onEach { file ->
                    file.parentFile!!.mkdirs()
                    file.writeText("content of ${file.name}")
                    file.setLastModified(longAgo)
                }
        // The working files the versions before left in the cache, and the files of the cache of
        // the other libraries
        listOf("image_manager_disk_cache/abc.0", "WebView/Default/Cookies", "notes.txt").forEach {
            name ->
            File(application.cacheDir, name).apply {
                parentFile!!.mkdirs()
                writeText(name)
                setLastModified(longAgo)
            }
        }
        return attachments
    }

    private fun openAsTheApp(): NotesDatabase =
        NotesDatabase.builder(context, dataInPublic = false)
            .openHelperFactory(BackupOpenHelperFactory(context))
            .allowMainThreadQueries()
            .build()
            .also { opened = it }

    @Test
    fun `the update keeps every note, every attachment and the database`() {
        createVersion11()
        val attachments = createFiles()
        val databaseFile = application.getDatabasePath(NotesDatabase.DATABASE_NAME)

        // The start of the app, as NotesApplication and NotesDatabase.getDatabase do it
        val preferences = NotesPreferences.getInstance(context)
        NotesDatabase.removeLeftoverCopies(context, preferences)
        runBlocking { EditTextPlainActivity.deleteOrphanDrafts(application).join() }
        context.deleteOrphanTemporaryFiles(startedBefore = System.currentTimeMillis())

        assertTrue("database deleted", databaseFile.isFile)
        attachments.forEach { assertTrue("attachment ${it.name} deleted", it.isFile) }
        listOf("image_manager_disk_cache/abc.0", "WebView/Default/Cookies", "notes.txt").forEach {
            assertTrue("file of the cache $it deleted", File(application.cacheDir, it).exists())
        }

        val database = openAsTheApp()
        val dao = database.getBaseNoteDao()
        val read = dao.getAll().sortedBy { it.id }
        val expected = notes.mapIndexed { index, note ->
            note.copy(
                id = index + 1L,
                modifiedTimestamp =
                    if (note.modifiedTimestamp <= 0) note.timestamp else note.modifiedTimestamp,
            )
        }
        assertEquals(expected, read)
        // Not compared by BaseNote.equals
        assertEquals(
            "dates of modification",
            expected.map { it.id to it.modifiedTimestamp },
            read.map { it.id to it.modifiedTimestamp },
        )
        assertEquals(
            setOf("Maison", "Achats/Été", "Voyage"),
            runBlocking { database.getLabelDao().getArrayOfAll() }.toSet(),
        )
        // The notes of a label with "/" are found
        assertEquals(
            listOf("Courses à faire"),
            runBlocking { dao.getListByLabel("Achats/Été") }.map { it.title },
        )

        // Written and read again, closed and opened again
        val edited =
            read[1].copy(
                title = "Valise modifiée",
                items = read[1].items + ListItem("Brosse", false, false, 4, mutableListOf()),
            )
        // A text that starts with U+FEFF, which SQLite took for a byte order mark (BUG-7-01)
        val added = note(Type.NOTE, Folder.NOTES, "Nouvelle", "\uFEFFcommence par U+FEFF")
        val addedId = runBlocking {
            dao.insert(edited)
            dao.insert(added)
        }
        database.close()
        opened = null
        val again = openAsTheApp().getBaseNoteDao().getAll().sortedBy { it.id }
        assertEquals(
            expected.toMutableList().apply {
                set(1, edited)
                add(added.copy(id = addedId))
            },
            again,
        )
        attachments.forEach { assertTrue("attachment ${it.name} deleted", it.isFile) }
    }
}

package com.klaver.notes.data.sync

import android.app.Application
import android.database.sqlite.SQLiteDatabase
import android.os.Environment
import androidx.core.net.toUri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.klaver.notes.data.NotesDatabase
import com.klaver.notes.data.ShadowContextImplMedia
import com.klaver.notes.data.model.BaseNote
import com.klaver.notes.data.model.FileAttachment
import com.klaver.notes.data.model.Folder
import com.klaver.notes.data.model.Label
import com.klaver.notes.data.model.NoteViewMode
import com.klaver.notes.data.model.Type
import com.klaver.notes.presentation.viewmodel.preference.NotesPreferences
import com.klaver.notes.test.FakeAndroidKeyStore
import com.klaver.notes.utils.backup.exportAsZip
import com.klaver.notes.utils.backup.importZip
import com.klaver.notes.utils.getBackupDir
import com.klaver.notes.utils.getCurrentAudioDirectory
import com.klaver.notes.utils.getCurrentFilesDirectory
import com.klaver.notes.utils.getCurrentImagesDirectory
import com.klaver.notes.utils.getExternalBackupsDirectory
import io.mockk.unmockkAll
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.runBlocking
import net.lingala.zip4j.ZipFile
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowEnvironment

/**
 * The backups and the identities of the notes for the synchronisation between devices: a backup
 * holds them, a backup restored on a device that doesn't know them gives them back (the notes are
 * still the same notes for the other devices), a note restored next to itself or after it was
 * deleted for good is another note, and the backups made before, or with identities that can't be
 * used, are restored all the same.
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [36], shadows = [ShadowContextImplMedia::class])
class SyncBackupTest {

    private lateinit var application: Application
    private lateinit var database: NotesDatabase
    private lateinit var workDir: File

    private val notes
        get() = database.getBaseNoteDao()

    private val sync
        get() = database.getSyncDao()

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
        workDir = File(application.cacheDir, "sync-backup").apply { mkdirs() }
    }

    @After
    fun tearDown() {
        unmockkAll()
        NotesDatabase.clearInstance()
        NotesPreferences.clearInstance()
        application.deleteDatabase(NotesDatabase.DATABASE_NAME)
        application.getExternalBackupsDirectory().listFiles()?.forEach { it.deleteRecursively() }
        clearAttachments()
        workDir.deleteRecursively()
    }

    private fun clearAttachments() =
        listOfNotNull(
                application.getCurrentImagesDirectory(),
                application.getCurrentFilesDirectory(),
                application.getCurrentAudioDirectory(),
            )
            .forEach { folder -> folder.listFiles()?.forEach { it.delete() } }

    private fun note(
        title: String,
        body: String = "Body of $title",
        labels: List<String> = listOf(),
        images: List<FileAttachment> = listOf(),
        folder: Folder = Folder.NOTES,
        hidden: Boolean = false,
    ) =
        BaseNote(
            id = 0,
            type = Type.NOTE,
            folder = folder,
            color = BaseNote.COLOR_DEFAULT,
            title = title,
            pinned = false,
            timestamp = 1_000,
            modifiedTimestamp = 2_000,
            labels = labels,
            body = body,
            spans = listOf(),
            items = listOf(),
            images = images,
            files = listOf(),
            audios = listOf(),
            reminders = listOf(),
            viewMode = NoteViewMode.EDIT,
            isPinnedToStatus = false,
            hidden = hidden,
        )

    private fun image(content: String): FileAttachment {
        val name = "${java.util.UUID.randomUUID()}.jpg"
        File(application.getCurrentImagesDirectory(), name).writeText(content)
        return FileAttachment(name, "$content.jpg", "image/jpeg")
    }

    private fun export(name: String): File {
        val zip = File(workDir, name)
        runBlocking { application.exportAsZip(zip.toUri(), password = "") }
        return zip
    }

    private fun restore(zip: File, checkDuplicates: Boolean = true) = runBlocking {
        application.importZip(zip.toUri(), application.getBackupDir(), "", checkDuplicates)
    }

    /** The identities of the notes by title, of the labels by text. */
    private fun identities(): Pair<Map<String, List<String>>, Map<String, String>> = runBlocking {
        val byId = sync.getAllNoteSync().associate { it.noteId to it.syncId }
        val ofNotes =
            notes.getAll().groupBy({ it.title }, { byId.getValue(it.id) }).mapValues {
                it.value.sorted()
            }
        ofNotes to sync.getAllLabelSync().associate { it.value to it.syncId }
    }

    private fun insertAll() = runBlocking {
        database.getLabelDao().insert(listOf(Label("Work", 0), Label("Home", 1)))
        notes.insert(note("Meeting", labels = listOf("Work")))
        notes.insert(note("Photo", images = listOf(image("photo of the car"))))
        notes.insert(note("Archived", folder = Folder.ARCHIVED))
        notes.insert(note("In the bin", folder = Folder.DELETED))
        notes.insert(note("Hidden", hidden = true))
    }

    /** A device made anew: no note, no label, no trace, no file. */
    private fun newDevice() {
        database.clearAllTables()
        clearAttachments()
    }

    @Test
    fun `a backup holds the identities`() {
        insertAll()
        val (ofNotes, ofLabels) = identities()

        val zip = export("backup.zip")

        val out = File(workDir, "out").apply { mkdirs() }
        ZipFile(zip).extractFile(NotesDatabase.DATABASE_NAME, out.path)
        val inBackup =
            SQLiteDatabase.openDatabase(
                    File(out, NotesDatabase.DATABASE_NAME).path,
                    null,
                    SQLiteDatabase.OPEN_READONLY,
                )
                .use { db ->
                    fun strings(sql: String) =
                        db.rawQuery(sql, null).use { cursor ->
                            buildList { while (cursor.moveToNext()) add(cursor.getString(0)) }
                        }
                    strings("SELECT syncId FROM NoteSync") to
                        strings("SELECT syncId FROM LabelSync")
                }
        assertEquals(ofNotes.values.flatten().sorted(), inBackup.first.sorted())
        assertEquals(ofLabels.values.sorted(), inBackup.second.sorted())
    }

    @Test
    fun `restored on a device made anew, the notes and the labels keep their identities`() {
        insertAll()
        val before = identities()
        val zip = export("backup.zip")
        newDevice()

        restore(zip)

        assertEquals(5, notes.count())
        assertEquals(before, identities())
        assertTrue(runBlocking { sync.getDeletedNotesSince(0) }.isEmpty())
        // The notes restored are changes to send to the other devices
        assertEquals(5, runBlocking { sync.getNoteChangesSince(0) }.size)
        assertEquals(
            "photo of the car",
            notes
                .getAll()
                .single { it.title == "Photo" }
                .images
                .single()
                .let { File(application.getCurrentImagesDirectory(), it.localName).readText() },
        )
    }

    @Test
    fun `restored twice, the notes are there once, with their identities`() {
        insertAll()
        val before = identities()
        val zip = export("backup.zip")
        newDevice()

        restore(zip)
        restore(zip)

        assertEquals(5, notes.count())
        assertEquals(before, identities())
    }

    @Test
    fun `restored next to the note changed since, the copy is another note`() {
        insertAll()
        val (before, labelsBefore) = identities()
        val zip = export("backup.zip")
        val meeting = notes.getAll().single { it.title == "Meeting" }
        runBlocking { notes.insert(meeting.copy(body = "Changed since the backup")) }

        restore(zip)

        // Only the note changed is not a duplicate of the one of the backup
        assertEquals(6, notes.count())
        val (after, labelsAfter) = identities()
        assertEquals(labelsBefore, labelsAfter)
        assertEquals(before - "Meeting", after - "Meeting")
        val meetings = after.getValue("Meeting")
        assertEquals(2, meetings.size)
        assertTrue(before.getValue("Meeting").single() in meetings)
        assertEquals(
            before.getValue("Meeting").single(),
            runBlocking { sync.getNoteSync(meeting.id) }!!.syncId,
        )
    }

    @Test
    fun `restored after it was deleted for good, a note is another note`() {
        insertAll()
        val (before, _) = identities()
        val zip = export("backup.zip")
        val meeting = notes.getAll().single { it.title == "Meeting" }
        runBlocking { notes.delete(meeting.id) }

        restore(zip)

        val (after, _) = identities()
        assertEquals(5, notes.count())
        assertNotEquals(before.getValue("Meeting"), after.getValue("Meeting"))
        // The other devices are still told that the first one was deleted
        assertNotNull(runBlocking { sync.getDeletedNote(before.getValue("Meeting").single()) })
    }

    /** The database of a backup made by [write], zipped as a backup is. */
    private fun backupOf(name: String, version: Int, write: (SQLiteDatabase) -> Unit): File {
        val file = File(workDir, "$name.db")
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            db.execSQL(
                "CREATE TABLE `BaseNote` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `type` TEXT NOT NULL, `folder` TEXT NOT NULL, `color` TEXT NOT NULL, `title` TEXT NOT NULL, `pinned` INTEGER NOT NULL, `timestamp` INTEGER NOT NULL, `modifiedTimestamp` INTEGER NOT NULL, `labels` TEXT NOT NULL, `body` TEXT NOT NULL, `spans` TEXT NOT NULL, `items` TEXT NOT NULL, `images` TEXT NOT NULL, `files` TEXT NOT NULL, `audios` TEXT NOT NULL, `reminders` TEXT NOT NULL, `viewMode` TEXT NOT NULL, `isPinnedToStatus` INTEGER NOT NULL, `hidden` INTEGER NOT NULL)"
            )
            db.execSQL(
                "CREATE TABLE `Label` (`value` TEXT NOT NULL, `order` INTEGER NOT NULL, PRIMARY KEY(`value`))"
            )
            listOf("One", "Two", "Three", "Four").forEach { title ->
                db.execSQL(
                    "INSERT INTO BaseNote (type, folder, color, title, pinned, timestamp, modifiedTimestamp, labels, body, spans, items, images, files, audios, reminders, viewMode, isPinnedToStatus, hidden) VALUES ('NOTE', 'NOTES', 'DEFAULT', ?, 0, 1000, 2000, '[]', ?, '[]', '[]', '[]', '[]', '[]', '[]', 'EDIT', 0, 0)",
                    arrayOf<Any>(title, "Body of $title"),
                )
            }
            db.execSQL("INSERT INTO Label VALUES ('Old', 0), ('Other', 1)")
            write(db)
            db.version = version
        }
        val zip = File(workDir, "$name.zip")
        ZipOutputStream(zip.outputStream()).use { out ->
            out.putNextEntry(ZipEntry(NotesDatabase.DATABASE_NAME))
            out.write(file.readBytes())
            out.closeEntry()
        }
        return zip
    }

    @Test
    fun `a backup made before the identities is restored, each note with a new identity`() {
        val zip = backupOf("before", version = 13) {}

        restore(zip)

        val (ofNotes, ofLabels) = identities()
        assertEquals(setOf("One", "Two", "Three", "Four"), ofNotes.keys)
        assertEquals(4, ofNotes.values.flatten().toSet().size)
        assertEquals(setOf("Old", "Other"), ofLabels.keys)
        assertTrue((ofNotes.values.flatten() + ofLabels.values).all { it.isSyncId() })
    }

    @Test
    fun `a backup with identities that can't be used is restored, with new ones for them`() {
        val good = "0123456789abcdef0123456789abcdef"
        val zip =
            backupOf("hostile", version = 14) { db ->
                // Not the tables of the app: whatever a file says, the notes are restored
                db.execSQL("CREATE TABLE NoteSync (noteId, syncId)")
                db.execSQL("CREATE TABLE LabelSync (value, syncId)")
                db.execSQL(
                    "INSERT INTO NoteSync VALUES (1, '$good'), (2, '$good'), (3, '../../x'), (4, 42), (NULL, 'a'), (99, NULL)"
                )
                db.execSQL("INSERT INTO LabelSync VALUES ('Old', ''), ('Other', '$good')")
            }

        restore(zip)

        val (ofNotes, ofLabels) = identities()
        assertEquals(4, notes.count())
        assertEquals(listOf(good), ofNotes.getValue("One"))
        val all = ofNotes.values.flatten()
        assertEquals(4, all.toSet().size)
        assertTrue(all.all { it.isSyncId() })
        assertTrue(ofLabels.values.all { it.isSyncId() })
        assertEquals(good, ofLabels.getValue("Other"))
    }

    @Test
    fun `a backup whose identities can't be read is restored`() {
        val zip =
            backupOf("unreadable", version = 14) { db ->
                db.execSQL("CREATE TABLE NoteSync (other)")
                db.execSQL("CREATE VIEW LabelSync AS SELECT * FROM missing")
            }

        restore(zip)

        assertEquals(4, notes.count())
        assertEquals(4, identities().first.values.flatten().toSet().size)
    }
}

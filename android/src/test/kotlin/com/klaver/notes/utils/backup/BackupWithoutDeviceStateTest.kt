package com.klaver.notes.utils.backup

import android.app.Application
import android.database.sqlite.SQLiteDatabase
import android.os.Environment
import androidx.core.net.toUri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.klaver.notes.data.NotesDatabase
import com.klaver.notes.data.ShadowContextImplMedia
import com.klaver.notes.data.model.BaseNote
import com.klaver.notes.data.model.Folder
import com.klaver.notes.data.model.NoteViewMode
import com.klaver.notes.data.model.Type
import com.klaver.notes.data.sync.PendingAttachment
import com.klaver.notes.data.sync.SyncDevice
import com.klaver.notes.data.sync.SyncNoteBase
import com.klaver.notes.presentation.viewmodel.preference.NotesPreferences
import com.klaver.notes.test.FakeAndroidKeyStore
import com.klaver.notes.utils.getBackupDir
import com.klaver.notes.utils.getExternalBackupsDirectory
import java.io.File
import kotlinx.coroutines.runBlocking
import net.lingala.zip4j.ZipFile
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowEnvironment

/**
 * A backup doesn't take what the phone keeps for the devices it is paired with (sous-étape 23,
 * revue 22, remarque 8): where the synchronisation stands with each, the bases of the merges (a
 * copy of each note, of notes deleted for good since too), the files awaited. They went into every
 * backup with the whole database, in clear when the backup has no password.
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [36], shadows = [ShadowContextImplMedia::class])
class BackupWithoutDeviceStateTest {

    private lateinit var application: Application
    private lateinit var database: NotesDatabase
    private lateinit var workDir: File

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
        workDir = File(application.cacheDir, "backup-device-state").apply { mkdirs() }
    }

    @After
    fun tearDown() {
        NotesDatabase.clearInstance()
        NotesPreferences.clearInstance()
        application.deleteDatabase(NotesDatabase.DATABASE_NAME)
        application.getExternalBackupsDirectory().listFiles()?.forEach { it.deleteRecursively() }
        workDir.deleteRecursively()
    }

    private fun note(title: String, body: String) =
        BaseNote(
            id = 0,
            type = Type.NOTE,
            folder = Folder.NOTES,
            color = BaseNote.COLOR_DEFAULT,
            title = title,
            pinned = false,
            timestamp = 1_000,
            modifiedTimestamp = 2_000,
            labels = listOf(),
            body = body,
            spans = listOf(),
            items = listOf(),
            images = listOf(),
            files = listOf(),
            audios = listOf(),
            reminders = listOf(),
            viewMode = NoteViewMode.EDIT,
            isPinnedToStatus = false,
        )

    private fun count(copy: SQLiteDatabase, table: String): Int =
        copy.rawQuery("SELECT COUNT(*) FROM `$table`", null).use {
            it.moveToFirst()
            it.getInt(0)
        }

    @Test
    fun `a backup holds the notes and their identities, nothing kept for the paired devices`() {
        val sync = database.getSyncDao()
        val id = runBlocking {
            database.getBaseNoteDao().insert(note("Gardée", "Texte que la note garde"))
        }
        val identity = runBlocking { sync.getNoteSync(id)!!.syncId }
        // What the synchronisation keeps for a computer, paired or forgotten: where it stands, the
        // base of a note deleted for good since, a file awaited
        runBlocking {
            sync.putDevice(SyncDevice(COMPUTER, "computer-database", 12, 7, 5_000, null))
            sync.putNoteBase(
                SyncNoteBase(COMPUTER, "a".repeat(32), """{"title":"$SECRET","body":"$SECRET"}""")
            )
            sync.putPendingAttachment(PendingAttachment("Images", "photo.jpg", "0".repeat(64), 9))
        }
        val zip = File(workDir, "backup.zip")

        runBlocking { application.exportAsZip(zip.toUri(), password = "") }

        ZipFile(zip).use { it.extractFile(NotesDatabase.DATABASE_NAME, workDir.path) }
        val extracted = File(workDir, NotesDatabase.DATABASE_NAME)
        SQLiteDatabase.openDatabase(extracted.path, null, SQLiteDatabase.OPEN_READONLY).use { copy
            ->
            for (table in DEVICE_STATE_TABLES) assertEquals(table, 0, count(copy, table))
            assertEquals(1, count(copy, "BaseNote"))
            assertEquals(1, count(copy, "NoteSync"))
        }
        assertFalse(
            "the text of the base is still in the file of the backup",
            String(extracted.readBytes(), Charsets.ISO_8859_1).contains(SECRET),
        )
        assertTrue(
            String(extracted.readBytes(), Charsets.ISO_8859_1).contains("Texte que la note garde")
        )
        // The phone itself keeps what it kept
        runBlocking {
            assertEquals(12L, sync.getDevice(COMPUTER)?.receivedRevision)
            assertEquals(1, sync.countNoteBases(COMPUTER))
            assertEquals(1, sync.getPendingAttachments().size)
        }

        // Restored on a phone made anew: the same note for the other devices
        database.clearAllTables()
        runBlocking { application.importZip(zip.toUri(), application.getBackupDir(), "", true) }
        val restored = database.getBaseNoteDao().getAll().single()
        assertEquals("Texte que la note garde", restored.body)
        assertEquals(identity, runBlocking { sync.getNoteSync(restored.id)!!.syncId })
    }

    /**
     * Revue 24, remark 8 (`archive/app-linux-synchro/24-rapport-revue.md`), corrected by the
     * sous-étape 25: the export of the database from the screen of errors is the last resort when
     * the app can't start. Since the sous-étape 23 it went through the copy made for the backups,
     * emptied of what is kept for the paired devices and rewritten (`VACUUM`), which reads the
     * whole database: a database damaged in part, that used to be copied as it is, could not be
     * exported any more.
     */
    @Test
    fun `the export of the screen of errors copies a damaged database as it is`() {
        val sync = database.getSyncDao()
        runBlocking {
            database.getBaseNoteDao().insert(note("Abîmée", NOTE_OF_THE_DAMAGED_PAGE))
            repeat(40) {
                database.getBaseNoteDao().insert(note("Note $it", "Texte $it ".repeat(200)))
            }
            sync.putDevice(SyncDevice(COMPUTER, "computer-database", 12, 7, 5_000, null))
            sync.putNoteBase(SyncNoteBase(COMPUTER, "a".repeat(32), """{"title":"$SECRET"}"""))
        }
        database.checkpoint()
        damagePageOf(application.getDatabasePath(NotesDatabase.DATABASE_NAME))
        val exported = File(workDir, "raw-database")

        runBlocking { application.exportRawDatabase(exported.toUri()) }

        assertTrue("the database is exported", exported.length() > 0)
        assertTrue(
            "with the notes that can still be read in it",
            String(exported.readBytes(), Charsets.ISO_8859_1).contains("Texte 39"),
        )
    }

    /** Makes the page of [file] that holds [NOTE_OF_THE_DAMAGED_PAGE] unreadable for SQLite. */
    private fun damagePageOf(file: File) {
        val bytes = file.readBytes()
        val pageSize = ((bytes[16].toInt() and 0xFF) shl 8) or (bytes[17].toInt() and 0xFF)
        val at = String(bytes, Charsets.ISO_8859_1).indexOf(NOTE_OF_THE_DAMAGED_PAGE)
        check(at > pageSize) { "the note is not in a page of its own table" }
        // (the first byte of a page tells what it is: no such kind of page)
        bytes[at - at % pageSize] = 0x7F
        file.writeBytes(bytes)
    }

    private companion object {
        const val NOTE_OF_THE_DAMAGED_PAGE = "Texte de la page qui sera illisible"
        const val COMPUTER = "computer000000000000000000000002"
        const val SECRET = "Texte de la base d une note"
    }
}

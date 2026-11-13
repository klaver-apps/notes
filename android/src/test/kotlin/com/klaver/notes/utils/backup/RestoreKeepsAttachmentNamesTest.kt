package com.klaver.notes.utils.backup

import android.app.Application
import android.os.Environment
import androidx.core.net.toUri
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
import com.klaver.notes.data.sync.toNote
import com.klaver.notes.presentation.viewmodel.preference.NotesPreferences
import com.klaver.notes.shared.merge.mergeNote
import com.klaver.notes.test.FakeAndroidKeyStore
import com.klaver.notes.utils.getBackupDir
import com.klaver.notes.utils.getCurrentAudioDirectory
import com.klaver.notes.utils.getCurrentFilesDirectory
import com.klaver.notes.utils.getCurrentImagesDirectory
import com.klaver.notes.utils.getExternalBackupsDirectory
import java.io.File
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowEnvironment

/**
 * A note restored under the identity it has on the other devices keeps the names of its files, as
 * the computer does (question of the sous-étape 15). Else a phone made anew, restored from its
 * backup then paired again with a computer that kept the notes, had each image, file and recording
 * twice in these notes: the same note on both devices, its files under two names, and the merge
 * without a base keeps both.
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [36], shadows = [ShadowContextImplMedia::class])
class RestoreKeepsAttachmentNamesTest {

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
        workDir = File(application.cacheDir, "restore-names").apply { mkdirs() }
    }

    @After
    fun tearDown() {
        NotesDatabase.clearInstance()
        NotesPreferences.clearInstance()
        application.deleteDatabase(NotesDatabase.DATABASE_NAME)
        application.getExternalBackupsDirectory().listFiles()?.forEach { it.deleteRecursively() }
        clearAttachments()
        workDir.deleteRecursively()
    }

    private fun folders() =
        listOfNotNull(
            application.getCurrentImagesDirectory(),
            application.getCurrentFilesDirectory(),
            application.getCurrentAudioDirectory(),
        )

    private fun clearAttachments() =
        folders().forEach { folder -> folder.listFiles()?.forEach { it.delete() } }

    private fun write(folder: File?, extension: String, content: String): String {
        val name = "${UUID.randomUUID()}.$extension"
        File(folder, name).writeText(content)
        return name
    }

    private fun noteWithFiles(): BaseNote =
        BaseNote(
            id = 0,
            type = Type.NOTE,
            folder = Folder.NOTES,
            color = BaseNote.COLOR_DEFAULT,
            title = "Facture",
            pinned = false,
            timestamp = 1_000,
            modifiedTimestamp = 2_000,
            labels = listOf(),
            body = "Garantie de la voiture",
            spans = listOf(),
            items = listOf(),
            images =
                listOf(
                    FileAttachment(
                        write(application.getCurrentImagesDirectory(), "jpg", "photo"),
                        "photo.jpg",
                        "image/jpeg",
                    )
                ),
            files =
                listOf(
                    FileAttachment(
                        write(application.getCurrentFilesDirectory(), "pdf", "facture"),
                        "facture.pdf",
                        "application/pdf",
                    )
                ),
            audios =
                listOf(
                    Audio(write(application.getCurrentAudioDirectory(), "m4a", "son"), 1_000, 1_500)
                ),
            reminders = listOf(),
            viewMode = NoteViewMode.EDIT,
            isPinnedToStatus = false,
        )

    private fun restore(zip: File, checkDuplicates: Boolean = true) = runBlocking {
        application.importZip(zip.toUri(), application.getBackupDir(), "", checkDuplicates)
    }

    private fun notes() = database.getBaseNoteDao().getAll()

    private fun syncId(note: BaseNote) = runBlocking {
        database.getSyncDao().getNoteSync(note.id)!!.syncId
    }

    @Test
    fun `a phone made anew restored from its backup then paired again has each file once`() {
        val inserted = runBlocking { database.getBaseNoteDao().insert(noteWithFiles()) }
        val before = notes().single { it.id == inserted }
        val identity = syncId(before)
        // As the computer holds it after the synchronisation
        val onComputer = before.toNote()
        val zip = File(workDir, "phone.zip")
        runBlocking { application.exportAsZip(zip.toUri(), password = "") }
        // The phone made anew
        database.clearAllTables()
        clearAttachments()

        restore(zip)

        val restored = notes().single()
        assertEquals(identity, syncId(restored))
        assertEquals(before.images.map { it.localName }, restored.images.map { it.localName })
        assertEquals(before.files.map { it.localName }, restored.files.map { it.localName })
        assertEquals(before.audios.map { it.name }, restored.audios.map { it.name })
        assertEquals(
            "photo",
            File(application.getCurrentImagesDirectory(), restored.images.single().localName)
                .readText(),
        )
        // Paired again: the same note on both devices, without a base
        val merged = mergeNote(identity, null, restored.toNote(), false, onComputer).note!!
        assertEquals(1, merged.images.size)
        assertEquals(1, merged.files.size)
        assertEquals(1, merged.audios.size)
    }

    @Test
    fun `a note restored as another note, or a name already taken here, gets new file names`() {
        val inserted = runBlocking { database.getBaseNoteDao().insert(noteWithFiles()) }
        val before = notes().single { it.id == inserted }
        val identity = syncId(before)
        val zip = File(workDir, "phone.zip")
        runBlocking { application.exportAsZip(zip.toUri(), password = "") }

        // Restored where the note still is, without the check for duplicates: another note, whose
        // files are its own (deleting one of the two notes never deletes the files of the other)
        restore(zip, checkDuplicates = false)

        val copy = notes().single { it.id != inserted }
        assertNotEquals(identity, syncId(copy))
        assertNotEquals(before.images.single().localName, copy.images.single().localName)
        assertNotEquals(before.files.single().localName, copy.files.single().localName)
        assertNotEquals(before.audios.single().name, copy.audios.single().name)
        assertEquals(
            "photo",
            File(application.getCurrentImagesDirectory(), before.images.single().localName)
                .readText(),
        )

        // A device made anew where a file of this name is already there (another note's): it is
        // left as it is, the restored note gets a new name
        database.clearAllTables()
        clearAttachments()
        val taken = before.images.single().localName
        File(application.getCurrentImagesDirectory(), taken).writeText("other")
        restore(zip)
        val restored = notes().single()
        assertEquals(identity, syncId(restored))
        assertNotEquals(taken, restored.images.single().localName)
        assertEquals("other", File(application.getCurrentImagesDirectory(), taken).readText())
        assertEquals(before.files.single().localName, restored.files.single().localName)
    }
}

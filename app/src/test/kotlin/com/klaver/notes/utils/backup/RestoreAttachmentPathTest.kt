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
import com.klaver.notes.presentation.viewmodel.preference.NotesPreferences
import com.klaver.notes.test.FakeAndroidKeyStore
import com.klaver.notes.utils.deleteAttachments
import com.klaver.notes.utils.getBackupDir
import com.klaver.notes.utils.getCurrentAudioDirectory
import com.klaver.notes.utils.getCurrentImagesDirectory
import com.klaver.notes.utils.getExternalBackupsDirectory
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowEnvironment

/**
 * The restore of a backup whose attachments have no entry in the ZIP: the name written in the
 * backup must never reach a file of the app, and a note keeps only the attachments whose file it
 * gets.
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [36], shadows = [ShadowContextImplMedia::class])
class RestoreAttachmentPathTest {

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
        NotesPreferences.getInstance(application)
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
        workDir = File(application.cacheDir, "restore-paths").apply { mkdirs() }
    }

    @After
    fun tearDown() {
        database.close()
        NotesDatabase.clearInstance()
        NotesPreferences.clearInstance()
        application.deleteDatabase(NotesDatabase.DATABASE_NAME)
        application.getExternalBackupsDirectory().listFiles()?.forEach { it.deleteRecursively() }
        workDir.deleteRecursively()
    }

    private fun image(name: String) = FileAttachment(name, "photo.jpg", "image/jpeg")

    private fun note(images: List<FileAttachment>, audios: List<Audio>) =
        BaseNote(
            0,
            Type.NOTE,
            Folder.NOTES,
            BaseNote.COLOR_DEFAULT,
            "Restored",
            false,
            0L,
            0L,
            listOf(),
            "Body",
            listOf(),
            listOf(),
            images,
            listOf(),
            audios,
            listOf(),
            NoteViewMode.EDIT,
            false,
        )

    @Test
    fun `a restored attachment without entry in the backup never names a file of the app`() {
        val secret = File(application.filesDir, "secret.txt").apply { writeText("private") }
        val imagesDir = application.getCurrentImagesDirectory()
        File(imagesDir, "present.jpg").writeText("present")
        File(application.getCurrentAudioDirectory(), "present.m4a").writeText("audio")
        runBlocking {
            database
                .getBaseNoteDao()
                .insert(
                    note(
                        images =
                            listOf(
                                image("present.jpg"),
                                image("../../secret.txt"),
                                image("gone.jpg"),
                                image("local.jpg"),
                            ),
                        audios =
                            listOf(
                                Audio("present.m4a", 1L, 0L),
                                Audio("../../../secret.txt", 1L, 0L),
                            ),
                    )
                )
        }
        val zip = File(workDir, "backup.zip")
        runBlocking { application.exportAsZip(zip.toUri(), password = "") }
        database.clearAllTables()
        // Only on this device, not in the backup: kept as it is
        File(imagesDir, "local.jpg").writeText("local")

        runBlocking { application.importZip(zip.toUri(), application.getBackupDir(), "", false) }

        val restored = database.getBaseNoteDao().getAll().single()
        assertEquals(
            listOf("present", "local"),
            restored.images.map { File(imagesDir, it.localName).readText() },
        )
        assertNotEquals("present.jpg", restored.images.first().localName)
        assertEquals("local.jpg", restored.images.last().localName)
        assertEquals(1, restored.audios.size)
        assertEquals(
            "audio",
            File(application.getCurrentAudioDirectory(), restored.audios.single().name).readText(),
        )

        // Deleted forever
        runBlocking { database.getBaseNoteDao().delete(restored.id) }
        application.deleteAttachments(listOf(restored))
        assertTrue("the private file of the app is deleted", secret.exists())
    }
}

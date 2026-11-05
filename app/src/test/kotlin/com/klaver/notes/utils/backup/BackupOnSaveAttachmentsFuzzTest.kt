package com.klaver.notes.utils.backup

import android.app.Application
import android.os.Environment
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
import com.klaver.notes.data.model.attachmentsDifferFrom
import com.klaver.notes.presentation.viewmodel.edit.EditActivityViewModel
import com.klaver.notes.presentation.viewmodel.preference.NotesPreferences
import com.klaver.notes.test.FakeAndroidKeyStore
import com.klaver.notes.utils.SUBFOLDER_AUDIOS
import com.klaver.notes.utils.SUBFOLDER_FILES
import com.klaver.notes.utils.SUBFOLDER_IMAGES
import com.klaver.notes.utils.getCurrentAudioDirectory
import com.klaver.notes.utils.getCurrentFilesDirectory
import com.klaver.notes.utils.getCurrentImagesDirectory
import com.klaver.notes.utils.getExternalBackupsDirectory
import java.io.File
import kotlin.random.Random
import kotlinx.coroutines.runBlocking
import net.lingala.zip4j.ZipFile
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowEnvironment

/**
 * The backup made when a note is saved ([autoBackupOnSave]): a full backup at first, then partial
 * ones (the previous backup, the database, and the files of the note saved). After every backup,
 * every attachment of the notes of the database must have its file in the backup, else a restore
 * gives notes whose attachments are lost.
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [36], shadows = [ShadowContextImplMedia::class])
class BackupOnSaveAttachmentsFuzzTest {

    private lateinit var application: Application
    private lateinit var preferences: NotesPreferences
    private lateinit var database: NotesDatabase

    @Before
    fun setUp() {
        FakeAndroidKeyStore.setup
        application = ApplicationProvider.getApplicationContext()
        androidx.preference.PreferenceManager.getDefaultSharedPreferences(application)
            .edit()
            .clear()
            .commit()
        NotesPreferences.clearInstance()
        preferences = NotesPreferences.getInstance(application)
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
    }

    @After
    fun tearDown() {
        database.close()
        NotesDatabase.clearInstance()
        NotesPreferences.clearInstance()
        application.deleteDatabase(NotesDatabase.DATABASE_NAME)
        application.getExternalBackupsDirectory().listFiles()?.forEach { it.deleteRecursively() }
    }

    private val dao
        get() = database.getBaseNoteDao()

    private var counter = 0

    private fun newImage(): FileAttachment {
        val name = "img${counter++}.jpg"
        File(application.getCurrentImagesDirectory(), name).writeText(name)
        return FileAttachment(name, "photo.jpg", "image/jpeg")
    }

    private fun newFile(): FileAttachment {
        val name = "file${counter++}.pdf"
        File(application.getCurrentFilesDirectory(), name).writeText(name)
        return FileAttachment(name, "doc.pdf", "application/pdf")
    }

    private fun newAudio(): Audio {
        val name = "audio${counter++}.m4a"
        File(application.getCurrentAudioDirectory(), name).writeText(name)
        return Audio(name, 1000L, 0L)
    }

    private fun note(
        title: String,
        images: List<FileAttachment> = listOf(),
        files: List<FileAttachment> = listOf(),
        audios: List<Audio> = listOf(),
    ) =
        BaseNote(
            0,
            Type.NOTE,
            Folder.NOTES,
            BaseNote.COLOR_DEFAULT,
            title,
            false,
            System.currentTimeMillis(),
            System.currentTimeMillis(),
            listOf(),
            "Body",
            listOf(),
            listOf(),
            images,
            files,
            audios,
            listOf(),
            NoteViewMode.EDIT,
            false,
        )

    private val folder
        get() = preferences.backupsFolder.value

    /**
     * As NoteModel.saveNote: a full backup if its attachments changed, else a partial one. A new
     * note ([before] null) starts empty in the editor.
     */
    private fun saveInEditor(before: BaseNote?, after: BaseNote) = runBlocking {
        val id = dao.insert(after)
        val saved = after.copy(id = id)
        val original = before ?: saved.copy(images = listOf(), files = listOf(), audios = listOf())
        val full = original.attachmentsDifferFrom(saved)
        application.autoBackupOnSave(folder, "", if (full) null else saved)
        saved
    }

    /** The attachments of the notes of the database whose file is not in the backup. */
    private fun missingFromBackup(): List<String> {
        val zip =
            ZipFile(File(application.getExternalBackupsDirectory(), "$ON_SAVE_BACKUP_FILE.zip"))
        val entries = zip.fileHeaders.map { it.fileName }.toSet()
        return dao.getAll().flatMap { note ->
            (note.images.map { "$SUBFOLDER_IMAGES/${it.localName}" } +
                    note.files.map { "$SUBFOLDER_FILES/${it.localName}" } +
                    note.audios.map { "$SUBFOLDER_AUDIOS/${it.name}" })
                .filter { it !in entries }
                .map { "'${note.title}': $it" }
        }
    }

    // BUG-3-02

    @Test
    fun `the backup on save made after a duplication has the files of the copy`() {
        preferences.backupOnSave.save(true)
        val original = saveInEditor(null, note("Original", images = listOf(newImage())))
        // Duplicated from the list of notes: no backup
        runBlocking {
            EditActivityViewModel(application, preferences).duplicateNotes(listOf(original))
        }
        // Another note written and saved: a partial backup
        saveInEditor(null, note("Other"))

        assertEquals(listOf<String>(), missingFromBackup())
    }

    /**
     * Random notes created with attachments, attachments added, notes edited, and backups made as
     * the editor makes them, and notes duplicated from the list of notes (without any backup, the
     * next one must have their files: BUG-3-02).
     */
    @Test
    fun `random edits keep every attachment in the backup on save`() {
        preferences.backupOnSave.save(true)
        var backups = 0
        for (seed in 0 until 8) {
            val random = Random(seed)
            database.clearAllTables()
            File(application.getExternalBackupsDirectory(), "$ON_SAVE_BACKUP_FILE.zip").delete()
            val log = ArrayList<String>()
            repeat(8) {
                val notes = dao.getAll()
                if (notes.isNotEmpty() && random.nextInt(4) == 0) {
                    val duplicated = notes.random(random)
                    log += "duplicate '${duplicated.title}'"
                    runBlocking {
                        EditActivityViewModel(application, preferences)
                            .duplicateNotes(listOf(duplicated))
                    }
                }
                when (if (notes.isEmpty()) 0 else random.nextInt(3)) {
                    0 -> {
                        log += "create"
                        saveInEditor(
                            null,
                            note(
                                "Note $it",
                                images = List(random.nextInt(2)) { newImage() },
                                files = List(random.nextInt(2)) { newFile() },
                                audios = List(random.nextInt(2)) { newAudio() },
                            ),
                        )
                    }
                    1 -> {
                        val edited = notes.random(random)
                        log += "add an image to '${edited.title}'"
                        saveInEditor(edited, edited.copy(images = edited.images + newImage()))
                    }
                    else -> {
                        val edited = notes.random(random)
                        log += "edit '${edited.title}'"
                        saveInEditor(edited, edited.copy(body = "Edited $it"))
                    }
                }
                backups++
                val missing = missingFromBackup()
                if (missing.isNotEmpty()) {
                    fail("seed $seed: $missing missing after\n${log.joinToString("\n")}")
                }
            }
        }
        assertTrue(backups >= 64)
    }
}

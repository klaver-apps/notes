package com.klaver.notes.utils

import android.app.Application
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
import java.io.File
import kotlin.random.Random
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The files of the attachments when notes are deleted forever (from the editor, or emptied from the
 * bin by [removeOldDeletedNotes]): the files of the deleted notes are deleted, those of the notes
 * left are kept, in both storages (private, default, and public folder).
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [36], shadows = [ShadowContextImplMedia::class])
class AttachmentDeletionFuzzTest {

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
        database =
            Room.inMemoryDatabaseBuilder(application, NotesDatabase::class.java)
                .allowMainThreadQueries()
                .build()
                .also { NotesDatabase.postInstance(it) }
    }

    @After
    fun tearDown() {
        NotesDatabase.clearInstance()
        NotesPreferences.clearInstance()
    }

    private fun usePublicFolder(public: Boolean) {
        preferences.dataInPublicFolder.save(public)
    }

    private var counter = 0

    /** A file attachment written where the app stores it in the current storage. */
    private fun newImage(): FileAttachment {
        val name = "image${counter++}.jpg"
        File(application.getCurrentImagesDirectory(), name).writeText(name)
        return FileAttachment(name, name, "image/jpeg")
    }

    private fun newFile(): FileAttachment {
        val name = "file${counter++}.pdf"
        File(application.getCurrentFilesDirectory(), name).writeText(name)
        return FileAttachment(name, name, "application/pdf")
    }

    private fun newAudio(): Audio {
        val name = "audio${counter++}.m4a"
        File(application.getCurrentAudioDirectory(), name).writeText(name)
        return Audio(name, 1000L, 0L)
    }

    private fun imageFile(image: FileAttachment) =
        File(application.getCurrentImagesDirectory(), image.localName)

    private fun BaseNote.attachmentFiles(): List<File> =
        images.map { File(application.getCurrentImagesDirectory(), it.localName) } +
            files.map { File(application.getCurrentFilesDirectory(), it.localName) } +
            audios.map { File(application.getCurrentAudioDirectory(), it.name) }

    private fun note(
        folder: Folder = Folder.NOTES,
        modified: Long = System.currentTimeMillis(),
        images: List<FileAttachment> = listOf(),
        files: List<FileAttachment> = listOf(),
        audios: List<Audio> = listOf(),
    ) =
        BaseNote(
            0,
            Type.NOTE,
            folder,
            BaseNote.COLOR_DEFAULT,
            "Title",
            false,
            modified,
            modified,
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

    private fun insert(note: BaseNote) = runBlocking {
        note.copy(id = database.getBaseNoteDao().insert(note))
    }

    private val days30 = 30L * 24 * 60 * 60 * 1000

    // BUG-2-01

    @Test
    fun `deleting the copy of a note keeps the images of the original`() {
        usePublicFolder(true)
        val original = insert(note(images = listOf(newImage())))
        val model = EditActivityViewModel(application, preferences)
        val copyId = runBlocking { model.duplicateNote(original) }

        // The copy deleted forever from its editor
        runBlocking {
            model.setState(copyId)
            model.deleteBaseNote(checkAutoSave = false)
        }

        assertTrue(
            "the image of the original note is deleted",
            imageFile(original.images.single()).exists(),
        )
    }

    @Test
    fun `emptying the bin of the copy of a note keeps the images of the original`() {
        usePublicFolder(true)
        preferences.autoRemoveDeletedNotesAfterDays.save(30)
        val original = insert(note(images = listOf(newImage())))
        val model = EditActivityViewModel(application, preferences)
        val copyId = runBlocking { model.duplicateNote(original) }
        // The copy put in the bin long ago
        runBlocking {
            database
                .getBaseNoteDao()
                .move(longArrayOf(copyId), Folder.DELETED, System.currentTimeMillis() - 2 * days30)
            application.removeOldDeletedNotes(preferences)
        }

        assertTrue(
            "the image of the original note is deleted",
            imageFile(original.images.single()).exists(),
        )
    }

    @Test
    fun `a duplicated note has its own copies of the files of its attachments`() {
        for (public in listOf(false, true)) {
            usePublicFolder(public)
            val original =
                insert(
                    note(
                        images = listOf(newImage()),
                        files = listOf(newFile()),
                        audios = listOf(newAudio()),
                    )
                )
            val model = EditActivityViewModel(application, preferences)
            val copy = runBlocking {
                database.getBaseNoteDao().get(model.duplicateNote(original))!!
            }

            val originalFiles = original.attachmentFiles()
            val copyFiles = copy.attachmentFiles()
            assertEquals(3, copyFiles.size)
            copyFiles.zip(originalFiles).forEach { (copied, file) ->
                assertTrue("public $public: ${copied.name}", copied != file && copied.exists())
                assertEquals(file.readText(), copied.readText())
            }
            assertEquals(
                original.images.map { it.originalName },
                copy.images.map { it.originalName },
            )

            // The original deleted forever: the copy keeps its files
            runBlocking {
                model.setState(original.id)
                model.deleteBaseNote(checkAutoSave = false)
            }
            originalFiles.forEach { assertFalse("public $public: ${it.name}", it.exists()) }
            copyFiles.forEach { assertTrue("public $public: ${it.name}", it.exists()) }
        }
    }

    @Test
    fun `a file shared by two notes is kept until both are deleted`() {
        for (public in listOf(false, true)) {
            usePublicFolder(public)
            // Notes duplicated by an older version share the same files
            val image = newImage()
            val audio = newAudio()
            val first = insert(note(images = listOf(image), audios = listOf(audio)))
            val second = insert(note(images = listOf(image), audios = listOf(audio)))
            val model = EditActivityViewModel(application, preferences)

            runBlocking {
                model.setState(first.id)
                model.deleteBaseNote(checkAutoSave = false)
            }
            assertTrue("public $public", first.attachmentFiles().all { it.exists() })

            runBlocking {
                database
                    .getBaseNoteDao()
                    .move(longArrayOf(second.id), Folder.DELETED, System.currentTimeMillis())
                model.setState(second.id)
                model.deleteBaseNote(checkAutoSave = false)
            }
            assertTrue("public $public", second.attachmentFiles().none { it.exists() })
        }
    }

    @Test
    fun `an image removed from one of two notes sharing it is kept`() {
        usePublicFolder(false)
        val image = newImage()
        val first = insert(note(images = listOf(image)))
        insert(note(folder = Folder.ARCHIVED, images = listOf(image)))
        runBlocking { database.getBaseNoteDao().updateImages(first.id, listOf()) }

        application.deleteAttachments(listOf(image))

        assertTrue(imageFile(image).exists())
    }

    @Test
    fun `an image attached as a file is deleted with its note`() {
        usePublicFolder(false)
        val name = "picture${counter++}.png"
        val file = File(application.getCurrentFilesDirectory(), name).apply { writeText(name) }
        val deleted = insert(note(files = listOf(FileAttachment(name, name, "image/png"))))
        val model = EditActivityViewModel(application, preferences)

        runBlocking {
            model.setState(deleted.id)
            model.deleteBaseNote(checkAutoSave = false)
        }

        assertFalse(file.exists())
    }

    // BUG-2-02

    @Test
    fun `deleting a note forever deletes its images in the private storage`() {
        usePublicFolder(false)
        val image = newImage()
        val deleted = insert(note(images = listOf(image)))
        val model = EditActivityViewModel(application, preferences)

        runBlocking {
            model.setState(deleted.id)
            model.deleteBaseNote(checkAutoSave = false)
        }

        assertFalse("the image of the note deleted forever is left", imageFile(image).exists())
    }

    // Fuzzing

    /**
     * Random notes, each with its own attachments, in random folders and deleted at random dates;
     * the bin emptied of the notes deleted for more than 30 days: the files of the notes removed
     * are deleted, those of the notes left are all there.
     */
    private fun fuzzAutoRemove(public: Boolean, checkDeleted: Boolean) {
        usePublicFolder(public)
        preferences.autoRemoveDeletedNotesAfterDays.save(30)
        var generated = 0
        for (seed in 0 until 40) {
            val random = Random(seed)
            database.clearAllTables()
            val now = System.currentTimeMillis()
            val notes =
                List(1 + random.nextInt(8)) {
                    insert(
                        note(
                            folder = Folder.entries.random(random),
                            modified = now - random.nextLong(0, 3 * days30),
                            images = List(random.nextInt(3)) { newImage() },
                            files = List(random.nextInt(2)) { newFile() },
                            audios = List(random.nextInt(2)) { newAudio() },
                        )
                    )
                }
            generated += notes.size

            runBlocking { application.removeOldDeletedNotes(preferences) }

            val left = database.getBaseNoteDao().getAll().map { it.id }.toSet()
            notes.forEach { note ->
                val removable =
                    note.folder == Folder.DELETED && note.modifiedTimestamp < now - days30
                assertEquals(
                    "seed $seed: note ${note.folder} modified ${(now - note.modifiedTimestamp) / 86_400_000} days ago",
                    !removable,
                    note.id in left,
                )
                note.attachmentFiles().forEach { file ->
                    if (!removable) {
                        assertTrue("seed $seed: ${file.name} of a note left", file.exists())
                    } else if (checkDeleted) {
                        assertFalse("seed $seed: ${file.name} of a removed note", file.exists())
                    }
                }
            }
        }
        assertTrue(generated > 100)
    }

    @Test
    fun `emptying the bin keeps the attachments of the notes left, public folder`() {
        fuzzAutoRemove(public = true, checkDeleted = true)
    }

    @Test
    fun `emptying the bin keeps the attachments of the notes left, private storage`() {
        fuzzAutoRemove(public = false, checkDeleted = true)
    }
}

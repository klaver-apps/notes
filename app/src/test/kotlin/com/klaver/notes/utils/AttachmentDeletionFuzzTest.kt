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
import org.junit.Ignore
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

    @Ignore(
        "BUG-2-01: a duplicated note shares the files of its attachments, deleting one deletes those of the other"
    )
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

    @Ignore(
        "BUG-2-01: a duplicated note shares the files of its attachments, deleting one deletes those of the other"
    )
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

    // BUG-2-02

    @Ignore(
        "BUG-2-02: in the private storage (default), the files of a note deleted forever are never deleted"
    )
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
        // The files of the removed notes are left there: BUG-2-02
        fuzzAutoRemove(public = false, checkDeleted = false)
    }
}

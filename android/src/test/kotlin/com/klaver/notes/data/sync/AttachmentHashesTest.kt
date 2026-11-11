package com.klaver.notes.data.sync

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
import com.klaver.notes.data.sync.AttachmentHashes.sha256
import com.klaver.notes.presentation.viewmodel.preference.NotesPreferences
import com.klaver.notes.test.FakeAndroidKeyStore
import com.klaver.notes.utils.SUBFOLDER_AUDIOS
import com.klaver.notes.utils.SUBFOLDER_FILES
import com.klaver.notes.utils.SUBFOLDER_IMAGES
import com.klaver.notes.utils.getCurrentAudioDirectory
import com.klaver.notes.utils.getCurrentFilesDirectory
import com.klaver.notes.utils.getCurrentImagesDirectory
import java.io.File
import kotlin.random.Random
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowEnvironment

/**
 * The fingerprints of the attachments ([AttachmentHashes]): the SHA-256 of the content of the file,
 * computed once and kept, computed again if the file changes, forgotten with the attachment.
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [36], shadows = [ShadowContextImplMedia::class])
class AttachmentHashesTest {

    private lateinit var application: Application
    private lateinit var database: NotesDatabase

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
            Room.inMemoryDatabaseBuilder(application, NotesDatabase::class.java)
                .allowMainThreadQueries()
                .build()
                .also { NotesDatabase.postInstance(it) }
    }

    @After
    fun tearDown() {
        NotesDatabase.clearInstance()
        NotesPreferences.clearInstance()
        folders().forEach { folder -> folder.listFiles()?.forEach { it.delete() } }
    }

    private fun folders() =
        listOf(
            application.getCurrentImagesDirectory(),
            application.getCurrentFilesDirectory(),
            application.getCurrentAudioDirectory(),
        )

    private fun note(
        images: List<FileAttachment> = listOf(),
        files: List<FileAttachment> = listOf(),
        audios: List<Audio> = listOf(),
    ) =
        BaseNote(
            0,
            Type.NOTE,
            Folder.NOTES,
            BaseNote.COLOR_DEFAULT,
            "Title",
            false,
            1_000L,
            2_000L,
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

    private fun image(name: String, content: String): FileAttachment {
        File(application.getCurrentImagesDirectory(), name).writeText(content)
        return FileAttachment(name, name, "image/jpeg")
    }

    private fun file(name: String, content: ByteArray): FileAttachment {
        File(application.getCurrentFilesDirectory(), name).writeBytes(content)
        return FileAttachment(name, name, "application/octet-stream")
    }

    private fun audio(name: String, content: String): Audio {
        File(application.getCurrentAudioDirectory(), name).writeText(content)
        return Audio(name, 1L, 2L)
    }

    private fun hashOf(subfolder: String, name: String) = runBlocking {
        AttachmentHashes.of(application, subfolder, name)
    }

    @Test
    fun `the fingerprint is the SHA-256 of the content`() {
        image("abc.jpg", "abc")
        image("empty.jpg", "")
        // Larger than the buffer it is read with
        val large = Random(1).nextBytes(700_000)
        file("large.bin", large)

        assertEquals(
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            hashOf(SUBFOLDER_IMAGES, "abc.jpg")!!.sha256,
        )
        assertEquals(3L, hashOf(SUBFOLDER_IMAGES, "abc.jpg")!!.size)
        assertEquals(
            "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
            hashOf(SUBFOLDER_IMAGES, "empty.jpg")!!.sha256,
        )
        val expected =
            java.security.MessageDigest.getInstance("SHA-256").digest(large).joinToString("") {
                "%02x".format(it)
            }
        assertEquals(expected, hashOf(SUBFOLDER_FILES, "large.bin")!!.sha256)
        assertEquals(expected, File(application.getCurrentFilesDirectory(), "large.bin").sha256())
    }

    @Test
    fun `a file missing, or not of the attachments, has no fingerprint`() {
        assertNull(hashOf(SUBFOLDER_IMAGES, "missing.jpg"))
        assertNull(hashOf(SUBFOLDER_IMAGES, "../../databases/NotallyDatabase"))
        assertNull(hashOf("Other", "abc.jpg"))
        assertEquals(0, runBlocking { sync.getAttachmentHashes() }.size)
    }

    @Test
    fun `a fingerprint is kept, and computed again when the file changes`() {
        val name = "photo.jpg"
        image(name, "first")
        val first = hashOf(SUBFOLDER_IMAGES, name)!!
        assertEquals(first, runBlocking { sync.getAttachmentHash(SUBFOLDER_IMAGES, name) })

        // Kept: what the database says is given back while the file is the same
        val kept = first.copy(sha256 = "kept")
        runBlocking { sync.insertAttachmentHash(kept) }
        assertEquals(kept, hashOf(SUBFOLDER_IMAGES, name))

        // Another content, of the same size or not
        val file = File(application.getCurrentImagesDirectory(), name)
        file.writeText("other")
        file.setLastModified(first.lastModified + 5_000)
        val second = hashOf(SUBFOLDER_IMAGES, name)!!
        assertNotEquals(first.sha256, second.sha256)
        assertEquals(file.sha256(), second.sha256)
        file.writeText("longer content")
        assertEquals(file.sha256(), hashOf(SUBFOLDER_IMAGES, name)!!.sha256)
        assertEquals(1, runBlocking { sync.getAttachmentHashes() }.size)
    }

    @Test
    fun `the fingerprints of all the notes are computed, and forgotten with the attachments`() {
        val photo = image("photo.jpg", "photo")
        val copy = image("copy.jpg", "photo")
        val document = file("document.pdf", "document".toByteArray())
        val memo = audio("memo.m4a", "memo")
        val gone = FileAttachment("gone.jpg", "gone.jpg", "image/jpeg")
        // No note has it: no fingerprint
        image("orphan.jpg", "orphan")
        val ids = runBlocking {
            listOf(
                database.getBaseNoteDao().insert(note(images = listOf(photo, gone))),
                database
                    .getBaseNoteDao()
                    .insert(note(images = listOf(copy), files = listOf(document))),
                database.getBaseNoteDao().insert(note(audios = listOf(memo))),
            )
        }

        assertEquals(4, runBlocking { AttachmentHashes.refresh(application) })
        val hashes = runBlocking { sync.getAttachmentHashes() }
        assertEquals(
            setOf(
                SUBFOLDER_IMAGES to "photo.jpg",
                SUBFOLDER_IMAGES to "copy.jpg",
                SUBFOLDER_FILES to "document.pdf",
                SUBFOLDER_AUDIOS to "memo.m4a",
            ),
            hashes.map { it.subfolder to it.name }.toSet(),
        )
        // Nothing more to compute
        assertEquals(0, runBlocking { AttachmentHashes.refresh(application) })
        assertEquals(hashes.toSet(), runBlocking { sync.getAttachmentHashes() }.toSet())

        // The same content under two names: one fingerprint, found by it
        val ofPhoto = hashes.single { it.name == "photo.jpg" }.sha256
        assertEquals(ofPhoto, hashes.single { it.name == "copy.jpg" }.sha256)
        assertEquals(2, runBlocking { sync.getAttachmentHashesBySha256(ofPhoto) }.size)
        val found = runBlocking { AttachmentHashes.find(application, ofPhoto.uppercase()) }!!
        assertEquals("photo", found.readText())
        assertNull(runBlocking { AttachmentHashes.find(application, "0".repeat(64)) })

        // A note deleted for good, an attachment added
        runBlocking {
            database.getBaseNoteDao().delete(ids[2])
            database.getBaseNoteDao().updateImages(ids[0], listOf(photo, image("new.jpg", "new")))
        }
        assertEquals(1, runBlocking { AttachmentHashes.refresh(application) })
        assertEquals(
            setOf("photo.jpg", "copy.jpg", "document.pdf", "new.jpg"),
            runBlocking { sync.getAttachmentHashes() }.map { it.name }.toSet(),
        )
        // Found by its fingerprint only while its file has this content
        File(application.getCurrentImagesDirectory(), "photo.jpg").delete()
        File(application.getCurrentImagesDirectory(), "copy.jpg").apply {
            writeText("changed")
            setLastModified(lastModified() + 5_000)
        }
        assertNull(runBlocking { AttachmentHashes.find(application, ofPhoto) })
    }

    @Test
    fun `adding an attachment to a note does not need its fingerprint`() {
        // The fingerprints are not part of the notes: the tracking of the notes ignores them
        val id = runBlocking { database.getBaseNoteDao().insert(note()) }
        val revision = runBlocking { sync.getRevision() }
        image("photo.jpg", "photo")
        hashOf(SUBFOLDER_IMAGES, "photo.jpg")
        assertEquals(revision, runBlocking { sync.getRevision() })
        assertEquals(revision, runBlocking { sync.getNoteSync(id) }!!.revision)
    }
}

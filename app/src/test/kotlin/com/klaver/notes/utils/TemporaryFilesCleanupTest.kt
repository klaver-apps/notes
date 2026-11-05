package com.klaver.notes.utils

import android.app.Application
import android.net.Uri
import android.os.Environment
import androidx.test.core.app.ApplicationProvider
import com.klaver.notes.data.ShadowContextImplMedia
import com.klaver.notes.data.model.FileAttachment
import com.klaver.notes.presentation.viewmodel.edit.NoteModel.FileType
import com.klaver.notes.presentation.viewmodel.preference.NotesPreferences
import com.klaver.notes.test.FakeAndroidKeyStore
import com.klaver.notes.utils.backup.importFile
import java.io.ByteArrayInputStream
import java.io.File
import java.io.InputStream
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowEnvironment

/**
 * The temporary files left by imports of attachments and exports to PDF cut short (app killed) are
 * deleted at the next start ([deleteOrphanTemporaryFiles]), in both storages, but never the file of
 * an import in progress, nor an attachment, nor a file written since the start of the process.
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [36], shadows = [ShadowContextImplMedia::class])
class TemporaryFilesCleanupTest {

    private val application = ApplicationProvider.getApplicationContext<Application>()
    private val oneHourAgo = System.currentTimeMillis() - 60 * 60 * 1000

    @Before
    fun setUp() {
        FakeAndroidKeyStore.setup
        NotesPreferences.clearInstance()
        ShadowEnvironment.setExternalStorageState(Environment.MEDIA_MOUNTED)
    }

    @After
    fun tearDown() {
        folders().forEach { folder -> folder.listFiles()?.forEach { it.delete() } }
        NotesPreferences.clearInstance()
    }

    private fun folders() =
        listOf(
            application.getPrivateImagesDirectory(),
            application.getPrivateFilesDirectory(),
            application.getExternalMediaDirectory(SUBFOLDER_IMAGES),
            application.getExternalMediaDirectory(SUBFOLDER_FILES),
            application.getExportedPath(),
        )

    private fun File.written(name: String, modified: Long = oneHourAgo) =
        File(this, name).apply {
            writeText("contents of $name")
            setLastModified(modified)
        }

    @Test
    fun `the temporary files left are deleted in every folder, and nothing else`() {
        val kept = mutableListOf<File>()
        val deleted = mutableListOf<File>()
        folders().forEach { folder ->
            // Left by operations of a previous process
            deleted +=
                folder.written("${TemporaryFiles.PREFIX}0f1e2d3c-4b5a-6978-8796-a5b4c3d2e1f0.tmp")
            deleted +=
                folder.written("${TemporaryFiles.PREFIX}1a2b3c4d-5e6f-7081-92a3-b4c5d6e7f809.pdf")
            // Attachments, and files whose name only looks like a temporary file
            kept += folder.written("3f2504e0-4f89-11d3-9a0c-0305e82c3301.jpg")
            kept += folder.written("3f2504e0-4f89-11d3-9a0c-0305e82c3302.pdf")
            kept += folder.written("tmp-not-hidden.tmp")
            kept += folder.written("Temp.pdf")
            kept += folder.written(".tmp")
            // Written since the start of the process (an operation running)
            kept +=
                folder.written(
                    "${TemporaryFiles.PREFIX}9e8d7c6b-5a49-3827-1605-f4e3d2c1b0a9.tmp",
                    System.currentTimeMillis() + 60_000,
                )
        }
        // The temporary files of the versions before
        val legacy =
            listOf(
                application.getPrivateImagesDirectory().written("Temp"),
                application.getPrivateFilesDirectory().written("Temp"),
                application.getExternalMediaDirectory(SUBFOLDER_IMAGES).written("Temp"),
                application.getExternalMediaDirectory(SUBFOLDER_FILES).written("Temp"),
                application.getExportedPath().written("temp.pdf"),
            )
        // Not in a folder of imports or exports: never touched
        val audioTemp = application.getPrivateAudioDirectory().written("Temp")

        val count = application.deleteOrphanTemporaryFiles(System.currentTimeMillis())

        assertEquals(deleted.size + legacy.size, count)
        (deleted + legacy).forEach { assertFalse("${it.path} deleted", it.exists()) }
        kept.forEach { assertTrue("${it.path} kept", it.exists()) }
        assertTrue(audioTemp.exists())
        audioTemp.delete()
    }

    /** A stream of [bytes] that stops halfway until [resume] is counted down. */
    private class PausingStream(
        private val bytes: ByteArray,
        val paused: CountDownLatch,
        val resume: CountDownLatch,
    ) : InputStream() {
        private val input = ByteArrayInputStream(bytes)
        private var read = 0

        override fun read(): Int = throw UnsupportedOperationException()

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (read >= bytes.size / 2 && paused.count > 0) {
                paused.countDown()
                resume.await(10, TimeUnit.SECONDS)
            }
            val count = input.read(b, off, minOf(len, 4096))
            if (count > 0) read += count
            return count
        }
    }

    @Test
    fun `the file of an import in progress is never deleted, whatever its date`() {
        val folder = application.getCurrentFilesDirectory()
        val bytes = ByteArray(64 * 1024) { (it % 251).toByte() }
        val uri = Uri.parse("content://test/large.pdf")
        val paused = CountDownLatch(1)
        val resume = CountDownLatch(1)
        shadowOf(application.contentResolver)
            .registerInputStream(uri, PausingStream(bytes, paused, resume))
        var result: Pair<FileAttachment?, Any?>? = null
        val import = thread {
            result = runBlocking {
                application.importFile(
                    uri,
                    folder,
                    FileType.ANY,
                    proposedMimeType = "application/pdf",
                )
            }
        }
        try {
            assertTrue(paused.await(10, TimeUnit.SECONDS))
            val inProgress = folder.listFiles()!!.single()
            assertTrue(TemporaryFiles.isTemporary(inProgress.name))
            // Even dated before the start of the process (clock changed), and with every file
            // counted as old: kept, as it is in use
            inProgress.setLastModified(oneHourAgo)
            val orphan = folder.written("${TemporaryFiles.PREFIX}orphan.tmp")

            val count = application.deleteOrphanTemporaryFiles(Long.MAX_VALUE)

            assertEquals(1, count)
            assertFalse(orphan.exists())
            assertTrue(inProgress.exists())
        } finally {
            resume.countDown()
            import.join(10_000)
        }
        val (attachment, error) = result!!
        assertEquals(null, error)
        assertArrayEquals(bytes, File(folder, attachment!!.localName).readBytes())
        assertEquals(listOf(attachment.localName), folder.list()!!.toList())
        // Once renamed, the attachment is never taken for a temporary file
        assertTrue(attachment.localName.isAttachmentFileName())
        assertFalse(TemporaryFiles.isTemporary(attachment.localName))
        assertEquals(0, application.deleteOrphanTemporaryFiles(Long.MAX_VALUE))
        assertTrue(File(folder, attachment.localName).exists())
    }

    @Test
    fun `moving the attachments between the storages leaves the file of an import in place`() {
        val privateFiles = application.getPrivateFilesDirectory()
        val attachment = privateFiles.written("3f2504e0-4f89-11d3-9a0c-0305e82c3301.pdf")
        val temporary = TemporaryFiles.create(privateFiles)
        try {
            application.migrateAllAttachments(toPrivate = false)

            assertFalse(attachment.exists())
            assertTrue(
                File(application.getExternalMediaDirectory(SUBFOLDER_FILES), attachment.name)
                    .exists()
            )
            // Still where the import renames it: the attachment is found there in both modes
            assertTrue(temporary.exists())
        } finally {
            TemporaryFiles.release(temporary)
        }
        assertFalse(temporary.exists())
    }
}

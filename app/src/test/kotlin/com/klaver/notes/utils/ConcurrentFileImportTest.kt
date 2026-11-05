package com.klaver.notes.utils

import android.app.Application
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.klaver.notes.data.model.FileAttachment
import com.klaver.notes.presentation.viewmodel.edit.NoteModel.FileType
import com.klaver.notes.utils.backup.importFile
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * BUG-8-01: files imported at the same time in the same folder of attachments. Each import copied
 * its file to the same temporary file, `Temp`, then renamed it (ImportExtensions.importFile): one
 * file was lost with "unknown error", and the other got bytes of both. Each import now has its own
 * temporary file (TemporaryFiles), renamed to its attachment, or deleted if the import fails. Found
 * by NoteModelLifecycleFuzzTest (two files added while the first is still copied).
 *
 * In the app: an import of notes from Settings (Google Keep, Evernote: NotesImporter, which imports
 * each image and file of the notes) still running while an image is added in an editor opened from
 * a widget or a shortcut; an image shared to Notes while an editor is still copying a large file
 * from the cloud; two editors side by side (multi-window).
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [36])
class ConcurrentFileImportTest {

    private val application = ApplicationProvider.getApplicationContext<Application>()

    /** A stream of [bytes] that stops after [pauseAt] bytes until [resume] is counted down. */
    private class PausingStream(
        bytes: ByteArray,
        private val pauseAt: Int,
        val paused: CountDownLatch,
        val resume: CountDownLatch,
    ) : InputStream() {
        private val input = ByteArrayInputStream(bytes)
        private var read = 0

        override fun read(): Int {
            pauseIfDue()
            return input.read().also { if (it >= 0) read++ }
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            pauseIfDue()
            val count = input.read(b, off, if (read < pauseAt) minOf(len, pauseAt - read) else len)
            if (count > 0) read += count
            return count
        }

        private fun pauseIfDue() {
            if (read >= pauseAt && paused.count > 0) {
                paused.countDown()
                resume.await(10, TimeUnit.SECONDS)
            }
        }
    }

    private val directory = File(application.filesDir, "concurrent-import").apply { mkdirs() }

    @After
    fun tearDown() {
        directory.deleteRecursively()
    }

    @Test
    fun `two files imported at the same time are each kept whole`() {
        val first = ByteArray(64 * 1024) { 'A'.code.toByte() }
        val second = ByteArray(16 * 1024) { 'B'.code.toByte() }
        val firstUri = Uri.parse("content://test/first.pdf")
        val secondUri = Uri.parse("content://test/second.pdf")
        val paused = CountDownLatch(1)
        val resume = CountDownLatch(1)
        val resolver = shadowOf(application.contentResolver)
        resolver.registerInputStream(firstUri, PausingStream(first, 32 * 1024, paused, resume))
        resolver.registerInputStream(secondUri, ByteArrayInputStream(second))

        // The first import stops halfway through its copy, as a large file copied from the cloud
        var firstResult: Pair<FileAttachment?, Any?>? = null
        val firstImport = thread {
            firstResult = runBlocking {
                application.importFile(
                    firstUri,
                    directory,
                    FileType.ANY,
                    proposedMimeType = "application/pdf",
                )
            }
        }
        assertTrue(paused.await(10, TimeUnit.SECONDS))
        // The second one runs meanwhile, whole
        val (secondAttachment, secondError) =
            runBlocking {
                application.importFile(
                    secondUri,
                    directory,
                    FileType.ANY,
                    proposedMimeType = "application/pdf",
                )
            }
        resume.countDown()
        firstImport.join(10_000)

        assertEquals(null, secondError)
        val (firstAttachment, firstError) = firstResult!!
        val secondFile = File(directory, secondAttachment!!.localName).readBytes()
        assertEquals(
            "second file: ${secondFile.count { it == 'A'.code.toByte() }} bytes of the first " +
                "file in it, ${secondFile.size} bytes; first import: $firstError",
            second.toList(),
            secondFile.toList(),
        )
        assertEquals("first import: $firstError", null, firstError)
        assertArrayEquals(first, File(directory, firstAttachment!!.localName).readBytes())
        // Nothing else left in the folder: each temporary file became its attachment
        assertEquals(
            setOf(firstAttachment.localName, secondAttachment.localName),
            directory.list()!!.toSet(),
        )
    }

    @Test
    fun `many files imported at the same time in the same folder are each kept whole`() {
        val contents = List(12) { index -> ByteArray(8 * 1024 + index * 4096) { index.toByte() } }
        val resolver = shadowOf(application.contentResolver)
        val uris = contents.mapIndexed { index, bytes ->
            Uri.parse("content://test/file$index.pdf").also {
                resolver.registerInputStream(it, ByteArrayInputStream(bytes))
            }
        }
        val start = CountDownLatch(1)
        val results = arrayOfNulls<FileAttachment>(contents.size)
        val errors = arrayOfNulls<Any>(contents.size)
        val threads = uris.mapIndexed { index, uri ->
            thread {
                start.await(10, TimeUnit.SECONDS)
                val (attachment, error) =
                    runBlocking {
                        application.importFile(
                            uri,
                            directory,
                            FileType.ANY,
                            proposedMimeType = "application/pdf",
                        )
                    }
                results[index] = attachment
                errors[index] = error
            }
        }
        start.countDown()
        threads.forEach { it.join(30_000) }

        contents.forEachIndexed { index, bytes ->
            assertEquals("import $index", null, errors[index])
            assertArrayEquals(
                "file $index",
                bytes,
                File(directory, results[index]!!.localName).readBytes(),
            )
        }
        assertEquals(results.map { it!!.localName }.toSet(), directory.list()!!.toSet())
    }

    @Test
    fun `an import that fails leaves no file in the folder`() {
        val resolver = shadowOf(application.contentResolver)
        // Not an image
        val notAnImage = Uri.parse("content://test/not-an-image.png")
        resolver.registerInputStream(notAnImage, ByteArrayInputStream(ByteArray(2048) { 7 }))
        // A stream that breaks in the middle of the copy (file of the cloud no longer reachable)
        val broken = Uri.parse("content://test/broken.pdf")
        resolver.registerInputStream(
            broken,
            object : InputStream() {
                private var read = 0

                override fun read(): Int {
                    if (read++ >= 10_000) throw IOException("connection lost")
                    return 1
                }
            },
        )

        val (image, imageError) =
            runBlocking { application.importFile(notAnImage, directory, FileType.IMAGE) }
        val (file, fileError) =
            runBlocking { application.importFile(broken, directory, FileType.ANY) }

        assertEquals(null, image)
        assertTrue(imageError != null)
        assertEquals(null, file)
        assertTrue(fileError != null)
        assertEquals(emptyList<String>(), directory.list()!!.toList())
    }
}

package com.klaver.notes.utils.backup

import android.app.Application
import android.content.Context
import android.print.PdfPrintListener
import android.print.printPdf
import androidx.documentfile.provider.DocumentFile
import androidx.test.core.app.ApplicationProvider
import com.klaver.notes.data.model.BaseNote
import com.klaver.notes.data.model.Folder
import com.klaver.notes.data.model.NoteViewMode
import com.klaver.notes.data.model.Type
import com.klaver.notes.presentation.viewmodel.preference.NotesPreferences
import com.klaver.notes.test.FakeAndroidKeyStore
import com.klaver.notes.utils.getExportedPath
import io.mockk.every
import io.mockk.mockkStatic
import io.mockk.unmockkAll
import java.io.File
import java.io.RandomAccessFile
import kotlin.random.Random
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * BUG-8-02: notes exported to PDF at once (several notes selected, Export, PDF, to a folder; or two
 * exports side by side) were all printed to the same file of the cache, "temp.pdf". The print is
 * asynchronous (WebView): every note is printed after the loop that starts them, each print writes
 * the file from its start without emptying it ("rw"), and each note gets what the file holds when
 * its print ends. A note got the PDF of another one, or the start of its own followed by the end of
 * a longer one (a broken PDF, whose readers show the pages of the other note).
 *
 * The print is replaced here by what it does with the file it is given ([printPdf] mocked): write
 * the PDF from the start of the file, without truncating it, then call the listener.
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [36])
class PdfExportTemporaryFileTest {

    private val application = ApplicationProvider.getApplicationContext<Application>()
    private lateinit var outputs: File

    /** The prints started: file to print to, listener. */
    private val prints = mutableListOf<Pair<DocumentFile, PdfPrintListener>>()

    @Before
    fun setUp() {
        FakeAndroidKeyStore.setup
        NotesPreferences.clearInstance()
        outputs = File(application.filesDir, "pdf-exports").apply { mkdirs() }
        mockkStatic("android.print.PdfExtensionsKt")
        every { any<Context>().printPdf(any(), any(), any()) } answers
            {
                prints += secondArg<DocumentFile>() to arg<PdfPrintListener>(3)
            }
    }

    @After
    fun tearDown() {
        unmockkAll()
        outputs.deleteRecursively()
        application.getExportedPath().deleteRecursively()
        NotesPreferences.clearInstance()
    }

    private fun note(title: String) =
        BaseNote(
            id = 0,
            type = Type.NOTE,
            folder = Folder.NOTES,
            color = BaseNote.COLOR_DEFAULT,
            title = title,
            pinned = false,
            timestamp = 0,
            modifiedTimestamp = 0,
            labels = listOf(),
            body = "Body of $title",
            spans = listOf(),
            items = listOf(),
            images = listOf(),
            files = listOf(),
            audios = listOf(),
            reminders = listOf(),
            viewMode = NoteViewMode.EDIT,
            isPinnedToStatus = false,
        )

    /** What a print does with its file: [pdf] written from its start, the file not truncated. */
    private fun DocumentFile.print(pdf: ByteArray) {
        RandomAccessFile(File(uri.path!!), "rw").use { it.write(pdf) }
    }

    private fun pdf(random: Random, size: Int) =
        "%PDF-1.4\n".toByteArray() + random.nextBytes(size) + "\n%%EOF\n".toByteArray()

    /** [count] notes exported at once, as [NotesFragmentViewModel.exportNotesToFolder] does. */
    private fun exportAtOnce(count: Int): List<File> {
        var finished = 0
        val files =
            List(count) { index ->
                File(outputs, "note$index.pdf").also { output ->
                    output.createNewFile()
                    exportPdfFile(
                        application,
                        note("Note $index"),
                        DocumentFile.fromFile(output),
                        pdfPrintListener =
                            object : PdfPrintListener {
                                override fun onSuccess(file: DocumentFile) {
                                    finished++
                                }

                                override fun onFailure(message: CharSequence?) {}
                            },
                    )
                }
            }
        assertEquals(count, prints.size)
        return files.also { assertEquals(0, finished) }
    }

    @Test
    fun `notes printed at the same time each get their own PDF`() {
        val random = Random(8_02)
        // The longest first: a shorter PDF written over it keeps its end
        val pdfs = listOf(pdf(random, 6000), pdf(random, 1500), pdf(random, 3000))
        val outputFiles = exportAtOnce(pdfs.size)

        // Every print writes its PDF, then each one ends
        prints.forEachIndexed { index, (file, _) -> file.print(pdfs[index]) }
        prints.forEach { (file, listener) -> listener.onSuccess(file) }

        pdfs.forEachIndexed { index, pdf ->
            assertArrayEquals("PDF of note $index", pdf, outputFiles[index].readBytes())
        }
        assertEquals(emptyList<String>(), application.getExportedPath().list()!!.toList())
    }

    @Test
    fun `notes printed one after the other each get their own PDF`() {
        val random = Random(8_021)
        val pdfs = listOf(pdf(random, 5000), pdf(random, 800), pdf(random, 2500), pdf(random, 10))
        val outputFiles = exportAtOnce(pdfs.size)

        prints.forEachIndexed { index, (file, listener) ->
            file.print(pdfs[index])
            listener.onSuccess(file)
        }

        pdfs.forEachIndexed { index, pdf ->
            assertArrayEquals("PDF of note $index", pdf, outputFiles[index].readBytes())
        }
        assertEquals(emptyList<String>(), application.getExportedPath().list()!!.toList())
    }

    @Test
    fun `a print that fails leaves no file, and the others are kept`() {
        val random = Random(8_022)
        val pdfs = listOf(pdf(random, 4000), pdf(random, 700))
        val outputFiles = exportAtOnce(pdfs.size)

        val (failing, failingListener) = prints[0]
        failing.print(pdfs[0].copyOf(1000))
        failingListener.onFailure("layout failed")
        val (file, listener) = prints[1]
        file.print(pdfs[1])
        listener.onSuccess(file)

        assertArrayEquals(pdfs[1], outputFiles[1].readBytes())
        assertEquals(emptyList<String>(), application.getExportedPath().list()!!.toList())
    }
}

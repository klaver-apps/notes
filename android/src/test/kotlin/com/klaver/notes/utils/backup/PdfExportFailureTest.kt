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
import com.klaver.notes.presentation.view.misc.Progress
import com.klaver.notes.presentation.viewmodel.preference.NotesPreferences
import com.klaver.notes.presentation.viewmodel.progress.ExportNotesProgress
import com.klaver.notes.test.FakeAndroidKeyStore
import com.klaver.notes.utils.getExportedPath
import io.mockk.every
import io.mockk.mockkStatic
import io.mockk.unmockkAll
import java.io.File
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Failures of an export to PDF (BUG-9-03, BUG-9-06).
 *
 * BUG-9-03: once the PDF is printed in the cache, [exportPdfFile] copies it to the file chosen, in
 * the listener of the print. The print is asynchronous: the WebView calls the listener later, on
 * the main thread, out of any coroutine and of its exception handler. An error while writing the
 * file chosen (folder or document deleted meanwhile, storage full or removed, document provider
 * that refuses) is thrown out of the listener: the app crashes instead of telling the export
 * failed.
 *
 * The print is replaced by what it does ([printPdf] mocked, as in [PdfExportTemporaryFileTest]):
 * write the PDF, then call the listener, here from the test as the main thread would.
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [36])
class PdfExportFailureTest {

    private val application = ApplicationProvider.getApplicationContext<Application>()
    private lateinit var outputs: File

    private val prints = mutableListOf<Pair<DocumentFile, PdfPrintListener>>()

    @Before
    fun setUp() {
        FakeAndroidKeyStore.setup
        NotesPreferences.clearInstance()
        outputs = File(application.filesDir, "pdf-exports-failure").apply { mkdirs() }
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

    private fun note() =
        BaseNote(
            id = 0,
            type = Type.NOTE,
            folder = Folder.NOTES,
            color = BaseNote.COLOR_DEFAULT,
            title = "Note",
            pinned = false,
            timestamp = 0,
            modifiedTimestamp = 0,
            labels = listOf(),
            body = "Body",
            spans = listOf(),
            items = listOf(),
            images = listOf(),
            files = listOf(),
            audios = listOf(),
            reminders = listOf(),
            viewMode = NoteViewMode.EDIT,
            isPinnedToStatus = false,
        )

    @Test
    fun `a file chosen that can't be written makes the export fail, without crash`() {
        // The folder chosen was deleted while the note was printed
        val output = File(File(outputs, "folder deleted"), "Note.pdf")
        val failures = mutableListOf<CharSequence?>()
        exportPdfFile(
            application,
            note(),
            DocumentFile.fromFile(output),
            pdfPrintListener =
                object : PdfPrintListener {
                    override fun onSuccess(file: DocumentFile) {}

                    override fun onFailure(message: CharSequence?) {
                        failures += message
                    }
                },
        )
        val (printed, listener) = prints.single()
        File(printed.uri.path!!).writeBytes("%PDF-1.4\n%%EOF\n".toByteArray())

        // The WebView ends the print: on the main thread, out of any exception handler
        val thrown = runCatching { listener.onSuccess(printed) }.exceptionOrNull()

        assertNull("thrown out of the listener of the print (crash): $thrown", thrown)
        assertEquals("failure told", 1, failures.size)
        assertEquals(emptyList<String>(), application.getExportedPath().list()!!.toList())
    }

    /**
     * BUG-9-06: notes exported to PDF at once (Export, PDF, to a folder) share one progress dialog,
     * not cancelable. [exportPdfFile] counts the prints that succeed only, and the listener of the
     * export (NotesFragmentViewModel.exportNotesToFolder, copied here) closes the dialog at the
     * last success, or at a failure. When a print fails before the others end, each later success
     * opens the dialog again, and the last success never comes (a failure is not counted): the
     * dialog stays, and the app can only be killed.
     */
    @Test
    fun `a print that fails before the others ends the progress of the export`() {
        val progress = MutableStateFlow<Progress?>(ExportNotesProgress(total = 3))
        val counter = AtomicInteger(0)
        val failed = AtomicInteger(0)
        val ends = mutableListOf<String>()
        // As NotesFragmentViewModel.exportNotesToFolder
        val listener =
            object : PdfPrintListener {
                override fun onSuccess(file: DocumentFile) {
                    ends += "success"
                    progress.value = ExportNotesProgress(inProgress = false)
                }

                override fun onFailure(message: CharSequence?) {
                    ends += "failure"
                    progress.value = ExportNotesProgress(inProgress = false)
                }
            }
        repeat(3) { index ->
            val output = File(outputs, "note$index.pdf").apply { createNewFile() }
            exportPdfFile(
                application,
                note(),
                DocumentFile.fromFile(output),
                progress,
                counter,
                3,
                listener,
                failed,
            )
        }
        // The first print fails, then the two others end
        prints[0].second.onFailure("write failed")
        for ((file, printListener) in prints.drop(1)) {
            File(file.uri.path!!).writeBytes("%PDF-1.4\n%%EOF\n".toByteArray())
            printListener.onSuccess(file)
        }

        assertEquals("dialog still shown: ${progress.value}", false, progress.value?.inProgress)
        // The export ends once, as failed: one note of three not exported
        assertEquals(listOf("failure"), ends)
        assertEquals(3 to 1, counter.get() to failed.get())
        assertEquals(emptyList<String>(), application.getExportedPath().list()!!.toList())
    }

    /**
     * BUG-9-08: exported to a folder, each note gets a new file, created before it is printed. A
     * print that fails left this file empty in the folder chosen, as if the note was exported.
     */
    @Test
    fun `a print that fails leaves no file in the folder`() {
        val folder = File(outputs, "folder").apply { mkdirs() }
        val failures = mutableListOf<CharSequence?>()
        exportPdfFileFolder(
            application,
            note(),
            DocumentFile.fromFile(folder),
            pdfPrintListener =
                object : PdfPrintListener {
                    override fun onSuccess(file: DocumentFile) {}

                    override fun onFailure(message: CharSequence?) {
                        failures += message
                    }
                },
        )
        assertEquals("file created for the note", 1, folder.list()!!.size)

        prints.single().second.onFailure("write failed")

        assertEquals(listOf<CharSequence?>("write failed"), failures)
        assertEquals("files left", emptyList<String>(), folder.list()!!.toList())
        assertEquals(emptyList<String>(), application.getExportedPath().list()!!.toList())
    }

    /**
     * BUG-9-06, the same when a note can't even be started (here its folder is missing): counted as
     * failed, the export of the others ends.
     */
    @Test
    fun `a note that can't be exported to the folder ends the progress of the export`() {
        val progress = MutableStateFlow<Progress?>(ExportNotesProgress(total = 2))
        val counter = AtomicInteger(0)
        val failed = AtomicInteger(0)
        val ends = mutableListOf<String>()
        val listener =
            object : PdfPrintListener {
                override fun onSuccess(file: DocumentFile) {
                    ends += "success"
                    progress.value = ExportNotesProgress(inProgress = false)
                }

                override fun onFailure(message: CharSequence?) {
                    ends += "failure"
                    progress.value = ExportNotesProgress(inProgress = false)
                }
            }
        val folder = File(outputs, "folder").apply { mkdirs() }
        exportPdfFileFolder(
            application,
            note(),
            DocumentFile.fromFile(folder),
            pdfPrintListener = listener,
            progress = progress,
            counter = counter,
            total = 2,
            failed = failed,
        )
        exportPdfFileFolder(
            application,
            note(),
            DocumentFile.fromFile(File(outputs, "missing folder")),
            pdfPrintListener = listener,
            progress = progress,
            counter = counter,
            total = 2,
            failed = failed,
        )
        assertEquals(1, prints.size)
        val (file, printListener) = prints.single()
        File(file.uri.path!!).writeBytes("%PDF-1.4\n%%EOF\n".toByteArray())
        printListener.onSuccess(file)

        assertEquals("dialog still shown: ${progress.value}", false, progress.value?.inProgress)
        assertEquals(listOf("failure"), ends)
        assertEquals(listOf("Note.pdf"), folder.list()!!.toList())
    }
}

package com.klaver.notes.utils.backup

import android.app.Application
import android.content.Context
import android.print.PdfPrintListener
import android.print.printPdf
import androidx.documentfile.provider.DocumentFile
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.klaver.notes.data.ShadowContextImplMedia
import com.klaver.notes.data.model.BaseNote
import com.klaver.notes.data.model.Folder
import com.klaver.notes.data.model.NoteViewMode
import com.klaver.notes.data.model.Type
import com.klaver.notes.presentation.viewmodel.ExportMimeType
import com.klaver.notes.presentation.viewmodel.preference.DocumentExportQuality
import com.klaver.notes.presentation.viewmodel.preference.NotesPreferences
import com.klaver.notes.shared.model.NoteFile
import com.klaver.notes.shared.model.NotePage
import com.klaver.notes.shared.model.PageTextRef
import com.klaver.notes.test.FakeAndroidKeyStore
import com.klaver.notes.utils.getCurrentFilesDirectory
import com.klaver.notes.utils.getCurrentImagesDirectory
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import io.mockk.every
import io.mockk.mockkStatic
import io.mockk.unmockkAll
import io.mockk.verify
import java.io.File
import java.nio.file.Files
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.runBlocking
import org.assertj.core.api.Assertions.assertThat
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

/**
 * The PDF of a document in the exports of notes (sous-étape 15, D29): beside its file in the folder
 * chosen, made of its pages in the quality of the export by default, under the same name; and the
 * export "PDF" of a document is its PDF, never its text printed.
 */
@RunWith(AndroidJUnit4::class)
@Config(manifest = Config.NONE, sdk = [36], shadows = [ShadowContextImplMedia::class])
class DocumentPdfExportTest {

    private val application = ApplicationProvider.getApplicationContext<Application>()
    private val fixtures = File("../scan-core/src/pdfboxTest/assets/documentpdf")
    private lateinit var folder: File

    @Before
    fun setUp() {
        FakeAndroidKeyStore.setup
        NotesPreferences.clearInstance()
        // No OpenCV under Robolectric: the high quality takes the pages as they are, without it
        NotesPreferences.getInstance(application)
            .documentExportQuality
            .save(DocumentExportQuality.HIGH)
        folder = Files.createTempDirectory("notes-export-").toFile()
        mockkStatic("android.print.PdfExtensionsKt")
        every { any<Context>().printPdf(any(), any(), any()) } answers {}
    }

    @After
    fun tearDown() {
        unmockkAll()
        folder.deleteRecursively()
        listOf(application.getCurrentImagesDirectory(), application.getCurrentFilesDirectory())
            .forEach { it.listFiles()?.forEach(File::delete) }
        NotesPreferences.clearInstance()
    }

    private fun note(type: Type, pages: List<NotePage> = emptyList()) =
        BaseNote(
            id = 0,
            type = type,
            folder = Folder.NOTES,
            color = BaseNote.COLOR_DEFAULT,
            title = "Bail",
            pinned = false,
            timestamp = 0,
            modifiedTimestamp = 0,
            labels = listOf(),
            body = "Signé le 3 octobre",
            spans = listOf(),
            items = listOf(),
            images = listOf(),
            files = listOf(),
            audios = listOf(),
            reminders = listOf(),
            viewMode = NoteViewMode.EDIT,
            isPinnedToStatus = false,
            pages = pages,
        )

    private fun document(): BaseNote {
        File(fixtures, "page-color.jpg")
            .copyTo(File(application.getCurrentImagesDirectory(), "page.jpg"), true)
        File(fixtures, "text-color.json")
            .copyTo(File(application.getCurrentFilesDirectory(), "page.json"), true)
        return note(
            Type.DOCUMENT,
            listOf(
                NotePage(
                    id = "page".padEnd(32, '0'),
                    original = NoteFile("photo.jpg"),
                    processed = "page.jpg",
                    text = PageTextRef("page.json", "page.jpg"),
                )
            ),
        )
    }

    private fun exportMarkdown(note: BaseNote, failures: AtomicInteger = AtomicInteger()) =
        runBlocking {
            exportPlainTextFileFolder(
                application,
                note,
                ExportMimeType.MD,
                DocumentFile.fromFile(folder),
                counter = AtomicInteger(),
                total = 1,
                pdfFailures = failures,
            )
        }

    private fun pdfText(file: File): String {
        PDFBoxResourceLoader.init(application)
        return PDDocument.load(file).use { pdf ->
            assertThat(pdf.numberOfPages).isEqualTo(1)
            // No properties (P8 of 21c): not even the title
            assertThat(pdf.documentInformation.title).isNull()
            PDFTextStripper().getText(pdf)
        }
    }

    @Test
    fun theMarkdownOfADocumentHasItsPdfBesideIt() {
        exportMarkdown(document())

        assertThat(folder.list()!!.toList()).containsExactlyInAnyOrder("Bail.md", "Bail.pdf")
        assertThat(File(folder, "Bail.md").readText()).startsWith("Signé le 3 octobre")
        // The PDF of its pages, its text read by the OCR in it (D11)
        assertThat(pdfText(File(folder, "Bail.pdf"))).contains("Zanzibar")
    }

    @Test
    fun aSecondExportTakesANameFreeForBothFiles() {
        File(folder, "Bail.pdf").writeText("a PDF there before")
        exportMarkdown(document())

        assertThat(folder.list()!!.toList())
            .containsExactlyInAnyOrder("Bail.pdf", "Bail (1).md", "Bail (1).pdf")
        assertThat(File(folder, "Bail.pdf").readText()).isEqualTo("a PDF there before")
    }

    /**
     * A6 of 21b: a document without title is "Document" in the exports of the list, as on its
     * screen.
     */
    @Test
    fun aDocumentWithoutTitleIsNamedDocument() {
        exportMarkdown(document().copy(title = ""))

        assertThat(folder.list()!!.toList())
            .containsExactlyInAnyOrder("Document.md", "Document.pdf")
    }

    @Test
    fun theExportPdfOfADocumentWithoutTitleIsNamedDocument() {
        val ended = ArrayList<CharSequence?>()
        exportPdfFileFolder(
            application,
            document().copy(title = ""),
            DocumentFile.fromFile(folder),
            pdfPrintListener =
                object : PdfPrintListener {
                    override fun onSuccess(file: DocumentFile) {
                        ended += null
                    }

                    override fun onFailure(message: CharSequence?) {
                        ended += (message ?: "failed")
                    }
                },
        )
        waitFor { ended.isNotEmpty() }

        assertThat(ended).containsExactly(null)
        assertThat(folder.list()!!.toList()).containsExactly("Document.pdf")
    }

    @Test
    fun aNoteHasNoPdfBesideIt() {
        exportMarkdown(note(Type.NOTE))
        assertThat(folder.list()!!.toList()).containsExactly("Bail.md")
    }

    @Test
    fun aPdfThatCantBeMadeIsLeftOutAndTold() {
        val missing =
            note(
                Type.DOCUMENT,
                listOf(NotePage(id = "gone".padEnd(32, '0'), original = NoteFile("x.jpg"))),
            )
        val failures = AtomicInteger()
        exportMarkdown(missing, failures)

        assertThat(folder.list()!!.toList()).containsExactly("Bail.md")
        assertThat(failures.get()).isEqualTo(1)
    }

    @Test
    fun theExportPdfOfADocumentIsItsPdfNotItsTextPrinted() {
        val output = File(folder, "Bail.pdf")
        val ended = ArrayList<CharSequence?>()
        exportPdfFile(
            application,
            document(),
            DocumentFile.fromFile(output),
            pdfPrintListener =
                object : PdfPrintListener {
                    override fun onSuccess(file: DocumentFile) {
                        ended += null
                    }

                    override fun onFailure(message: CharSequence?) {
                        ended += (message ?: "failed")
                    }
                },
        )
        waitFor { ended.isNotEmpty() }

        assertThat(ended).containsExactly(null)
        assertThat(pdfText(output)).contains("Zanzibar")
        verify(exactly = 0) { any<Context>().printPdf(any(), any(), any()) }
    }

    @Test
    fun theExportPdfOfADocumentNotOnThePhoneFailsAndLeavesNothing() {
        val output = File(folder, "Bail.pdf")
        val ended = ArrayList<CharSequence?>()
        val missing =
            note(
                Type.DOCUMENT,
                listOf(NotePage(id = "gone".padEnd(32, '0'), original = NoteFile("x.jpg"))),
            )
        exportPdfFileFolder(
            application,
            missing,
            DocumentFile.fromFile(folder),
            pdfPrintListener =
                object : PdfPrintListener {
                    override fun onSuccess(file: DocumentFile) {
                        ended += null
                    }

                    override fun onFailure(message: CharSequence?) {
                        ended += (message ?: "failed")
                    }
                },
        )
        waitFor { ended.isNotEmpty() }

        assertThat(ended.single()).isNotNull()
        assertThat(output).doesNotExist()
        assertThat(folder.list()!!.toList()).isEmpty()
    }

    /** The PDF of a document is made on another thread, then ends on the main one. */
    private fun waitFor(done: () -> Boolean) {
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(20)
        while (!done() && System.nanoTime() < deadline) {
            ShadowLooper.idleMainLooper(50, TimeUnit.MILLISECONDS)
            Thread.sleep(20)
        }
    }
}

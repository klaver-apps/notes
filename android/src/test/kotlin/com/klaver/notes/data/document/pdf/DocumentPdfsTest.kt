package com.klaver.notes.data.document.pdf

import android.content.ContextWrapper
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.klaver.notes.data.ShadowContextImplMedia
import com.klaver.notes.documentpdf.MissingPageFilesException
import com.klaver.notes.scancore.ScanQuality
import com.klaver.notes.scancore.pdf.PdfImages
import com.klaver.notes.shared.model.NoteFile
import com.klaver.notes.shared.model.NotePage
import com.klaver.notes.shared.model.NotePageKind
import com.klaver.notes.shared.model.PageTextRef
import com.klaver.notes.shared.sync.AttachmentKind
import com.klaver.notes.test.context
import com.klaver.notes.utils.getCurrentFilesDirectory
import com.klaver.notes.utils.getCurrentImagesDirectory
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import java.io.ByteArrayOutputStream
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.assertj.core.api.Assertions.assertThat
import org.junit.After
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * The PDF of a document on the phone (sous-étape 14): the files of its pages read in the
 * attachments of the app, the scratch folder of the cache emptied, stopped with its coroutine. What
 * the PDF holds is tested by `DocumentPdfWriterTest`, the same on both apps.
 */
@RunWith(AndroidJUnit4::class)
@Config(manifest = Config.NONE, sdk = [36], shadows = [ShadowContextImplMedia::class])
class DocumentPdfsTest {

    private val app: ContextWrapper
        get() = context

    private val fixtures = File("../scan-core/src/pdfboxTest/assets/documentpdf")

    // No OpenCV under Robolectric: the high quality takes the pages as they are, without it
    private val pdfs
        get() = DocumentPdfs(app, PdfImages { throw AssertionError("No OpenCV here") })

    private val scratch
        get() = File(app.cacheDir, "pdf-scratch")

    private fun document(): List<NotePage> {
        File(fixtures, "page-color.jpg")
            .copyTo(File(app.getCurrentImagesDirectory(), "page.jpg"), true)
        File(fixtures, "text-color.json")
            .copyTo(File(app.getCurrentFilesDirectory(), "page.json"), true)
        File(fixtures, "contract.pdf")
            .copyTo(File(app.getCurrentFilesDirectory(), "contract.pdf"), true)
        return listOf(
            NotePage(
                id = "page".padEnd(32, '0'),
                original = NoteFile("photo.jpg"),
                processed = "page.jpg",
                text = PageTextRef("page.json", "page.jpg"),
            ),
            NotePage(
                id = "pdf".padEnd(32, '0'),
                kind = NotePageKind.PDF,
                original = NoteFile("contract.pdf", "contrat.pdf", "application/pdf"),
                pageCount = 2,
            ),
        )
    }

    @After
    fun tearDown() {
        listOf(app.getCurrentImagesDirectory(), app.getCurrentFilesDirectory()).forEach {
            it.listFiles()?.forEach(File::delete)
        }
    }

    @Test
    fun thePdfIsMadeOfTheAttachmentsOfTheApp(): Unit = runBlocking {
        val pages = ArrayList<Int>()
        val output = ByteArrayOutputStream()
        pdfs.write(document(), "Bail", ScanQuality.HIGH, output) { pages += it }

        assertThat(pages).containsExactly(1, 3)
        PDDocument.load(output.toByteArray()).use { pdf ->
            assertThat(pdf.numberOfPages).isEqualTo(3)
            // No properties (P8 of 21c): not even the title
            assertThat(pdf.documentInformation.title).isNull()
            val text = PDFTextStripper().getText(pdf)
            assertThat(text).contains("Zanzibar", "Ornithorynque")
        }
        assertThat(scratch.listFiles().orEmpty()).isEmpty()
    }

    @Test
    fun aFileNotOnThePhoneYetIsToldBeforeAnythingIsWritten(): Unit = runBlocking {
        val pages =
            document() + NotePage(id = "gone".padEnd(32, '0'), original = NoteFile("gone.jpg"))
        val output = ByteArrayOutputStream()
        try {
            pdfs.write(pages, "", ScanQuality.HIGH, output)
            fail("A file is missing")
        } catch (e: MissingPageFilesException) {
            assertThat(e.files).containsExactly(AttachmentKind.IMAGE to "gone.jpg")
        }
        assertThat(output.size()).isEqualTo(0)
        // Not a name of a file of the attachments: never looked for elsewhere
        val outside =
            NotePage(id = "out".padEnd(32, '0'), original = NoteFile("../databases/x.jpg"))
        try {
            pdfs.write(listOf(outside), "", ScanQuality.HIGH, output)
            fail("Not a name of an attachment")
        } catch (e: MissingPageFilesException) {
            assertThat(e.files).containsExactly(AttachmentKind.IMAGE to "../databases/x.jpg")
        }
    }

    @Test
    fun aCancelledExportStopsBetweenTwoPagesAndLeavesNothing(): Unit = runBlocking {
        val output = ByteArrayOutputStream()
        val job = Job()
        try {
            withContext(job) {
                pdfs.write(document(), "", ScanQuality.HIGH, output) { job.cancel() }
            }
            fail("Cancelled")
        } catch (_: CancellationException) {}
        assertThat(output.size()).isEqualTo(0)
        assertThat(scratch.listFiles().orEmpty()).isEmpty()
    }
}

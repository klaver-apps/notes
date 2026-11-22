package com.klaver.notes.data.document.export

import android.content.ContextWrapper
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.klaver.notes.data.ShadowContextImplMedia
import com.klaver.notes.data.document.imports.PdfPageRenderer
import com.klaver.notes.data.document.pdf.DocumentPdfs
import com.klaver.notes.documentpdf.MissingPageFilesException
import com.klaver.notes.scancore.ScanQuality
import com.klaver.notes.scancore.pdf.PdfImages
import com.klaver.notes.shared.model.NoteFile
import com.klaver.notes.shared.model.NotePage
import com.klaver.notes.shared.model.NotePageKind
import com.klaver.notes.shared.model.PageTextRef
import com.klaver.notes.shared.sync.AttachmentKind
import com.klaver.notes.test.context
import com.klaver.notes.utils.TemporaryFiles
import com.klaver.notes.utils.deleteOrphanTemporaryFiles
import com.klaver.notes.utils.getCurrentFilesDirectory
import com.klaver.notes.utils.getCurrentImagesDirectory
import com.tom_roush.pdfbox.pdmodel.PDDocument
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.runBlocking
import org.assertj.core.api.Assertions.assertThat
import org.junit.After
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * The exports of a document on the phone (sous-étape 15, D8): the JPEG of its pages at the quality
 * chosen, the files shared or opened in the cache under the name of the export and deleted after,
 * the intents given to the other apps, the size measured.
 */
@RunWith(AndroidJUnit4::class)
@Config(manifest = Config.NONE, sdk = [36], shadows = [ShadowContextImplMedia::class])
class DocumentExportsTest {

    private val app: ContextWrapper
        get() = context

    private val fixtures = File("../scan-core/src/pdfboxTest/assets/documentpdf")

    /** The sides the pages of the PDF were drawn with, by the fake renderer. */
    private val drawn = ArrayList<Int>()

    private val renderer = PdfPageRenderer { _, _, maxSide ->
        drawn += maxSide
        Bitmap.createBitmap(maxSide * 210 / 297, maxSide, Bitmap.Config.ARGB_8888).apply {
            eraseColor(android.graphics.Color.WHITE)
        }
    }

    /** No OpenCV under Robolectric: the high quality takes the pages as they are, without it. */
    private val images = PdfImages { throw IllegalStateException("No OpenCV here") }

    private val exports
        get() =
            DocumentExports(app, DocumentPdfs(app, images), AndroidPageJpegs(app, renderer, images))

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
        DocumentExports.sharedFolder(app).deleteRecursively()
    }

    @Test
    fun thePagesAreJpegImagesAtTheQualityChosen(): Unit = runBlocking {
        val jpegs = ArrayList<Pair<Int, ByteArray>>()
        exports.writeJpegs(document(), ScanQuality.HIGH) { number, jpeg -> jpegs += number to jpeg }

        assertThat(jpegs.map { it.first }).containsExactly(1, 2, 3)
        // A scanned page in high quality: the page kept, byte for byte
        assertThat(jpegs[0].second).isEqualTo(File(fixtures, "page-color.jpg").readBytes())
        // The pages of the imported PDF drawn at the pixels of the quality, a JPEG each
        assertThat(drawn).containsExactly(2378, 2378)
        jpegs.drop(1).forEach { (_, jpeg) ->
            assertThat(jpeg.take(3)).containsExactly(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte())
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size, bounds)
            assertThat(bounds.outHeight).isEqualTo(2378)
        }

        drawn.clear()
        val pdfOnly = document().drop(1)
        exports.writeJpegs(pdfOnly, ScanQuality.LOW) { _, _ -> }
        exports.writeJpegs(pdfOnly, ScanQuality.BALANCED) { _, _ -> }
        assertThat(drawn).containsExactly(1189, 1189, 1681, 1681)
        // A scanned page in a lower quality is made again by OpenCV, never kept as it is
        try {
            exports.writeJpegs(document().take(1), ScanQuality.LOW) { _, _ ->
                fail("Not the page kept")
            }
            fail("OpenCV is needed")
        } catch (e: IllegalStateException) {
            assertThat(e).hasMessage("No OpenCV here")
        }
    }

    @Test
    fun aPageNotOnThePhoneYetIsToldBeforeAnyImage(): Unit = runBlocking {
        val pages = document() + NotePage(id = "gone".padEnd(32, '0'), original = NoteFile("x.jpg"))
        try {
            exports.writeJpegs(pages, ScanQuality.HIGH) { _, _ -> fail("Nothing written") }
            fail("A file is missing")
        } catch (e: MissingPageFilesException) {
            assertThat(e.files).containsExactly(AttachmentKind.IMAGE to "x.jpg")
        }
    }

    @Test
    fun theSizeIsWhatTheExportWrites(): Unit = runBlocking {
        val pages = document()
        val pdf = File(app.cacheDir, "size.pdf")
        pdf.outputStream().use { exports.writePdf(pages, "Bail", ScanQuality.HIGH, it) }
        assertThat(exports.size(pages, "Bail", DocumentExportFormat.PDF, ScanQuality.HIGH))
            .isEqualTo(pdf.length())
        var jpegs = 0L
        exports.writeJpegs(pages, ScanQuality.HIGH) { _, jpeg -> jpegs += jpeg.size }
        assertThat(exports.size(pages, "Bail", DocumentExportFormat.JPEG, ScanQuality.HIGH))
            .isEqualTo(jpegs)
        pdf.delete()
    }

    @Test
    fun theFilesSharedAreInTheCacheUnderTheNameOfTheExportThenDeleted(): Unit = runBlocking {
        val pages = document()
        val pdf =
            exports.sharedFiles(
                pages,
                "Bail: 2026/11",
                "Bail",
                DocumentExportFormat.PDF,
                ScanQuality.HIGH,
            )
        assertThat(pdf.map { it.name }).containsExactly("Bail_ 2026_11.pdf")
        assertThat(pdf.single().parentFile!!.parentFile)
            .isEqualTo(DocumentExports.sharedFolder(app))
        PDDocument.load(pdf.single()).use { assertThat(it.numberOfPages).isEqualTo(3) }
        // Served by the FileProvider of the app, in the folder of the exports
        val uri = app.sharedUris(pdf).single()
        assertThat(uri.scheme).isEqualTo("content")
        assertThat(uri.authority).isEqualTo("${app.packageName}.provider")
        assertThat(uri.path).startsWith("/exported/documents/").endsWith("/Bail_ 2026_11.pdf")

        val jpegs =
            exports.sharedFiles(pages, "Bail", "Bail", DocumentExportFormat.JPEG, ScanQuality.HIGH)
        assertThat(jpegs.map { it.name })
            .containsExactly("Bail - 01.jpg", "Bail - 02.jpg", "Bail - 03.jpg")

        exports.deleteShared()
        assertThat(pdf + jpegs).noneMatch(File::exists)
        assertThat(DocumentExports.sharedFolder(app)).doesNotExist()
    }

    @Test
    fun anExportThatFailsLeavesNoFileToShare(): Unit = runBlocking {
        val pages = document() + NotePage(id = "gone".padEnd(32, '0'), original = NoteFile("x.jpg"))
        try {
            exports.sharedFiles(pages, "Bail", "Bail", DocumentExportFormat.JPEG, ScanQuality.HIGH)
            fail("A file is missing")
        } catch (_: MissingPageFilesException) {}
        assertThat(DocumentExports.sharedFolder(app).listFiles().orEmpty()).isEmpty()
    }

    @Test
    fun theFilesSharedLeftByTheAppStoppedAreDeletedAtTheNextStart(): Unit = runBlocking {
        val left =
            exports
                .sharedFiles(document(), "Bail", "Bail", DocumentExportFormat.PDF, ScanQuality.HIGH)
                .single()
        val scratch = File(app.cacheDir, "pdf-scratch/left").apply { mkdirs() }
        app.deleteOrphanTemporaryFiles(startedBefore = System.currentTimeMillis() + 1_000)
        assertThat(left).doesNotExist()
        assertThat(scratch).doesNotExist()

        // Those of this process (written after it started) are kept
        val kept =
            exports
                .sharedFiles(document(), "Bail", "Bail", DocumentExportFormat.PDF, ScanQuality.HIGH)
                .single()
        app.deleteOrphanTemporaryFiles(startedBefore = TemporaryFiles.processStartTime())
        assertThat(kept).exists()
    }

    @Test
    fun theJpegOfSeveralPagesAreSavedInTheFolderChosen(): Unit = runBlocking {
        val folder = Files.createTempDirectory("notes-export-").toFile()
        File(folder, "Bail - 01.jpg").writeText("there before")
        val saved =
            exports.saveJpegs(document(), "Bail", ScanQuality.HIGH, DocumentFile.fromFile(folder))
        assertThat(saved).isEqualTo(3)
        // Never over a file already there
        assertThat(File(folder, "Bail - 01.jpg").readText()).isEqualTo("there before")
        assertThat(folder.list()!!.toList()).hasSize(4).contains("Bail - 02.jpg", "Bail - 03.jpg")
        folder.deleteRecursively()
    }

    @Test
    fun theIntentsGiveTheFilesToReadOnly() {
        val one = Uri.parse("content://com.klaver.notes.provider/exported/documents/a/Bail.pdf")
        val two = Uri.parse("content://com.klaver.notes.provider/exported/documents/a/Bail 2.jpg")

        val share = app.documentShareIntent(listOf(one), DocumentExportFormat.PDF, "Bail")
        assertThat(share.action).isEqualTo(Intent.ACTION_CHOOSER)
        val send = share.target()
        assertThat(send.action).isEqualTo(Intent.ACTION_SEND)
        assertThat(send.type).isEqualTo("application/pdf")
        assertThat(send.stream()).isEqualTo(one)
        assertThat(send.getStringExtra(Intent.EXTRA_SUBJECT)).isEqualTo("Bail")
        assertThat(send.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION).isNotZero()
        assertThat(send.flags and Intent.FLAG_GRANT_WRITE_URI_PERMISSION).isZero()
        assertThat(send.clipData!!.getItemAt(0).uri).isEqualTo(one)

        val several =
            app.documentShareIntent(listOf(one, two), DocumentExportFormat.JPEG, "Bail").target()
        assertThat(several.action).isEqualTo(Intent.ACTION_SEND_MULTIPLE)
        assertThat(several.type).isEqualTo("image/jpeg")
        @Suppress("DEPRECATION")
        assertThat(several.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM))
            .containsExactly(one, two)
        assertThat(several.clipData!!.itemCount).isEqualTo(2)

        val view = app.documentViewIntent(one, DocumentExportFormat.PDF)
        assertThat(view.action).isEqualTo(Intent.ACTION_CHOOSER)
        val open = view.target()
        assertThat(open.action).isEqualTo(Intent.ACTION_VIEW)
        assertThat(open.data).isEqualTo(one)
        assertThat(open.type).isEqualTo("application/pdf")
        assertThat(open.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION).isNotZero()
        assertThat(open.flags and Intent.FLAG_GRANT_WRITE_URI_PERMISSION).isZero()
    }

    @Test
    fun theNamesOfTheFiles() {
        assertThat(DocumentExports.fileName("  Bail / 2026 : *?  ")).isEqualTo("Bail _ 2026 _ __")
        assertThat(DocumentExports.fileName("   ")).isEqualTo("Document")
        assertThat(DocumentExports.fileName("...")).isEqualTo("Document")
        assertThat(DocumentExports.jpegNames("Bail", 3))
            .containsExactly("Bail - 01.jpg", "Bail - 02.jpg", "Bail - 03.jpg")
        assertThat(DocumentExports.jpegNames("Bail", 120).last()).isEqualTo("Bail - 120.jpg")
    }

    @Suppress("DEPRECATION")
    private fun Intent.target(): Intent = getParcelableExtra(Intent.EXTRA_INTENT)!!

    @Suppress("DEPRECATION")
    private fun Intent.stream(): Uri? = getParcelableExtra(Intent.EXTRA_STREAM)
}

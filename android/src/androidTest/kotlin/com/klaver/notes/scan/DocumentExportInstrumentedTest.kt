package com.klaver.notes.scan

import android.graphics.BitmapFactory
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.klaver.notes.data.document.export.AndroidPageJpegs
import com.klaver.notes.data.document.export.DocumentExports
import com.klaver.notes.data.document.export.sharedUris
import com.klaver.notes.data.document.imports.AndroidPdfPageRenderer
import com.klaver.notes.data.document.scan.ScanNatives
import com.klaver.notes.documentpdf.DocumentPdfFiles
import com.klaver.notes.documentpdf.DocumentPdfInfo
import com.klaver.notes.documentpdf.DocumentPdfWriter
import com.klaver.notes.scancore.ScanQuality
import com.klaver.notes.scancore.pdf.PdfImages
import com.klaver.notes.shared.model.NoteFile
import com.klaver.notes.shared.model.NotePage
import com.klaver.notes.shared.model.NotePageKind
import com.klaver.notes.shared.model.PageColorMode
import com.klaver.notes.shared.model.PagePoint
import com.klaver.notes.shared.model.PageQuad
import com.klaver.notes.shared.model.PageSettings
import com.klaver.notes.shared.model.PageTextFile
import com.klaver.notes.shared.sync.AttachmentKind
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import kotlinx.coroutines.runBlocking
import org.fairscan.imageprocessing.ColorMode
import org.fairscan.imageprocessing.encodeJpeg
import org.fairscan.imageprocessing.encodePng
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.Point
import org.opencv.core.Scalar
import org.opencv.imgproc.Imgproc

/**
 * The exports of a document on the phone (sous-étape 15): the JPEG of the pages in each quality by
 * OpenCV Android and the `PdfRenderer` of the system (what the JVM tests can't run), the weight of
 * a page in each quality (told by the dialog of the settings, `DocumentExportQuality`), and a file
 * to share read back through the FileProvider of the app. Everything in the cache of the test, or
 * in the folder of the shares emptied after: nothing of the notes is touched.
 */
@RunWith(AndroidJUnit4::class)
class DocumentExportInstrumentedTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val folder = File(context.cacheDir, "export-test")

    @Before
    fun setUp() {
        PDFBoxResourceLoader.init(context)
        ScanNatives.load()
        folder.mkdirs()
    }

    @After
    fun tearDown() {
        folder.deleteRecursively()
        DocumentExports.sharedFolder(context).deleteRecursively()
    }

    private val quad =
        PageQuad(PagePoint(0.1, 0.1), PagePoint(0.9, 0.1), PagePoint(0.9, 0.9), PagePoint(0.1, 0.9))

    /** A page of a letter as the scan keeps it: paper a little grey and uneven, lines of text. */
    private fun letter(width: Int, height: Int, grey: Boolean): Mat {
        val page = Mat(height, width, if (grey) CvType.CV_8UC1 else CvType.CV_8UC3)
        page.setTo(if (grey) Scalar(255.0) else Scalar(238.0, 242.0, 245.0))
        val noise = Mat(height, width, page.type())
        Core.randn(noise, 0.0, 4.0)
        Core.add(page, noise, page)
        val ink = if (grey) Scalar(0.0) else Scalar(60.0, 45.0, 40.0)
        var y = height * 0.08
        var line = 0
        while (y < height * 0.92) {
            val words = if (line % 7 == 6) 5 else 11
            Imgproc.putText(
                page,
                List(words) { "Quittance" }.joinToString(" "),
                Point(width * 0.08, y),
                Imgproc.FONT_HERSHEY_SIMPLEX,
                width / 1500.0,
                ink,
                (width / 700).coerceAtLeast(1),
            )
            y += height / 42.0
            line++
        }
        return page
    }

    private fun importedPdf(file: File) {
        PDDocument().use { pdf ->
            repeat(2) { index ->
                val page = PDPage(PDRectangle.A4)
                pdf.addPage(page)
                PDPageContentStream(pdf, page).use { stream ->
                    stream.beginText()
                    stream.setFont(PDType1Font.HELVETICA, 12f)
                    stream.newLineAtOffset(72f, 760f)
                    stream.showText("Contrat, page ${index + 1}")
                    stream.endText()
                }
            }
            pdf.save(file)
        }
    }

    private fun pages(): List<NotePage> {
        File(folder, "colour.jpg").writeBytes(encodeJpeg(letter(1700, 2350, grey = false), 80))
        File(folder, "bw.png").writeBytes(encodePng(letter(2400, 3400, grey = true)))
        importedPdf(File(folder, "contract.pdf"))
        return listOf(
            NotePage(
                id = "colour".padEnd(32, '0'),
                original = NoteFile("original.jpg"),
                processed = "colour.jpg",
                settings = PageSettings(quad = quad, autoColorMode = PageColorMode.COLOR),
            ),
            NotePage(
                id = "bw".padEnd(32, '0'),
                original = NoteFile("original-bw.jpg"),
                processed = "bw.png",
                settings = PageSettings(quad = quad, colorMode = PageColorMode.BLACK_AND_WHITE),
            ),
            NotePage(
                id = "pdf".padEnd(32, '0'),
                kind = NotePageKind.PDF,
                original = NoteFile("contract.pdf", "contrat.pdf", "application/pdf"),
                pageCount = 2,
            ),
        )
    }

    private val images = PdfImages { ScanNatives.load() }

    private val jpegs =
        AndroidPageJpegs(AndroidPdfPageRenderer, images) { _, name ->
            File(folder, name).takeIf { it.isFile }
        }

    private val files =
        object : DocumentPdfFiles {
            override fun exists(kind: AttachmentKind, name: String) = File(folder, name).isFile

            override fun open(kind: AttachmentKind, name: String): InputStream =
                File(folder, name).inputStream()

            override fun text(name: String): PageTextFile? = null
        }

    @Test
    fun thePagesAreJpegImagesInEachQuality(): Unit = runBlocking {
        val pages = pages()
        val totals =
            ScanQuality.entries.associateWith { quality ->
                val start = System.nanoTime()
                val written = ArrayList<ByteArray>()
                jpegs.write(pages, quality) { number, jpeg ->
                    assertEquals(written.size + 1, number)
                    written += jpeg
                }
                assertEquals(4, written.size)
                written.forEachIndexed { index, jpeg ->
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size, bounds)
                    assertEquals("image/jpeg", bounds.outMimeType)
                    val pixels = bounds.outWidth.toLong() * bounds.outHeight
                    // A page in black and white in grey: the pixels of a page in colour
                    assertTrue(
                        "page ${index + 1}: $pixels",
                        pixels <= quality.maxPixels(ColorMode.COLOR),
                    )
                    assertTrue(bounds.outHeight > bounds.outWidth)
                }
                Log.i(
                    "DocumentExportTest",
                    "JPEG $quality: ${written.map { it.size }} bytes in " +
                        "${(System.nanoTime() - start) / 1_000_000} ms",
                )
                written.sumOf { it.size }
            }
        assertTrue(totals.getValue(ScanQuality.LOW) < totals.getValue(ScanQuality.BALANCED))
        assertTrue(totals.getValue(ScanQuality.BALANCED) < totals.getValue(ScanQuality.HIGH))
    }

    /** The weight of a scanned page in a PDF of each quality, for the dialog of the settings. */
    @Test
    fun theWeightOfAPageInEachQuality() {
        val pages = pages().take(2)
        val writer = DocumentPdfWriter(images, File(folder, "scratch"))
        val sizes =
            ScanQuality.entries.associateWith { quality ->
                pages.map { page ->
                    ByteArrayOutputStream()
                        .also {
                            writer.write(listOf(page), files, quality, it, DocumentPdfInfo("Essai"))
                        }
                        .size()
                }
            }
        sizes.forEach { (quality, bytes) ->
            Log.i("DocumentExportTest", "PDF $quality, colour and B&W pages: $bytes bytes")
        }
        assertTrue(sizes.getValue(ScanQuality.LOW)[0] < sizes.getValue(ScanQuality.HIGH)[0])
    }

    @Test
    fun aFileSharedIsReadThroughTheFileProviderOfTheApp() {
        val shared =
            File(DocumentExports.sharedFolder(context), "essai/Bail.pdf").apply {
                parentFile!!.mkdirs()
                writeBytes("%PDF-1.7 essai".toByteArray())
            }
        val uri = context.sharedUris(listOf(shared)).single()
        assertEquals("content", uri.scheme)
        assertEquals("application/pdf", context.contentResolver.getType(uri))
        val read = context.contentResolver.openInputStream(uri)!!.use { it.readBytes() }
        assertArrayEquals(shared.readBytes(), read)
    }
}

package com.klaver.notes.scan

import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.klaver.notes.data.document.scan.ScanNatives
import com.klaver.notes.documentpdf.DocumentPdfFiles
import com.klaver.notes.documentpdf.DocumentPdfInfo
import com.klaver.notes.documentpdf.DocumentPdfWriter
import com.klaver.notes.scancore.ScanQuality
import com.klaver.notes.scancore.pdf.PdfImages
import com.klaver.notes.shared.model.NoteFile
import com.klaver.notes.shared.model.NotePage
import com.klaver.notes.shared.model.PageColorMode
import com.klaver.notes.shared.model.PagePoint
import com.klaver.notes.shared.model.PageQuad
import com.klaver.notes.shared.model.PageSettings
import com.klaver.notes.shared.model.PageTextFile
import com.klaver.notes.shared.sync.AttachmentKind
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.cos.COSDictionary
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.cos.COSStream
import com.tom_roush.pdfbox.pdmodel.PDDocument
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import org.fairscan.imageprocessing.ColorMode
import org.fairscan.imageprocessing.encodeJpeg
import org.fairscan.imageprocessing.encodePng
import org.junit.After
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
 * The PDF of a document on the phone (sous-étape 14): the qualities lower than the one kept, made
 * again by OpenCV Android (natives the JVM tests can't load), pdfbox-android on the phone itself.
 * Everything in the cache of the test: nothing of the app is touched.
 */
@RunWith(AndroidJUnit4::class)
class DocumentPdfInstrumentedTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val folder = File(context.cacheDir, "pdf-test")

    @Before
    fun setUp() {
        PDFBoxResourceLoader.init(context)
        ScanNatives.load()
        folder.mkdirs()
    }

    @After
    fun tearDown() {
        folder.deleteRecursively()
    }

    private fun noise(width: Int, height: Int): Mat {
        val image = Mat(height, width, CvType.CV_8UC3)
        Core.randu(image, 0.0, 255.0)
        Imgproc.GaussianBlur(image, image, org.opencv.core.Size(3.0, 3.0), 0.0)
        return image
    }

    private val files =
        object : DocumentPdfFiles {
            override fun exists(kind: AttachmentKind, name: String) = File(folder, name).isFile

            override fun open(kind: AttachmentKind, name: String): InputStream =
                File(folder, name).inputStream()

            override fun text(name: String): PageTextFile? = null
        }

    private val quad =
        PageQuad(PagePoint(0.1, 0.1), PagePoint(0.9, 0.1), PagePoint(0.9, 0.9), PagePoint(0.1, 0.9))

    private fun images(document: PDDocument, page: Int): COSStream {
        val xObjects =
            document.getPage(page).resources.cosObject.getDictionaryObject(COSName.XOBJECT)
                as COSDictionary
        return xObjects.keySet().map { xObjects.getDictionaryObject(it) as COSStream }.single()
    }

    @Test
    fun eachQualityMakesItsPagesAgainOnThePhone() {
        File(folder, "page.jpg").writeBytes(encodeJpeg(noise(1700, 2350), 80))
        val bw = Mat(3400, 2400, CvType.CV_8UC1, Scalar(255.0))
        for (line in 0 until 40) {
            Imgproc.line(
                bw,
                Point(200.0, 200.0 + line * 70),
                Point(2200.0, 210.0 + line * 70),
                Scalar(0.0),
                6,
            )
        }
        File(folder, "bw.png").writeBytes(encodePng(bw))
        File(folder, "photo.jpg").writeBytes(encodeJpeg(noise(1200, 900), 90))
        val pages =
            listOf(
                NotePage(
                    id = "page".padEnd(32, '0'),
                    original = NoteFile("original.jpg"),
                    processed = "page.jpg",
                    settings = PageSettings(quad = quad, autoColorMode = PageColorMode.COLOR),
                ),
                NotePage(
                    id = "bw".padEnd(32, '0'),
                    original = NoteFile("original-bw.jpg"),
                    processed = "bw.png",
                    settings = PageSettings(quad = quad, colorMode = PageColorMode.BLACK_AND_WHITE),
                ),
                NotePage(
                    id = "photo".padEnd(32, '0'),
                    original = NoteFile("photo.jpg"),
                    settings = PageSettings(rotation = 90),
                ),
            )
        val writer = DocumentPdfWriter(PdfImages { ScanNatives.load() }, File(folder, "scratch"))
        val sizes =
            ScanQuality.entries.associateWith { quality ->
                val start = System.nanoTime()
                val bytes =
                    ByteArrayOutputStream()
                        .also { writer.write(pages, files, quality, it, DocumentPdfInfo("Essai")) }
                        .toByteArray()
                Log.i(
                    "DocumentPdfTest",
                    "$quality: ${bytes.size} bytes in ${(System.nanoTime() - start) / 1_000_000} ms",
                )
                PDDocument.load(bytes).use { document ->
                    assertEquals(3, document.numberOfPages)
                    val colour = images(document, 0)
                    val pixels =
                        colour.getInt(COSName.WIDTH).toLong() * colour.getInt(COSName.HEIGHT)
                    assertTrue(pixels <= quality.maxPixels(ColorMode.COLOR))
                    val bitonal = images(document, 1)
                    assertEquals(
                        COSName.CCITTFAX_DECODE,
                        bitonal.getDictionaryObject(COSName.FILTER),
                    )
                    assertEquals(1, bitonal.getInt(COSName.BITS_PER_COMPONENT))
                    val photo = images(document, 2)
                    assertTrue(photo.getInt(COSName.WIDTH) < photo.getInt(COSName.HEIGHT))
                }
                bytes.size
            }
        assertTrue(sizes.getValue(ScanQuality.LOW) < sizes.getValue(ScanQuality.BALANCED))
        assertTrue(sizes.getValue(ScanQuality.BALANCED) < sizes.getValue(ScanQuality.HIGH))
        assertTrue(File(folder, "scratch").listFiles().orEmpty().isEmpty())
    }
}

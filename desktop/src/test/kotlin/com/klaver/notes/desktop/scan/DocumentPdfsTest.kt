package com.klaver.notes.desktop.scan

import com.klaver.notes.desktop.attachments.PrivateTemp
import com.klaver.notes.desktop.data.TestDataDir
import com.klaver.notes.documentpdf.MissingPageFilesException
import com.klaver.notes.scancore.ScanQuality
import com.klaver.notes.shared.model.NoteFile
import com.klaver.notes.shared.model.NotePage
import com.klaver.notes.shared.model.NotePageKind
import com.klaver.notes.shared.model.PageColorMode
import com.klaver.notes.shared.model.PagePoint
import com.klaver.notes.shared.model.PageQuad
import com.klaver.notes.shared.model.PageSettings
import com.klaver.notes.shared.model.PageTextContent
import com.klaver.notes.shared.model.PageTextFile
import com.klaver.notes.shared.model.PageTextRef
import com.klaver.notes.shared.model.PageWord
import com.klaver.notes.shared.sync.AttachmentKind
import java.io.ByteArrayOutputStream
import java.io.File
import org.apache.pdfbox.cos.COSDictionary
import org.apache.pdfbox.cos.COSName
import org.apache.pdfbox.cos.COSStream
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.text.PDFTextStripper
import org.fairscan.imageprocessing.encodeJpeg
import org.fairscan.imageprocessing.encodePng
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.Point
import org.opencv.core.Scalar
import org.opencv.imgproc.Imgproc

/**
 * The PDF of a document on the computer (sous-étape 14): its files read from the encrypted store,
 * the three qualities (OpenCV, which the tests of both apps leave to this one and to the Pixel 7),
 * a photo that waits for its processing, nothing left in the private folder.
 */
class DocumentPdfsTest {
    private val data = TestDataDir()
    private val storage = data.open()
    private val temp = PrivateTemp(File(data.dir, "private-temp"))
    private val pdfs = DocumentPdfs(storage, temp)

    @After
    fun cleanUp() {
        storage.close()
        data.delete()
    }

    private fun noise(width: Int, height: Int): Mat {
        OpenCvNative.load()
        val image = Mat(height, width, CvType.CV_8UC3)
        Core.randu(image, 0.0, 255.0)
        Imgproc.GaussianBlur(image, image, org.opencv.core.Size(3.0, 3.0), 0.0)
        return image
    }

    private fun put(kind: AttachmentKind, name: String, bytes: ByteArray) {
        storage.attachments.add(kind, name, bytes.inputStream())
    }

    private val quad =
        PageQuad(PagePoint(0.1, 0.1), PagePoint(0.9, 0.1), PagePoint(0.9, 0.9), PagePoint(0.1, 0.9))

    private fun document(): List<NotePage> {
        // A page kept in high quality (4 megapixels, JPEG 80), its text read on it
        put(AttachmentKind.IMAGE, "page.jpg", encodeJpeg(noise(1700, 2350), 80))
        val text =
            PageTextFile(
                source = "page.jpg",
                pages =
                    listOf(
                        PageTextContent(
                            text = "Bail Zanzibar",
                            width = 1700,
                            height = 2350,
                            words =
                                listOf(
                                    PageWord("Bail", 100, 100, 300, 160, 60, 160),
                                    PageWord("Zanzibar", 340, 100, 700, 160, 60, 160),
                                ),
                        )
                    ),
            )
        put(AttachmentKind.FILE, "page.json", text.encode().toByteArray())
        // A page in black and white (16 megapixels at most: here 8)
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
        put(AttachmentKind.IMAGE, "bw.png", encodePng(bw))
        put(
            AttachmentKind.FILE,
            "contract.pdf",
            File("../scan-core/src/pdfboxTest/assets/documentpdf/contract.pdf").readBytes(),
        )
        // A photo of the camera that waits for its processing: landscape, turned by its shot
        put(AttachmentKind.IMAGE, "photo.jpg", encodeJpeg(noise(1200, 900), 90))
        return listOf(
            NotePage(
                id = "page".padEnd(32, '0'),
                original = NoteFile("original.jpg"),
                processed = "page.jpg",
                settings = PageSettings(quad = quad, autoColorMode = PageColorMode.COLOR),
                text = PageTextRef("page.json", "page.jpg"),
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
            NotePage(
                id = "photo".padEnd(32, '0'),
                original = NoteFile("photo.jpg"),
                settings = PageSettings(rotation = 90, sourceWidth = 1200, sourceHeight = 900),
            ),
        )
    }

    private fun pdf(pages: List<NotePage>, quality: ScanQuality): ByteArray =
        ByteArrayOutputStream()
            .also { pdfs.write(pages, "Bail", quality, it) }
            .toByteArray()
            .also {
                File("build/test-pdf").mkdirs()
                File("build/test-pdf/quality-${quality.name.lowercase()}.pdf").writeBytes(it)
            }

    private fun images(document: PDDocument, page: Int): List<COSStream> {
        val xObjects =
            document.getPage(page).resources.cosObject.getDictionaryObject(COSName.XOBJECT)
                as COSDictionary
        return xObjects.keySet().map { xObjects.getDictionaryObject(it) as COSStream }
    }

    @Test
    fun theQualityChosenMakesThePdfSmallerOrLarger() {
        val pages = document()
        val sizes = ScanQuality.entries.associateWith { pdf(pages, it) }
        assertTrue(sizes.getValue(ScanQuality.LOW).size < sizes.getValue(ScanQuality.BALANCED).size)
        assertTrue(
            sizes.getValue(ScanQuality.BALANCED).size < sizes.getValue(ScanQuality.HIGH).size
        )
        for ((quality, bytes) in sizes) {
            PDDocument.load(bytes).use { document ->
                assertEquals(5, document.numberOfPages)
                // No properties (P8 of 21c): not even the title
                assertEquals(null, document.documentInformation.title)
                val stripper =
                    PDFTextStripper().apply {
                        startPage = 1
                        endPage = 1
                    }
                assertEquals("Bail Zanzibar", stripper.getText(document).trim())
                val colour = images(document, 0).single()
                val pixels = colour.getInt(COSName.WIDTH).toLong() * colour.getInt(COSName.HEIGHT)
                assertTrue(
                    "$quality: $pixels pixels",
                    pixels <= quality.maxPixels(org.fairscan.imageprocessing.ColorMode.COLOR),
                )
                val bw = images(document, 1).single()
                assertEquals(COSName.CCITTFAX_DECODE, bw.getDictionaryObject(COSName.FILTER))
                val bwPixels = bw.getInt(COSName.WIDTH).toLong() * bw.getInt(COSName.HEIGHT)
                assertTrue(
                    bwPixels <=
                        quality.maxPixels(org.fairscan.imageprocessing.ColorMode.BLACK_AND_WHITE)
                )
                // The photo that waits: shown turned by its shot, portrait
                val photo = images(document, 4).single()
                val ratio = photo.getInt(COSName.WIDTH).toDouble() / photo.getInt(COSName.HEIGHT)
                assertEquals(0.75, ratio, 0.01)
                assertTrue(document.getPage(4).mediaBox.width < document.getPage(4).mediaBox.height)
            }
        }
        // The same size of the pages whatever the quality
        val boxes =
            sizes.values.map { bytes ->
                PDDocument.load(bytes).use { document ->
                    document.pages.map { it.mediaBox.toString() }
                }
            }
        assertEquals(1, boxes.distinct().size)
        // High: the page kept goes as it is
        PDDocument.load(sizes.getValue(ScanQuality.HIGH)).use { document ->
            val raw = images(document, 0).single().createRawInputStream().use { it.readBytes() }
            assertTrue(
                raw.contentEquals(storage.attachments.readBytes(AttachmentKind.IMAGE, "page.jpg"))
            )
        }
        // Nothing of the document left in the private folder
        assertTrue(temp.directory.listFiles().orEmpty().isEmpty())
    }

    @Test
    fun aFileNotOnTheComputerIsToldBeforeAnythingIsWritten() {
        val pages =
            document() + NotePage(id = "gone".padEnd(32, '0'), original = NoteFile("gone.jpg"))
        val output = ByteArrayOutputStream()
        try {
            pdfs.write(pages, "", ScanQuality.HIGH, output)
            fail("A file is missing")
        } catch (e: MissingPageFilesException) {
            assertEquals(listOf(AttachmentKind.IMAGE to "gone.jpg"), e.files)
        }
        assertEquals(0, output.size())
        assertTrue(temp.directory.listFiles().orEmpty().isEmpty())
    }
}

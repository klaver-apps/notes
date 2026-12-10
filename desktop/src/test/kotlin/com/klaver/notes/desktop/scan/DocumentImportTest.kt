package com.klaver.notes.desktop.scan

import com.klaver.notes.desktop.data.NoteQuery
import com.klaver.notes.desktop.data.TestDataDir
import com.klaver.notes.shared.model.NotePageKind
import com.klaver.notes.shared.model.NoteType
import com.klaver.notes.shared.model.PDF_TEXT_ENGINE
import com.klaver.notes.shared.model.PageColorMode
import com.klaver.notes.shared.model.PageTextFile
import com.klaver.notes.shared.model.PageTextOrigin
import com.klaver.notes.shared.sync.AttachmentKind
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import javax.imageio.ImageIO
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.pdmodel.PDPage
import org.apache.pdfbox.pdmodel.PDPageContentStream
import org.apache.pdfbox.pdmodel.font.PDType1Font
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.opencv.imgcodecs.Imgcodecs

/**
 * The imports of images and PDFs into a document on the computer (sous-étape 17 of
 * `archive/document-scanning`), the rules of Android (13): an image kept as it is and processed
 * with the whole image as its frame, its text to read by the phone; a PDF kept byte for byte as one
 * block, its text taken out of it, its pages without text left to the phone; what a document
 * doesn't take left out, what can't be read counted.
 */
class DocumentImportTest {
    private val data = TestDataDir()
    private val storage = data.open()
    private val importer = DocumentImporter(storage, clock = { data.now })
    private val files = File(data.dir, "to-import").apply { mkdirs() }

    @After
    fun cleanUp() {
        storage.close()
        data.delete()
    }

    private fun image(name: String, width: Int, height: Int, format: String): File {
        val image = BufferedImage(width, height, BufferedImage.TYPE_INT_RGB)
        val graphics = image.createGraphics()
        graphics.color = Color.WHITE
        graphics.fillRect(0, 0, width, height)
        graphics.color = Color.DARK_GRAY
        graphics.fillRect(width / 8, height / 8, width / 2, height / 10)
        graphics.dispose()
        return File(files, name).also { check(ImageIO.write(image, format, it)) }
    }

    /** A PDF of one page a text ([texts]; empty: a page without text). */
    private fun pdf(name: String, texts: List<String>): File {
        val file = File(files, name)
        PDDocument().use { document ->
            for (text in texts) {
                val page = PDPage()
                document.addPage(page)
                if (text.isNotEmpty()) {
                    PDPageContentStream(document, page).use { content ->
                        content.beginText()
                        content.setFont(PDType1Font.HELVETICA, 14f)
                        content.newLineAtOffset(72f, 700f)
                        content.showText(text)
                        content.endText()
                    }
                }
            }
            document.save(file)
        }
        return file
    }

    /** The JPEG [jpeg] with an EXIF that says [orientation] (APP1 put after its SOI). */
    private fun withExifOrientation(jpeg: ByteArray, orientation: Int): ByteArray {
        val tiff =
            byteArrayOf(
                'M'.code.toByte(),
                'M'.code.toByte(),
                0,
                42,
                0,
                0,
                0,
                8, // header, IFD0 at 8
                0,
                1, // one entry
                0x01,
                0x12,
                0,
                3,
                0,
                0,
                0,
                1,
                0,
                orientation.toByte(),
                0,
                0, // orientation
                0,
                0,
                0,
                0, // no next IFD
            )
        val payload = "Exif".toByteArray() + byteArrayOf(0, 0) + tiff
        val length = payload.size + 2
        val app1 =
            byteArrayOf(0xFF.toByte(), 0xE1.toByte(), (length shr 8).toByte(), length.toByte())
        return jpeg.copyOfRange(0, 2) + app1 + payload + jpeg.copyOfRange(2, jpeg.size)
    }

    private fun attachmentFiles(): Int = File(data.dir, "attachments").walk().count { it.isFile }

    private fun bytes(kind: AttachmentKind, name: String) =
        storage.attachments.readBytes(kind, name)

    @Test
    fun anImageIsKeptAsItIsAndProcessedWithTheWholeImageAsItsFrame() {
        val png = image("scan-001.png", 400, 560, "png")
        val result = importer.create(listOf(png), "scan-001")
        val id = result.noteId
        assertNotNull(id)
        id!!
        val note = storage.database.readBlocking { note(id) }!!.note
        assertEquals(NoteType.DOCUMENT, note.type)
        assertEquals("scan-001", note.title)
        assertEquals(data.now, note.timestamp)
        val page = note.pages.single()
        assertEquals(NotePageKind.IMAGE, page.kind)
        // Kept byte for byte (D31), the name of the file kept to be shown
        assertArrayEquals(png.readBytes(), bytes(AttachmentKind.IMAGE, page.original!!.localName))
        assertEquals("scan-001.png", page.original!!.originalName)
        assertEquals("image/png", page.original!!.mimeType)
        // Processed as the camera of Android without a frame found: whole image, in colour
        val processed = bytes(AttachmentKind.IMAGE, page.processed!!)
        assertTrue(processed[0] == 0xFF.toByte() && processed[1] == 0xD8.toByte())
        val settings = page.settings!!
        assertNull(settings.quad)
        assertEquals(0, settings.rotation)
        assertEquals(PageColorMode.COLOR, settings.autoColorMode)
        assertEquals(400, settings.sourceWidth)
        assertEquals(560, settings.sourceHeight)
        // No OCR on the computer (D13): the phone reads its text
        assertNull(page.text)
        assertTrue(page.needsText)
        assertEquals(0, result.failed)
        assertEquals(0, result.leftOut)
    }

    @Test
    fun theOrientationOfTheExifTurnsThePageCountedFromItsPixels() {
        val plain =
            ByteArrayOutputStream().also {
                ImageIO.write(
                    ImageIO.read(image("photo.jpg", 300, 200, "jpg")),
                    "jpg",
                    it,
                )
            }
        val turned =
            File(files, "turned.jpg").apply {
                writeBytes(withExifOrientation(plain.toByteArray(), 6))
            }
        assertEquals(90, jpegExifRotation(turned.readBytes()))
        val id = importer.create(listOf(turned), "turned").noteId!!
        val page = storage.database.readBlocking { note(id) }!!.note.pages.single()
        assertEquals(90, page.settings!!.rotation)
        // The pixels as they are stored (300 × 200), the page turned upright (200 × 300)
        assertEquals(300, page.settings!!.sourceWidth)
        OpenCvNative.load()
        val processed =
            Imgcodecs.imdecode(
                org.opencv.core.MatOfByte(*bytes(AttachmentKind.IMAGE, page.processed!!)),
                Imgcodecs.IMREAD_COLOR,
            )
        assertEquals(200, processed.width())
        assertEquals(300, processed.height())
    }

    @Test
    fun theOtherOrientationsOfTheExif() {
        val jpeg =
            ByteArrayOutputStream()
                .also { ImageIO.write(BufferedImage(8, 8, BufferedImage.TYPE_INT_RGB), "jpg", it) }
                .toByteArray()
        assertEquals(0, jpegExifRotation(jpeg))
        assertEquals(180, jpegExifRotation(withExifOrientation(jpeg, 3)))
        assertEquals(270, jpegExifRotation(withExifOrientation(jpeg, 8)))
        assertEquals(0, jpegExifRotation(withExifOrientation(jpeg, 1)))
        assertEquals(0, jpegExifRotation("not a jpeg".toByteArray()))
    }

    @Test
    fun aPdfIsKeptByteForByteAsOneBlockAndItsTextIsTakenOut() {
        val contract = pdf("contrat.pdf", listOf("Article premier Zanzibar", "", "Article trois"))
        val id = importer.create(listOf(contract), "contrat").noteId!!
        val note = storage.database.readBlocking { note(id) }!!.note
        val entry = note.pages.single()
        assertEquals(NotePageKind.PDF, entry.kind)
        assertEquals(3, entry.pageCount)
        assertArrayEquals(
            contract.readBytes(),
            bytes(AttachmentKind.FILE, entry.original!!.localName),
        )
        assertEquals("application/pdf", entry.original!!.mimeType)
        // Its text, written at once; its page without text left to the phone (D36)
        val ref = entry.text!!
        assertEquals(entry.fingerprint, ref.source)
        assertTrue(ref.partial)
        assertTrue(entry.needsText)
        val text = PageTextFile.decode(bytes(AttachmentKind.FILE, ref.file).decodeToString())!!
        assertEquals(PDF_TEXT_ENGINE, text.engine)
        assertEquals(
            listOf(PageTextOrigin.PDF, PageTextOrigin.NONE, PageTextOrigin.PDF),
            text.pages.map { it.origin },
        )
        assertEquals("Article premier Zanzibar", text.pages[0].text)
        // The search finds the document by the text of its PDF
        val found =
            storage.database.readBlocking { notes(NoteQuery(keyword = "Zanzibar")) }.map { it.id }
        assertEquals(listOf(id), found)
    }

    @Test
    fun theFilesAreInTheirOrderImagesAsPagesEachPdfAsABlock() {
        val first = image("a.png", 100, 140, "png")
        val contract = pdf("b.pdf", listOf("Un", "Deux"))
        val last = image("c.png", 100, 140, "png")
        val result = importer.create(listOf(first, contract, last), "a")
        val pages = storage.database.readBlocking { note(result.noteId!!) }!!.note.pages
        assertEquals(
            listOf(NotePageKind.IMAGE, NotePageKind.PDF, NotePageKind.IMAGE),
            pages.map { it.kind },
        )
        assertEquals(listOf("a.png", "b.pdf", "c.png"), pages.map { it.original!!.originalName })
        assertEquals(result.pages.map { it.id }, pages.map { it.id })
    }

    @Test
    fun anImageOfAnotherFormatIsWrittenAsAJpeg() {
        val gif = image("dessin.gif", 120, 80, "gif")
        val id = importer.create(listOf(gif), "dessin").noteId!!
        val page = storage.database.readBlocking { note(id) }!!.note.pages.single()
        assertEquals("image/jpeg", page.original!!.mimeType)
        assertTrue(page.original!!.localName.endsWith(".jpg"))
        val original = bytes(AttachmentKind.IMAGE, page.original!!.localName)
        assertTrue(original[0] == 0xFF.toByte() && original[1] == 0xD8.toByte())
    }

    @Test
    fun whatADocumentDoesntTakeIsLeftOutAndWhatCantBeReadIsCounted() {
        val text = File(files, "notes.txt").apply { writeText("Une liste de courses") }
        val broken = File(files, "abime.pdf").apply { writeText("%PDF-1.4 pas vraiment un PDF") }
        val brokenImage =
            File(files, "abime.png").apply {
                writeBytes(image("x.png", 10, 10, "png").readBytes().copyOfRange(0, 20))
            }
        val good = image("bon.png", 100, 140, "png")
        val result = importer.create(listOf(text, broken, brokenImage, good), "notes")
        assertEquals(1, result.leftOut)
        assertEquals(2, result.failed)
        assertEquals(1, result.pages.size)
        // Nothing of the files refused stays among the attachments: the original and the page
        // processed of the image only
        assertEquals(2, attachmentFiles())
    }

    @Test
    fun noDocumentIsMadeOfFilesItCantTake() {
        val text = File(files, "notes.txt").apply { writeText("rien") }
        val result = importer.create(listOf(text), "notes")
        assertNull(result.noteId)
        assertEquals(1, result.leftOut)
        assertTrue(
            storage.database.readBlocking { allNotes() }.none { it.note.type == NoteType.DOCUMENT }
        )
    }

    @Test
    fun filesAddedToADocumentGoAtItsEndAndAHiddenDocumentStaysHidden() {
        val id =
            importer.create(listOf(image("a.png", 100, 140, "png")), "a", hidden = true).noteId!!
        val before = storage.database.readBlocking { note(id) }!!.note
        assertTrue(before.hidden)
        val result =
            importer.add(id, listOf(pdf("b.pdf", listOf("Deux")), image("c.png", 90, 90, "png")))
        assertEquals(id, result.noteId)
        val after = storage.database.readBlocking { note(id) }!!.note
        assertEquals(before.pages, after.pages.take(1))
        assertEquals(
            listOf("a.png", "b.pdf", "c.png"),
            after.pages.map { it.original!!.originalName },
        )
        assertTrue(after.hidden)
        // The text of the PDF added is written too
        assertFalse(after.pages[1].needsText)
    }

    @Test
    fun nothingIsAddedToADocumentThatIsGone() {
        val result = importer.add("0".repeat(32), listOf(image("a.png", 100, 140, "png")))
        assertNull(result.noteId)
        assertTrue(result.pages.isEmpty())
        assertEquals(0, attachmentFiles())
    }

    @Test
    fun theKindOfAFileIsToldByItsBytesNotItsName() {
        val pdfNamedPng =
            File(files, "faux.png").apply { writeBytes(pdf("x.pdf", listOf("a")).readBytes()) }
        assertEquals(DocumentFileKind.PDF, documentFileKind(pdfNamedPng))
        assertEquals(DocumentFileKind.IMAGE, documentFileKind(image("i.bmp", 4, 4, "bmp")))
        assertNull(documentFileKind(File(files, "t.pdf").apply { writeText("texte") }))
    }
}

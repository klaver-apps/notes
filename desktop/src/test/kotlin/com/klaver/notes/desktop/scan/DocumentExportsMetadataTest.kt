package com.klaver.notes.desktop.scan

import com.klaver.notes.desktop.attachments.PrivateTemp
import com.klaver.notes.desktop.main.MainTestData
import com.klaver.notes.scancore.ScanQuality
import com.klaver.notes.shared.model.Note
import com.klaver.notes.shared.model.NoteFile
import com.klaver.notes.shared.model.NotePage
import com.klaver.notes.shared.model.NoteType
import com.klaver.notes.shared.sync.AttachmentKind
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * What the PC exports of a document says nothing of the photos of its pages (P8 of 21c,
 * `feat/document-scanning`): a photo kept as it is (imported without being processed: no OpenCV)
 * keeps its EXIF in the attachments, never in the JPEG of its page nor in "Save the image…".
 */
class DocumentExportsMetadataTest {
    private lateinit var data: MainTestData
    private lateinit var exports: DocumentExports
    private lateinit var out: File

    @Before
    fun setUp() {
        data = MainTestData()
        exports = DocumentExports(data.storage, PrivateTemp(File(data.storage.dataDir, "temp")))
        out = Files.createTempDirectory("notes-export-metadata").toFile()
    }

    @After
    fun tearDown() {
        data.close()
        out.deleteRecursively()
    }

    private val clean = File("../scan-core/src/pdfboxTest/assets/documentpdf/page-color.jpg")

    /** The page with a place, a camera and ImageMagick in it, kept as it is. */
    private fun keptPhoto(): Note {
        val bytes = clean.readBytes()
        val afterJfif = 4 + (((bytes[4].toInt() and 0xFF) shl 8) or (bytes[5].toInt() and 0xFF))
        val exif = "Exif\u0000\u0000MM\u0000*GPS 48.85N 2.35E Pixel 7 ImageMagick".toByteArray()
        val length = exif.size + 2
        val tagged =
            bytes.copyOfRange(0, afterJfif) +
                byteArrayOf(-1, 0xE1.toByte(), (length shr 8).toByte(), length.toByte()) +
                exif +
                bytes.copyOfRange(afterJfif, bytes.size)
        data.storage.attachments.add(AttachmentKind.IMAGE, "photo.jpg", tagged.inputStream())
        return Note(
            type = NoteType.DOCUMENT,
            title = "Photo",
            pages =
                listOf(
                    NotePage(
                        id = "f6".padEnd(32, '0'),
                        original = NoteFile("photo.jpg", "photo.jpg", "image/jpeg"),
                    )
                ),
        )
    }

    private fun File.hasExif(): Boolean =
        String(readBytes(), Charsets.ISO_8859_1).let { it.contains("Exif") || it.contains("GPS") }

    @Test
    fun theJpegOfAPageSaysNothingOfThePhoto() {
        val note = keptPhoto()
        val result = runBlocking { exports.exportJpegs(note, ScanQuality.HIGH, out) }
        val file = (result as DocumentExportResult.Done).files.single()
        assertFalse(file.hasExif())
        assertArrayEquals(clean.readBytes(), file.readBytes())
    }

    @Test
    fun theImageOfAPageSavedSaysNothingOfThePhoto() {
        keptPhoto()
        val target = File(out, "page.jpg")
        val result = runBlocking { exports.savePageImage("photo.jpg", target) }
        assertTrue(result is DocumentExportResult.Done)
        assertFalse(target.hasExif())
        assertArrayEquals(clean.readBytes(), target.readBytes())
        // The file kept by the app is unchanged
        val kept = data.storage.attachments.readBytes(AttachmentKind.IMAGE, "photo.jpg")
        assertEquals(true, String(kept, Charsets.ISO_8859_1).contains("GPS"))
    }

    @Test
    fun thePdfSaysNothingOfThePhotoNorOfItself() {
        val note = keptPhoto()
        val target = File(out, "photo.pdf")
        runBlocking { exports.exportPdf(note, ScanQuality.HIGH, target) }
        val text = String(target.readBytes(), Charsets.ISO_8859_1)
        assertFalse(text.contains("GPS"))
        assertFalse(text.contains("/Info"))
        assertFalse(text.contains("/Metadata"))
    }
}

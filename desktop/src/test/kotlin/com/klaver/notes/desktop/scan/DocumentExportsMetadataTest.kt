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
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * What the PC exports of a document says nothing of the photos of its pages (P8 of 21c,
 * `archive/document-scanning`): a photo kept as it is (imported without being processed: no OpenCV)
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

    private companion object {
        const val EXIF = 0x08
        const val XMP = 0x04
    }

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

    /**
     * 21c.8 of 21e: an image kept as it is that is a WebP (with its EXIF and XMP, as a camera or
     * ImageMagick write them) saved by "Save the image…" says nothing of itself either; it is still
     * the same image.
     */
    @Test
    fun theWebpOfAPageSavedSaysNothingOfThePhoto() {
        val photo = Image.makeFromEncoded(clean.readBytes())
        val encoded = photo.encodeToData(EncodedImageFormat.WEBP, 90)!!.bytes
        // What Skia writes after RIFF and WEBP: an extended WebP ("VP8X" first, with the ICC
        // profile of the photo) is given the flags of EXIF and XMP; a simple one, a "VP8X" with
        // them
        val chunks = encoded.copyOfRange(12, encoded.size)
        val extended = String(chunks, 0, 4) == "VP8X"
        val expected =
            if (extended) encoded
            else riff(chunk("VP8X", vp8x(0, photo.width, photo.height)) + chunks)
        val header =
            if (extended)
                chunks.copyOfRange(0, 18).also { it[8] = (it[8].toInt() or EXIF or XMP).toByte() }
            else chunk("VP8X", vp8x(EXIF or XMP, photo.width, photo.height))
        val tagged =
            riff(
                header +
                    chunks.copyOfRange(if (extended) 18 else 0, chunks.size) +
                    chunk("EXIF", "MM\u0000*GPS 48.85N 2.35E Pixel 7".toByteArray()) +
                    chunk("XMP ", "<x:xmpmeta>ImageMagick</x:xmpmeta>".toByteArray())
            )
        data.storage.attachments.add(AttachmentKind.IMAGE, "photo.webp", tagged.inputStream())
        val target = File(out, "page.webp")
        val result = runBlocking { exports.savePageImage("photo.webp", target) }
        assertTrue(result is DocumentExportResult.Done)
        val saved = target.readBytes()
        assertFalse(target.hasExif())
        assertFalse(String(saved, Charsets.ISO_8859_1).contains("ImageMagick"))
        assertArrayEquals(expected, saved)
        val image = Image.makeFromEncoded(saved)
        assertEquals(photo.width to photo.height, image.width to image.height)
        // The file kept by the app is unchanged
        val kept = data.storage.attachments.readBytes(AttachmentKind.IMAGE, "photo.webp")
        assertArrayEquals(tagged, kept)
    }

    private fun le(value: Int, bytes: Int) = ByteArray(bytes) { (value shr (8 * it)).toByte() }

    private fun chunk(name: String, payload: ByteArray): ByteArray =
        name.toByteArray() +
            le(payload.size, 4) +
            payload +
            (if (payload.size % 2 == 1) byteArrayOf(0) else ByteArray(0))

    private fun vp8x(flags: Int, width: Int, height: Int): ByteArray =
        byteArrayOf(flags.toByte(), 0, 0, 0) + le(width - 1, 3) + le(height - 1, 3)

    private fun riff(chunks: ByteArray): ByteArray {
        val body = "WEBP".toByteArray() + chunks
        return "RIFF".toByteArray() + le(body.size, 4) + body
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

package com.klaver.notes.scancore

import com.klaver.notes.scancore.pdf.PdfImage
import com.klaver.notes.scancore.pdf.PdfImages
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.CRC32
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/**
 * An image that leaves the app (a page in a PDF, the JPEG of a page, "Save the image…") says
 * nothing of itself (P8 of 21c, `feat/document-scanning`): no EXIF (place, camera, date), no XMP,
 * no comment, no other application segment, nothing written after the image; only what its pixels
 * and colours need (JFIF, the ICC profile, Adobe's colour transform).
 */
class ImageMetadataTest {
    private val clean = File("src/pdfboxTest/assets/documentpdf/page-color.jpg").readBytes()

    @Test
    fun aJpegLosesItsExifXmpCommentsAndWhatFollowsIt() {
        val tagged = clean.withMetadata() + "trailing ImageMagick".toByteArray()
        assertTrue(markersOf(tagged).contains(0xE1))
        val stripped = imageWithoutMetadata(tagged)
        // Exactly the image of before: its JFIF, its tables, its pixels
        assertArrayEquals(clean, stripped)
    }

    @Test
    fun aJpegKeepsWhatItsColoursNeed() {
        val icc = segment(0xE2, "ICC_PROFILE\u0000\u0001\u0001".toByteArray() + ByteArray(40) { 7 })
        val adobe = segment(0xEE, "Adobe".toByteArray() + byteArrayOf(0, 100, 0, 0, 0, 0, 1))
        val mpf = segment(0xE2, "MPF\u0000".toByteArray() + ByteArray(20))
        val withColours = clean.inserted(icc + mpf + adobe)
        assertArrayEquals(clean.inserted(icc + adobe), imageWithoutMetadata(withColours))
    }

    @Test
    fun aProgressiveJpegKeepsAllItsScans() {
        // Several scans, tables between them, a restart marker in the data
        val scan = segment(0xDA, byteArrayOf(1, 1, 0, 0, 63, 0))
        val data = byteArrayOf(0x12, 0xFF.toByte(), 0x00, 0x34, 0xFF.toByte(), 0xD0.toByte(), 0x56)
        val tables = segment(0xC4, ByteArray(20) { 1 })
        val image =
            byteArrayOf(0xFF.toByte(), 0xD8.toByte()) +
                segment(0xE0, "JFIF\u0000".toByteArray() + ByteArray(9)) +
                segment(0xC2, ByteArray(15)) +
                scan +
                data +
                tables +
                segment(0xFE, "made by ImageMagick".toByteArray()) +
                scan +
                data +
                byteArrayOf(0xFF.toByte(), 0xD9.toByte())
        val expected =
            byteArrayOf(0xFF.toByte(), 0xD8.toByte()) +
                segment(0xE0, "JFIF\u0000".toByteArray() + ByteArray(9)) +
                segment(0xC2, ByteArray(15)) +
                scan +
                data +
                tables +
                scan +
                data +
                byteArrayOf(0xFF.toByte(), 0xD9.toByte())
        assertArrayEquals(expected, imageWithoutMetadata(image))
    }

    @Test
    fun aPngLosesItsTextsItsExifAndItsDate() {
        val header = byteArrayOf(-119, 80, 78, 71, 13, 10, 26, 10)
        val ihdr = chunk("IHDR", byteArrayOf(0, 0, 0, 1, 0, 0, 0, 1, 8, 0, 0, 0, 0))
        val srgb = chunk("sRGB", byteArrayOf(0))
        val idat = chunk("IDAT", byteArrayOf(120, -38, 99, 0, 0, 0, 2, 0, 1))
        val end = chunk("IEND", ByteArray(0))
        val tagged =
            header +
                ihdr +
                chunk("tEXt", "Software\u0000ImageMagick".toByteArray()) +
                srgb +
                chunk("eXIf", ByteArray(12) { 1 }) +
                chunk("tIME", ByteArray(7)) +
                chunk("iTXt", "XML:com.adobe.xmp\u0000\u0000\u0000\u0000\u0000x".toByteArray()) +
                chunk("zTXt", "Comment\u0000\u0000x".toByteArray()) +
                idat +
                end
        assertArrayEquals(header + ihdr + srgb + idat + end, imageWithoutMetadata(tagged))
    }

    @Test
    fun anImageOfAnotherKindIsLeftAsItIs() {
        val webp = "RIFF\u0000\u0000\u0000\u0000WEBPVP8 ".toByteArray()
        assertArrayEquals(webp, imageWithoutMetadata(webp))
        val broken = clean.copyOf(clean.size / 2)
        assertArrayEquals(broken, imageWithoutMetadata(broken))
    }

    @Test
    fun theJpegOfAPageGoesIntoAPdfWithoutItsMetadata() {
        // High quality: the page as it is kept (D31), without what it says of itself
        val image =
            PdfImages { throw AssertionError("No OpenCV in high quality") }
                .image(clean.withMetadata(), false, 0, ScanQuality.HIGH) as PdfImage.Jpeg
        assertArrayEquals(clean, image.bytes)
        assertFalse(markersOf(image.bytes).contains(0xE1))
    }

    private fun assertTrue(condition: Boolean) = assertEquals(true, condition)

    companion object {
        /** A segment of a JPEG: its marker, its length, its [payload]. */
        fun segment(marker: Int, payload: ByteArray): ByteArray {
            val length = payload.size + 2
            return byteArrayOf(
                0xFF.toByte(),
                marker.toByte(),
                (length shr 8).toByte(),
                length.toByte(),
            ) + payload
        }

        /** [segments] put in the JPEG right after its JFIF segment. */
        fun ByteArray.inserted(segments: ByteArray): ByteArray {
            val afterJfif =
                2 + 2 + (((this[4].toInt() and 0xFF) shl 8) or (this[5].toInt() and 0xFF))
            return copyOfRange(0, afterJfif) + segments + copyOfRange(afterJfif, size)
        }

        /**
         * The JPEG with what a camera and ImageMagick write in it: EXIF (with a place), XMP,
         * Photoshop's IPTC, a comment.
         */
        fun ByteArray.withMetadata(): ByteArray =
            inserted(
                segment(0xE1, "Exif\u0000\u0000MM\u0000*GPS 48.85N 2.35E Pixel 7".toByteArray()) +
                    segment(
                        0xE1,
                        ("http://ns.adobe.com/xap/1.0/\u0000<x:xmpmeta><dc:creator>ImageMagick" +
                                "</dc:creator></x:xmpmeta>")
                            .toByteArray(),
                    ) +
                    segment(0xED, "Photoshop 3.0\u00008BIM".toByteArray()) +
                    segment(0xFE, "ImageMagick".toByteArray())
            )

        /** The markers of the segments of a JPEG, up to its first scan. */
        fun markersOf(jpeg: ByteArray): List<Int> {
            val markers = ArrayList<Int>()
            var at = 2
            while (at + 4 <= jpeg.size) {
                val marker = jpeg[at + 1].toInt() and 0xFF
                markers += marker
                if (marker == 0xDA) break
                at +=
                    2 + (((jpeg[at + 2].toInt() and 0xFF) shl 8) or (jpeg[at + 3].toInt() and 0xFF))
            }
            return markers
        }

        private fun chunk(type: String, data: ByteArray): ByteArray {
            val out = ByteArrayOutputStream()
            val length = data.size
            out.write(
                byteArrayOf(
                    (length shr 24).toByte(),
                    (length shr 16).toByte(),
                    (length shr 8).toByte(),
                    length.toByte(),
                )
            )
            val typeBytes = type.toByteArray(Charsets.ISO_8859_1)
            out.write(typeBytes)
            out.write(data)
            val crc =
                CRC32()
                    .apply {
                        update(typeBytes)
                        update(data)
                    }
                    .value
            out.write(
                byteArrayOf(
                    (crc shr 24).toByte(),
                    (crc shr 16).toByte(),
                    (crc shr 8).toByte(),
                    crc.toByte(),
                )
            )
            return out.toByteArray()
        }
    }
}

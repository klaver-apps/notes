/*
 * Copyright 2025-2026 The FairScan authors
 *
 * This program is free software: you can redistribute it and/or modify it
 * under the terms of the GNU General Public License as published by the Free
 * Software Foundation, either version 3 of the License, or (at your option)
 * any later version.
 * This program is distributed in the hope that it will be useful, but WITHOUT
 * ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or
 * FITNESS FOR A PARTICULAR PURPOSE. See the GNU General Public License for
 * more details.
 * You should have received a copy of the GNU General Public License along with
 * this program. If not, see <https://www.gnu.org/licenses/>.
 */
package com.klaver.notes.scancore.pdf

// Adapted by Notes from FairScan v2.4.0 (commit 1f0fce5): `pagesToExport`,
// `resizeImageForMaxPixels` of `app/…/domain/ExportPreparation.kt` and `packBitonal` of
// `app/…/domain/Image.kt`. The page kept by Notes is already in high quality (D31): the high
// quality of the export takes it as it is, without any codec (and without OpenCV: the same bytes on
// both apps); a lower quality makes it again, smaller, with OpenCV.
import com.klaver.notes.scancore.ScanQuality
import com.klaver.notes.scancore.decodeOriginal
import com.klaver.notes.scancore.imageWithoutMetadata
import java.io.ByteArrayOutputStream
import java.util.zip.DataFormatException
import java.util.zip.Inflater
import kotlin.math.abs
import org.fairscan.imageprocessing.ColorMode
import org.fairscan.imageprocessing.encodeJpeg
import org.fairscan.imageprocessing.packBitsMsbFirst
import org.fairscan.imageprocessing.resizeForMaxPixels
import org.fairscan.imageprocessing.rotate
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.MatOfByte
import org.opencv.imgcodecs.Imgcodecs
import org.opencv.imgproc.Imgproc

/**
 * An image as it goes into a PDF.
 *
 * @property width pixels in the PDF
 * @property shownWidth pixels of the image as the app shows it (turned, before any reduction): what
 *   the size of the page is made from, the same whatever the quality
 */
sealed class PdfImage {
    abstract val width: Int
    abstract val height: Int
    abstract val shownWidth: Int
    abstract val shownHeight: Int

    /**
     * A JPEG put as it is (`DCTDecode`).
     *
     * @property components 1 (grey) or 3 (colour)
     */
    class Jpeg(
        val bytes: ByteArray,
        override val width: Int,
        override val height: Int,
        val components: Int,
        override val shownWidth: Int = width,
        override val shownHeight: Int = height,
    ) : PdfImage()

    /**
     * One bit a pixel, MSB first, each row padded to whole bytes, a set bit black: what the CCITT
     * G4 encoder of PDFBox takes.
     */
    class Bitonal(
        override val width: Int,
        override val height: Int,
        val bits: ByteArray,
        override val shownWidth: Int = width,
        override val shownHeight: Int = height,
    ) : PdfImage()
}

/**
 * The images of the pages of a PDF.
 *
 * @param loadOpenCv loads the native library of OpenCV (Android: `OpenCVLoader.initLocal()`, PC:
 *   `OpenCvNative.load()`); called before the first use only, never for a page in high quality that
 *   the PDF takes as it is
 */
class PdfImages(private val loadOpenCv: () -> Unit) {

    @Volatile private var loaded = false

    private fun openCv() {
        if (!loaded) {
            synchronized(this) {
                if (!loaded) {
                    loadOpenCv()
                    loaded = true
                }
            }
        }
    }

    /**
     * The image [bytes] (a JPEG, a PNG, a WebP…) as it goes into a PDF of [quality], turned by
     * [rotation] (degrees clockwise: 0, 90, 180, 270), its EXIF orientation never applied (the
     * rotation of a page is counted from its pixels).
     *
     * In [ScanQuality.HIGH], a JPEG within the pixels of the quality and a page in black and white
     * kept as a grey PNG go as they are (the page kept by Notes is made in high quality, D31): the
     * same bytes on both apps, without what the file says of itself ([imageWithoutMetadata]).
     * Otherwise, the image is made again by OpenCV: at most the pixels of [quality] (four times
     * more in black and white), a JPEG of its quality, or one bit a pixel.
     *
     * @param bitonal a page in black and white: one bit a pixel
     * @throws IllegalArgumentException if [bytes] is not an image
     */
    fun image(bytes: ByteArray, bitonal: Boolean, rotation: Int, quality: ScanQuality): PdfImage {
        val turn = ((rotation % 360) + 360) % 360
        if (quality == ScanQuality.HIGH && turn == 0) {
            if (bitonal) {
                greyPng(bytes)?.let { grey ->
                    return PdfImage.Bitonal(
                        grey.width,
                        grey.height,
                        packBitsMsbFirst(grey.pixels, grey.width, grey.height),
                    )
                }
            } else {
                val jpeg = jpegInfo(bytes)
                if (
                    jpeg != null &&
                        jpeg.components in listOf(1, 3) &&
                        jpeg.width.toLong() * jpeg.height <= quality.maxPixels(ColorMode.COLOR)
                ) {
                    // Without what it says of itself (EXIF of a photo kept as it is: P8 of 21c)
                    return PdfImage.Jpeg(
                        imageWithoutMetadata(bytes),
                        jpeg.width,
                        jpeg.height,
                        jpeg.components,
                    )
                }
            }
        }
        require(isImage(bytes)) { "Not an image" }
        openCv()
        return if (bitonal) madeBitonal(bytes, turn, quality) else madeJpeg(bytes, turn, quality)
    }

    private fun madeJpeg(bytes: ByteArray, rotation: Int, quality: ScanQuality): PdfImage {
        val decoded = decodeKeepingGrey(bytes)
        val turned = rotate(decoded, rotation)
        decoded.release()
        val resized = resizeForMaxPixels(turned, quality.maxPixels(ColorMode.COLOR).toDouble())
        val (shownWidth, shownHeight) = turned.width() to turned.height()
        turned.release()
        return try {
            val encoded = encodeJpeg(resized, quality.jpegQuality)
            val info = checkNotNull(jpegInfo(encoded)) { "OpenCV made no JPEG" }
            PdfImage.Jpeg(
                encoded,
                info.width,
                info.height,
                info.components,
                shownWidth,
                shownHeight,
            )
        } finally {
            resized.release()
        }
    }

    /**
     * As [decodeOriginal] (its EXIF orientation ignored), a grey image kept grey: a page in grey
     * stays a grey JPEG, a third of the size.
     */
    private fun decodeKeepingGrey(bytes: ByteArray): Mat {
        val source = MatOfByte(*bytes)
        val decoded =
            Imgcodecs.imdecode(
                source,
                Imgcodecs.IMREAD_ANYCOLOR or Imgcodecs.IMREAD_IGNORE_ORIENTATION,
            )
        source.release()
        if (decoded.empty()) {
            decoded.release()
            throw IllegalArgumentException("Not an image")
        }
        if (decoded.channels() == 1 || decoded.channels() == 3) return decoded
        val colour = Mat()
        Imgproc.cvtColor(decoded, colour, Imgproc.COLOR_BGRA2BGR)
        decoded.release()
        return colour
    }

    private fun madeBitonal(bytes: ByteArray, rotation: Int, quality: ScanQuality): PdfImage {
        val decoded = decodeOriginal(bytes)
        val grey = Mat()
        Imgproc.cvtColor(decoded, grey, Imgproc.COLOR_BGR2GRAY)
        decoded.release()
        val turned = rotate(grey, rotation)
        grey.release()
        val resized =
            resizeForMaxPixels(turned, quality.maxPixels(ColorMode.BLACK_AND_WHITE).toDouble())
        val (shownWidth, shownHeight) = turned.width() to turned.height()
        turned.release()
        return try {
            check(resized.type() == CvType.CV_8UC1)
            val width = resized.width()
            val height = resized.height()
            val pixels = ByteArray(width * height)
            resized.get(0, 0, pixels)
            val bits = packBitsMsbFirst(pixels, width, height)
            PdfImage.Bitonal(width, height, bits, shownWidth, shownHeight)
        } finally {
            resized.release()
        }
    }
}

/**
 * Whether [bytes] begins as an image that OpenCV may read (JPEG, PNG, WebP, GIF, BMP, TIFF, HEIF):
 * anything else is refused before OpenCV is loaded.
 */
private fun isImage(bytes: ByteArray): Boolean {
    fun starts(vararg prefix: Int, at: Int = 0) =
        bytes.size >= at + prefix.size &&
            prefix.withIndex().all { (i, b) -> (bytes[at + i].toInt() and 0xFF) == b }
    return starts(0xFF, 0xD8, 0xFF) ||
        starts(0x89, 'P'.code, 'N'.code, 'G'.code) ||
        (starts('R'.code, 'I'.code, 'F'.code, 'F'.code) &&
            starts('W'.code, 'E'.code, 'B'.code, 'P'.code, at = 8)) ||
        starts('G'.code, 'I'.code, 'F'.code, '8'.code) ||
        starts('B'.code, 'M'.code) ||
        starts('I'.code, 'I'.code, 0x2A, 0x00) ||
        starts('M'.code, 'M'.code, 0x00, 0x2A) ||
        starts('f'.code, 't'.code, 'y'.code, 'p'.code, at = 4)
}

/** What the header of a JPEG says: its size and its number of components. */
class JpegInfo(val width: Int, val height: Int, val components: Int)

/**
 * The size and the components of the JPEG [bytes] (the first frame header of a baseline, extended
 * or progressive JPEG with Huffman coding: what a PDF reader shows); `null` if [bytes] is not such
 * a JPEG (another image, a lossless or arithmetic JPEG).
 */
fun jpegInfo(bytes: ByteArray): JpegInfo? {
    fun byte(at: Int) = bytes[at].toInt() and 0xFF
    fun short(at: Int) = (byte(at) shl 8) or byte(at + 1)
    if (bytes.size < 4 || byte(0) != 0xFF || byte(1) != 0xD8) return null
    var at = 2
    while (at + 4 <= bytes.size) {
        if (byte(at) != 0xFF) return null
        val marker = byte(at + 1)
        when {
            // Fill bytes before a marker
            marker == 0xFF -> {
                at++
                continue
            }
            // Markers without a length
            marker == 0x01 || marker in 0xD0..0xD7 -> {
                at += 2
                continue
            }
            marker == 0xD9 || marker == 0xDA -> return null
        }
        val length = short(at + 2)
        if (length < 2 || at + 2 + length > bytes.size) return null
        if (marker in 0xC0..0xCF && marker != 0xC4 && marker != 0xC8 && marker != 0xCC) {
            // SOF0 (baseline), SOF1 (extended), SOF2 (progressive): shown by every reader
            if (marker !in 0xC0..0xC2 || length < 8) return null
            val height = short(at + 5)
            val width = short(at + 7)
            val components = byte(at + 9)
            return if (width > 0 && height > 0) JpegInfo(width, height, components) else null
        }
        at += 2 + length
    }
    return null
}

/** A grey image, one byte a pixel. */
internal class GreyImage(val width: Int, val height: Int, val pixels: ByteArray)

/**
 * The pixels of [bytes] if it is a grey PNG of 8 bits, not interlaced (the page in black and white
 * that OpenCV writes, `encodePng` of a grey image); `null` otherwise (then read by OpenCV).
 */
internal fun greyPng(bytes: ByteArray): GreyImage? {
    val signature = byteArrayOf(-119, 80, 78, 71, 13, 10, 26, 10)
    if (bytes.size < 8 || !bytes.copyOfRange(0, 8).contentEquals(signature)) return null
    fun int(at: Int) =
        ((bytes[at].toInt() and 0xFF) shl 24) or
            ((bytes[at + 1].toInt() and 0xFF) shl 16) or
            ((bytes[at + 2].toInt() and 0xFF) shl 8) or
            (bytes[at + 3].toInt() and 0xFF)
    var at = 8
    var width = 0
    var height = 0
    val data = ByteArrayOutputStream()
    while (at + 8 <= bytes.size) {
        val length = int(at)
        val type = String(bytes, at + 4, 4, Charsets.ISO_8859_1)
        val start = at + 8
        if (length < 0 || start + length + 4 > bytes.size) return null
        when (type) {
            "IHDR" -> {
                if (length < 13) return null
                width = int(start)
                height = int(start + 4)
                val depth = bytes[start + 8].toInt()
                val colour = bytes[start + 9].toInt()
                val interlace = bytes[start + 12].toInt()
                if (depth != 8 || colour != 0 || interlace != 0) return null
                if (width <= 0 || height <= 0 || width.toLong() * height > Int.MAX_VALUE / 2) {
                    return null
                }
            }
            "IDAT" -> data.write(bytes, start, length)
            "IEND" -> break
        }
        at = start + length + 4
    }
    if (width == 0) return null
    val stride = width + 1
    val raw = ByteArray(stride * height)
    val inflater = Inflater()
    try {
        inflater.setInput(data.toByteArray())
        var read = 0
        while (read < raw.size) {
            val count = inflater.inflate(raw, read, raw.size - read)
            if (count == 0 && (inflater.finished() || inflater.needsInput())) break
            read += count
        }
        if (read < raw.size) return null
    } catch (_: DataFormatException) {
        return null
    } finally {
        inflater.end()
    }
    return GreyImage(width, height, unfiltered(raw, width, height) ?: return null)
}

/**
 * The rows of a grey PNG of one byte a pixel without their filters (PNG specification, 9), a loop
 * of its own for each filter: this runs on the 16 megapixels of a page in black and white.
 */
private fun unfiltered(raw: ByteArray, width: Int, height: Int): ByteArray? {
    val pixels = ByteArray(width * height)
    for (y in 0 until height) {
        val source = y * (width + 1) + 1
        val row = y * width
        val above = row - width
        when (raw[source - 1].toInt()) {
            0 -> System.arraycopy(raw, source, pixels, row, width)
            1 -> {
                var left = 0
                for (x in 0 until width) {
                    left = (raw[source + x] + left) and 0xFF
                    pixels[row + x] = left.toByte()
                }
            }
            2 ->
                if (y == 0) {
                    System.arraycopy(raw, source, pixels, row, width)
                } else {
                    for (x in 0 until width) {
                        pixels[row + x] = (raw[source + x] + pixels[above + x]).toByte()
                    }
                }
            3 -> {
                var left = 0
                for (x in 0 until width) {
                    val up = if (y > 0) pixels[above + x].toInt() and 0xFF else 0
                    left = (raw[source + x] + ((left + up) shr 1)) and 0xFF
                    pixels[row + x] = left.toByte()
                }
            }
            4 -> {
                var left = 0
                var upLeft = 0
                for (x in 0 until width) {
                    val up = if (y > 0) pixels[above + x].toInt() and 0xFF else 0
                    left = (raw[source + x] + paeth(left, up, upLeft)) and 0xFF
                    pixels[row + x] = left.toByte()
                    upLeft = up
                }
            }
            else -> return null
        }
    }
    return pixels
}

private fun paeth(a: Int, b: Int, c: Int): Int {
    val p = a + b - c
    val pa = abs(p - a)
    val pb = abs(p - b)
    val pc = abs(p - c)
    return if (pa <= pb && pa <= pc) a else if (pb <= pc) b else c
}

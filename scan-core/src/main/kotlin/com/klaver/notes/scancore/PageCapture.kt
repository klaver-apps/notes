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
package com.klaver.notes.scancore

// Adapted by Notes from FairScan v2.4.0 (commit 1f0fce5): `extractDocumentFromBitmap` and
// `encodeImage` of `app/…/platform/ImageProcessor.kt`, `ExportQuality` of
// `app/…/domain/ExportQuality.kt`; on a Mat decoded from the photo, without Android, so that both
// apps make the same page from the same photo.

import org.fairscan.imageprocessing.ColorMode
import org.fairscan.imageprocessing.ImageEncoding
import org.fairscan.imageprocessing.ImageSize
import org.fairscan.imageprocessing.Mask
import org.fairscan.imageprocessing.Mode
import org.fairscan.imageprocessing.OpticalMeasures
import org.fairscan.imageprocessing.Quad
import org.fairscan.imageprocessing.autoColorMode
import org.fairscan.imageprocessing.detectDocumentQuad
import org.fairscan.imageprocessing.encodeJpeg
import org.fairscan.imageprocessing.encodePng
import org.fairscan.imageprocessing.extractDocument
import org.fairscan.imageprocessing.resizeForMaxPixels
import org.fairscan.imageprocessing.rotate
import org.fairscan.imageprocessing.scaledTo
import org.opencv.core.Mat
import org.opencv.core.MatOfByte
import org.opencv.imgcodecs.Imgcodecs

/**
 * The qualities of an image of a page (`ExportQuality` of FairScan): the page kept in a document is
 * made in [HIGH] (D31), the export chooses one (14, 15).
 */
enum class ScanQuality(val jpegQuality: Int, private val maxPixels: Long) {
    LOW(jpegQuality = 60, maxPixels = 1_000_000),
    BALANCED(jpegQuality = 75, maxPixels = 2_000_000),
    HIGH(jpegQuality = 80, maxPixels = 4_000_000);

    /** At most this many pixels: four times more in black and white (one bit a pixel). */
    fun maxPixels(colorMode: ColorMode): Long =
        if (colorMode == ColorMode.BLACK_AND_WHITE) maxPixels * 4 else maxPixels
}

/** A page encoded: JPEG, or PNG in black and white. */
class EncodedPage(val bytes: ByteArray, val encoding: ImageEncoding) {
    /** The extension of its file, without the dot. */
    val extension: String
        get() = encoding.fileNameExtension.removePrefix(".")
}

/**
 * What a photo gave: the page and how it was made.
 *
 * @property quad the frame of the page on the photo, each point from 0 to 1, before rotation;
 *   `null`: no page was found, the page is the whole photo
 * @property autoColorMode the colour mode the photo calls for, which made the page
 */
class CapturedPage(val page: EncodedPage, val quad: Quad?, val autoColorMode: ColorMode)

/**
 * A photo decoded as its pixels are stored, **its EXIF orientation ignored**: the rotation of a
 * page (that of the camera, then those of the user) is always counted from these pixels. A photo of
 * the camera may say its orientation in its EXIF as well: decoded with it, it would be turned
 * twice. Decodes in BGR, as the rest of the module expects.
 */
fun decodeOriginal(bytes: ByteArray): Mat {
    val source = MatOfByte(*bytes)
    val decoded =
        Imgcodecs.imdecode(source, Imgcodecs.IMREAD_COLOR or Imgcodecs.IMREAD_IGNORE_ORIENTATION)
    source.release()
    if (decoded.empty()) {
        decoded.release()
        throw IllegalArgumentException("Not an image")
    }
    return decoded
}

/**
 * The page of the photo [original] (BGR, [decodeOriginal]), as the camera of FairScan makes it: the
 * frame of the page is found on the [mask] of the segmentation (`null`: none), the page is
 * straightened, enhanced in the colour mode the photo calls for and turned by [rotationDegrees] (0,
 * 90, 180, 270, clockwise). Without a frame, the page is the whole photo, only reduced and turned.
 *
 * @param quality [ScanQuality.HIGH] for the page kept in a document (D31)
 * @param mode [Mode.IMPORT] for an image imported (of the gallery, shared to the app): its frame is
 *   kept only when it is sure ([importedPageQuad]), else the page is the whole image
 */
fun processCapture(
    original: Mat,
    mask: Mask?,
    rotationDegrees: Int,
    quality: ScanQuality = ScanQuality.HIGH,
    opticalMeasures: OpticalMeasures? = null,
    mode: Mode = Mode.CAPTURE,
): CapturedPage {
    val width = original.width()
    val height = original.height()
    val quadInMask = mask?.let {
        if (mode == Mode.IMPORT) importedPageQuad(it, original)
        else detectDocumentQuad(it, ImageSize(width, height), Mode.CAPTURE)
    }
    if (mask == null || quadInMask == null) {
        // No document detected
        val resized = resizeForMaxPixels(original, quality.maxPixels(ColorMode.COLOR).toDouble())
        val page = rotate(resized, rotationDegrees)
        resized.release()
        return try {
            CapturedPage(encodePage(page, ColorMode.COLOR, quality), null, ColorMode.COLOR)
        } finally {
            page.release()
        }
    }
    val quad = quadInMask.scaledTo(mask.width, mask.height, width, height)
    val autoColorMode = autoColorMode(original, mask, quad)
    val page =
        extractDocument(
            original,
            quad,
            rotationDegrees,
            autoColorMode,
            autoColorMode,
            quality.maxPixels(autoColorMode),
            opticalMeasures,
        )
    return try {
        CapturedPage(
            encodePage(page, autoColorMode, quality),
            quad.scaledTo(width, height, 1, 1),
            autoColorMode,
        )
    } finally {
        page.release()
    }
}

/** [image] encoded for [colorMode]: PNG in black and white, else JPEG of [quality]. */
fun encodePage(image: Mat, colorMode: ColorMode, quality: ScanQuality): EncodedPage =
    if (colorMode == ColorMode.BLACK_AND_WHITE) EncodedPage(encodePng(image), ImageEncoding.PNG)
    else EncodedPage(encodeJpeg(image, quality.jpegQuality), ImageEncoding.JPEG)

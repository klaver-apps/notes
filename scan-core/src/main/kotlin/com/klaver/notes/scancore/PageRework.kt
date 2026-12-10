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

// Adapted by Notes from FairScan v2.4.0 (commit 1f0fce5): `processedImage` of
// `app/…/platform/ImageProcessor.kt` (a page made again from its photo and its settings, by
// `ImageRepository.updatePage`), on a Mat decoded from the photo, without Android, so that both
// apps
// make the same page from the same photo and the same settings (sous-étapes 11 and 19 of
// `archive/document-scanning`).

import org.fairscan.imageprocessing.ColorMode
import org.fairscan.imageprocessing.ImageSize
import org.fairscan.imageprocessing.Mask
import org.fairscan.imageprocessing.Mode
import org.fairscan.imageprocessing.OpticalMeasures
import org.fairscan.imageprocessing.Point
import org.fairscan.imageprocessing.Quad
import org.fairscan.imageprocessing.detectDocumentQuad
import org.fairscan.imageprocessing.extractDocument
import org.fairscan.imageprocessing.resizeForMaxPixels
import org.fairscan.imageprocessing.rotate
import org.fairscan.imageprocessing.scaledTo
import org.opencv.core.Mat

/** The frame of a whole image, each point from 0 to 1 ("Whole image" of the crop). */
val WHOLE_IMAGE: Quad = Quad(Point(0.0, 0.0), Point(1.0, 0.0), Point(1.0, 1.0), Point(0.0, 1.0))

/**
 * The page of the photo [original] (BGR, [decodeOriginal]) made again from its settings, after a
 * crop, a rotation or a colour mode changed: the same page [processCapture] makes from the same
 * photo with the same settings.
 *
 * @param quad the frame of the page on the photo, each point from 0 to 1, before rotation; `null`:
 *   no frame (the camera found none), the whole photo
 * @param rotationDegrees 0, 90, 180 or 270, clockwise: that of the shot plus those of the user
 * @param colorMode the colour mode the user chose; `null`: automatic, [autoColorMode]
 * @param autoColorMode the colour mode the photo called for (`PageSettings.autoColorMode`)
 * @param quality [ScanQuality.HIGH] for the page kept in a document (D31)
 */
fun reworkPage(
    original: Mat,
    quad: Quad?,
    rotationDegrees: Int,
    colorMode: ColorMode?,
    autoColorMode: ColorMode?,
    quality: ScanQuality = ScanQuality.HIGH,
    opticalMeasures: OpticalMeasures? = null,
): EncodedPage {
    val width = original.width()
    val height = original.height()
    if (quad == null && colorMode == null) {
        // As the camera made it without a frame: the whole photo, only reduced and turned
        val resized = resizeForMaxPixels(original, quality.maxPixels(ColorMode.COLOR).toDouble())
        val page = rotate(resized, rotationDegrees)
        resized.release()
        return try {
            encodePage(page, ColorMode.COLOR, quality)
        } finally {
            page.release()
        }
    }
    val mode = colorMode ?: autoColorMode ?: ColorMode.COLOR
    val page =
        extractDocument(
            original,
            (quad ?: WHOLE_IMAGE).scaledTo(1, 1, width, height),
            rotationDegrees,
            mode,
            autoColorMode ?: mode,
            quality.maxPixels(mode),
            opticalMeasures,
        )
    return try {
        encodePage(page, mode, quality)
    } finally {
        page.release()
    }
}

/**
 * The frame of the page found on the [mask] of the segmentation of a photo of [width] × [height]
 * pixels ("Detect" of the crop), each point from 0 to 1; `null` when there is none.
 */
fun detectPage(mask: Mask, width: Int, height: Int): Quad? =
    detectDocumentQuad(mask, ImageSize(width, height), Mode.CAPTURE)
        ?.scaledTo(mask.width, mask.height, 1, 1)

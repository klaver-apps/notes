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

// Adapted by Notes from FairScan v2.4.0 (commit 1f0fce5): `constrainToMaxFormat` and the size of a
// page of `writePdfFromJpegs` (`app/…/platform/AndroidPdfWriter.kt`), `estimatedDimensions` of
// `PageToExport` (`app/…/domain/ExportPreparation.kt`); without Android, for both apps.

import org.fairscan.imageprocessing.EstimatedDimensions
import org.fairscan.imageprocessing.OpticalMeasures
import org.fairscan.imageprocessing.PaperFormats
import org.fairscan.imageprocessing.Quad
import org.fairscan.imageprocessing.estimateRealDimensions
import org.fairscan.imageprocessing.scaledTo

/** The size of a page of a PDF, in points (72 to the inch). */
data class PdfPageSize(val width: Float, val height: Float)

/** PDF has 72 points to the inch, 25.4 mm. */
private const val POINTS_PER_MM = 72f / 25.4f

/**
 * The physical size of a page cut from a photo, in millimetres, when the photo says it (its frame
 * and its optical measures: focal length, sensor, distance), snapped to a paper format when close;
 * `null` otherwise (then the page takes the size of an A4 sheet on its longer side: [pdfPageSize]).
 *
 * @param quad the frame of the page on the photo, each point from 0 to 1, before rotation
 * @param rotation the rotation of the page, degrees clockwise: 90 and 270 swap the sides
 */
fun physicalPageSize(
    quad: Quad,
    sourceWidth: Int,
    sourceHeight: Int,
    opticalMeasures: OpticalMeasures?,
    rotation: Int,
): EstimatedDimensions.Physical? {
    if (sourceWidth <= 0 || sourceHeight <= 0) return null
    val inPixels = quad.scaledTo(1.0, 1.0, sourceWidth.toDouble(), sourceHeight.toDouble())
    val dimensions =
        estimateRealDimensions(inPixels, sourceWidth, sourceHeight, opticalMeasures)
            .snapToStandardFormat() as? EstimatedDimensions.Physical ?: return null
    val turned = ((rotation % 360) + 360) % 360
    return if (turned == 90 || turned == 270) {
        EstimatedDimensions.Physical(dimensions.heightMm, dimensions.widthMm)
    } else {
        dimensions
    }
}

/**
 * The size in the PDF of a page of [imageWidth] × [imageHeight] pixels: its [physical] size when
 * known, else the size of an A4 sheet on its longer side; both brought within an A4 and a Letter
 * sheet ([constrainToMaxFormat]).
 */
fun pdfPageSize(
    imageWidth: Int,
    imageHeight: Int,
    physical: EstimatedDimensions.Physical? = null,
): PdfPageSize {
    val (widthMm, heightMm) =
        if (physical != null) {
            constrainToMaxFormat(physical.widthMm, physical.heightMm)
        } else {
            // No physical dimensions available
            val maxDimMm = PaperFormats.A4.heightMm
            val scalePxToMm = maxDimMm / maxOf(imageWidth, imageHeight).coerceAtLeast(1)
            constrainToMaxFormat(imageWidth * scalePxToMm, imageHeight * scalePxToMm)
        }
    return PdfPageSize(widthMm.toFloat() * POINTS_PER_MM, heightMm.toFloat() * POINTS_PER_MM)
}

/**
 * [widthMm] × [heightMm] made smaller, its ratio kept, until its longer side is at most the height
 * of an A4 sheet and its shorter side at most the width of a Letter sheet; unchanged if it is
 * already within.
 */
fun constrainToMaxFormat(widthMm: Double, heightMm: Double): Pair<Double, Double> {
    val maxDim = 297.0 // A4 height
    val minDim = 215.9 // Letter width

    val scale = minOf(maxDim / maxOf(widthMm, heightMm), minDim / minOf(widthMm, heightMm), 1.0)
    return widthMm * scale to heightMm * scale
}

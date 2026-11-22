package com.klaver.notes.data.document.scan

import com.klaver.notes.shared.model.PageColorMode
import com.klaver.notes.shared.model.PagePoint
import com.klaver.notes.shared.model.PageQuad
import com.klaver.notes.shared.model.PageSettings
import org.fairscan.imageprocessing.CameraIntrinsics
import org.fairscan.imageprocessing.ColorMode
import org.fairscan.imageprocessing.OpticalMeasures
import org.fairscan.imageprocessing.Point
import org.fairscan.imageprocessing.Quad

/*
 * The settings of a page (`PageSettings` of `:shared`, which has no OpenCV) to and from the types of
 * the image processing (`:scan-core`).
 */

fun Quad.toPageQuad(): PageQuad =
    PageQuad(
        topLeft.toPagePoint(),
        topRight.toPagePoint(),
        bottomRight.toPagePoint(),
        bottomLeft.toPagePoint(),
    )

fun PageQuad.toQuad(): Quad =
    Quad(topLeft.toPoint(), topRight.toPoint(), bottomRight.toPoint(), bottomLeft.toPoint())

private fun Point.toPagePoint() = PagePoint(x, y)

private fun PagePoint.toPoint() = Point(x, y)

fun ColorMode.toPageColorMode(): PageColorMode =
    when (this) {
        ColorMode.COLOR -> PageColorMode.COLOR
        ColorMode.GRAYSCALE -> PageColorMode.GRAYSCALE
        ColorMode.BLACK_AND_WHITE -> PageColorMode.BLACK_AND_WHITE
    }

fun PageColorMode.toColorMode(): ColorMode =
    when (this) {
        PageColorMode.COLOR -> ColorMode.COLOR
        PageColorMode.GRAYSCALE -> ColorMode.GRAYSCALE
        PageColorMode.BLACK_AND_WHITE -> ColorMode.BLACK_AND_WHITE
    }

/** These settings with the optical measures of the shot ([OpticalMeasures]), `null` kept. */
fun PageSettings.withOptics(optics: OpticalMeasures?): PageSettings =
    if (optics == null) this
    else
        copy(
            focalLength = optics.cameraIntrinsics.focalLength,
            sensorWidth = optics.cameraIntrinsics.sensorWidth,
            subjectDistance = optics.subjectDistance,
        )

/** The optical measures these settings keep, `null` without the focal length or the sensor. */
fun PageSettings.opticalMeasures(): OpticalMeasures? {
    val focal = focalLength ?: return null
    val sensor = sensorWidth ?: return null
    return OpticalMeasures(CameraIntrinsics(focal, sensor), subjectDistance)
}

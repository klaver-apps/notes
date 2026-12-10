package com.klaver.notes.scancore

import java.io.File
import kotlin.math.abs
import org.assertj.core.api.Assertions.assertThat
import org.fairscan.imageprocessing.Point
import org.fairscan.imageprocessing.Quad
import org.junit.BeforeClass
import org.junit.Test
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.MatOfPoint
import org.opencv.core.Scalar
import org.opencv.imgcodecs.Imgcodecs
import org.opencv.imgproc.Imgproc

/**
 * "Detect" of the crop on the computer (sous-étape 19 of `archive/document-scanning`, D10): the
 * page found on a photo by classical OpenCV, without the segmentation model of the phone. On the
 * photos of reference of FairScan, the frame is the one the phone finds with its model (measured on
 * the Pixel 7 by `DocumentReworkInstrumentedTest`), to a few hundredths of the photo.
 */
class PageDetectionTest {

    companion object {
        @JvmStatic
        @BeforeClass
        fun load() {
            OpenCvTestLibrary.load()
        }

        /**
         * The frames the phone found on the photos of reference (LiteRT then `detectPage`, logged
         * by `PageReworkDeviceTest` on the Pixel 7, 2026-11-22).
         */
        val PHONE_IMG01 =
            Quad(
                Point(0.2099, 0.2344),
                Point(0.7952, 0.2049),
                Point(0.8656, 0.8906),
                Point(0.1638, 0.8906),
            )

        val PHONE_IMG02 =
            Quad(
                Point(0.1387, 0.1545),
                Point(0.8137, 0.1005),
                Point(0.9183, 0.8755),
                Point(0.1967, 0.9051),
            )
    }

    private fun reference(name: String): Mat =
        decodeOriginal(javaClass.getResourceAsStream("/scan/$name")!!.use { it.readBytes() })

    private fun Quad.corners() = listOf(topLeft, topRight, bottomRight, bottomLeft)

    private fun assertClose(actual: Quad?, expected: Quad, tolerance: Double) {
        assertThat(actual).describedAs("no page found").isNotNull()
        actual!!.corners().zip(expected.corners()).forEach { (point, wanted) ->
            assertThat(abs(point.x - wanted.x)).describedAs("$point, $wanted").isLessThan(tolerance)
            assertThat(abs(point.y - wanted.y)).describedAs("$point, $wanted").isLessThan(tolerance)
        }
    }

    /** The photo with the frame found drawn on it, in build/test-images (to look at). */
    private fun debugImage(name: String, photo: Mat, quad: Quad?) {
        val copy = photo.clone()
        if (quad != null) {
            val points =
                quad.corners().map {
                    org.opencv.core.Point(it.x * photo.width(), it.y * photo.height())
                }
            Imgproc.polylines(
                copy,
                listOf(MatOfPoint(*points.toTypedArray())),
                true,
                Scalar(80.0, 220.0, 90.0),
                4,
            )
        }
        val folder = File("build/test-images/detection").apply { mkdirs() }
        Imgcodecs.imwrite(File(folder, "$name.jpg").path, copy)
        copy.release()
    }

    @Test
    fun theSheetOfTheSyntheticPhotoIsFound() {
        val photo = sheetPhoto()
        val quad = findPageOnPhoto(photo)
        debugImage("synthetic", photo, quad)
        val sheet = SHEET.map { Point(it.x, it.y) }
        assertClose(quad, Quad(sheet[0], sheet[1], sheet[2], sheet[3]), 0.02)
    }

    @Test
    fun thePageOfTheFirstPhotoOfReferenceIsTheOneThePhoneFinds() {
        val photo = reference("fairscan-img01.jpg")
        val quad = findPageOnPhoto(photo)
        debugImage("fairscan-img01", photo, quad)
        assertClose(quad, PHONE_IMG01, 0.03)
    }

    @Test
    fun thePageOfTheSecondPhotoOfReferenceIsTheOneThePhoneFinds() {
        // A magazine on a red cloth, another magazine beside it
        val photo = reference("fairscan-img02.jpg")
        val quad = findPageOnPhoto(photo)
        debugImage("fairscan-img02", photo, quad)
        assertClose(quad, PHONE_IMG02, 0.03)
    }

    @Test
    fun aPhotoWithoutAPageGivesNothing() {
        val plain = Mat(900, 1200, CvType.CV_8UC3, Scalar(60.0, 90.0, 120.0))
        assertThat(findPageOnPhoto(plain)).isNull()
        val noise = Mat(900, 1200, CvType.CV_8UC3)
        org.opencv.core.Core.randu(noise, 0.0, 255.0)
        assertThat(findPageOnPhoto(noise)).isNull()
    }

    @Test
    fun aPhotoThatIsAllPageGivesNothingRatherThanItsBorder() {
        // A page photographed so close that it fills the photo: the whole image is already there
        val page = Mat(1400, 1000, CvType.CV_8UC3, Scalar(245.0, 245.0, 245.0))
        for (line in 0 until 30) {
            val y = 100.0 + line * 40
            Imgproc.line(
                page,
                org.opencv.core.Point(80.0, y),
                org.opencv.core.Point(900.0, y),
                Scalar(40.0, 40.0, 40.0),
                3,
            )
        }
        val quad = findPageOnPhoto(page)
        // Never a frame of the lines of text alone, which would cut the page
        if (quad != null) assertThat(area(quad)).isGreaterThan(0.6)
    }

    private fun area(quad: Quad): Double {
        val p = quad.corners()
        var sum = 0.0
        for (i in p.indices) sum += p[i].x * p[(i + 1) % 4].y - p[(i + 1) % 4].x * p[i].y
        return abs(sum) / 2
    }
}

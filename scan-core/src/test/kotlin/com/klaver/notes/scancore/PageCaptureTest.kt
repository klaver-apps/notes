package com.klaver.notes.scancore

import java.io.ByteArrayOutputStream
import kotlin.math.abs
import org.assertj.core.api.Assertions.assertThat
import org.fairscan.imageprocessing.ImageEncoding
import org.fairscan.imageprocessing.Mode
import org.fairscan.imageprocessing.decodeJpegOrPng
import org.fairscan.imageprocessing.encodeJpeg
import org.junit.BeforeClass
import org.junit.Test
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.Point
import org.opencv.core.Scalar
import org.opencv.imgproc.Imgproc

/**
 * The page made from a photo of the camera (sous-étape 10 of `archive/document-scanning`), the same
 * on both apps: found on the mask of the segmentation, straightened, turned; the whole photo
 * without a frame; the EXIF orientation of the photo never applied on top of its rotation.
 */
class PageCaptureTest {

    companion object {
        @JvmStatic
        @BeforeClass
        fun load() {
            OpenCvTestLibrary.load()
        }
    }

    @Test
    fun thePageIsFoundStraightenedAndTurned() {
        val page = processCapture(sheetPhoto(), SheetMask(), rotationDegrees = 90)

        val quad = requireNotNull(page.quad)
        val found = listOf(quad.topLeft, quad.topRight, quad.bottomRight, quad.bottomLeft)
        // The frame is that of the sheet, on the photo, before rotation
        found.zip(SHEET).forEach { (point, expected) ->
            assertThat(abs(point.x - expected.x)).isLessThan(0.03)
            assertThat(abs(point.y - expected.y)).isLessThan(0.03)
        }
        assertThat(page.page.encoding).isEqualTo(ImageEncoding.JPEG)
        val image = decodeJpegOrPng(page.page.bytes)
        // A portrait sheet turned by 90°: wider than high
        assertThat(image.width()).isGreaterThan(image.height())
        assertThat(image.width().toLong() * image.height())
            .isLessThanOrEqualTo(ScanQuality.HIGH.maxPixels(page.autoColorMode))
    }

    @Test
    fun withoutAFrameThePageIsTheWholePhotoTurned() {
        val page = processCapture(sheetPhoto(), mask = null, rotationDegrees = 90)

        assertThat(page.quad).isNull()
        val image = decodeJpegOrPng(page.page.bytes)
        assertThat(image.width()).isEqualTo(PHOTO_HEIGHT)
        assertThat(image.height()).isEqualTo(PHOTO_WIDTH)
    }

    // ---------------------------------------------------------------------------------------
    // An imported image (A9 of sous-étape 21b, Q1 answered): its frame kept only when it is sure,
    // sharp and clearly smaller than the image, else the whole image
    // ---------------------------------------------------------------------------------------

    /** A page that fills the image, without a border: text from top to bottom. */
    private fun pageFillingTheImage(): Mat {
        val image = Mat(PHOTO_HEIGHT, PHOTO_WIDTH, CvType.CV_8UC3, Scalar(245.0, 245.0, 245.0))
        for (line in 0 until 24) {
            val y = PHOTO_HEIGHT * (0.08 + line * 0.035)
            Imgproc.line(
                image,
                Point(PHOTO_WIDTH * 0.06, y),
                Point(PHOTO_WIDTH * 0.9, y),
                Scalar(30.0, 30.0, 30.0),
                3,
            )
        }
        return image
    }

    /** What the segmentation gave on such an image: the block of text, unsure, the margins half. */
    private val textBlock =
        listOf(Point(0.12, 0.1), Point(0.86, 0.12), Point(0.85, 0.9), Point(0.1, 0.88))

    @Test
    fun anImportedPageWithoutASureFrameIsTheWholeImage() {
        val mask = ProbabilityTestMask(textBlock, inside = 0.7, outside = 0.4)

        val page =
            processCapture(pageFillingTheImage(), mask, rotationDegrees = 0, mode = Mode.IMPORT)

        assertThat(page.quad).isNull()
        val image = decodeJpegOrPng(page.page.bytes)
        assertThat(image.width()).isEqualTo(PHOTO_WIDTH)
        assertThat(image.height()).isEqualTo(PHOTO_HEIGHT)
    }

    /**
     * What the segmentation of the phone gave on a page alone (`seite-deutsch.jpg` of 21b): a part
     * of the page, sure of itself (0.92 in it, 0.004 out of it, 17 % of the image), its outline
     * drawn across the paper and the text (22 % on edges, against 84 and 91 % for photos of a sheet
     * on a table).
     */
    @Test
    fun anImportedPageWhoseSureFrameHasNoBorderIsTheWholeImage() {
        val part = listOf(Point(0.09, 0.1), Point(0.73, 0.1), Point(0.47, 0.46), Point(0.06, 0.35))
        val mask = ProbabilityTestMask(part, inside = 0.92, outside = 0.004)

        val page =
            processCapture(pageFillingTheImage(), mask, rotationDegrees = 0, mode = Mode.IMPORT)

        assertThat(page.quad).isNull()
    }

    @Test
    fun anImportedPageWhoseFrameIsAlmostTheWholeImageIsTheWholeImage() {
        val almostAll =
            listOf(Point(0.02, 0.02), Point(0.98, 0.03), Point(0.97, 0.98), Point(0.03, 0.97))
        val mask = ProbabilityTestMask(almostAll, inside = 0.99, outside = 0.01)

        val page = processCapture(sheetPhoto(), mask, rotationDegrees = 0, mode = Mode.IMPORT)

        assertThat(page.quad).isNull()
    }

    @Test
    fun anImportedPhotoOfASheetKeepsItsSureFrame() {
        val mask = ProbabilityTestMask(SHEET, inside = 0.98, outside = 0.02)

        val page = processCapture(sheetPhoto(), mask, rotationDegrees = 0, mode = Mode.IMPORT)

        val quad = requireNotNull(page.quad)
        listOf(quad.topLeft, quad.topRight, quad.bottomRight, quad.bottomLeft).zip(SHEET).forEach {
            (point, expected) ->
            assertThat(abs(point.x - expected.x)).isLessThan(0.03)
            assertThat(abs(point.y - expected.y)).isLessThan(0.03)
        }
    }

    @Test
    fun aPhotoOfTheCameraKeepsItsFrameAsBefore() {
        // The camera: the frame found on the same unsure mask is kept (the user frames the sheet)
        val mask = ProbabilityTestMask(textBlock, inside = 0.7, outside = 0.4)

        val page = processCapture(pageFillingTheImage(), mask, rotationDegrees = 0)

        assertThat(page.quad).isNotNull()
    }

    @Test
    fun theHighQualityKeepsAtMostFourMillionPixels() {
        val large = Mat()
        Imgproc.resize(sheetPhoto(), large, org.opencv.core.Size(4000.0, 3000.0))

        val page = processCapture(large, mask = null, rotationDegrees = 0)

        val image = decodeJpegOrPng(page.page.bytes)
        assertThat(image.width().toLong() * image.height()).isLessThanOrEqualTo(4_000_000)
        assertThat(image.width().toLong() * image.height()).isGreaterThan(3_900_000)
    }

    @Test
    fun theOrientationOfTheExifIsIgnored() {
        // A photo of the camera that says "turn by 90°" in its EXIF: the rotation of the page
        // already counts it, decoded with it the page would be turned twice
        val jpeg = withExifOrientation(encodeJpeg(sheetPhoto(), 90), orientation = 6)
        assertThat(decodeJpegOrPng(jpeg).width())
            .isEqualTo(PHOTO_HEIGHT) // what OpenCV does by default

        val decoded = decodeOriginal(jpeg)

        assertThat(decoded.width()).isEqualTo(PHOTO_WIDTH)
        assertThat(decoded.height()).isEqualTo(PHOTO_HEIGHT)
    }

    /** [jpeg] with an EXIF segment that holds only its orientation (1 to 8). */
    private fun withExifOrientation(jpeg: ByteArray, orientation: Int): ByteArray {
        val tiff =
            byteArrayOf(
                'I'.code.toByte(),
                'I'.code.toByte(),
                42,
                0,
                8,
                0,
                0,
                0, // header, IFD at 8
                1,
                0, // one entry
                0x12,
                0x01,
                3,
                0,
                1,
                0,
                0,
                0,
                orientation.toByte(),
                0,
                0,
                0, // orientation, SHORT
                0,
                0,
                0,
                0, // no next IFD
            )
        val payload = "Exif".toByteArray() + byteArrayOf(0, 0) + tiff
        val length = payload.size + 2
        val segment =
            byteArrayOf(0xFF.toByte(), 0xE1.toByte(), (length shr 8).toByte(), length.toByte()) +
                payload
        val out = ByteArrayOutputStream()
        out.write(jpeg, 0, 2) // SOI
        out.write(segment)
        out.write(jpeg, 2, jpeg.size - 2)
        return out.toByteArray()
    }
}

package com.klaver.notes.scancore

import java.io.ByteArrayOutputStream
import kotlin.math.abs
import org.assertj.core.api.Assertions.assertThat
import org.fairscan.imageprocessing.ImageEncoding
import org.fairscan.imageprocessing.decodeJpegOrPng
import org.fairscan.imageprocessing.encodeJpeg
import org.junit.BeforeClass
import org.junit.Test
import org.opencv.core.Mat
import org.opencv.imgproc.Imgproc

/**
 * The page made from a photo of the camera (sous-étape 10 of `feat/document-scanning`), the same on
 * both apps: found on the mask of the segmentation, straightened, turned; the whole photo without a
 * frame; the EXIF orientation of the photo never applied on top of its rotation.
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

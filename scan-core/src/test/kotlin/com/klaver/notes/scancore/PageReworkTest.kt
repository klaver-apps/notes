package com.klaver.notes.scancore

import kotlin.math.abs
import org.assertj.core.api.Assertions.assertThat
import org.fairscan.imageprocessing.ColorMode
import org.fairscan.imageprocessing.ImageEncoding
import org.fairscan.imageprocessing.Point
import org.fairscan.imageprocessing.Quad
import org.fairscan.imageprocessing.decodeJpegOrPng
import org.junit.BeforeClass
import org.junit.Test
import org.opencv.core.Core
import org.opencv.core.Mat

/**
 * A page made again from its photo and its settings (sous-étape 11 of `archive/document-scanning`):
 * crop, rotation, colour mode; the same page as the camera made with the same settings, so that the
 * phone and the computer (19) make the same page.
 */
class PageReworkTest {

    companion object {
        @JvmStatic
        @BeforeClass
        fun load() {
            OpenCvTestLibrary.load()
        }
    }

    /** The mean difference of two images of the same size, from 0 to 255. */
    private fun difference(first: Mat, second: Mat): Double {
        val diff = Mat()
        Core.absdiff(first, second, diff)
        val mean = Core.mean(diff).`val`
        diff.release()
        return mean.take(first.channels()).average()
    }

    @Test
    fun withTheSettingsOfTheCameraThePageIsTheSameAsTheCameraMade() {
        val photo = sheetPhoto()
        val captured = processCapture(photo, SheetMask(), rotationDegrees = 90)

        val page =
            reworkPage(
                photo,
                captured.quad,
                rotationDegrees = 90,
                colorMode = null,
                autoColorMode = captured.autoColorMode,
            )

        val made = decodeJpegOrPng(captured.page.bytes)
        val again = decodeJpegOrPng(page.bytes)
        assertThat(page.encoding).isEqualTo(captured.page.encoding)
        assertThat(again.width()).isEqualTo(made.width())
        assertThat(again.height()).isEqualTo(made.height())
        assertThat(difference(made, again)).isLessThan(1.0)
    }

    @Test
    fun aRotationTurnsThePage() {
        val photo = sheetPhoto()
        val captured = processCapture(photo, SheetMask(), rotationDegrees = 0)
        val upright = decodeJpegOrPng(captured.page.bytes)

        val page = reworkPage(photo, captured.quad, 90, null, captured.autoColorMode)

        val turned = decodeJpegOrPng(page.bytes)
        assertThat(turned.width()).isEqualTo(upright.height())
        assertThat(turned.height()).isEqualTo(upright.width())
    }

    @Test
    fun aFrameCropsThePage() {
        val photo = sheetPhoto()
        val whole = decodeJpegOrPng(reworkPage(photo, WHOLE_IMAGE, 0, ColorMode.COLOR, null).bytes)

        val half =
            Quad(Point(0.0, 0.0), Point(0.5, 0.0), Point(0.5, 1.0), Point(0.0, 1.0))
                .let { reworkPage(photo, it, 0, ColorMode.COLOR, null) }
                .let { decodeJpegOrPng(it.bytes) }

        assertThat(whole.width()).isEqualTo(PHOTO_WIDTH)
        assertThat(whole.height()).isEqualTo(PHOTO_HEIGHT)
        assertThat(abs(half.width() - PHOTO_WIDTH / 2)).isLessThanOrEqualTo(2)
        assertThat(abs(half.height() - PHOTO_HEIGHT)).isLessThanOrEqualTo(2)
    }

    @Test
    fun blackAndWhiteIsAPngAndGrayHasNoColour() {
        val photo = sheetPhoto()
        val captured = processCapture(photo, SheetMask(), rotationDegrees = 0)

        val blackAndWhite =
            reworkPage(photo, captured.quad, 0, ColorMode.BLACK_AND_WHITE, captured.autoColorMode)
        val gray = reworkPage(photo, captured.quad, 0, ColorMode.GRAYSCALE, captured.autoColorMode)

        assertThat(blackAndWhite.encoding).isEqualTo(ImageEncoding.PNG)
        assertThat(gray.encoding).isEqualTo(ImageEncoding.JPEG)
        val image = decodeJpegOrPng(gray.bytes)
        val channels = ArrayList<Mat>().also { Core.split(image, it) }
        if (channels.size == 3) {
            assertThat(difference(channels[0], channels[1])).isLessThan(1.0)
            assertThat(difference(channels[1], channels[2])).isLessThan(1.0)
        }
    }

    @Test
    fun withoutAFrameNorAColourThePageIsThePhotoAsTheCameraMadeIt() {
        val photo = sheetPhoto()
        val captured = processCapture(photo, mask = null, rotationDegrees = 90)

        val page = reworkPage(photo, null, 90, null, captured.autoColorMode)

        assertThat(page.bytes).isEqualTo(captured.page.bytes)
    }

    @Test
    fun aColourChosenWithoutAFrameWorksTheWholePhoto() {
        val photo = sheetPhoto()

        val page = reworkPage(photo, null, 0, ColorMode.GRAYSCALE, ColorMode.COLOR)

        val image = decodeJpegOrPng(page.bytes)
        assertThat(image.width()).isEqualTo(PHOTO_WIDTH)
        assertThat(image.height()).isEqualTo(PHOTO_HEIGHT)
    }

    @Test
    fun detectFindsTheSheet() {
        val quad = requireNotNull(detectPage(SheetMask(), PHOTO_WIDTH, PHOTO_HEIGHT))

        listOf(quad.topLeft, quad.topRight, quad.bottomRight, quad.bottomLeft).zip(SHEET).forEach {
            (point, expected) ->
            assertThat(abs(point.x - expected.x)).isLessThan(0.03)
            assertThat(abs(point.y - expected.y)).isLessThan(0.03)
        }
    }
}

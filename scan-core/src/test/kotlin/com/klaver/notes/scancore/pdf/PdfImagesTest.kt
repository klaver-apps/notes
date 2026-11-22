package com.klaver.notes.scancore.pdf

import com.klaver.notes.scancore.OpenCvTestLibrary
import com.klaver.notes.scancore.ScanQuality
import com.klaver.notes.scancore.reworkPage
import com.klaver.notes.scancore.sheetPhoto
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.fairscan.imageprocessing.ColorMode
import org.fairscan.imageprocessing.ImageEncoding
import org.fairscan.imageprocessing.encodeJpeg
import org.fairscan.imageprocessing.encodePng
import org.fairscan.imageprocessing.packBitsMsbFirst
import org.junit.BeforeClass
import org.junit.Test
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.MatOfByte
import org.opencv.core.MatOfInt
import org.opencv.core.Scalar
import org.opencv.imgcodecs.Imgcodecs
import org.opencv.imgproc.Imgproc

/**
 * The images of the pages of the PDF of a document (sous-étape 14): in high quality the page kept
 * by the app as it is, without OpenCV; in a lower quality made again, smaller.
 */
class PdfImagesTest {

    companion object {
        @JvmStatic
        @BeforeClass
        fun load() {
            OpenCvTestLibrary.load()
        }
    }

    private var loads = 0
    private val images = PdfImages { loads++ }

    /** A photo-like image: noise, which a JPEG can't make small. */
    private fun noise(width: Int, height: Int, type: Int = CvType.CV_8UC3): Mat {
        val image = Mat(height, width, type)
        Core.randu(image, 0.0, 255.0)
        Imgproc.GaussianBlur(image, image, org.opencv.core.Size(3.0, 3.0), 0.0)
        return image
    }

    private fun decode(bytes: ByteArray, flags: Int = Imgcodecs.IMREAD_UNCHANGED): Mat =
        Imgcodecs.imdecode(MatOfByte(*bytes), flags)

    @Test
    fun theHeaderOfAJpegGivesItsSizeAndItsComponents() {
        val colour = jpegInfo(encodeJpeg(noise(64, 48), 80))!!
        assertThat(listOf(colour.width, colour.height, colour.components))
            .containsExactly(64, 48, 3)
        val grey = jpegInfo(encodeJpeg(noise(30, 40, CvType.CV_8UC1), 80))!!
        assertThat(listOf(grey.width, grey.height, grey.components)).containsExactly(30, 40, 1)
        val progressiveBytes = MatOfByte()
        Imgcodecs.imencode(
            ".jpg",
            noise(50, 20),
            progressiveBytes,
            MatOfInt(Imgcodecs.IMWRITE_JPEG_PROGRESSIVE, 1),
        )
        val progressive = jpegInfo(progressiveBytes.toArray())!!
        assertThat(progressive.width to progressive.height).isEqualTo(50 to 20)
        assertThat(jpegInfo(encodePng(noise(10, 10)))).isNull()
        assertThat(jpegInfo(byteArrayOf(-1, -40, -1))).isNull()
        assertThat(jpegInfo(ByteArray(0))).isNull()
    }

    @Test
    fun aGreyPngIsReadAsOpenCvReadsIt() {
        // A real page in black and white, as reworkPage makes it, and grey noise (every filter)
        val page = reworkPage(sheetPhoto(), null, 0, ColorMode.BLACK_AND_WHITE, ColorMode.COLOR)
        assertThat(page.encoding).isEqualTo(ImageEncoding.PNG)
        for (png in listOf(page.bytes, encodePng(noise(301, 97, CvType.CV_8UC1)))) {
            val grey = greyPng(png)!!
            val expected = decode(png, Imgcodecs.IMREAD_GRAYSCALE)
            val pixels = ByteArray(expected.width() * expected.height())
            expected.get(0, 0, pixels)
            assertThat(grey.width to grey.height).isEqualTo(expected.width() to expected.height())
            assertThat(grey.pixels).isEqualTo(pixels)
        }
        // Not a grey PNG of 8 bits: left to OpenCV
        assertThat(greyPng(encodePng(noise(20, 20)))).isNull()
        assertThat(greyPng(encodeJpeg(noise(20, 20), 80))).isNull()
    }

    @Test
    fun inHighQualityThePageKeptGoesAsItIsWithoutOpenCv() {
        val jpeg = encodeJpeg(noise(800, 1100), 80)
        val image = images.image(jpeg, bitonal = false, rotation = 0, ScanQuality.HIGH)
        assertThat(image).isInstanceOf(PdfImage.Jpeg::class.java)
        assertThat((image as PdfImage.Jpeg).bytes).isSameAs(jpeg)
        assertThat(image.components).isEqualTo(3)

        val page = reworkPage(sheetPhoto(), null, 0, ColorMode.BLACK_AND_WHITE, ColorMode.COLOR)
        val bitonal = images.image(page.bytes, bitonal = true, rotation = 0, ScanQuality.HIGH)
        val grey = decode(page.bytes, Imgcodecs.IMREAD_GRAYSCALE)
        val pixels = ByteArray(grey.width() * grey.height())
        grey.get(0, 0, pixels)
        assertThat(bitonal).isInstanceOf(PdfImage.Bitonal::class.java)
        assertThat((bitonal as PdfImage.Bitonal).bits)
            .isEqualTo(packBitsMsbFirst(pixels, grey.width(), grey.height()))
        assertThat(loads).isEqualTo(0)
    }

    @Test
    fun aLowerQualityMakesTheImageAgainSmaller() {
        // A page kept in high quality: 4 megapixels, JPEG 80
        val kept = encodeJpeg(noise(1700, 2350), ScanQuality.HIGH.jpegQuality)
        val sizes =
            ScanQuality.entries.associateWith { quality ->
                val image =
                    images.image(kept, bitonal = false, rotation = 0, quality) as PdfImage.Jpeg
                assertThat(image.width.toLong() * image.height)
                    .isLessThanOrEqualTo(quality.maxPixels(ColorMode.COLOR))
                assertThat(jpegInfo(image.bytes)!!.width).isEqualTo(image.width)
                image.bytes.size
            }
        assertThat(sizes.getValue(ScanQuality.LOW)).isLessThan(sizes.getValue(ScanQuality.BALANCED))
        assertThat(sizes.getValue(ScanQuality.BALANCED))
            .isLessThan(sizes.getValue(ScanQuality.HIGH))
        assertThat(loads).isEqualTo(1)
    }

    @Test
    fun anImageLargerThanTheHighQualityIsMadeSmallerAndAGreyImageStaysGrey() {
        val photo = encodeJpeg(noise(2600, 2000), 95)
        val image =
            images.image(photo, bitonal = false, rotation = 0, ScanQuality.HIGH) as PdfImage.Jpeg
        assertThat(image.width.toLong() * image.height).isLessThanOrEqualTo(4_000_000)
        val grey = encodeJpeg(noise(600, 800, CvType.CV_8UC1), 80)
        val low =
            images.image(grey, bitonal = false, rotation = 0, ScanQuality.LOW) as PdfImage.Jpeg
        assertThat(low.components).isEqualTo(1)
        // A PNG in colour (an image kept as it is) becomes a JPEG
        val png =
            images.image(encodePng(noise(40, 30)), false, 0, ScanQuality.HIGH) as PdfImage.Jpeg
        assertThat(png.components).isEqualTo(3)
    }

    @Test
    fun aRotationTurnsThePixels() {
        val image = Mat(100, 200, CvType.CV_8UC3, Scalar(255.0, 255.0, 255.0))
        // A black square in the top left corner
        Imgproc.rectangle(image, org.opencv.core.Rect(0, 0, 20, 20), Scalar(0.0, 0.0, 0.0), -1)
        val turned =
            images.image(encodeJpeg(image, 95), bitonal = true, rotation = 90, ScanQuality.HIGH)
                as PdfImage.Bitonal
        assertThat(turned.width to turned.height).isEqualTo(100 to 200)
        // Turned clockwise: the square is now in the top right corner
        val stride = (turned.width + 7) / 8
        fun black(x: Int, y: Int) = (turned.bits[y * stride + x / 8].toInt() shr (7 - x % 8)) and 1
        assertThat(black(95, 5)).isEqualTo(1)
        assertThat(black(5, 5)).isEqualTo(0)
    }

    @Test
    fun inALowerQualityAPageInBlackAndWhiteKeepsFourTimesThePixels() {
        val page = Mat(3000, 2200, CvType.CV_8UC1, Scalar(255.0))
        Imgproc.line(
            page,
            org.opencv.core.Point(10.0, 10.0),
            org.opencv.core.Point(2000.0, 2800.0),
            Scalar(0.0),
            5,
        )
        val image =
            images.image(encodePng(page), bitonal = true, rotation = 0, ScanQuality.LOW)
                as PdfImage.Bitonal
        assertThat(image.width.toLong() * image.height).isLessThanOrEqualTo(4_000_000)
        assertThat(image.width.toLong() * image.height).isGreaterThan(3_900_000)
    }

    @Test
    fun whatIsNotAnImageIsRefusedWithoutLoadingOpenCv() {
        assertThatThrownBy { images.image("{}".toByteArray(), false, 0, ScanQuality.LOW) }
            .isInstanceOf(IllegalArgumentException::class.java)
        assertThat(loads).isEqualTo(0)
        // An image cut short: OpenCV can't read it
        val cut = encodeJpeg(noise(50, 50), 80).copyOf(30)
        assertThatThrownBy { images.image(cut, false, 90, ScanQuality.LOW) }
            .isInstanceOf(IllegalArgumentException::class.java)
    }
}

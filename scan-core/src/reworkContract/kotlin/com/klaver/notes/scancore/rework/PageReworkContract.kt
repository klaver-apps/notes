package com.klaver.notes.scancore.rework

import com.klaver.notes.scancore.EncodedPage
import com.klaver.notes.scancore.WHOLE_IMAGE
import com.klaver.notes.scancore.decodeOriginal
import com.klaver.notes.scancore.reworkPage
import java.security.MessageDigest
import kotlin.math.max
import org.fairscan.imageprocessing.ColorMode
import org.fairscan.imageprocessing.Point
import org.fairscan.imageprocessing.Quad
import org.fairscan.imageprocessing.decodeJpegOrPng
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc

/**
 * The same page on both apps (sous-étape 19 of `archive/document-scanning`, risk "Rendu identique
 * Android / PC" of the spec): pages made from the photos of reference of FairScan with given
 * settings (crop, rotation, colour mode), by `reworkPage` of `:scan-core`, over OpenCV 4.9.0 on the
 * computer (the jar of openpnp, the tests of `:scan-core`) and 4.12.0 on the phone (OpenCV Android,
 * `PageReworkDeviceTest` on the Pixel 7).
 *
 * The pages of reference are those of the computer, recorded in `scan-core/src/fixtures/rework/`
 * (`NOTES_RECORD_FIXTURES=1 ./gradlew :scan-core:test --tests '*PageReworkFixturesTest*'`): for
 * each case its size, its encoding and the SHA-256 of its file (`rework.digest`), and a reduced
 * copy of its pixels (`<case>.png`, lossless), which the phone compares with its own page.
 *
 * **Tolerance** (the two versions of OpenCV and of their JPEG coders differ): the same size to
 * [SIZE_TOLERANCE] pixel, and, on the reduced copies, a mean difference of at most [MAX_MEAN] (out
 * of 255) and at most [MAX_SHARE] of the pixels differing by more than [FAR]. Measured on the Pixel
 * 7: see `docs/agent/documents-scan.md`, "Même page sur les deux apps".
 */
object PageReworkContract {
    /** A page to make: a photo of reference and the settings of the page. */
    data class Case(
        val name: String,
        val photo: String,
        val quad: Quad?,
        val rotation: Int,
        val colorMode: ColorMode?,
        val autoColorMode: ColorMode?,
    )

    /** The sheet of `fairscan-img01.jpg`, as the segmentation of the phone finds it. */
    private val SHEET_01 =
        Quad(
            Point(0.2099, 0.2344),
            Point(0.7952, 0.2049),
            Point(0.8656, 0.8906),
            Point(0.1638, 0.8906),
        )

    /** The magazine of `fairscan-img02.jpg`, as the segmentation of the phone finds it. */
    private val SHEET_02 =
        Quad(
            Point(0.1387, 0.1545),
            Point(0.8137, 0.1005),
            Point(0.9183, 0.8755),
            Point(0.1967, 0.9051),
        )

    private const val PHOTO_01 = "fairscan-img01.jpg"
    private const val PHOTO_02 = "fairscan-img02.jpg"

    val cases =
        listOf(
            // As the camera makes it: the frame found, the colour mode the photo calls for
            Case("img01-auto", PHOTO_01, SHEET_01, 0, null, ColorMode.GRAYSCALE),
            Case("img01-color-90", PHOTO_01, SHEET_01, 90, ColorMode.COLOR, ColorMode.GRAYSCALE),
            Case("img01-gray-180", PHOTO_01, SHEET_01, 180, ColorMode.GRAYSCALE, null),
            Case("img01-bw-270", PHOTO_01, SHEET_01, 270, ColorMode.BLACK_AND_WHITE, null),
            // "Whole image" in colour: the perspective of the whole photo, enhanced
            Case("img01-whole", PHOTO_01, WHOLE_IMAGE, 0, ColorMode.COLOR, null),
            // No frame nor colour chosen: the photo only reduced and turned
            Case("img01-raw-90", PHOTO_01, null, 90, null, ColorMode.COLOR),
            Case("img02-auto", PHOTO_02, SHEET_02, 0, null, ColorMode.COLOR),
            Case("img02-bw", PHOTO_02, SHEET_02, 0, ColorMode.BLACK_AND_WHITE, ColorMode.COLOR),
        )

    /** The page of [case] made from the bytes of its [photo]: OpenCV must be loaded. */
    fun make(case: Case, photo: ByteArray): EncodedPage {
        val original = decodeOriginal(photo)
        try {
            return reworkPage(
                original,
                case.quad,
                case.rotation,
                case.colorMode,
                case.autoColorMode,
            )
        } finally {
            original.release()
        }
    }

    /** What `rework.digest` says of a page: `<case> <width> <height> <encoding> <sha256>`. */
    data class Digest(
        val name: String,
        val width: Int,
        val height: Int,
        val encoding: String,
        val sha256: String,
    ) {
        override fun toString() = "$name $width $height $encoding $sha256"

        companion object {
            fun of(name: String, page: EncodedPage): Digest {
                val image = decodeJpegOrPng(page.bytes)
                try {
                    return Digest(
                        name,
                        image.width(),
                        image.height(),
                        page.encoding.name,
                        sha256(page.bytes),
                    )
                } finally {
                    image.release()
                }
            }

            fun parse(line: String): Digest {
                val parts = line.trim().split(' ')
                return Digest(parts[0], parts[1].toInt(), parts[2].toInt(), parts[3], parts[4])
            }
        }
    }

    fun parseDigests(text: String): Map<String, Digest> =
        text.lines().filter { it.isNotBlank() }.map(Digest::parse).associateBy { it.name }

    fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    /** The longer side of the reduced copies of the pages. */
    const val THUMB_SIDE = 320

    /** The pixels of [page] reduced to [THUMB_SIDE] on their longer side, in BGR. */
    fun thumbnail(page: ByteArray): Mat {
        val image = decodeJpegOrPng(page)
        val scale = THUMB_SIDE.toDouble() / max(image.width(), image.height())
        val small = Mat()
        Imgproc.resize(
            image,
            small,
            Size(
                Math.round(image.width() * scale).toDouble(),
                Math.round(image.height() * scale).toDouble(),
            ),
            0.0,
            0.0,
            Imgproc.INTER_AREA,
        )
        image.release()
        return small
    }

    const val SIZE_TOLERANCE = 1
    const val MAX_MEAN = 1.0
    const val MAX_SHARE = 0.005
    const val FAR = 48.0

    /** How far two reduced copies are: the mean difference and the share of pixels far apart. */
    data class Difference(val mean: Double, val share: Double) {
        val withinTolerance: Boolean
            get() = mean <= MAX_MEAN && share <= MAX_SHARE

        override fun toString() = "mean %.4f, far %.5f".format(java.util.Locale.ROOT, mean, share)
    }

    /** [first] and [second] compared (resized to [first] when their sizes differ by a pixel). */
    fun difference(first: Mat, second: Mat): Difference {
        val other = Mat()
        if (first.size() == second.size()) second.copyTo(other)
        else Imgproc.resize(second, other, first.size(), 0.0, 0.0, Imgproc.INTER_AREA)
        val diff = Mat()
        Core.absdiff(first, other, diff)
        val mean = Core.mean(diff).`val`.take(diff.channels()).average()
        // The largest difference of the channels of each pixel
        val gray = Mat()
        if (diff.channels() == 1) diff.copyTo(gray)
        else {
            val channels = ArrayList<Mat>()
            Core.split(diff, channels)
            channels[0].copyTo(gray)
            for (channel in channels.drop(1)) Core.max(gray, channel, gray)
            channels.forEach { it.release() }
        }
        val far = Mat()
        Imgproc.threshold(gray, far, FAR, 255.0, Imgproc.THRESH_BINARY)
        far.convertTo(far, CvType.CV_8U)
        val share = Core.countNonZero(far).toDouble() / far.total()
        listOf(other, diff, gray, far).forEach { it.release() }
        return Difference(mean, share)
    }
}

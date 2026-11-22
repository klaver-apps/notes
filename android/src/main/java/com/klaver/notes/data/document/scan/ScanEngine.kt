package com.klaver.notes.data.document.scan

import android.graphics.Bitmap
import com.klaver.notes.scancore.ScanQuality
import com.klaver.notes.scancore.decodeOriginal
import com.klaver.notes.scancore.detectPage
import com.klaver.notes.scancore.processCapture
import com.klaver.notes.scancore.reworkPage
import com.klaver.notes.shared.model.PageQuad
import com.klaver.notes.shared.model.PageSettings
import org.fairscan.imageprocessing.ImageSize
import org.fairscan.imageprocessing.Mask
import org.fairscan.imageprocessing.Mode
import org.fairscan.imageprocessing.Quad
import org.fairscan.imageprocessing.detectDocumentQuad
import org.opencv.android.OpenCVLoader
import org.opencv.android.Utils
import org.opencv.core.Mat
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc

/*
 * What the scan asks of the native libraries (LiteRT, OpenCV: arm64 only, never under Robolectric),
 * behind interfaces that the tests on the JVM replace with fakes (sous-étape 10 of
 * feat/document-scanning).
 */

/** The segmentation of an image: where the document is ([ImageSegmentationService]). */
fun interface PageSegmenter {
    suspend fun segment(image: Bitmap): Mask
}

/** A frame of the preview, analysed: the frame of the document found on it. */
data class FrameAnalysis(
    /** The frame of the document, in the coordinates of [size], turned as the preview shows it. */
    val quad: Quad?,
    /** The size of the image the quad is in. */
    val size: ImageSize,
)

/** Finds the document on the frames of the preview (live analysis of the camera). */
fun interface FrameAnalyzer {
    /** [frame] as the sensor gives it, to turn by [rotationDegrees] to be upright. */
    suspend fun analyze(frame: Bitmap, rotationDegrees: Int): FrameAnalysis?
}

/** A photo processed: the file of the page and the settings that made it from the photo. */
class ProcessedCapture(val bytes: ByteArray, val extension: String, val settings: PageSettings)

/** Makes the page of a photo of the camera. */
fun interface CaptureProcessor {
    /**
     * The page of the photo [original] (the bytes of its file), whose [settings] say the rotation,
     * the size and the optical measures of the shot. Long: never on the main thread.
     */
    suspend fun process(original: ByteArray, settings: PageSettings): ProcessedCapture
}

/**
 * Works a page again from its photo (sous-étape 11): its crop, its rotation or its colour mode
 * changed; and finds the page on a photo ("Detect" of the crop).
 */
interface PageReworker {
    /**
     * The page of the photo [original] (the bytes of its file) made from [settings], the same page
     * the camera makes from them (`reworkPage` of `:scan-core`). Long: never on the main thread.
     */
    suspend fun rework(original: ByteArray, settings: PageSettings): ProcessedCapture

    /** The frame of the page found on the photo [original], `null` when there is none. */
    suspend fun detect(original: ByteArray): PageQuad?
}

/** OpenCV Android, loaded once from the APK. */
object ScanNatives {
    private val loaded by lazy { check(OpenCVLoader.initLocal()) { "OpenCV could not be loaded" } }

    fun load() = loaded
}

/** The live analysis of FairScan (`CameraViewModel.liveAnalysis`): segmentation, then the frame. */
class OpenCvFrameAnalyzer(private val segmenter: PageSegmenter) : FrameAnalyzer {
    override suspend fun analyze(frame: Bitmap, rotationDegrees: Int): FrameAnalysis {
        ScanNatives.load()
        val mask = segmenter.segment(frame)
        val maskSize = ImageSize(mask.width, mask.height)
        val turns = rotationDegrees / 90
        val quad =
            detectDocumentQuad(mask, ImageSize(frame.width, frame.height), Mode.LIVE_ANALYSIS)
                ?.rotate90(turns, maskSize)
        val size = if (turns % 2 == 1) ImageSize(maskSize.height, maskSize.width) else maskSize
        return FrameAnalysis(quad, size)
    }
}

/**
 * The page of a photo, as the camera of FairScan makes it (`processCapture` of `:scan-core`, the
 * same on the computer): the photo decoded without its EXIF orientation, segmented on a reduced
 * copy, the page found, straightened, enhanced and turned, in high quality (D31).
 */
class OpenCvCaptureProcessor(private val segmenter: PageSegmenter) : CaptureProcessor {
    override suspend fun process(original: ByteArray, settings: PageSettings): ProcessedCapture {
        ScanNatives.load()
        val photo = decodeOriginal(original)
        try {
            val mask = segmenter.segment(reduced(photo))
            val captured =
                processCapture(
                    photo,
                    mask,
                    settings.rotation,
                    ScanQuality.HIGH,
                    settings.opticalMeasures(),
                )
            return ProcessedCapture(
                captured.page.bytes,
                captured.page.extension,
                settings.copy(
                    quad = captured.quad?.toPageQuad(),
                    autoColorMode = captured.autoColorMode.toPageColorMode(),
                    sourceWidth = photo.width(),
                    sourceHeight = photo.height(),
                ),
            )
        } finally {
            photo.release()
        }
    }

    companion object {
        /** The longer side of the image given to the segmentation (its model reads less). */
        private const val SEGMENTATION_SIDE = 1024

        /**
         * [photo] (BGR) reduced for the segmentation, whose model reads a small image: a photo of
         * 12 million pixels is not copied whole into a bitmap.
         */
        internal fun reduced(photo: Mat): Bitmap {
            val scale =
                minOf(1.0, SEGMENTATION_SIDE.toDouble() / maxOf(photo.width(), photo.height()))
            val small = Mat()
            Imgproc.resize(
                photo,
                small,
                Size(photo.width() * scale, photo.height() * scale),
                0.0,
                0.0,
                Imgproc.INTER_AREA,
            )
            val rgba = Mat()
            Imgproc.cvtColor(small, rgba, Imgproc.COLOR_BGR2RGBA)
            small.release()
            val bitmap = Bitmap.createBitmap(rgba.width(), rgba.height(), Bitmap.Config.ARGB_8888)
            Utils.matToBitmap(rgba, bitmap)
            rgba.release()
            return bitmap
        }
    }
}

/**
 * A page made again from its photo with OpenCV (`reworkPage` of `:scan-core`, the same on the
 * computer), in high quality (D31); "Detect" segments the photo (LiteRT) as the camera does.
 */
class OpenCvPageReworker(private val segmenter: PageSegmenter) : PageReworker {
    override suspend fun rework(original: ByteArray, settings: PageSettings): ProcessedCapture {
        ScanNatives.load()
        val photo = decodeOriginal(original)
        try {
            val page =
                reworkPage(
                    photo,
                    settings.quad?.toQuad(),
                    settings.rotation,
                    settings.colorMode?.toColorMode(),
                    settings.autoColorMode?.toColorMode(),
                    ScanQuality.HIGH,
                    settings.opticalMeasures(),
                )
            return ProcessedCapture(
                page.bytes,
                page.extension,
                settings.copy(sourceWidth = photo.width(), sourceHeight = photo.height()),
            )
        } finally {
            photo.release()
        }
    }

    override suspend fun detect(original: ByteArray): PageQuad? {
        ScanNatives.load()
        val photo = decodeOriginal(original)
        try {
            val mask = segmenter.segment(OpenCvCaptureProcessor.reduced(photo))
            return detectPage(mask, photo.width(), photo.height())?.toPageQuad()
        } finally {
            photo.release()
        }
    }
}

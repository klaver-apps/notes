package com.klaver.notes.scancore

import org.fairscan.imageprocessing.ImageSize
import org.fairscan.imageprocessing.Mask
import org.fairscan.imageprocessing.Mode
import org.fairscan.imageprocessing.Quad
import org.fairscan.imageprocessing.detectDocumentQuad
import org.fairscan.imageprocessing.scaledTo
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.MatOfPoint
import org.opencv.core.Point
import org.opencv.core.Scalar
import org.opencv.imgproc.Imgproc

/*
 * The frame of the page on an imported image (A9 of sous-étape 21b of `archive/document-scanning`, Q1
 * answered by the user): kept only when it is sure, else the page is the whole image. A photo of the
 * camera is framed by the user, who sees the frame; an image of the gallery is often a page alone
 * (a scan, a screenshot), and the segmentation then found a part of the page, which cut its first
 * letters and turned its lines (the text read badly). Notes' own code, not FairScan's.
 */

/** A frame is sure when it covers at most this part of the image: clearly smaller than it... */
const val IMPORT_MAX_AREA = 0.85

/** ... when the segmentation is this sure of the page in it, on average (from 0 to 1)... */
const val IMPORT_MIN_INSIDE = 0.8

/** ... and of the background outside it (the probability of the page at most this)... */
const val IMPORT_MAX_OUTSIDE = 0.2

/** ... and when this part of its outline at least lies on edges of the image (a sharp border). */
const val IMPORT_MIN_EDGES = 0.6

/** A mask of the segmentation that knows the probability of each pixel, not only page or not. */
interface ProbabilityMask : Mask {
    /**
     * The probability that each pixel is the page, from 0 to 1 (`CV_32FC1`, the size of the mask).
     */
    fun probabilities(): Mat
}

/**
 * How sure a frame found on a mask is: the part of the image it covers ([area]), the probability of
 * the page in it ([inside]) and out of it ([outside]), the part of its outline on edges of the
 * image ([edges]), from 0 to 1.
 */
data class FrameConfidence(
    val area: Double,
    val inside: Double,
    val outside: Double,
    val edges: Double,
) {
    /** Whether an imported image keeps this frame: sharp, and clearly smaller than the image. */
    val sureForImport: Boolean
        get() =
            area <= IMPORT_MAX_AREA &&
                inside >= IMPORT_MIN_INSIDE &&
                outside <= IMPORT_MAX_OUTSIDE &&
                edges >= IMPORT_MIN_EDGES
}

/**
 * How sure the frame [quad] (in the pixels of [mask]) found on [original] (BGR, before rotation)
 * is: on the probabilities of a [ProbabilityMask], else on the page of [Mask.toMat] (0 or 255: a
 * mask that only says page or not is as sure as it says), and on the edges of [original].
 */
fun frameConfidence(mask: Mask, quad: Quad, original: Mat): FrameConfidence {
    val probabilities =
        if (mask is ProbabilityMask) mask.probabilities()
        else {
            val page = mask.toMat()
            Mat().also {
                val scale = if (page.depth() == CvType.CV_8U) 1 / 255.0 else 1.0
                page.convertTo(it, CvType.CV_32FC1, scale)
                page.release()
            }
        }
    val frame = Mat.zeros(probabilities.rows(), probabilities.cols(), CvType.CV_8UC1)
    val corners =
        listOf(quad.topLeft, quad.topRight, quad.bottomRight, quad.bottomLeft).map {
            Point(it.x, it.y)
        }
    val polygon = MatOfPoint(*corners.toTypedArray())
    Imgproc.fillConvexPoly(frame, polygon, Scalar(255.0))
    val outsideFrame = Mat()
    Core.bitwise_not(frame, outsideFrame)
    try {
        val pixels = probabilities.rows().toDouble() * probabilities.cols()
        val covered = Core.countNonZero(frame)
        val inside = if (covered > 0) Core.mean(probabilities, frame).`val`[0] else 0.0
        val outside = if (covered < pixels) Core.mean(probabilities, outsideFrame).`val`[0] else 0.0
        val edges = edgeSupportOnPhoto(original, quad.scaledTo(mask.width, mask.height, 1, 1))
        return FrameConfidence(covered / pixels, inside, outside, edges)
    } finally {
        listOf(probabilities, frame, outsideFrame, polygon).forEach(Mat::release)
    }
}

/**
 * The frame of the page on the imported image [original] (BGR, before rotation), in the pixels of
 * [mask], found as FairScan finds it on an import ([Mode.IMPORT]: one threshold, no rectangle
 * around the region by default) and kept only when it is sure ([FrameConfidence.sureForImport]);
 * `null`: the page is the whole image.
 */
fun importedPageQuad(mask: Mask, original: Mat): Quad? {
    val size = ImageSize(original.width(), original.height())
    val quad = detectDocumentQuad(mask, size, Mode.IMPORT) ?: return null
    return quad.takeIf { frameConfidence(mask, it, original).sureForImport }
}

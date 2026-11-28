package com.klaver.notes.scancore

import org.fairscan.imageprocessing.Mask
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.MatOfPoint
import org.opencv.core.Point
import org.opencv.core.Scalar
import org.opencv.imgproc.Imgproc

/*
 * A photo of a sheet of paper, as a sensor gives it, and the mask the segmentation gives of it: the
 * pictures of the tests of the pages made from a photo (PageCaptureTest, PageReworkTest).
 */

const val PHOTO_WIDTH = 1200
const val PHOTO_HEIGHT = 900

/** The corners of the sheet on the photo, from 0 to 1: a portrait page, a little turned. */
val SHEET = listOf(Point(0.36, 0.08), Point(0.68, 0.11), Point(0.66, 0.92), Point(0.33, 0.89))

/** A photo as a sensor gives it (landscape): a white sheet with lines on a brown floor. */
fun sheetPhoto(): Mat {
    val image = Mat(PHOTO_HEIGHT, PHOTO_WIDTH, CvType.CV_8UC3, Scalar(40.0, 70.0, 110.0))
    val corners = SHEET.map { Point(it.x * PHOTO_WIDTH, it.y * PHOTO_HEIGHT) }
    Imgproc.fillConvexPoly(image, MatOfPoint(*corners.toTypedArray()), Scalar(235.0, 238.0, 240.0))
    for (line in 0 until 20) {
        val y = PHOTO_HEIGHT * (0.2 + line * 0.03)
        Imgproc.line(
            image,
            Point(PHOTO_WIDTH * 0.42, y),
            Point(PHOTO_WIDTH * 0.6, y + 4),
            Scalar(50.0, 50.0, 50.0),
            3,
        )
    }
    return image
}

/** The mask the segmentation gives of [sheetPhoto]: the sheet, at the size of the model. */
class SheetMask(override val width: Int = 256, override val height: Int = 256) : Mask {
    override fun toMat(): Mat {
        val mat = Mat(height, width, CvType.CV_8UC1, Scalar(0.0))
        val corners = SHEET.map { Point(it.x * width, it.y * height) }
        Imgproc.fillConvexPoly(mat, MatOfPoint(*corners.toTypedArray()), Scalar(255.0))
        return mat
    }
}

/**
 * A mask of the segmentation with its probabilities: [inside] in the frame [corners] (from 0 to 1),
 * [outside] elsewhere.
 */
class ProbabilityTestMask(
    private val corners: List<Point>,
    private val inside: Double,
    private val outside: Double,
    override val width: Int = 256,
    override val height: Int = 256,
) : ProbabilityMask {
    override fun probabilities(): Mat {
        val mat = Mat(height, width, CvType.CV_32FC1, Scalar(outside))
        val points = corners.map { Point(it.x * width, it.y * height) }
        Imgproc.fillConvexPoly(mat, MatOfPoint(*points.toTypedArray()), Scalar(inside))
        return mat
    }

    /** As the segmentation of the phone: page where the probability is at least 0.5. */
    override fun toMat(): Mat {
        val probabilities = probabilities()
        val mask = Mat()
        Imgproc.threshold(probabilities, mask, 0.5, 255.0, Imgproc.THRESH_BINARY)
        probabilities.release()
        val bytes = Mat()
        mask.convertTo(bytes, CvType.CV_8UC1)
        mask.release()
        return bytes
    }
}

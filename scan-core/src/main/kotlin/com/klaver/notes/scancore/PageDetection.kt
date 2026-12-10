package com.klaver.notes.scancore

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt
import org.fairscan.imageprocessing.Point
import org.fairscan.imageprocessing.Quad
import org.fairscan.imageprocessing.createQuad
import org.opencv.core.Core
import org.opencv.core.Mat
import org.opencv.core.MatOfInt
import org.opencv.core.MatOfPoint
import org.opencv.core.MatOfPoint2f
import org.opencv.core.Scalar
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc

/*
 * "Detect" of the crop on the computer (sous-étape 19 of `archive/document-scanning`, D10): the page
 * found on a photo by classical OpenCV alone, without the segmentation model of the phone (LiteRT
 * is not on the computer). Notes' own code, not FairScan's.
 *
 * Frames are proposed from the outlines of the photo (its edges, closed) and from its bright parts
 * (a sheet is lighter than the table), each one the convex outline of a region brought to four
 * corners; the frame kept is the one whose four sides lie best on edges of the photo (a sheet has a
 * border all around), large enough to be a page.
 */

/** The longer side the photo is reduced to before it is looked at (pixels). */
private const val WORK_SIDE = 512.0

/** A frame is a page when it covers at least this part of the photo. */
private const val MIN_AREA = 0.08

/** ... and when at least this part of its outline lies on edges of the photo. */
private const val MIN_EDGE_SUPPORT = 0.55

/** How far from an edge a point of the outline may be (pixels of the reduced photo). */
private const val EDGE_REACH = 3

/** Points looked at on each side of a frame. */
private const val SAMPLES_PER_SIDE = 48

/**
 * The frame of the page on [photo] (BGR, as [decodeOriginal] gives it, before rotation), each point
 * from 0 to 1; `null` when no page is found.
 */
fun findPageOnPhoto(photo: Mat): Quad? {
    if (photo.empty()) return null
    return lookedAt(photo) { small, blurred, edges, reach ->
        val width = small.width().toDouble()
        val height = small.height().toDouble()
        val candidates =
            edgeFrames(edges, width, height) + brightFrames(blurred, small, width, height)
        val best =
            candidates
                .map { it to edgeSupport(it, reach) }
                .filter { (_, support) -> support >= MIN_EDGE_SUPPORT }
                // The outline best on edges; of two as good, the larger (the sheet, not its text)
                .maxWithOrNull(
                    compareBy<Pair<Quad, Double>> { (_, support) -> (support * 20).roundToInt() }
                        .thenBy { (quad, _) -> area(quad) }
                )
                ?.first
        best?.let { normalized(it, width, height) }
    }
}

/**
 * The part of the outline of [frame] (each point from 0 to 1) that lies on edges of [photo] (BGR,
 * before rotation): a sheet has a border all around, a frame drawn across a page has not (A9 of
 * sous-étape 21b: the frame of an imported image is kept only when it is sure).
 */
fun edgeSupportOnPhoto(photo: Mat, frame: Quad): Double {
    if (photo.empty()) return 0.0
    return lookedAt(photo) { small, _, _, reach ->
        val width = small.width().toDouble()
        val height = small.height().toDouble()
        fun Point.scaled() = Point(x * width, y * height)
        edgeSupport(
            Quad(
                frame.topLeft.scaled(),
                frame.topRight.scaled(),
                frame.bottomRight.scaled(),
                frame.bottomLeft.scaled(),
            ),
            reach,
        )
    }
}

/**
 * Runs [look] on [photo] reduced to [WORK_SIDE], with its grey blurred, its edges and its edges
 * thickened by [EDGE_REACH].
 */
private fun <T> lookedAt(
    photo: Mat,
    look: (small: Mat, blurred: Mat, edges: Mat, reach: Mat) -> T,
): T {
    val scale = minOf(1.0, WORK_SIDE / max(photo.width(), photo.height()))
    val small = Mat()
    Imgproc.resize(
        photo,
        small,
        Size(photo.width() * scale, photo.height() * scale),
        0.0,
        0.0,
        Imgproc.INTER_AREA,
    )
    val gray = Mat()
    if (small.channels() == 1) small.copyTo(gray)
    else Imgproc.cvtColor(small, gray, Imgproc.COLOR_BGR2GRAY)
    val blurred = Mat()
    Imgproc.GaussianBlur(gray, blurred, Size(5.0, 5.0), 0.0)
    val edges = edgesOf(blurred)
    val reach = Mat()
    Imgproc.dilate(
        edges,
        reach,
        Imgproc.getStructuringElement(
            Imgproc.MORPH_RECT,
            Size(EDGE_REACH * 2 + 1.0, EDGE_REACH * 2 + 1.0),
        ),
    )
    try {
        return look(small, blurred, edges, reach)
    } finally {
        listOf(small, gray, blurred, edges, reach).forEach(Mat::release)
    }
}

/** The edges of [gray] (Canny, its thresholds from the median of the photo). */
private fun edgesOf(gray: Mat): Mat {
    val median = median(gray)
    val edges = Mat()
    Imgproc.Canny(
        gray,
        edges,
        (0.66 * median).coerceIn(10.0, 120.0),
        (1.33 * median).coerceIn(30.0, 250.0),
    )
    return edges
}

private fun median(gray: Mat): Double {
    val histogram = Mat()
    Imgproc.calcHist(
        listOf(gray),
        MatOfInt(0),
        Mat(),
        histogram,
        MatOfInt(256),
        org.opencv.core.MatOfFloat(0f, 256f),
    )
    val total = gray.total().toDouble()
    var seen = 0.0
    for (level in 0 until 256) {
        seen += histogram.get(level, 0)[0]
        if (seen >= total / 2) {
            histogram.release()
            return level.toDouble()
        }
    }
    histogram.release()
    return 128.0
}

/** Frames from the regions the edges close (the edges thickened so that a border joins up). */
private fun edgeFrames(edges: Mat, width: Double, height: Double): List<Quad> {
    val closed = Mat()
    Imgproc.dilate(
        edges,
        closed,
        Imgproc.getStructuringElement(Imgproc.MORPH_RECT, Size(3.0, 3.0)),
    )
    val frames = framesOfRegions(closed, width, height, Imgproc.RETR_LIST)
    closed.release()
    return frames
}

/**
 * Frames from the bright parts of the photo: the gray levels split in two (Otsu), and the parts
 * light and little coloured (a white sheet on a coloured table).
 */
private fun brightFrames(gray: Mat, color: Mat, width: Double, height: Double): List<Quad> {
    val frames = ArrayList<Quad>()
    val bright = Mat()
    Imgproc.threshold(gray, bright, 0.0, 255.0, Imgproc.THRESH_BINARY or Imgproc.THRESH_OTSU)
    frames += framesOfRegions(cleaned(bright), width, height, Imgproc.RETR_EXTERNAL)
    bright.release()
    if (color.channels() == 3) {
        val hsv = Mat()
        Imgproc.cvtColor(color, hsv, Imgproc.COLOR_BGR2HSV)
        val paper = Mat()
        // Saturation low, value high: paper, whatever the light
        Core.inRange(hsv, Scalar(0.0, 0.0, 120.0), Scalar(180.0, 60.0, 255.0), paper)
        frames += framesOfRegions(cleaned(paper), width, height, Imgproc.RETR_EXTERNAL)
        hsv.release()
        paper.release()
    }
    return frames
}

/** [mask] without its small holes nor its small specks (in place). */
private fun cleaned(mask: Mat): Mat {
    val kernel = Imgproc.getStructuringElement(Imgproc.MORPH_ELLIPSE, Size(7.0, 7.0))
    Imgproc.morphologyEx(mask, mask, Imgproc.MORPH_CLOSE, kernel)
    Imgproc.morphologyEx(mask, mask, Imgproc.MORPH_OPEN, kernel)
    return mask
}

/** Four corners for each region of [mask] large enough to be a page. */
private fun framesOfRegions(mask: Mat, width: Double, height: Double, mode: Int): List<Quad> {
    val contours = ArrayList<MatOfPoint>()
    val hierarchy = Mat()
    Imgproc.findContours(mask.clone(), contours, hierarchy, mode, Imgproc.CHAIN_APPROX_SIMPLE)
    hierarchy.release()
    val minArea = MIN_AREA * width * height
    val frames =
        contours
            .filter { abs(Imgproc.contourArea(it)) >= minArea }
            .sortedByDescending { abs(Imgproc.contourArea(it)) }
            .take(MAX_REGIONS)
            .mapNotNull { fourCorners(it) }
            .filter { area(it) >= minArea && area(it) <= 0.995 * width * height && it.isConvex() }
    contours.forEach { it.release() }
    return frames
}

private const val MAX_REGIONS = 8

/**
 * The convex outline of [contour] brought to four corners (the polygon simplified more and more
 * until it has four), `null` when it never has four.
 */
private fun fourCorners(contour: MatOfPoint): Quad? {
    val hullIndices = MatOfInt()
    Imgproc.convexHull(contour, hullIndices)
    val points = contour.toArray()
    val hull = MatOfPoint2f(*hullIndices.toArray().map { points[it] }.toTypedArray())
    hullIndices.release()
    val perimeter = Imgproc.arcLength(hull, true)
    var epsilon = 0.01
    while (epsilon <= 0.1) {
        val approx = MatOfPoint2f()
        Imgproc.approxPolyDP(hull, approx, epsilon * perimeter, true)
        val corners = approx.toArray()
        approx.release()
        if (corners.size == 4) {
            hull.release()
            return createQuad(corners.map { Point(it.x, it.y) })
        }
        if (corners.size < 4) break
        epsilon += 0.005
    }
    hull.release()
    return null
}

/** The part of the outline of [quad] that lies on the edges ([reach]: the edges thickened). */
private fun edgeSupport(quad: Quad, reach: Mat): Double {
    var on = 0
    var all = 0
    for (side in quad.edges()) {
        for (step in 0 until SAMPLES_PER_SIDE) {
            val t = (step + 0.5) / SAMPLES_PER_SIDE
            val x = (side.from.x + (side.to.x - side.from.x) * t).roundToInt()
            val y = (side.from.y + (side.to.y - side.from.y) * t).roundToInt()
            if (x < 0 || y < 0 || x >= reach.width() || y >= reach.height()) continue
            all++
            if (reach.get(y, x)[0] > 0) on++
        }
    }
    return if (all == 0) 0.0 else on.toDouble() / all
}

private fun area(quad: Quad): Double {
    val points = listOf(quad.topLeft, quad.topRight, quad.bottomRight, quad.bottomLeft)
    var sum = 0.0
    for (i in points.indices) {
        val a = points[i]
        val b = points[(i + 1) % points.size]
        sum += a.x * b.y - b.x * a.y
    }
    return abs(sum) / 2
}

private fun normalized(quad: Quad, width: Double, height: Double): Quad {
    fun Point.scaled() = Point((x / width).coerceIn(0.0, 1.0), (y / height).coerceIn(0.0, 1.0))
    return Quad(
        quad.topLeft.scaled(),
        quad.topRight.scaled(),
        quad.bottomRight.scaled(),
        quad.bottomLeft.scaled(),
    )
}

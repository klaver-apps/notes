/*
 * Copyright 2025-2026 The FairScan authors
 *
 * This program is free software: you can redistribute it and/or modify it
 * under the terms of the GNU General Public License as published by the Free
 * Software Foundation, either version 3 of the License, or (at your option)
 * any later version.
 * This program is distributed in the hope that it will be useful, but WITHOUT
 * ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or
 * FITNESS FOR A PARTICULAR PURPOSE. See the GNU General Public License for
 * more details.
 * You should have received a copy of the GNU General Public License along with
 * this program. If not, see <https://www.gnu.org/licenses/>.
 */
package com.klaver.notes.presentation.view.note.document.crop

// Adapted by Notes from FairScan v2.4.0 (commit 1f0fce5): `app/…/ui/screens/crop/
// QuadEditingHandler.kt`, with the handles in the middle of the edges of the design (M3 B of
// `feat/document-scanning/design/`, sous-étape 11): a handle is a corner (0 to 3) or the middle of
// an edge (4 to 7: top, right, bottom, left), which pulls the whole edge.

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntSize
import kotlin.math.sqrt
import org.fairscan.imageprocessing.Point
import org.fairscan.imageprocessing.Quad

class QuadEditingHandler {

    companion object {
        const val CORNER_RADIUS = 40f
        const val CORNER_TOUCH_RADIUS = 90f

        /** The first handle in the middle of an edge: 4 top, 5 right, 6 bottom, 7 left. */
        const val FIRST_EDGE = 4

        /** The corners of [quad], in the order of the handles (0 to 3). */
        fun corners(quad: Quad): List<Point> =
            listOf(quad.topLeft, quad.topRight, quad.bottomRight, quad.bottomLeft)

        /** The point of the handle [index] of [quad]: a corner or the middle of an edge. */
        fun handlePoint(quad: Quad, index: Int): Point? {
            val corners = corners(quad)
            return when (index) {
                in 0..3 -> corners[index]
                in FIRST_EDGE..FIRST_EDGE + 3 -> {
                    val edge = index - FIRST_EDGE
                    val a = corners[edge]
                    val b = corners[(edge + 1) % 4]
                    Point((a.x + b.x) / 2, (a.y + b.y) / 2)
                }
                else -> null
            }
        }
    }

    fun findTouchedCorner(
        touchPos: Offset,
        quad: Quad,
        containerSize: IntSize,
        displaySize: IntSize,
    ): Int {
        return findTouchedCornerCandidates(touchPos, quad, containerSize, displaySize).firstOrNull()
            ?: -1
    }

    fun findTouchedCornerCandidates(
        touchPos: Offset,
        quad: Quad,
        containerSize: IntSize,
        displaySize: IntSize,
    ): List<Int> {
        val corners = getCornerPositions(quad, containerSize, displaySize)
        return corners
            .mapIndexed { index, corner -> index to (touchPos - corner).getDistance() }
            .filter { (_, distance) -> distance < CORNER_TOUCH_RADIUS }
            .sortedBy { (_, distance) -> distance }
            .map { (index, _) -> index }
    }

    /**
     * The handle under [touchPos]: a corner first (they win over the middles of the edges, which
     * come close to them on a small frame), else the closest middle of an edge; -1 for none.
     */
    fun findTouchedHandle(
        touchPos: Offset,
        quad: Quad,
        containerSize: IntSize,
        displaySize: IntSize,
    ): Int {
        val corner = findTouchedCorner(touchPos, quad, containerSize, displaySize)
        if (corner >= 0) return corner
        return (FIRST_EDGE..FIRST_EDGE + 3)
            .map { index ->
                val middle =
                    QuadCoordinateUtils.normalizedToScreen(
                        handlePoint(quad, index)!!,
                        containerSize,
                        displaySize,
                    )
                index to (touchPos - middle).getDistance()
            }
            .filter { (_, distance) -> distance < CORNER_TOUCH_RADIUS }
            .minByOrNull { (_, distance) -> distance }
            ?.first ?: -1
    }

    fun updateQuadCorner(quad: Quad, cornerIndex: Int, delta: Offset): Quad {
        val normalizedDelta = Point(delta.x.toDouble(), delta.y.toDouble())
        val candidate =
            when (cornerIndex) {
                0 -> quad.copy(topLeft = clampPoint(quad.topLeft + normalizedDelta))
                1 -> quad.copy(topRight = clampPoint(quad.topRight + normalizedDelta))
                2 -> quad.copy(bottomRight = clampPoint(quad.bottomRight + normalizedDelta))
                3 -> quad.copy(bottomLeft = clampPoint(quad.bottomLeft + normalizedDelta))
                else -> quad
            }
        return if (candidate.isConvex()) candidate else quad
    }

    /**
     * Moves the edge [edgeIndex] (0 top, 1 right, 2 bottom, 3 left) across itself by the part of
     * [delta] (in pixels on screen) that is perpendicular to it, on an image shown at
     * [displaySize]: the edge keeps its direction, its two corners go together. Refused when the
     * frame would not be convex any more.
     */
    fun updateQuadEdge(quad: Quad, edgeIndex: Int, delta: Offset, displaySize: IntSize): Quad {
        if (edgeIndex !in 0..3 || displaySize.width <= 0 || displaySize.height <= 0) return quad
        val corners = corners(quad)
        val a = corners[edgeIndex]
        val b = corners[(edgeIndex + 1) % 4]
        val width = displaySize.width.toDouble()
        val height = displaySize.height.toDouble()
        // In pixels: the frame is not square on screen
        val dx = (b.x - a.x) * width
        val dy = (b.y - a.y) * height
        val length = sqrt(dx * dx + dy * dy)
        if (length < 1e-6) return quad
        val nx = -dy / length
        val ny = dx / length
        val along = delta.x * nx + delta.y * ny
        val move = Point(along * nx / width, along * ny / height)
        val moved = corners.toMutableList()
        moved[edgeIndex] = clampPoint(a + move)
        moved[(edgeIndex + 1) % 4] = clampPoint(b + move)
        val candidate = Quad(moved[0], moved[1], moved[2], moved[3])
        return if (candidate.isConvex()) candidate else quad
    }

    /**
     * Moves the handle [handle] by [delta], in pixels on screen: a corner follows it, an edge moves
     * across itself.
     */
    fun updateQuadHandle(quad: Quad, handle: Int, delta: Offset, displaySize: IntSize): Quad =
        if (handle in 0..3) {
            updateQuadCorner(
                quad,
                handle,
                QuadCoordinateUtils.screenDeltaToNormalized(delta, displaySize),
            )
        } else updateQuadEdge(quad, handle - FIRST_EDGE, delta, displaySize)

    private fun getCornerPositions(
        quad: Quad,
        containerSize: IntSize,
        displaySize: IntSize,
    ): List<Offset> {
        return listOf(
            QuadCoordinateUtils.normalizedToScreen(quad.topLeft, containerSize, displaySize),
            QuadCoordinateUtils.normalizedToScreen(quad.topRight, containerSize, displaySize),
            QuadCoordinateUtils.normalizedToScreen(quad.bottomRight, containerSize, displaySize),
            QuadCoordinateUtils.normalizedToScreen(quad.bottomLeft, containerSize, displaySize),
        )
    }

    private fun clampPoint(point: Point): Point {
        return Point(point.x.coerceIn(0.0, 1.0), point.y.coerceIn(0.0, 1.0))
    }

    private operator fun Point.plus(other: Point): Point {
        return Point(this.x + other.x, this.y + other.y)
    }
}

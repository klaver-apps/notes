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

// Adapted by Notes from FairScan v2.4.0 (commit 1f0fce5): `app/…/ui/screens/crop/QuadOverlay.kt`,
// drawn as the design shows it (M3 B of `archive/document-scanning/design/`, sous-étape 11): the
// frame in the accent of Ardoise, white handles at the four corners and in the middle of the edges,
// the handle held larger.

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.klaver.commons.compose.theme.ardoise.ArdoiseTheme
import com.klaver.notes.documentcrop.QuadCoordinateUtils
import com.klaver.notes.documentcrop.QuadEditingHandler
import kotlin.math.max
import kotlin.math.min
import org.fairscan.imageprocessing.Point
import org.fairscan.imageprocessing.Quad

@Composable
fun QuadOverlay(
    quad: Quad,
    containerSize: IntSize,
    displaySize: IntSize,
    heldHandle: Int = -1,
    modifier: Modifier = Modifier,
) {
    val accent = ArdoiseTheme.colors.accent
    val density = LocalDensity.current
    val stroke = with(density) { 2.5.dp.toPx() }
    val corner = with(density) { 8.dp.toPx() }
    val held = with(density) { 11.dp.toPx() }
    val middle = with(density) { 7.dp.toPx() }

    Canvas(
        modifier =
            modifier
                .fillMaxSize()
                // Android limits the exclusion areas, so we cannot simply exclude the whole
                // quad/image. Instead, the corners (and the middles of the side edges, where the
                // gesture "back" starts) must get excluded individually.
                .systemGestureExclusion { exclusionRect(quad.topLeft, containerSize, displaySize) }
                .systemGestureExclusion { exclusionRect(quad.topRight, containerSize, displaySize) }
                .systemGestureExclusion {
                    exclusionRect(quad.bottomRight, containerSize, displaySize)
                }
                .systemGestureExclusion {
                    exclusionRect(quad.bottomLeft, containerSize, displaySize)
                }
                .systemGestureExclusion {
                    exclusionRect(
                        QuadEditingHandler.handlePoint(quad, QuadEditingHandler.FIRST_EDGE + 1)!!,
                        containerSize,
                        displaySize,
                    )
                }
                .systemGestureExclusion {
                    exclusionRect(
                        QuadEditingHandler.handlePoint(quad, QuadEditingHandler.FIRST_EDGE + 3)!!,
                        containerSize,
                        displaySize,
                    )
                }
    ) {
        fun screen(point: Point) =
            QuadCoordinateUtils.normalizedToScreen(point, containerSize, displaySize)

        val corners = QuadEditingHandler.corners(quad).map(::screen)
        val outline =
            Path().apply {
                moveTo(corners[0].x, corners[0].y)
                corners.drop(1).forEach { lineTo(it.x, it.y) }
                close()
            }
        drawPath(outline, accent.copy(alpha = 0.1f))
        drawPath(outline, accent, style = Stroke(width = stroke))

        // The middles of the edges: rounded squares
        for (edge in 0 until 4) {
            val index = QuadEditingHandler.FIRST_EDGE + edge
            val center = screen(QuadEditingHandler.handlePoint(quad, index)!!)
            val half = if (index == heldHandle) held else middle
            val topLeft = Offset(center.x - half, center.y - half)
            val size = Size(half * 2, half * 2)
            val radius = CornerRadius(half * 0.55f)
            drawRoundRect(Color.White, topLeft, size, radius)
            drawRoundRect(accent, topLeft, size, radius, style = Stroke(width = stroke))
        }
        // The corners: circles
        corners.forEachIndexed { index, center ->
            val radius = if (index == heldHandle) held else corner
            drawCircle(Color.White, radius, center)
            drawCircle(accent, radius, center, style = Stroke(width = stroke))
        }
    }
}

fun Point.toOffset() = Offset(x.toFloat(), y.toFloat())

private fun exclusionRect(corner: Point, containerSize: IntSize, displaySize: IntSize): Rect {
    val pos = QuadCoordinateUtils.normalizedToScreen(corner, containerSize, displaySize)
    val r = QuadEditingHandler.CORNER_TOUCH_RADIUS
    return Rect(
        max(.0f, pos.x - r),
        max(.0f, pos.y - r),
        min(containerSize.width.toFloat(), pos.x + r),
        min(containerSize.height.toFloat(), pos.y + r),
    )
}

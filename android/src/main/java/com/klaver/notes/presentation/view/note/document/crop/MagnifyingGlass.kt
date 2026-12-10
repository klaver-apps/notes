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
// MagnifyingGlass.kt`. The loupe of the design (M3 B of `archive/document-scanning/design/`,
// sous-étape
// 11) stays still in the corner opposite to the finger (`computeLoupeCenter` of FairScan put it
// above the finger), with a reticle on the point held; white border, frame in the accent.

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.klaver.commons.compose.theme.ardoise.ArdoiseTheme
import com.klaver.notes.documentcrop.QuadCoordinateUtils
import kotlin.math.roundToInt
import org.fairscan.imageprocessing.Quad

private val LOUPE_BORDER_WIDTH = 3.dp
private val RETICLE_ARM = 9.dp
private const val ZOOM_FACTOR = 3f

/**
 * Layout parameters for the magnifying-glass loupe.
 *
 * Use `LoupeLayoutConfig<Dp>` in Compose UI code and [toPx] to convert to
 * `LoupeLayoutConfig<Float>` for pixel-level calculations.
 */
data class LoupeLayoutConfig<T>(
    /** Radius of the loupe circle */
    val loupeRadius: T,
    /** Minimum space between the loupe and the edge of the photo */
    val screenMargin: T,
) {
    companion object {
        val Default = LoupeLayoutConfig(loupeRadius = 60.dp, screenMargin = 12.dp)
    }
}

/** Convert a dp-valued config to pixels using the current [LocalDensity]. */
@Composable
internal fun LoupeLayoutConfig<Dp>.toPx(): LoupeLayoutConfig<Float> {
    val density = LocalDensity.current
    return with(density) {
        LoupeLayoutConfig(loupeRadius = loupeRadius.toPx(), screenMargin = screenMargin.toPx())
    }
}

/**
 * Displays a magnifying glass / loupe showing a zoomed-in patch of [bitmap] centred around
 * [focusPosition], in the corner of the container opposite to the finger ([loupeCenterInCorner]).
 *
 * @param bitmap The full source bitmap (the photo, turned as shown).
 * @param fingerPosition Current finger position in screen (container) coordinates, used for loupe
 *   placement.
 * @param focusPosition The exact point to zoom into (a corner or the middle of an edge) in screen
 *   coordinates.
 * @param containerSize Size of the container of the photo.
 * @param displaySize Size of the image as rendered (letterboxed inside the container).
 */
@Composable
fun MagnifyingGlass(
    bitmap: Bitmap,
    fingerPosition: Offset,
    focusPosition: Offset,
    containerSize: IntSize,
    displaySize: IntSize,
    quad: Quad? = null,
    configDp: LoupeLayoutConfig<Dp> = LoupeLayoutConfig.Default,
) {
    val density = LocalDensity.current
    val configPx = configDp.toPx()
    val borderWidth = with(density) { LOUPE_BORDER_WIDTH.toPx() }
    val reticle = with(density) { RETICLE_ARM.toPx() }

    val loupeCenter = loupeCenterInCorner(fingerPosition, configPx, containerSize)

    // compute the bitmap region to sample
    val imageOffset = QuadCoordinateUtils.getImageOffset(containerSize, displaySize)

    // Focus position mapped to bitmap pixel coordinates
    val bitmapX =
        ((focusPosition.x - imageOffset.width) / displaySize.width * bitmap.width).coerceIn(
            0f,
            (bitmap.width - 1).toFloat(),
        )
    val bitmapY =
        ((focusPosition.y - imageOffset.height) / displaySize.height * bitmap.height).coerceIn(
            0f,
            (bitmap.height - 1).toFloat(),
        )

    // How many bitmap pixels the loupe shows in each direction
    val bitmapRegionHalf =
        (bitmap.width / displaySize.width.toFloat()) * configPx.loupeRadius / ZOOM_FACTOR

    val imageBitmap = remember(bitmap) { bitmap.asImageBitmap() }

    val quadLineColor = ArdoiseTheme.colors.accent
    val backgroundColor = ArdoiseTheme.colors.bg

    Canvas(
        modifier =
            Modifier.size(configDp.loupeRadius * 2).layout { measurable, constraints ->
                val placeable = measurable.measure(constraints)
                layout(placeable.width, placeable.height) {
                    placeable.placeRelative(
                        IntOffset(
                            (loupeCenter.x - configPx.loupeRadius).roundToInt(),
                            (loupeCenter.y - configPx.loupeRadius).roundToInt(),
                        )
                    )
                }
            }
    ) {
        val loupeDiameter = configPx.loupeRadius * 2
        val circlePath =
            Path().apply {
                addOval(androidx.compose.ui.geometry.Rect(0f, 0f, loupeDiameter, loupeDiameter))
            }

        clipPath(circlePath) {
            // Fill background so areas outside the image are opaque
            drawRect(color = backgroundColor)

            // Source rect in bitmap coordinates
            val srcLeft = (bitmapX - bitmapRegionHalf).toInt().coerceAtLeast(0)
            val srcTop = (bitmapY - bitmapRegionHalf).toInt().coerceAtLeast(0)
            val srcRight = (bitmapX + bitmapRegionHalf).toInt().coerceAtMost(bitmap.width)
            val srcBottom = (bitmapY + bitmapRegionHalf).toInt().coerceAtMost(bitmap.height)

            if (srcRight > srcLeft && srcBottom > srcTop) {

                // Destination offset – compensate when the source rect was clamped
                val dstOffsetX =
                    ((srcLeft - (bitmapX - bitmapRegionHalf)) / (2 * bitmapRegionHalf) *
                        loupeDiameter)
                val dstOffsetY =
                    ((srcTop - (bitmapY - bitmapRegionHalf)) / (2 * bitmapRegionHalf) *
                        loupeDiameter)

                val dstWidth =
                    ((srcRight - srcLeft) / (2 * bitmapRegionHalf) * loupeDiameter).toInt()
                val dstHeight =
                    ((srcBottom - srcTop) / (2 * bitmapRegionHalf) * loupeDiameter).toInt()

                drawImage(
                    image = imageBitmap,
                    srcOffset = IntOffset(srcLeft, srcTop),
                    srcSize = IntSize(srcRight - srcLeft, srcBottom - srcTop),
                    dstOffset = IntOffset(dstOffsetX.toInt(), dstOffsetY.toInt()),
                    dstSize = IntSize(dstWidth, dstHeight),
                )
            }

            // Draw quad overlay and edges inside the loupe
            // Convert each normalized quad corner to bitmap-pixel coords,
            // then to loupe-local coords using the same mapping as the bitmap sampling.
            if (quad != null) {
                val bitmapOriginX = bitmapX - bitmapRegionHalf
                val bitmapOriginY = bitmapY - bitmapRegionHalf
                val scale = loupeDiameter / (2 * bitmapRegionHalf)

                fun normalizedToLoupe(nx: Double, ny: Double): Offset {
                    val bx = (nx * bitmap.width).toFloat()
                    val by = (ny * bitmap.height).toFloat()
                    return Offset((bx - bitmapOriginX) * scale, (by - bitmapOriginY) * scale)
                }

                val loupeCorners =
                    listOf(
                        normalizedToLoupe(quad.topLeft.x, quad.topLeft.y),
                        normalizedToLoupe(quad.topRight.x, quad.topRight.y),
                        normalizedToLoupe(quad.bottomRight.x, quad.bottomRight.y),
                        normalizedToLoupe(quad.bottomLeft.x, quad.bottomLeft.y),
                    )

                // Draw quad edge lines on top
                for (i in 0 until 4) {
                    drawLine(
                        color = quadLineColor,
                        start = loupeCorners[i],
                        end = loupeCorners[(i + 1) % 4],
                        strokeWidth = 3f,
                    )
                }
            }
        }

        // The reticle, on the point held
        val center = Offset(configPx.loupeRadius, configPx.loupeRadius)
        drawReticle(center, reticle)

        // Border
        drawCircle(
            color = Color.White,
            radius = configPx.loupeRadius - borderWidth / 2,
            center = center,
            style = Stroke(width = borderWidth),
        )
    }
}

/**
 * Where the loupe stays while a handle is held (design M3 B): in the corner of the container
 * diagonally opposite to the finger, so that the finger never hides it nor the point it shows.
 */
internal fun loupeCenterInCorner(
    fingerPosition: Offset,
    configPx: LoupeLayoutConfig<Float>,
    containerSize: IntSize,
): Offset {
    val inset = configPx.screenMargin + configPx.loupeRadius
    val width = containerSize.width.toFloat()
    val height = containerSize.height.toFloat()
    val x = if (fingerPosition.x < width / 2) width - inset else inset
    val y = if (fingerPosition.y < height / 2) height - inset else inset
    return Offset(x, y)
}

/**
 * The reticle of the loupe: a cross of arms of [arm] pixels on [center], the point held. White on a
 * dark outline, seen on a white sheet as on a dark table (A4 of sous-étape 21b: white only, it
 * could not be seen on paper).
 */
internal fun DrawScope.drawReticle(center: Offset, arm: Float) {
    val outline = (density * RETICLE_OUTLINE_DP).coerceAtLeast(3f)
    val line = (density * RETICLE_LINE_DP).coerceAtLeast(1.5f)
    for ((color, width) in listOf(RETICLE_OUTLINE to outline, Color.White to line)) {
        drawLine(color, center - Offset(arm, 0f), center + Offset(arm, 0f), width)
        drawLine(color, center - Offset(0f, arm), center + Offset(0f, arm), width)
    }
}

private val RETICLE_OUTLINE = Color.Black.copy(alpha = 0.7f)
private const val RETICLE_OUTLINE_DP = 3.5f
private const val RETICLE_LINE_DP = 1.5f

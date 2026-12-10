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

// Adapted by Notes from FairScan v2.4.0 (commit 1f0fce5): `app/…/ui/screens/crop/CropScreen.kt`
// (the gestures on the frame: `DragQuadOverlay`, `DragMagnifyingGlass`), in the screen of the
// design
// (M3 B of `archive/document-scanning/design/`, sous-étape 11): on the photo of the page, always
// dark;
// handles at the corners and in the middle of the edges, the loupe in the opposite corner; Rotate
// left and right, Detect, Whole image; Cancel and Apply. The photo, the frame and the rotation are
// held by [PageCrop] (the crop of Notes reads its photo itself, `CropInitState` of FairScan isn't
// used).

import android.graphics.Bitmap
import android.graphics.Matrix
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.klaver.commons.R as CommonsR
import com.klaver.commons.compose.components.ardoise.ArdoiseButton
import com.klaver.commons.compose.components.ardoise.ArdoiseButtonVariant
import com.klaver.commons.compose.components.ardoise.ardoiseTopAppBarColors
import com.klaver.commons.compose.theme.ardoise.ArdoiseTheme
import com.klaver.notes.R
import com.klaver.notes.documentcrop.CropScreenState
import com.klaver.notes.documentcrop.QuadCoordinateUtils
import com.klaver.notes.documentcrop.QuadEditingHandler
import com.klaver.notes.documentcrop.Rotation
import com.klaver.notes.presentation.view.note.document.PageTool
import com.klaver.notes.presentation.view.note.document.WorkIndicator
import kotlinx.coroutines.delay

/**
 * The crop of a page (design M3 B), on its photo: [crop] holds the photo, the frame and the
 * rotation; [onApply] is called with the frame and the rotation once "Apply" is touched.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PageCropScreen(
    crop: PageCrop,
    title: String,
    onDetect: () -> Unit,
    onCancel: () -> Unit,
    onApply: () -> Unit,
) {
    val colors = ArdoiseTheme.colors
    Column(
        Modifier.fillMaxSize().background(colors.bg).windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        TopAppBar(
            title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            navigationIcon = {
                IconButton(onClick = onCancel) {
                    Icon(
                        painterResource(R.drawable.close),
                        contentDescription = stringResource(CommonsR.string.close),
                    )
                }
            },
            colors = ardoiseTopAppBarColors(),
            windowInsets = WindowInsets(0),
        )
        Box(
            Modifier.weight(1f).fillMaxWidth().padding(PHOTO_MARGIN),
            contentAlignment = Alignment.Center,
        ) {
            val photo = crop.photo
            if (photo == null) {
                WorkIndicator(Modifier.size(32.dp))
            } else {
                val shown = remember(photo, crop.rotation) { photo.turned(crop.rotation) }
                CropArea(crop.state, shown)
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceAround,
        ) {
            PageTool(
                R.drawable.rotate_left,
                R.string.rotate,
                description = R.string.rotate_left_description,
            ) {
                crop.rotate(clockwise = false)
            }
            PageTool(
                R.drawable.rotate_right,
                R.string.rotate,
                description = R.string.rotate_right_description,
            ) {
                crop.rotate(clockwise = true)
            }
            PageTool(
                R.drawable.document_scanner,
                R.string.crop_detect,
                enabled = crop.photo != null,
                working = crop.detecting,
                onClick = onDetect,
            )
            PageTool(R.drawable.crop, R.string.crop_whole_image, enabled = crop.photo != null) {
                crop.wholeImage()
            }
        }
        Row(
            Modifier.fillMaxWidth()
                .padding(horizontal = ArdoiseTheme.spacing.screen)
                .padding(bottom = ArdoiseTheme.spacing.s3, top = ArdoiseTheme.spacing.s1),
            horizontalArrangement = Arrangement.spacedBy(ArdoiseTheme.spacing.s3),
        ) {
            ArdoiseButton(
                text = stringResource(CommonsR.string.cancel),
                onClick = onCancel,
                variant = ArdoiseButtonVariant.Secondary,
                modifier = Modifier.weight(1f),
                block = true,
            )
            ArdoiseButton(
                text = stringResource(CommonsR.string.apply),
                onClick = onApply,
                enabled = crop.photo != null,
                modifier = Modifier.weight(1f),
                block = true,
            )
        }
    }
}

/** Room around the photo, for the handles on its edges. */
private val PHOTO_MARGIN = 20.dp

/** [this] photo turned by [rotation], clockwise. */
private fun Bitmap.turned(rotation: Rotation): Bitmap =
    if (rotation == Rotation.R0) this
    else {
        val matrix = Matrix().apply { postRotate(rotation.degrees.toFloat()) }
        Bitmap.createBitmap(this, 0, 0, width, height, matrix, true)
    }

@Composable
private fun CropArea(state: CropScreenState, bitmap: Bitmap) {
    val quadHandler = remember { QuadEditingHandler() }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val imageBitmap = remember(bitmap) { bitmap.asImageBitmap() }
        Image(
            bitmap = imageBitmap,
            contentDescription = null,
            modifier =
                Modifier.fillMaxSize().onGloballyPositioned { coordinates ->
                    state.containerSize = coordinates.size
                },
            contentScale = ContentScale.Fit,
        )
        DragQuadOverlay(state, quadHandler, bitmap)
        // Placed from the top left of the photo (the loupe places itself)
        Box(Modifier.fillMaxSize()) { DragMagnifyingGlass(state, bitmap) }
    }
}

@Composable
private fun DragQuadOverlay(state: CropScreenState, quadHandler: QuadEditingHandler, bmp: Bitmap) {
    if (state.editableQuad == null || state.containerSize == null) return

    val containerSize = state.containerSize!!
    val displaySize = QuadCoordinateUtils.calculateDisplaySize(bmp.width, bmp.height, containerSize)
    val liftWiggleThresholdPx =
        with(LocalDensity.current) { CropScreenState.LIFT_WIGGLE_MAX_DISTANCE.toPx() }

    QuadOverlay(
        quad = state.editableQuad!!,
        containerSize = containerSize,
        displaySize = displaySize,
        heldHandle =
            state.draggedCornerIndex.takeIf { it >= 0 }
                ?: state.touchDownCornerIndex.takeIf { state.isTouching }
                ?: -1,
        modifier =
            Modifier.pointerInput(containerSize, displaySize) {
                    detectDragGestures(
                        onDragStart = { startPos ->
                            val quad = state.editableQuad ?: return@detectDragGestures
                            state.dragPosition = startPos

                            // Prefer the index stored at raw touch-down (exact touch position,
                            // before slop). Fall back to re-detecting at the slop position only
                            // when the raw-touch handler missed the down event.
                            val handle =
                                if (state.touchDownCornerIndex >= 0) {
                                    state.touchDownCornerIndex
                                } else {
                                    quadHandler.findTouchedHandle(
                                        startPos,
                                        quad,
                                        containerSize,
                                        displaySize,
                                    )
                                }

                            if (handle >= 0) {
                                state.startCornerDrag(handle)
                            }
                        },
                        onDragEnd = {
                            state.rollbackLastDragStepIfLikelyLiftWiggle(liftWiggleThresholdPx)
                            state.endDrag()
                            state.onTouchUp()
                        },
                        onDragCancel = {
                            state.rollbackLastDragStepIfLikelyLiftWiggle(liftWiggleThresholdPx)
                            state.endDrag()
                            state.onTouchUp()
                        },
                        onDrag = { change, dragAmount ->
                            // change.consume() is intentionally omitted: detectDragGestures
                            // already calls it.consume() internally after this callback returns.
                            state.dragPosition = change.position
                            val quad = state.editableQuad ?: return@detectDragGestures
                            state.recordDragStep(quad, dragAmount)
                            if (state.draggedCornerIndex >= 0) {
                                state.updateQuad(
                                    quadHandler.updateQuadHandle(
                                        quad,
                                        state.draggedCornerIndex,
                                        dragAmount,
                                        displaySize,
                                    )
                                )
                            }
                        },
                    )
                }
                // Second pointer-input: fires immediately on press (before touch slop)
                // so the loupe appears as soon as the finger touches a handle.
                .pointerInput(containerSize, displaySize) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val quad = state.editableQuad
                        if (quad != null) {
                            val index =
                                quadHandler.findTouchedHandle(
                                    down.position,
                                    quad,
                                    containerSize,
                                    displaySize,
                                )
                            if (index >= 0) {
                                state.onTouchDown(down.position, index)
                            }
                        }
                        // For a tap (no drag): waitForUpOrCancellation() sees the UP event and
                        // returns it, so we call onTouchUp() here.
                        // For a drag: detectDragGestures consumes move events, causing
                        // waitForUpOrCancellation() to return null. We do NOT call onTouchUp()
                        // here; onDragEnd / onDragCancel above handle that instead.
                        if (waitForUpOrCancellation() != null) {
                            state.onTouchUp()
                        }
                    }
                },
    )
}

@Composable
private fun DragMagnifyingGlass(state: CropScreenState, bitmap: Bitmap) {
    // showLoupe becomes true immediately on touch-down and stays true for
    // one additional second after the finger is lifted.
    var showLoupe by remember { mutableStateOf(false) }
    // Remember the last valid focus position so the loupe keeps rendering
    // correctly during the 1-second fade-out (when dragged indices are reset).
    var lastKnownHandle by remember { mutableIntStateOf(-1) }

    LaunchedEffect(state.isTouching) {
        if (state.isTouching) {
            showLoupe = true
        } else {
            delay(1_000)
            showLoupe = false
        }
    }

    if (!showLoupe || state.dragPosition == null || state.containerSize == null) return

    val containerSize = state.containerSize!!
    val displaySize =
        QuadCoordinateUtils.calculateDisplaySize(bitmap.width, bitmap.height, containerSize)
    val quad = state.editableQuad

    // Resolve which handle to focus on.
    // Priority: active drag > pre-drag touch-down > the last one (fade-out phase).
    val activeHandle =
        state.draggedCornerIndex.takeIf { it >= 0 } ?: state.touchDownCornerIndex.takeIf { it >= 0 }
    if (activeHandle != null) lastKnownHandle = activeHandle
    val handle = activeHandle ?: lastKnownHandle

    val focusPosition =
        quad
            ?.let { QuadEditingHandler.handlePoint(it, handle) }
            ?.let { QuadCoordinateUtils.normalizedToScreen(it, containerSize, displaySize) }
            ?: state.dragPosition
            ?: return

    MagnifyingGlass(
        bitmap = bitmap,
        fingerPosition = state.dragPosition ?: Offset.Zero,
        focusPosition = focusPosition,
        containerSize = containerSize,
        displaySize = displaySize,
        quad = quad,
    )
}

package com.klaver.notes.desktop.editor.document

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.awt.Cursor

/**
 * The edge of the panel of the note, dragged to resize it (P15 of 21c, asked by the user): a band
 * [EDGE_WIDTH] wide over the line between the reader and the panel, with the pointer of a
 * horizontal resize. The panel follows the pointer exactly ([onResize] with the width it would
 * have, from [width] at the press; dragged to the left, it grows), [onResizeEnd] when the button is
 * released; a double click gives it the width of the design again ([onReset]).
 */
@Composable
internal fun PanelEdge(
    width: Dp,
    onResize: (Dp) -> Unit,
    onResizeEnd: () -> Unit,
    onReset: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val current by rememberUpdatedState(width)
    val resize by rememberUpdatedState(onResize)
    val resizeEnd by rememberUpdatedState(onResizeEnd)
    val reset by rememberUpdatedState(onReset)
    Box(
        modifier =
            modifier
                .width(EDGE_WIDTH)
                .fillMaxHeight()
                .pointerHoverIcon(PointerIcon(Cursor(Cursor.E_RESIZE_CURSOR)))
                .pointerInput(Unit) {
                    var lastTap = 0L
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        down.consume()
                        val start = current
                        // In pixels: the band moves with the panel, a change is told in its place
                        // of the moment, so the sum of the changes is what the pointer did
                        var moved = 0f
                        while (true) {
                            val change =
                                awaitPointerEvent().changes.firstOrNull { it.id == down.id }
                                    ?: break
                            if (!change.pressed) {
                                change.consume()
                                break
                            }
                            val step = change.positionChange().x
                            if (step != 0f) {
                                moved += step
                                resize(start - moved.toDp())
                            }
                            change.consume()
                        }
                        if (moved == 0f) {
                            val double =
                                down.uptimeMillis - lastTap <=
                                    viewConfiguration.doubleTapTimeoutMillis
                            lastTap = if (double) 0L else down.uptimeMillis
                            if (double) reset()
                        } else {
                            lastTap = 0L
                            resizeEnd()
                        }
                    }
                }
                .testTag(DOCUMENT_PANEL_EDGE_TAG)
    )
}

/** The band that takes the pointer, over the line between the reader and the panel. */
internal val EDGE_WIDTH = 8.dp

/** How much of [EDGE_WIDTH] is over the reader (the rest is over the panel). */
internal val EDGE_OVER_READER = 2.dp

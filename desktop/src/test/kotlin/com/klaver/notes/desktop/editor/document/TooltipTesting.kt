@file:OptIn(ExperimentalTestApi::class)

package com.klaver.notes.desktop.editor.document

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performMouseInput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue

/** Longer than the delay of the tooltips of the PC (600 ms). */
private const val TOOLTIP_WAIT_MILLIS = 1_500L

/**
 * The pointer moved over the node tagged [tag] (at [x], [y] of its size, its centre by default) and
 * left there longer than the delay of a tooltip: the bounds in the window of the tooltip that says
 * [text] (`null`: no tooltip), with those of the node.
 */
internal fun ComposeUiTest.hoverTooltip(
    tag: String,
    text: String,
    x: Float = 0.5f,
    y: Float = 0.5f,
): Pair<Rect?, Rect> {
    val node = onNodeWithTag(tag, useUnmergedTree = true)
    node.performMouseInput { moveTo(androidx.compose.ui.geometry.Offset(width * x, height * y)) }
    mainClock.advanceTimeBy(TOOLTIP_WAIT_MILLIS)
    waitForIdle()
    val bounds = node.fetchSemanticsNode().boundsInWindow
    val tooltip = onAllNodes(hasText(text)).fetchSemanticsNodes().singleOrNull()?.boundsInWindow
    return tooltip to bounds
}

/** The pointer leaves the node tagged [tag] (to the top left corner of the window). */
internal fun ComposeUiTest.leave(tag: String) {
    onNodeWithTag(tag, useUnmergedTree = true).performMouseInput {
        moveTo(androidx.compose.ui.geometry.Offset(-left - 1f, -top - 1f))
    }
    mainClock.advanceTimeBy(TOOLTIP_WAIT_MILLIS)
    waitForIdle()
}

/**
 * P17 of 21c: the tooltip that says [text] is shown above the node tagged [tag], over none of it
 * (it would take the clicks of the pointer), wherever the pointer is on it.
 */
internal fun ComposeUiTest.assertTooltipAbove(tag: String, text: String) {
    for ((x, y) in listOf(0.5f to 0.5f, 0.5f to 0.95f, 0.05f to 0.05f, 0.95f to 0.95f)) {
        val (tooltip, bounds) = hoverTooltip(tag, text, x, y)
        assertTrue("no tooltip \"$text\" over $tag at ($x, $y)", tooltip != null)
        tooltip!!
        assertTrue(
            "tooltip \"$text\" $tooltip not above $tag $bounds (pointer at $x, $y)",
            tooltip.bottom <= bounds.top,
        )
        leave(tag)
    }
}

/** P17 of 21c: no tooltip that says [text] over the node tagged [tag]. */
internal fun ComposeUiTest.assertNoTooltip(tag: String, text: String) {
    val (tooltip, _) = hoverTooltip(tag, text)
    assertEquals("tooltip \"$text\" over $tag", null, tooltip)
    leave(tag)
}

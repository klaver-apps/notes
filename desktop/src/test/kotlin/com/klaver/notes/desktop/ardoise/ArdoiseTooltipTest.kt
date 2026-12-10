package com.klaver.notes.desktop.ardoise

import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * P17 of 21c (`archive/document-scanning`): a tooltip of the PC is beside its component, centred on
 * it, never over it. Placed near the pointer (the default of `TooltipArea`), it was moved up over
 * the pointer at the bottom of the window and took the clicks of the button.
 */
class ArdoiseTooltipTest {
    private val window = IntSize(1000, 600)
    private val tooltip = IntSize(100, 20)
    private val gap = 4

    private fun place(above: Boolean, button: IntRect) =
        BesidePositionProvider(above, gap)
            .calculatePosition(button, window, LayoutDirection.Ltr, tooltip)

    @Test
    fun belowTheComponentByDefault() {
        assertEquals(IntOffset(450, 244), place(false, IntRect(480, 200, 520, 240)))
    }

    @Test
    fun aboveTheComponentWhenAsked() {
        assertEquals(IntOffset(450, 176), place(true, IntRect(480, 200, 520, 240)))
    }

    /** The case of the zoom of the documents: at the bottom of the window. */
    @Test
    fun aboveAtTheBottomOfTheWindowNotOverTheComponent() {
        assertEquals(IntOffset(450, 546), place(false, IntRect(480, 570, 520, 590)))
    }

    /** The case of "Page X of N" of the viewer of the PDF joined, in a bar at the top. */
    @Test
    fun belowAtTheTopOfTheWindow() {
        assertEquals(IntOffset(450, 24), place(true, IntRect(480, 0, 520, 20)))
    }

    @Test
    fun movedSidewaysToStayInTheWindow() {
        assertEquals(IntOffset(896, 176), place(true, IntRect(960, 200, 1000, 240)))
        assertEquals(IntOffset(4, 176), place(true, IntRect(0, 200, 30, 240)))
    }
}

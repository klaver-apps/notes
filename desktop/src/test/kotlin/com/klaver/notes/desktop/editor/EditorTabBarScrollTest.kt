package com.klaver.notes.desktop.editor

import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerButtons
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.ScrollWheel
import androidx.compose.ui.test.SkikoComposeUiTest
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.test.withKeyDown
import com.klaver.notes.desktop.ardoise.TAB_BAR_FADE_END_TAG
import com.klaver.notes.desktop.ardoise.TAB_BAR_FADE_START_TAG
import com.klaver.notes.desktop.data.SampleData
import com.klaver.notes.desktop.data.StoredNote
import com.klaver.notes.desktop.main.MainModel
import com.klaver.notes.desktop.main.MainTestData
import com.klaver.notes.desktop.main.TIMEOUT
import com.klaver.notes.desktop.main.WINDOW_HEIGHT
import com.klaver.notes.desktop.main.WINDOW_WIDTH
import java.awt.event.MouseEvent
import java.awt.event.MouseWheelEvent
import java.util.Locale
import javax.swing.JComponent
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * The bar of the tabs when they don't fit (P7 of 21c, `archive/document-scanning`): the mouse wheel
 * (vertical) and the touchpad (horizontal) over the bar move it; the tab shown (a click in the
 * column, Ctrl+Tab) comes into view; a fade at an edge says there are tabs beyond it.
 */
@OptIn(ExperimentalTestApi::class, InternalComposeUiApi::class)
class EditorTabBarScrollTest {
    private lateinit var defaultLocale: Locale
    private lateinit var data: MainTestData

    @Before
    fun setUp() {
        defaultLocale = Locale.getDefault()
        Locale.setDefault(Locale.FRANCE)
        data = MainTestData()
    }

    @After
    fun tearDown() {
        Locale.setDefault(defaultLocale)
        data.close()
    }

    private fun note(id: String): StoredNote = runBlocking { data.database.note(id) }!!

    /** The notes of the sample data, opened one after the other: ten tabs. */
    private fun ComposeUiTest.openTenTabs(): Pair<MainModel, List<String>> {
        val ids =
            SampleData.notes().map { it.first }.filter { note(it).note.folder.name == "NOTES" }
        val opened = ids.take(TABS)
        val model = showEditorWindow(data) { model -> opened.forEach { model.openNote(note(it)) } }
        awaitTag(EDITOR_TITLE_TAG)
        waitUntil(timeoutMillis = TIMEOUT) { model.editors.tabs.value.size == TABS }
        waitForIdle()
        return model to opened
    }

    private fun ComposeUiTest.bar(): Rect =
        onNodeWithTag(EDITOR_TAB_BAR_TAG).fetchSemanticsNode().boundsInRoot

    /**
     * Where the tab [index] (in the order of the tabs) starts, scrolled out of the bar or not (its
     * bounds in the window are clipped by the bar).
     */
    private fun ComposeUiTest.tabStart(index: Int): Float =
        onAllNodesWithTag(EDITOR_TAB_TAG, useUnmergedTree = true)
            .fetchSemanticsNodes()
            .plus(onNodeWithTag(EDITOR_ACTIVE_TAB_TAG).fetchSemanticsNode())
            .map { it.positionInRoot.x }
            .sorted()[index]

    private fun ComposeUiTest.firstTabLeft(): Float = tabStart(0)

    @Test
    fun theMouseWheelOverTheBarMovesTheTabs() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            openTenTabs()
            // The last one opened is shown, at the end: the first ones are out of the bar
            val start = firstTabLeft()
            assertTrue("first tab at $start, bar ${bar()}", start < bar().left)
            // Wheel up (towards the start), then down
            onNodeWithTag(EDITOR_TAB_BAR_TAG).performMouseInput {
                moveTo(center)
                scroll(-WHEEL, ScrollWheel.Vertical)
            }
            waitForIdle()
            val back = firstTabLeft()
            assertTrue("wheel up: first tab from $start to $back", back > start + MOVED)
            onNodeWithTag(EDITOR_TAB_BAR_TAG).performMouseInput {
                moveTo(center)
                scroll(WHEEL, ScrollWheel.Vertical)
            }
            waitForIdle()
            assertTrue("wheel down: first tab at ${firstTabLeft()}", firstTabLeft() < back - MOVED)
        }

    @Test
    fun theWheelOfAMouseOfTheDesktopMovesTheTabs() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            openTenTabs()
            val start = firstTabLeft()
            val at = bar().center
            // As the window gets them from AWT (`ComposeSceneMediator`): the pointer over the
            // bar, then notches of the wheel up (towards the start), each its own event
            sendAwtPointer(PointerEventType.Move, at)
            repeat(NOTCHES) {
                sendAwtPointer(
                    PointerEventType.Scroll,
                    at,
                    delta = Offset(0f, -1f),
                    native = wheelEvent(at, -1),
                )
                waitForIdle()
            }
            mainClock.advanceTimeBy(ANIMATION_MILLIS)
            waitForIdle()
            val back = firstTabLeft()
            assertTrue("AWT wheel up: first tab from $start to $back", back > start + MOVED)
        }

    @Test
    fun theTouchpadOfTheDesktopThroughXWaylandMovesTheTabs() {
        // Two fingers sideways on the touchpad: XWayland gives the X buttons 6 (left) and 7
        // (right), which AWT doesn't take for a wheel but for the buttons 4 and 5 (`XWindow`):
        // a press and a release for each step, "back" and "forward" for Compose
        for (width in listOf(WINDOW_WIDTH, NARROW_WIDTH)) {
            runDesktopComposeUiTest(width, WINDOW_HEIGHT) {
                openTenTabs()
                val start = firstTabLeft()
                val at = bar().center
                sendAwtPointer(PointerEventType.Move, at)
                repeat(NOTCHES) { sideStep(at, AWT_SCROLL_LEFT) }
                val back = firstTabLeft()
                assertTrue("$width: left from $start to $back", back > start + MOVED)
                repeat(NOTCHES) { sideStep(at, AWT_SCROLL_RIGHT) }
                assertTrue("$width: right from $back", firstTabLeft() < back - MOVED)
            }
        }
    }

    /** One step of a sideways scroll of the touchpad, as AWT gives it under X11 ([button]). */
    private fun SkikoComposeUiTest.sideStep(at: Offset, button: Int) {
        val left = button == AWT_SCROLL_LEFT
        val pressed = PointerButtons(isBackPressed = left, isForwardPressed = !left)
        val composeButton = if (left) PointerButton.Back else PointerButton.Forward
        sendAwtPointer(
            PointerEventType.Press,
            at,
            buttons = pressed,
            button = composeButton,
            native = mouseEvent(at, MouseEvent.MOUSE_PRESSED, button),
        )
        sendAwtPointer(
            PointerEventType.Release,
            at,
            button = composeButton,
            native = mouseEvent(at, MouseEvent.MOUSE_RELEASED, button),
        )
        waitForIdle()
    }

    @Test
    fun theTouchpadOverTheBarMovesTheTabs() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            openTenTabs()
            val start = firstTabLeft()
            // Two fingers to the right on the touchpad: a horizontal scroll, towards the start
            onNodeWithTag(EDITOR_TAB_BAR_TAG).performMouseInput {
                moveTo(center)
                scroll(-WHEEL, ScrollWheel.Horizontal)
            }
            waitForIdle()
            val back = firstTabLeft()
            assertTrue("touchpad: first tab from $start to $back", back > start + MOVED)
        }

    @Test
    fun theTabShownComesIntoView() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val (model, opened) = openTenTabs()
            // Ctrl+Tab from the last one: the first tab is shown, and in view
            onNodeWithTag(EDITOR_TITLE_TAG).performKeyInput {
                withKeyDown(Key.CtrlLeft) { pressKey(Key.Tab) }
            }
            waitUntil(timeoutMillis = TIMEOUT) {
                model.editors.active.value?.noteId == opened.first()
            }
            waitForIdle()
            val shown = onNodeWithTag(EDITOR_ACTIVE_TAB_TAG).fetchSemanticsNode().boundsInRoot
            assertTrue("Ctrl+Tab: $shown in ${bar()}", shown.left >= bar().left - 1f)
            // A note already open, opened again (the column): its tab is shown, in view
            runOnIdle { model.openNote(note(opened.last())) }
            waitUntil(timeoutMillis = TIMEOUT) {
                model.editors.active.value?.noteId == opened.last()
            }
            waitForIdle()
            val last = onNodeWithTag(EDITOR_ACTIVE_TAB_TAG).fetchSemanticsNode().boundsInRoot
            assertTrue("opened again: $last in ${bar()}", last.right <= bar().right + 1f)
        }

    @Test
    fun aFadeAtAnEdgeSaysThereAreMoreTabs() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            openTenTabs()
            // At the end: more tabs before, none after
            awaitTag(TAB_BAR_FADE_START_TAG)
            assertTrue(onAllNodesWithTag(TAB_BAR_FADE_END_TAG).fetchSemanticsNodes().isEmpty())
            onNodeWithTag(EDITOR_TAB_BAR_TAG).performMouseInput {
                moveTo(center)
                scroll(-WHEEL * 20, ScrollWheel.Vertical)
            }
            // At the start: more tabs after, none before
            awaitTag(TAB_BAR_FADE_END_TAG)
            waitUntil(timeoutMillis = TIMEOUT) {
                onAllNodesWithTag(TAB_BAR_FADE_START_TAG).fetchSemanticsNodes().isEmpty()
            }
        }

    private fun SkikoComposeUiTest.sendAwtPointer(
        type: PointerEventType,
        at: Offset,
        delta: Offset = Offset.Zero,
        buttons: PointerButtons = PointerButtons(),
        button: PointerButton? = null,
        native: MouseEvent? = null,
    ) = runOnUiThread {
        scene.sendPointerEvent(
            eventType = type,
            position = at,
            scrollDelta = delta,
            timeMillis = mainClock.currentTime,
            type = PointerType.Mouse,
            buttons = buttons,
            nativeEvent = native,
            button = button,
        )
    }

    private fun mouseEvent(at: Offset, id: Int, button: Int) =
        MouseEvent(
            AwtSource,
            id,
            System.currentTimeMillis(),
            0,
            at.x.toInt(),
            at.y.toInt(),
            at.x.toInt(),
            at.y.toInt(),
            1,
            false,
            button,
        )

    /** A notch of the wheel of a mouse, as AWT gives it under X11 (3 lines, `rotation`). */
    private fun wheelEvent(at: Offset, rotation: Int) =
        MouseWheelEvent(
            AwtSource,
            MouseEvent.MOUSE_WHEEL,
            System.currentTimeMillis(),
            0,
            at.x.toInt(),
            at.y.toInt(),
            at.x.toInt(),
            at.y.toInt(),
            0,
            false,
            MouseWheelEvent.WHEEL_UNIT_SCROLL,
            3,
            rotation,
            rotation.toDouble(),
        )

    private object AwtSource : JComponent()

    private companion object {
        const val NOTCHES = 3
        /** The X buttons 6 and 7 (scroll left, right), as AWT names them. */
        const val AWT_SCROLL_LEFT = 4
        const val AWT_SCROLL_RIGHT = 5
        const val NARROW_WIDTH = 800
        const val ANIMATION_MILLIS = 1000L
        const val TABS = 10
        const val WHEEL = 3f
        const val MOVED = 20f
    }
}

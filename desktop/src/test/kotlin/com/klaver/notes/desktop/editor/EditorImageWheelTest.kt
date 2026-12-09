package com.klaver.notes.desktop.editor

import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerButtons
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.ScrollWheel
import androidx.compose.ui.test.SkikoComposeUiTest
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import com.klaver.notes.desktop.data.StoredNote
import com.klaver.notes.desktop.main.MainTestData
import com.klaver.notes.desktop.main.WINDOW_HEIGHT
import com.klaver.notes.desktop.main.WINDOW_WIDTH
import com.klaver.notes.desktop.main.awaitText
import java.awt.event.MouseEvent
import java.awt.event.MouseWheelEvent
import java.util.Locale
import javax.swing.JComponent
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * G3 of 21g (the user: "ajoute aussi la possibilité de scroller avec la molette pour faire défiler
 * les images ; une fois sur la dernière image, scroller ne revient _pas_ au début"): the wheel and
 * the touchpad over the images of a note show the next or the previous one, one per gesture, never
 * from the last back to the first; past the last (or the first) one, and beside the images, the
 * note scrolls as before. Real wheel events: those of the test and those AWT gives under X11.
 */
@OptIn(ExperimentalTestApi::class, InternalComposeUiApi::class)
class EditorImageWheelTest {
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

    private val beach = MainTestData.id("Week-end à la mer")

    private fun note(id: String): StoredNote = runBlocking { data.database.note(id) }!!

    /** The beach (three images), long enough to scroll when [long]. */
    private fun ComposeUiTest.openBeach(long: Boolean = false) {
        if (long) {
            runBlocking {
                data.database.updateNotes(listOf(beach)) {
                    it.copy(body = (1..80).joinToString("\n") { line -> "Ligne $line" })
                }
            }
        }
        showEditorWindow(data) { it.openNote(note(beach)) }
        awaitTag(EDITOR_TITLE_TAG)
        awaitTag(EDITOR_IMAGES_TAG)
        awaitText("1 / 3")
    }

    private fun ComposeUiTest.editorScroll(): Float =
        onNodeWithTag(EDITOR_CONTENT_TAG)
            .fetchSemanticsNode()
            .config[SemanticsProperties.VerticalScrollAxisRange]
            .value()

    /** "2 / 3" over the images, once the pager rests. */
    private fun ComposeUiTest.place(): String {
        mainClock.advanceTimeBy(ANIMATION_MILLIS)
        waitForIdle()
        return onNode(
                hasText(" / ", substring = true) and hasAnyAncestor(hasTestTag(EDITOR_IMAGES_TAG)),
                useUnmergedTree = true,
            )
            .fetchSemanticsNode()
            .config[SemanticsProperties.Text]
            .joinToString { it.text }
    }

    /** A gesture of its own: the previous one is over (the user's pause between two). */
    private fun pause() = Thread.sleep(GESTURE_GAP_MILLIS + 100)

    /** One notch of the wheel over the images (a test's event), down when [delta] > 0. */
    private fun ComposeUiTest.wheel(delta: Float, axis: ScrollWheel = ScrollWheel.Vertical) {
        pause()
        onNodeWithTag(EDITOR_IMAGES_TAG).performMouseInput {
            moveTo(center)
            scroll(delta, axis)
        }
        waitForIdle()
    }

    @Test
    fun theWheelOverTheImagesShowsTheNextAndThePreviousOneWithoutLooping() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            openBeach()
            wheel(1f)
            assertEquals("2 / 3", place())
            wheel(1f)
            assertEquals("3 / 3", place())
            // The last one: never back to the first
            wheel(1f)
            assertEquals("3 / 3", place())
            wheel(-1f)
            assertEquals("2 / 3", place())
            wheel(-1f)
            assertEquals("1 / 3", place())
            wheel(-1f)
            assertEquals("1 / 3", place())
        }

    @Test
    fun aSidewaysScrollOverTheImagesShowsTheNextOne() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            openBeach()
            wheel(1f, ScrollWheel.Horizontal)
            assertEquals("2 / 3", place())
            wheel(-1f, ScrollWheel.Horizontal)
            assertEquals("1 / 3", place())
        }

    /**
     * The touchpad: many small steps (Wayland), or many whole notches in a row (XWayland makes
     * clicks of the wheel of them), for one gesture of two fingers: one image, not one per step.
     */
    @Test
    fun aGestureOfTheTouchpadShowsOneImageOnly() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            openBeach()
            // Whole notches in a row, one a frame, as AWT gives them under X11: one image
            pause()
            val at = onNodeWithTag(EDITOR_IMAGES_TAG).fetchSemanticsNode().boundsInRoot.center
            sendAwtPointer(PointerEventType.Move, at)
            repeat(12) { frameStep(at, 1f, native = wheelEvent(at, 1)) }
            assertEquals("2 / 3", place())
            // Small steps (Wayland): nothing until they make a notch, then one image
            pause()
            repeat(4) { frameStep(at, -0.2f) }
            assertEquals("2 / 3", place())
            repeat(26) { frameStep(at, -0.2f) }
            assertEquals("1 / 3", place())
        }

    /** A step of the touchpad over the images, then a frame: the pager moves meanwhile. */
    private fun SkikoComposeUiTest.frameStep(at: Offset, delta: Float, native: MouseEvent? = null) {
        sendAwtPointer(PointerEventType.Scroll, at, delta = Offset(0f, delta), native = native)
        mainClock.advanceTimeBy(FRAME_MILLIS)
        Thread.sleep(FRAME_MILLIS)
    }

    /** The wheel of a mouse as the window gets it from AWT: a notch, an image. */
    @Test
    fun theWheelOfAMouseOfTheDesktopShowsTheNextImage() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            openBeach()
            val at = onNodeWithTag(EDITOR_IMAGES_TAG).fetchSemanticsNode().boundsInRoot.center
            repeat(2) {
                pause()
                sendAwtPointer(PointerEventType.Move, at)
                sendAwtPointer(
                    PointerEventType.Scroll,
                    at,
                    delta = Offset(0f, 1f),
                    native = wheelEvent(at, 1),
                )
                waitForIdle()
            }
            assertEquals("3 / 3", place())
        }

    /**
     * Two fingers sideways on the touchpad through XWayland: the X buttons 6 and 7, pressed then
     * released at each step, which AWT gives as its buttons 4 and 5 (see the tab bar).
     */
    @Test
    fun theTouchpadSidewaysThroughXWaylandShowsTheNextImage() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            openBeach()
            pause()
            val at = onNodeWithTag(EDITOR_IMAGES_TAG).fetchSemanticsNode().boundsInRoot.center
            sendAwtPointer(PointerEventType.Move, at)
            repeat(8) { sideStep(at, AWT_SCROLL_RIGHT) }
            assertEquals("2 / 3", place())
            pause()
            repeat(8) { sideStep(at, AWT_SCROLL_LEFT) }
            assertEquals("1 / 3", place())
        }

    /**
     * Past the last image the wheel hands over to the note, which scrolls; before the first one,
     * the same (the note is at its top: nothing moves). Beside the images, the note scrolls.
     */
    @Test
    fun pastTheLastImageTheWheelScrollsTheNote() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            openBeach(long = true)
            wheel(1f)
            wheel(1f)
            assertEquals("3 / 3", place())
            assertEquals(0f, editorScroll())
            wheel(WHEEL)
            mainClock.advanceTimeBy(ANIMATION_MILLIS)
            waitForIdle()
            assertEquals("3 / 3", place())
            assertTrue("the note scrolled: ${editorScroll()}", editorScroll() > 0f)
        }

    @Test
    fun besideTheImagesTheWheelScrollsTheNote() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            openBeach(long = true)
            pause()
            onNodeWithTag(EDITOR_BODY_TAG).performMouseInput {
                moveTo(center)
                scroll(WHEEL)
            }
            mainClock.advanceTimeBy(ANIMATION_MILLIS)
            waitForIdle()
            assertEquals("1 / 3", place())
            assertTrue("the note scrolled: ${editorScroll()}", editorScroll() > 0f)
        }

    /**
     * The note scrolled by the wheel brings its images under the pointer: the gesture goes on
     * scrolling the note, it doesn't turn into a change of image on the way.
     */
    @Test
    fun aScrollOfTheNoteGoesOnOverTheImagesItBrings() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            openBeach(long = true)
            wheel(1f)
            assertEquals("2 / 3", place())
            // Down the note, beside the images
            pause()
            onNodeWithTag(EDITOR_BODY_TAG).performMouseInput {
                moveTo(center)
                scroll(WHEEL * 3)
            }
            mainClock.advanceTimeBy(ANIMATION_MILLIS)
            waitForIdle()
            val down = editorScroll()
            assertTrue("the note scrolled: $down", down > 0f)
            // Then up, the pointer where the images come back: one gesture, the note only
            pause()
            val at =
                onNodeWithTag(EDITOR_CONTENT_TAG).fetchSemanticsNode().boundsInRoot.topCenter +
                    Offset(0f, 100f)
            sendAwtPointer(PointerEventType.Move, at)
            repeat(30) {
                sendAwtPointer(
                    PointerEventType.Scroll,
                    at,
                    delta = Offset(0f, -1f),
                    native = wheelEvent(at, -1),
                )
                mainClock.advanceTimeBy(FRAME_MILLIS)
                Thread.sleep(FRAME_MILLIS)
            }
            mainClock.advanceTimeBy(ANIMATION_MILLIS)
            waitForIdle()
            assertEquals(0f, editorScroll())
            assertEquals("2 / 3", place())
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
        mainClock.advanceTimeBy(FRAME_MILLIS)
        Thread.sleep(FRAME_MILLIS)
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
        /** The X buttons 6 and 7 (scroll left, right), as AWT names them. */
        const val AWT_SCROLL_LEFT = 4
        const val AWT_SCROLL_RIGHT = 5
        const val ANIMATION_MILLIS = 1000L
        const val FRAME_MILLIS = 16L
        const val WHEEL = 10f
    }
}

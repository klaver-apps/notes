package com.klaver.notes.desktop.editor

import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SkikoComposeUiTest
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import com.klaver.notes.desktop.data.StoredNote
import com.klaver.notes.desktop.main.MainTestData
import com.klaver.notes.desktop.main.WINDOW_HEIGHT
import com.klaver.notes.desktop.main.WINDOW_WIDTH
import com.klaver.notes.desktop.main.awaitText
import java.awt.event.KeyEvent as AwtKeyEvent
import java.awt.event.MouseEvent
import java.awt.event.MouseWheelEvent
import java.util.Locale
import javax.swing.JComponent
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

/**
 * G4 of 21g (the user: "dans la visionneuse, une fois la photo ouverte, on doit pouvoir utiliser la
 * molette et les flèches du clavier pour naviguer"): in the viewer of an image of a note, the wheel
 * (one image per gesture, as over the images of the note) and the arrows ← → show the previous or
 * the next image, never from the last back to the first. Real events: the viewer opened by a click,
 * the keys and the wheel as the window gets them from AWT.
 */
@OptIn(ExperimentalTestApi::class, InternalComposeUiApi::class)
class EditorImageViewerTest {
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

    /** The beach (three images), its first image in the viewer, opened by a click. */
    private fun ComposeUiTest.openViewer() {
        showEditorWindow(data) { it.openNote(note(beach)) }
        awaitTag(EDITOR_TITLE_TAG)
        awaitTag(EDITOR_IMAGES_TAG)
        onNodeWithTag(EDITOR_IMAGES_TAG).performMouseInput { click(center) }
        awaitTag(IMAGE_VIEWER_TAG)
        waitForIdle()
        assertEquals("1 / 3", place())
    }

    /** "2 / 3" in the bar of the viewer. */
    private fun ComposeUiTest.place(): String {
        waitForIdle()
        return onNode(
                hasText(" / ", substring = true) and hasAnyAncestor(hasTestTag(IMAGE_VIEWER_TAG)),
                useUnmergedTree = true,
            )
            .fetchSemanticsNode()
            .config[SemanticsProperties.Text]
            .joinToString { it.text }
    }

    /** A gesture of its own: the previous one is over (the user's pause between two). */
    private fun pause() = Thread.sleep(GESTURE_GAP_MILLIS + 100)

    /** A key pressed and released, as the window gets it from AWT (to the focused element). */
    private fun SkikoComposeUiTest.press(code: Int) {
        for (id in listOf(AwtKeyEvent.KEY_PRESSED, AwtKeyEvent.KEY_RELEASED)) {
            runOnUiThread {
                val native =
                    AwtKeyEvent(
                        AwtSource,
                        id,
                        System.currentTimeMillis(),
                        0,
                        code,
                        AwtKeyEvent.CHAR_UNDEFINED,
                    )
                val type =
                    if (id == AwtKeyEvent.KEY_PRESSED) KeyEventType.KeyDown else KeyEventType.KeyUp
                scene.sendKeyEvent(KeyEvent(Key(code), type, nativeEvent = native))
            }
        }
        waitForIdle()
    }

    /**
     * A notch of the wheel of a mouse over the image, as AWT gives it (down when [rotation] > 0).
     */
    private fun SkikoComposeUiTest.wheel(rotation: Int) {
        pause()
        val at = onNodeWithTag(IMAGE_VIEWER_TAG).fetchSemanticsNode().boundsInRoot.center
        pointer(PointerEventType.Move, at)
        pointer(
            PointerEventType.Scroll,
            at,
            Offset(0f, rotation.toFloat()),
            wheelEvent(at, rotation),
        )
        waitForIdle()
    }

    private fun SkikoComposeUiTest.pointer(
        type: PointerEventType,
        at: Offset,
        delta: Offset = Offset.Zero,
        native: MouseEvent? = null,
    ) = runOnUiThread {
        scene.sendPointerEvent(
            eventType = type,
            position = at,
            scrollDelta = delta,
            timeMillis = mainClock.currentTime,
            type = PointerType.Mouse,
            nativeEvent = native,
        )
    }

    @Test
    fun theArrowsShowTheNextAndThePreviousImageWithoutLooping() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            openViewer()
            press(AwtKeyEvent.VK_RIGHT)
            assertEquals("2 / 3", place())
            press(AwtKeyEvent.VK_RIGHT)
            assertEquals("3 / 3", place())
            press(AwtKeyEvent.VK_RIGHT)
            assertEquals("3 / 3", place())
            press(AwtKeyEvent.VK_LEFT)
            assertEquals("2 / 3", place())
            press(AwtKeyEvent.VK_LEFT)
            press(AwtKeyEvent.VK_LEFT)
            assertEquals("1 / 3", place())
        }

    @Test
    fun theWheelShowsTheNextAndThePreviousImageWithoutLooping() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            openViewer()
            wheel(1)
            assertEquals("2 / 3", place())
            wheel(1)
            assertEquals("3 / 3", place())
            wheel(1)
            assertEquals("3 / 3", place())
            wheel(-1)
            assertEquals("2 / 3", place())
            wheel(-1)
            wheel(-1)
            assertEquals("1 / 3", place())
        }

    /** One gesture of the touchpad, many notches in a row (X11): one image, not one per notch. */
    @Test
    fun aGestureOfTheTouchpadShowsOneImageOnly() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            openViewer()
            pause()
            val at = onNodeWithTag(IMAGE_VIEWER_TAG).fetchSemanticsNode().boundsInRoot.center
            pointer(PointerEventType.Move, at)
            repeat(12) {
                pointer(PointerEventType.Scroll, at, Offset(0f, 1f), wheelEvent(at, 1))
                mainClock.advanceTimeBy(FRAME_MILLIS)
                Thread.sleep(FRAME_MILLIS)
            }
            assertEquals("2 / 3", place())
        }

    /** The arrows still work after a click on the "Next" button of the viewer. */
    @Test
    fun theArrowsWorkAfterAClickOnTheButtons() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            openViewer()
            onNode(
                    hasContentDescription("Suivant") and
                        hasAnyAncestor(hasTestTag(IMAGE_VIEWER_TAG))
                )
                .performMouseInput { click(center) }
            assertEquals("2 / 3", place())
            press(AwtKeyEvent.VK_RIGHT)
            assertEquals("3 / 3", place())
        }

    /** The text of the note had the focus (the cursor in it) when the image was opened. */
    @Test
    fun theArrowsWorkWhenTheTextHadTheFocus() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            showEditorWindow(data) { it.openNote(note(beach)) }
            awaitTag(EDITOR_BODY_TAG)
            onNodeWithTag(EDITOR_BODY_TAG).performMouseInput { click(center) }
            waitForIdle()
            onNodeWithTag(EDITOR_IMAGES_TAG).performMouseInput { click(center) }
            awaitTag(IMAGE_VIEWER_TAG)
            assertEquals("1 / 3", place())
            press(AwtKeyEvent.VK_RIGHT)
            assertEquals("2 / 3", place())
        }

    /** After the question of "Delete" (a dialog, which had the focus), the arrows still work. */
    @Test
    fun theArrowsWorkAfterDeletingAnImage() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            openViewer()
            onNode(
                    hasContentDescription("Supprimer") and
                        hasAnyAncestor(hasTestTag(IMAGE_VIEWER_TAG))
                )
                .performMouseInput { click(center) }
            awaitText("Supprimer l'image définitivement ?")
            onNodeWithText("Supprimer").performMouseInput { click(center) }
            awaitText("1 / 2")
            press(AwtKeyEvent.VK_RIGHT)
            assertEquals("2 / 2", place())
        }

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
        const val FRAME_MILLIS = 16L
    }
}

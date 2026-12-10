package com.klaver.notes.desktop.editor.document

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import com.klaver.notes.desktop.main.MainTestData
import com.klaver.notes.desktop.main.TIMEOUT
import com.klaver.notes.desktop.scan.DocumentReworks
import com.klaver.notes.scancore.WHOLE_IMAGE
import com.klaver.notes.shared.model.NotePage
import com.klaver.notes.shared.model.PageColorMode
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * "Rework the page" of the computer, without its screen (sous-étape 19 of
 * `archive/document-scanning`, design P3 A): the photo, the frame and its handles, "Detect", "Whole
 * image", the rotation, the colour and its previews, the arrows of the keyboard; what "Apply" would
 * write.
 */
class PageReworkStateTest {
    private val data = MainTestData()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val reworks = DocumentReworks(data.storage)
    private val lease = MainTestData.id("Bail de l'appartement")
    private var noPageFound = 0

    @After
    fun tearDown() {
        // Every coroutine of the test ended before the database closes
        runBlocking { scope.coroutineContext.job.cancelAndJoin() }
        data.close()
    }

    private fun page(): NotePage = data.storage.documents.pages(lease)!!.first()

    private fun open(page: NotePage = page()): PageReworkState =
        PageReworkState(page, 1, reworks, scope) { noPageFound++ }
            .also { state ->
                await("photo and previews") { state.photo != null && state.previewsUpToDate }
            }

    private fun await(what: String, condition: () -> Boolean) = runBlocking {
        withTimeout(TIMEOUT) { while (!condition()) delay(10) }
        assertTrue(what, condition())
    }

    @Test
    fun itOpensOnThePhotoWithTheFrameAndTheColourOfThePage() {
        val rework = open()
        // The sample page has no frame: the whole photo, nothing changed yet
        assertEquals(WHOLE_IMAGE, rework.frame.quad)
        assertNull(rework.colorMode)
        assertFalse(rework.changed)
        assertEquals(page().settings, rework.settings)
        assertEquals(PageReworkState.COLOR_MODES.toSet(), rework.previews.keys)
        rework.close()
    }

    @Test
    fun theRotationTurnsThePhotoAndTheSettings() {
        val rework = open()
        val portrait = rework.shownSize!!
        rework.rotate(clockwise = true)
        assertEquals(portrait.height, rework.shownSize!!.width)
        assertEquals(90, rework.settings.rotation)
        assertTrue(rework.changed)
        // The previews follow: a page in landscape now
        await("previews turned") { rework.previewsUpToDate }
        rework.previews.values.forEach { assertTrue(it.width > it.height) }
        rework.rotate(clockwise = false)
        assertFalse(rework.changed)
        rework.close()
    }

    @Test
    fun detectFindsTheSheetAndWholeImageComesBack() {
        val rework = open()
        rework.detect()
        await("detected") { !rework.frame.detecting && rework.frame.quad != WHOLE_IMAGE }
        assertTrue(rework.changed)
        val quad = rework.settings.quad!!
        assertTrue("$quad", abs(quad.topLeft.x - 1.0 / 12) < 0.02)
        rework.wholeImage()
        assertEquals(WHOLE_IMAGE, rework.frame.quad)
        // A page without a frame keeps none while its frame is the whole photo
        assertNull(rework.settings.quad)
        assertEquals(0, noPageFound)
        rework.close()
    }

    @Test
    fun theArrowsMoveTheHandleChosenByAPixelOfThePhoto() {
        val rework = open()
        rework.detect()
        await("detected") { !rework.frame.detecting && rework.frame.quad != WHOLE_IMAGE }
        val size = rework.shownSize!!
        val before = rework.frame.quad!!
        // No handle chosen: the first corner
        rework.nudge(1, 0)
        assertEquals(0, rework.selectedHandle)
        val moved = rework.frame.quad!!
        assertEquals(before.topLeft.x + 1.0 / size.width, moved.topLeft.x, 1e-9)
        assertEquals(before.topLeft.y, moved.topLeft.y, 1e-9)
        // The bottom edge, ten pixels down: its two corners together
        rework.select(6)
        rework.nudge(0, 10)
        val edge = rework.frame.quad!!
        assertEquals(moved.bottomRight.y + 10.0 / size.height, edge.bottomRight.y, 1e-6)
        assertEquals(moved.bottomLeft.y + 10.0 / size.height, edge.bottomLeft.y, 1e-6)
        assertEquals(moved.topRight, edge.topRight)
        rework.close()
    }

    @Test
    fun theColourChosenIsInTheSettingsAndItsPreviewIsTheResult() {
        val rework = open()
        rework.chooseColor(PageColorMode.BLACK_AND_WHITE)
        assertEquals(PageColorMode.BLACK_AND_WHITE, rework.settings.colorMode)
        assertTrue(rework.changed)
        // The previews don't depend on the colour chosen: no new ones
        assertTrue(rework.previewsUpToDate)
        assertNotEquals(rework.previews[null], rework.previews[PageColorMode.BLACK_AND_WHITE])
        rework.chooseColor(null)
        assertFalse(rework.changed)
        rework.close()
    }

    @Test
    fun aPhotoNotOnThisComputerIsSaid() {
        val page = page()
        val rework =
            PageReworkState(
                page.copy(original = page.original!!.copy(localName = "missing.jpg")),
                1,
                reworks,
                scope,
            )
        await("photo missing") { rework.photoMissing }
        assertNull(rework.photo)
        rework.close()
    }

    @Test
    fun theLoupeStaysNearThePointerInsideTheStage() {
        val stage = Size(800f, 600f)
        // Above and to the right of the pointer
        assertEquals(
            Offset(484f, 216f),
            loupeCenterNearPointer(Offset(400f, 300f), 56f, 28f, stage),
        )
        // Near the right edge: on its left; near the top: below it
        assertEquals(Offset(696f, 104f), loupeCenterNearPointer(Offset(780f, 20f), 56f, 28f, stage))
    }
}

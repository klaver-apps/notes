package com.klaver.notes.desktop.editor.document

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import com.klaver.notes.desktop.attachments.PrivateTemp
import com.klaver.notes.desktop.main.MainModel
import com.klaver.notes.desktop.main.MainTestData
import com.klaver.notes.desktop.main.TIMEOUT
import com.klaver.notes.desktop.main.WINDOW_HEIGHT
import com.klaver.notes.desktop.main.showMainWindow
import com.klaver.notes.desktop.scan.DocumentExports
import com.klaver.notes.desktop.scan.DocumentSettings
import com.klaver.notes.shared.model.NoteType
import java.io.File
import java.util.Locale
import kotlin.math.abs
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * P15 of 21c (`archive/document-scanning`, asked by the user: "on a 21:9 screen in full screen the
 * PDF is much too zoomed"; "make the zone of text at the right of the document resizable"; "always
 * fold the recognized text by default"): in a wide window a page is no wider than an A4 page at 100
 * % at first, the button of the zoom gives it the whole width; the panel of the note is resized by
 * dragging its edge, between bounds, and keeps its width (the settings, every tab); "Recognized
 * text of the pages" is folded whenever a document is opened.
 */
@OptIn(ExperimentalTestApi::class)
class DocumentViewerSizeTest {
    private lateinit var defaultLocale: Locale
    private lateinit var data: MainTestData

    private val lease = MainTestData.id("Bail de l'appartement")
    private val insurance = MainTestData.id("Contrat d'assurance")

    /** An A4 page at 100 % (the size of the page in points). */
    private val a4 = DocumentPageImages.A4_WIDTH_POINTS.toFloat()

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

    private fun ComposeUiTest.show(): MainModel =
        showMainWindow(
            data,
            documentExports =
                DocumentExports(data.storage, PrivateTemp(File(data.storage.dataDir, "temp"))),
            setUp = { it.showType(NoteType.DOCUMENT) },
        )

    private fun ComposeUiTest.open(model: MainModel, id: String): DocumentViewerState {
        runOnIdle { runBlocking { model.openNote(id) } }
        waitUntil(timeoutMillis = TIMEOUT) { model.editors.active.value?.noteId == id }
        waitUntil(timeoutMillis = TIMEOUT) {
            onAllNodesWithContentDescription("Page 1").fetchSemanticsNodes().isNotEmpty()
        }
        waitForIdle()
        return model.editors.active.value!!.viewer!!
    }

    private fun ComposeUiTest.width(tag: String): Float =
        onAllNodesWithTag(tag, useUnmergedTree = true)[0].getBoundsInRoot().let {
            (it.right - it.left).value
        }

    private fun assertNear(what: String, expected: Float, actual: Float, tolerance: Float = 1.5f) =
        assertTrue("$what: $actual instead of $expected", abs(expected - actual) <= tolerance)

    @Test
    fun inAWideWindowAPageIsNoWiderThanAnA4PageAtFirst() =
        runDesktopComposeUiTest(WIDE_WIDTH, WIDE_HEIGHT) {
            val model = show()
            val viewer = open(model, lease)
            val reader = width(DOCUMENT_READER_TAG)
            assertTrue("reader of $reader: not wider than a page", reader > a4 * 1.5f)

            assertNear("page at first", a4, width(DOCUMENT_PAGE_TAG + 1))

            // The button of the zoom: the whole width of the reader
            onNodeWithTag(DOCUMENT_ZOOM_VALUE_TAG).performClick()
            waitForIdle()
            assertNull(viewer.zoom)
            assertNear("page at the whole width", reader - 36f, width(DOCUMENT_PAGE_TAG + 1))
            // … and the steps go on from there
            onNodeWithTag(DOCUMENT_ZOOM_IN_TAG).performClick()
            waitForIdle()
            assertTrue(width(DOCUMENT_PAGE_TAG + 1) > reader - 36f)

            // The page in big of the edition mode: no bigger than an A4 page at first either
            runOnIdle { viewer.startEditing() }
            waitUntil(timeoutMillis = TIMEOUT) {
                onAllNodesWithTag(DOCUMENT_STAGE_TAG).fetchSemanticsNodes().isNotEmpty()
            }
            waitForIdle()
            assertNear("page in big", a4, width(DOCUMENT_PAGE_TAG + 1))

            // Back to reading: the default size again
            runOnIdle { viewer.finishEditing() }
            waitForIdle()
            assertNear("page read again", a4, width(DOCUMENT_PAGE_TAG + 1))
        }

    @Test
    fun theRecognizedTextIsFoldedWheneverADocumentIsOpened() =
        runDesktopComposeUiTest(WIDE_WIDTH, WINDOW_HEIGHT) {
            val model = show()
            open(model, lease)
            assertFolded()

            onNodeWithTag(DOCUMENT_RECOGNIZED_TAG).performClick()
            waitForIdle()
            onNodeWithTag(DOCUMENT_RECOGNIZED_TAG)
                .assert(SemanticsMatcher.expectValue(SemanticsProperties.Selected, true))

            // Another document, then the first one opened again
            open(model, insurance)
            assertFolded()
            runOnIdle { model.editors.closeAll() }
            waitForIdle()
            open(model, lease)
            assertFolded()
        }

    private fun ComposeUiTest.assertFolded() {
        onNodeWithTag(DOCUMENT_RECOGNIZED_TAG)
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Selected, false))
        assertTrue(onAllNodesWithTag(DOCUMENT_RECOGNIZED_TEXT_TAG).fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun thePanelIsResizedByDraggingItsEdgeAndKeepsItsWidth() =
        runDesktopComposeUiTest(WIDE_WIDTH, WINDOW_HEIGHT) {
            val model = show()
            open(model, lease)
            assertNear("panel at first", 340f, width(DOCUMENT_PANEL_TAG))

            drag(-100f)
            assertNear("panel made wider", 440f, width(DOCUMENT_PANEL_TAG))
            waitUntil(timeoutMillis = TIMEOUT) {
                model.settings[DocumentSettings.PanelWidth] in 438..442
            }

            // Kept for the other documents
            open(model, insurance)
            assertNear("panel of another document", 440f, width(DOCUMENT_PANEL_TAG))

            // Within its bounds
            drag(2000f)
            assertNear("narrowest panel", 260f, width(DOCUMENT_PANEL_TAG))
            drag(-3000f)
            val reader = width(DOCUMENT_READER_TAG)
            assertNear("widest panel", 640f, width(DOCUMENT_PANEL_TAG))
            assertTrue("reader of $reader", reader >= 280f)

            // A double click: the width of the design again
            onNodeWithTag(DOCUMENT_PANEL_EDGE_TAG).performMouseInput { doubleClick() }
            waitForIdle()
            assertNear("panel back to its width", 340f, width(DOCUMENT_PANEL_TAG))
            assertEquals(0, model.settings[DocumentSettings.PanelWidth])
        }

    /** The edge of the panel dragged [by] dp (negative: to the left, the panel grows). */
    private fun ComposeUiTest.drag(by: Float) {
        val edge = onNodeWithTag(DOCUMENT_PANEL_EDGE_TAG)
        val density = edge.fetchSemanticsNode().layoutInfo.density.density
        val steps = 20
        edge.performMouseInput {
            moveTo(center)
            press()
            repeat(steps) { moveBy(Offset(by * density / steps, 0f)) }
            release()
        }
        waitForIdle()
    }

    private companion object {
        /** A wide window, as a screen of 21:9 in full screen. */
        const val WIDE_WIDTH = 2400
        const val WIDE_HEIGHT = 1400
    }
}

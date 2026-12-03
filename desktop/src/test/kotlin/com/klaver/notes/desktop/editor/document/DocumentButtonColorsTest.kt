package com.klaver.notes.desktop.editor.document

import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import com.klaver.notes.desktop.attachments.PrivateTemp
import com.klaver.notes.desktop.main.MainModel
import com.klaver.notes.desktop.main.MainTestData
import com.klaver.notes.desktop.main.TIMEOUT
import com.klaver.notes.desktop.main.WINDOW_HEIGHT
import com.klaver.notes.desktop.main.WINDOW_WIDTH
import com.klaver.notes.desktop.main.showMainWindow
import com.klaver.notes.desktop.scan.DocumentExports
import com.klaver.notes.desktop.scan.DocumentReworks
import com.klaver.notes.shared.model.NoteType
import java.io.File
import kotlin.math.max
import kotlin.math.min
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The colours of the text buttons of the tab of a document against the design (21b, A20, design P2
 * edition mode and P3): "Add pages…" of the bar of the edition mode and "Cancel" of the rework of a
 * page are written in ink (`.dbtn.t` of the design), not in the colour of the accent.
 */
@OptIn(ExperimentalTestApi::class)
class DocumentButtonColorsTest {
    private val lease = MainTestData.id("Bail de l'appartement")

    /** The most coloured pixel of the node [tag] (0: grey; the accent is far from it). */
    private fun ComposeUiTest.saturation(tag: String): Float {
        val pixels = onNodeWithTag(tag).captureToImage().toPixelMap()
        var most = 0f
        for (y in 0 until pixels.height) for (x in 0 until pixels.width) {
            val color = pixels[x, y]
            val high = max(color.red, max(color.green, color.blue))
            val low = min(color.red, min(color.green, color.blue))
            most = max(most, high - low)
        }
        return most
    }

    /** The lease opened in its tab, on sample data of its own. */
    private fun withLease(dark: Boolean, then: ComposeUiTest.(DocumentViewerState) -> Unit) {
        val data = MainTestData()
        try {
            open(data, dark, then)
        } finally {
            data.close()
        }
    }

    private fun open(
        data: MainTestData,
        dark: Boolean,
        then: ComposeUiTest.(DocumentViewerState) -> Unit,
    ) =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val model: MainModel =
                showMainWindow(
                    data,
                    darkTheme = dark,
                    documentExports =
                        DocumentExports(
                            data.storage,
                            PrivateTemp(File(data.storage.dataDir, "temp")),
                        ),
                    documentReworks = DocumentReworks(data.storage),
                    setUp = { it.showType(NoteType.DOCUMENT) },
                )
            runOnIdle { runBlocking { model.openNote(lease) } }
            waitUntil(timeoutMillis = TIMEOUT) { model.editors.active.value?.noteId == lease }
            waitUntil(timeoutMillis = TIMEOUT) {
                onAllNodesWithContentDescription("Page 1").fetchSemanticsNodes().isNotEmpty()
            }
            then(model.editors.active.value!!.viewer!!)
        }

    @Test
    fun addPagesIsWrittenInInk() {
        for (dark in listOf(false, true)) {
            withLease(dark) { viewer ->
                runOnIdle { viewer.startEditing() }
                waitForIdle()
                val most = saturation(DOCUMENT_ADD_PAGES_TAG)
                assertTrue("\"Add pages…\" in a colour (dark = $dark): $most", most < 0.12f)
            }
        }
    }

    @Test
    fun cancelOfTheReworkIsWrittenInInk() {
        for (dark in listOf(false, true)) {
            withLease(dark) { viewer ->
                runOnIdle {
                    viewer.startEditing()
                    viewer.select(0)
                    viewer.startRework(viewer.selectedPage!!)
                }
                waitUntil(timeoutMillis = TIMEOUT) { viewer.rework?.photo != null }
                waitForIdle()
                val most = saturation(REWORK_CANCEL_TAG)
                assertTrue("\"Cancel\" in a colour (dark = $dark): $most", most < 0.12f)
            }
        }
    }
}

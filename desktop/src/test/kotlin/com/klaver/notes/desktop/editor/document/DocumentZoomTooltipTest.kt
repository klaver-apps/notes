package com.klaver.notes.desktop.editor.document

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import com.klaver.notes.desktop.main.MainModel
import com.klaver.notes.desktop.main.MainTestData
import com.klaver.notes.desktop.main.NOTE_CARD_TAG
import com.klaver.notes.desktop.main.TIMEOUT
import com.klaver.notes.desktop.main.WINDOW_HEIGHT
import com.klaver.notes.desktop.main.WINDOW_WIDTH
import com.klaver.notes.desktop.main.awaitCard
import com.klaver.notes.desktop.main.awaitText
import com.klaver.notes.desktop.main.showMainWindow
import com.klaver.notes.shared.model.NoteType
import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

/**
 * P17 of 21c (`archive/document-scanning`, asked by the user: "remove the tooltips of the zoom
 * buttons, they keep the buttons from being clicked; keep those of "Go to page" and "Fit to width"
 * but above their button, without blocking it"): "−" and "+" of the zoom have no tooltip; those of
 * "Page X of N" and of the value of the zoom are above them, over none of them, when reading and
 * when editing.
 */
@OptIn(ExperimentalTestApi::class)
class DocumentZoomTooltipTest {
    private lateinit var defaultLocale: Locale
    private lateinit var data: MainTestData

    private val insurance = MainTestData.id("Contrat d'assurance")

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

    private fun ComposeUiTest.open(): DocumentViewerState {
        val model: MainModel = showMainWindow(data, setUp = { it.showType(NoteType.DOCUMENT) })
        awaitCard(insurance)
        onNodeWithTag(NOTE_CARD_TAG + insurance).performClick()
        waitUntil(timeoutMillis = TIMEOUT) { model.editors.active.value?.noteId == insurance }
        onNodeWithTag(DOCUMENT_VIEWER_TAG).assertIsDisplayed()
        awaitText("Page 1 sur 4")
        return model.editors.active.value!!.viewer!!
    }

    private fun ComposeUiTest.assertZoomTooltips() {
        assertNoTooltip(DOCUMENT_ZOOM_OUT_TAG, "Zoom arrière")
        assertNoTooltip(DOCUMENT_ZOOM_IN_TAG, "Zoom avant")
        assertTooltipAbove(DOCUMENT_ZOOM_VALUE_TAG, "Ajuster à la largeur")
        assertTooltipAbove(PAGE_NUMBER_TAG, "Aller à la page (Ctrl+G)")
    }

    @Test
    fun theZoomButtonsHaveNoTooltipAndTheOthersAreAboveWhenReading() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            open()
            assertZoomTooltips()
        }

    @Test
    fun theZoomButtonsHaveNoTooltipAndTheOthersAreAboveWhenEditing() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val viewer = open()
            onNodeWithTag(DOCUMENT_EDIT_TAG).performClick()
            waitForIdle()
            assertEquals(ViewerMode.EDIT, viewer.shownMode)
            assertZoomTooltips()
        }
}

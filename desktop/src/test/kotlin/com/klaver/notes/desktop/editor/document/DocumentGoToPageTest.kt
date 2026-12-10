package com.klaver.notes.desktop.editor.document

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.test.withKeyDown
import com.klaver.notes.desktop.editor.mostVisibleItem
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
 * P13 of 21c (`archive/document-scanning`, asked by the user: "enter the number of a page to go
 * there, as the basic PDF viewers"): "Page X of N" of the tab of a document is a field. A click (or
 * Ctrl+G) opens it on the number shown; a number and Enter go to that page, Escape leaves it as it
 * was, a number beyond the pages goes to the last one (0: the first); only as many digits as the
 * number of pages has are typed. In the reading mode the pages scroll to it; in the edition mode it
 * is chosen.
 */
@OptIn(ExperimentalTestApi::class)
class DocumentGoToPageTest {
    private lateinit var defaultLocale: Locale
    private lateinit var data: MainTestData

    /** Four pages: the three of an imported PDF, then a page scanned. */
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
        return model.editors.active.value!!.viewer!!
    }

    private fun ComposeUiTest.ctrlG() =
        onNodeWithTag(DOCUMENT_VIEWER_TAG).performKeyInput {
            withKeyDown(Key.CtrlLeft) { pressKey(Key.G) }
        }

    private fun ComposeUiTest.type(number: String, key: Key = Key.Enter) {
        val field = onNodeWithTag(PAGE_NUMBER_FIELD_TAG)
        field.assertIsFocused()
        field.performTextReplacement(number)
        field.performKeyInput { pressKey(key) }
        waitForIdle()
    }

    private fun ComposeUiTest.fieldClosed() =
        onAllNodesWithTag(PAGE_NUMBER_FIELD_TAG).fetchSemanticsNodes().isEmpty()

    @Test
    fun aNumberTypedScrollsThePagesToItWhenReading() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val viewer = open()
            awaitText("Page 1 sur 4")

            onNodeWithText("Page 1 sur 4").performClick()
            type("4")
            waitUntil(timeoutMillis = TIMEOUT) {
                viewer.readerScroll.layoutInfo.mostVisibleItem() == 3
            }
            awaitText("Page 4 sur 4")
            assertEquals(true, fieldClosed())

            // Ctrl+G, then Escape: nothing moves
            ctrlG()
            type("2", Key.Escape)
            assertEquals(true, fieldClosed())
            assertEquals(3, viewer.readerScroll.layoutInfo.mostVisibleItem())

            ctrlG()
            type("2")
            waitUntil(timeoutMillis = TIMEOUT) {
                viewer.readerScroll.layoutInfo.mostVisibleItem() == 1
            }
            awaitText("Page 2 sur 4")

            // Beyond the pages: the last one; 0: the first
            ctrlG()
            type("9")
            waitUntil(timeoutMillis = TIMEOUT) {
                viewer.readerScroll.layoutInfo.mostVisibleItem() == 3
            }
            ctrlG()
            type("0")
            waitUntil(timeoutMillis = TIMEOUT) {
                viewer.readerScroll.layoutInfo.mostVisibleItem() == 0
            }
            awaitText("Page 1 sur 4")
        }

    @Test
    fun aNumberTypedChoosesThePageWhenEditing() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val viewer = open()
            onNodeWithTag(DOCUMENT_EDIT_TAG).performClick()
            waitForIdle()
            assertEquals(ViewerMode.EDIT, viewer.shownMode)
            awaitText("Page 1 sur 4")

            // The shortcuts of the tab from the strip of the pages
            onNodeWithTag(DOCUMENT_THUMB_TAG + 1).performClick()
            ctrlG()
            type("3")
            assertEquals(2, viewer.selected)
            awaitText("Page 3 sur 4")

            onNodeWithText("Page 3 sur 4").performClick()
            type("4")
            assertEquals(3, viewer.selected)
            awaitText("Page 4 sur 4")
        }
}

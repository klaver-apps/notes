package com.klaver.notes.desktop.editor.document

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import com.klaver.notes.desktop.attachments.PrivateTemp
import com.klaver.notes.desktop.editor.FakeClipboard
import com.klaver.notes.desktop.main.GarbageDocuments
import com.klaver.notes.desktop.main.MainModel
import com.klaver.notes.desktop.main.MainTestData
import com.klaver.notes.desktop.main.NOTE_CARD_TAG
import com.klaver.notes.desktop.main.TIMEOUT
import com.klaver.notes.desktop.main.WINDOW_HEIGHT
import com.klaver.notes.desktop.main.WINDOW_WIDTH
import com.klaver.notes.desktop.main.awaitCard
import com.klaver.notes.desktop.main.showMainWindow
import com.klaver.notes.desktop.scan.DocumentExports
import com.klaver.notes.shared.model.NoteType
import java.io.File
import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

/**
 * The recognized text of a document shows its readable lines only, the lines of garbage the OCR of
 * the phone wrote for handwriting or a photo hidden: in the panel of the note ("Texte reconnu des
 * pages") and in the text of a page of the edition mode, "Tout afficher" shows them, "Masquer les
 * lignes illisibles" hides them again, "Copier" copies what is shown; a page of garbage only says
 * "Aucune ligne lisible". Rendered off screen, in French.
 */
@OptIn(ExperimentalTestApi::class)
class DocumentHiddenLinesTest {
    private lateinit var defaultLocale: Locale
    private lateinit var data: MainTestData
    private lateinit var document: String
    private val clipboard = FakeClipboard()

    @Before
    fun setUp() {
        defaultLocale = Locale.getDefault()
        Locale.setDefault(Locale.FRANCE)
        data = MainTestData()
        document = invoiceAndNotes(data)
    }

    @After
    fun tearDown() {
        Locale.setDefault(defaultLocale)
        data.close()
    }

    private fun ComposeUiTest.open(): DocumentViewerState {
        val model: MainModel =
            showMainWindow(
                data,
                documentExports =
                    DocumentExports(data.storage, PrivateTemp(File(data.storage.dataDir, "t"))),
                clipboard = clipboard,
                setUp = { it.showType(NoteType.DOCUMENT) },
            )
        awaitCard(document)
        onNodeWithTag(NOTE_CARD_TAG + document).performClick()
        waitUntil(timeoutMillis = TIMEOUT) { model.editors.active.value?.noteId == document }
        return model.editors.active.value!!.viewer!!
    }

    private fun ComposeUiTest.count(text: String) =
        onAllNodesWithText(text).fetchSemanticsNodes().size

    private fun ComposeUiTest.await(text: String) =
        waitUntil(timeoutMillis = TIMEOUT) { count(text) > 0 }

    @Test
    fun thePanelOfTheNoteShowsTheReadableLinesAndTheOthersOnDemand() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val viewer = open()
            onNodeWithTag(DOCUMENT_RECOGNIZED_TAG).performClick()
            await(GarbageDocuments.INVOICE_READABLE)
            assertEquals(0, count(GarbageDocuments.INVOICE))
            assertEquals("the page of handwriting left out", 0, count("Page 2"))
            assertEquals(1, count("5 lignes illisibles masquées"))
            onNodeWithText("Copier").performClick()
            waitUntil(timeoutMillis = TIMEOUT) { clipboard.text != null }
            assertEquals(GarbageDocuments.INVOICE_READABLE, clipboard.text)

            onNodeWithText("Tout afficher").performClick()
            await(GarbageDocuments.INVOICE)
            assertEquals(1, count(GarbageDocuments.HANDWRITING))
            assertEquals(1, count("Page 2"))
            assertEquals(0, count("5 lignes illisibles masquées"))
            assertEquals(true, viewer.showAllLines)
            onNodeWithText("Copier").performClick()
            waitUntil(timeoutMillis = TIMEOUT) {
                clipboard.text == GarbageDocuments.INVOICE + "\n\n" + GarbageDocuments.HANDWRITING
            }

            onNodeWithText("Masquer les lignes illisibles").performClick()
            await(GarbageDocuments.INVOICE_READABLE)
            assertEquals(0, count(GarbageDocuments.HANDWRITING))
        }

    @Test
    fun theTextOfAPageOfTheEditionModeShowsItsReadableLinesAndTheOthersOnDemand() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val viewer = open()
            onNodeWithTag(DOCUMENT_EDIT_TAG).performClick()
            waitForIdle()
            onNodeWithTag(DOCUMENT_TEXT_TAB_TAG + DocumentTextTab.RECOGNIZED.name).performClick()
            waitUntil(timeoutMillis = TIMEOUT) {
                onAllNodes(
                        hasText(GarbageDocuments.INVOICE_READABLE) and
                            hasTestTag(DOCUMENT_RECOGNIZED_TEXT_TAG)
                    )
                    .fetchSemanticsNodes()
                    .isNotEmpty()
            }
            onNodeWithTag(DOCUMENT_HIDDEN_LINES_TAG).assertExists()
            onNodeWithText("Tout afficher").performClick()
            await(GarbageDocuments.INVOICE)

            // The page of handwriting: all of it, as asked; hidden again, nothing readable
            onNodeWithTag(DOCUMENT_THUMB_TAG + 2).performClick()
            await(GarbageDocuments.HANDWRITING)
            onNodeWithText("Masquer les lignes illisibles").performClick()
            await("Aucune ligne lisible")
            assertEquals(0, count(GarbageDocuments.HANDWRITING))
            assertEquals(false, viewer.showAllLines)
        }

    companion object {
        /**
         * A document of an invoice (a line of garbage among its lines) and of a page of handwriting
         * (garbage only), as Tesseract read them.
         */
        internal fun invoiceAndNotes(data: MainTestData): String {
            val invoice = GarbageDocuments.scan(10)
            val notes = GarbageDocuments.scan(11)
            return GarbageDocuments.document(
                data.storage,
                "Facture EDF",
                listOf(invoice, notes),
                mapOf(
                    invoice to listOf(GarbageDocuments.tesseract(GarbageDocuments.INVOICE)),
                    notes to
                        listOf(
                            GarbageDocuments.tesseract(
                                GarbageDocuments.HANDWRITING,
                                GarbageDocuments.HANDWRITING_SURE,
                            )
                        ),
                ),
                data.now,
            )
        }
    }
}

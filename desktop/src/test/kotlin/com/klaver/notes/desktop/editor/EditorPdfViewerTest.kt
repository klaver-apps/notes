package com.klaver.notes.desktop.editor

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.rightClick
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.test.withKeyDown
import com.klaver.notes.desktop.ardoise.NotesIcons
import com.klaver.notes.desktop.data.SampleData
import com.klaver.notes.desktop.editor.document.DOCUMENT_PAGE_TAG
import com.klaver.notes.desktop.editor.document.DOCUMENT_ZOOM_IN_TAG
import com.klaver.notes.desktop.editor.document.DOCUMENT_ZOOM_OUT_TAG
import com.klaver.notes.desktop.editor.document.DOCUMENT_ZOOM_VALUE_TAG
import com.klaver.notes.desktop.editor.document.PAGE_NUMBER_FIELD_TAG
import com.klaver.notes.desktop.editor.document.PAGE_NUMBER_TAG
import com.klaver.notes.desktop.editor.document.assertNoTooltip
import com.klaver.notes.desktop.editor.document.assertTooltipAbove
import com.klaver.notes.desktop.main.MainTestData
import com.klaver.notes.desktop.main.TIMEOUT
import com.klaver.notes.desktop.main.WINDOW_HEIGHT
import com.klaver.notes.desktop.main.WINDOW_WIDTH
import com.klaver.notes.desktop.main.awaitText
import com.klaver.notes.shared.sync.AttachmentKind
import java.io.File
import java.nio.file.Files
import java.util.Locale
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * P10 of 21c (`archive/document-scanning`, asked by the user): a PDF joined to a note opened in the
 * default app; it opens in the viewer of Notes now, over the editor ("Page 1 of 1", its page drawn,
 * "Open with the default app", "Save as…", Escape), and its chip has the icon of the documents. The
 * other files still open with their application.
 */
@OptIn(ExperimentalTestApi::class)
class EditorPdfViewerTest {
    private lateinit var defaultLocale: Locale
    private lateinit var data: MainTestData
    private lateinit var dir: File
    private val picker = FakeFilePicker()
    private val opener = FakeFileOpener()

    private val camp = MainTestData.id("Bivouac : matériel")

    @Before
    fun setUp() {
        defaultLocale = Locale.getDefault()
        Locale.setDefault(Locale.FRANCE)
        data = MainTestData()
        dir = Files.createTempDirectory("notes-editor-pdf").toFile()
    }

    @After
    fun tearDown() {
        Locale.setDefault(defaultLocale)
        data.close()
        dir.deleteRecursively()
    }

    private fun ComposeUiTest.openCamp() {
        showEditorWindow(data, picker = picker, opener = opener) {
            it.openNote(runBlocking { data.database.note(camp) }!!)
        }
        awaitTag(EDITOR_TITLE_TAG)
        awaitTag(EDITOR_FILE_TAG + "reservation.pdf")
    }

    private fun ComposeUiTest.awaitGone(tag: String) =
        waitUntil(timeoutMillis = TIMEOUT) {
            onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().isEmpty()
        }

    @Test
    fun aPdfOfTheNoteOpensInTheViewerOfNotes() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            openCamp()

            onNodeWithTag(EDITOR_FILE_TAG + "reservation.pdf").performClick()

            awaitTag(PDF_VIEWER_TAG)
            assertTrue("opened in another app: ${opener.opened}", opener.opened.isEmpty())
            awaitText("Page 1 sur 1")
            awaitTag(DOCUMENT_PAGE_TAG + 1)
            onNode(hasText("reservation.pdf") and hasAnyAncestor(hasTestTag(PDF_VIEWER_TAG)))
                .assertExists()

            // What a click did before, from its bar
            onNodeWithContentDescription("Ouvrir avec l’app par défaut").performClick()
            waitUntil(timeoutMillis = TIMEOUT) { opener.opened.isNotEmpty() }
            val (name, content) = opener.opened.single()
            assertEquals("reservation.pdf", name)
            assertArrayEquals(
                data.storage.attachments.readBytes(AttachmentKind.FILE, SampleData.FILE_PDF),
                content,
            )
            val target = File(dir, "copie.pdf")
            picker.save += target
            onNodeWithContentDescription("Enregistrer sous…").performClick()
            waitUntil(timeoutMillis = TIMEOUT) { target.isFile }
            assertEquals("reservation.pdf", picker.asked.last().first)

            onNodeWithTag(PDF_VIEWER_TAG).performKeyInput { pressKey(Key.Escape) }
            awaitGone(PDF_VIEWER_TAG)
        }

    @Test
    fun theMenuOfAPdfOpensItWithTheDefaultAppToo() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            openCamp()

            onNodeWithTag(EDITOR_FILE_TAG + "reservation.pdf").performMouseInput { rightClick() }
            onNodeWithText("Ouvrir avec l’app par défaut").performClick()

            waitUntil(timeoutMillis = TIMEOUT) { opener.opened.isNotEmpty() }
            assertEquals("reservation.pdf", opener.opened.single().first)
            assertTrue(onAllNodesWithTag(PDF_VIEWER_TAG).fetchSemanticsNodes().isEmpty())
            // A text file still opens with its application, from a click
            onNodeWithTag(EDITOR_FILE_TAG + "materiel.txt").performClick()
            waitUntil(timeoutMillis = TIMEOUT) { opener.opened.size == 2 }
            assertTrue(onAllNodesWithTag(PDF_VIEWER_TAG).fetchSemanticsNodes().isEmpty())
        }

    /**
     * P13 of 21c (asked by the user): "Page 1 of 3" is a field, as in the basic viewers of PDF. A
     * click (or Ctrl+G) and a number with Enter go to that page; Escape leaves the field, not the
     * viewer; a number beyond the pages goes to the last one.
     */
    @Test
    fun aPageNumberTypedGoesToThatPage() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            // The PDF of the note with three pages
            val attachments = data.storage.attachments
            attachments.open(AttachmentKind.FILE, SampleData.PDF_INSURANCE).use {
                attachments.add(AttachmentKind.FILE, SampleData.FILE_PDF, it)
            }
            openCamp()
            onNodeWithTag(EDITOR_FILE_TAG + "reservation.pdf").performClick()
            awaitTag(PDF_VIEWER_TAG)
            awaitText("Page 1 sur 3")

            onNodeWithText("Page 1 sur 3").performClick()
            typePage("3")
            awaitText("Page 3 sur 3")
            awaitGone(PAGE_NUMBER_FIELD_TAG)

            // Escape leaves the field, the viewer stays
            onNodeWithTag(PDF_VIEWER_TAG).performKeyInput {
                withKeyDown(Key.CtrlLeft) { pressKey(Key.G) }
            }
            typePage("1", Key.Escape)
            awaitGone(PAGE_NUMBER_FIELD_TAG)
            onNodeWithTag(PDF_VIEWER_TAG).assertExists()
            onNodeWithText("Page 3 sur 3").assertExists()

            onNodeWithTag(PDF_VIEWER_TAG).performKeyInput {
                withKeyDown(Key.CtrlLeft) { pressKey(Key.G) }
            }
            typePage("2")
            awaitText("Page 2 sur 3")
            onNodeWithText("Page 2 sur 3").performClick()
            typePage("9")
            awaitText("Page 3 sur 3")
        }

    /**
     * P17 of 21c (asked by the user): "−" and "+" of the zoom have no tooltip; those of "Page X of
     * N" (in the bar at the top) and of the value of the zoom are above them, over none of them.
     */
    @Test
    fun theZoomButtonsHaveNoTooltipAndTheOthersAreAbove() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            openCamp()
            onNodeWithTag(EDITOR_FILE_TAG + "reservation.pdf").performClick()
            awaitTag(PDF_VIEWER_TAG)
            awaitText("Page 1 sur 1")

            assertNoTooltip(DOCUMENT_ZOOM_OUT_TAG, "Zoom arrière")
            assertNoTooltip(DOCUMENT_ZOOM_IN_TAG, "Zoom avant")
            assertTooltipAbove(DOCUMENT_ZOOM_VALUE_TAG, "Ajuster à la largeur")
            assertTooltipAbove(PAGE_NUMBER_TAG, "Aller à la page (Ctrl+G)")
        }

    private fun ComposeUiTest.typePage(number: String, key: Key = Key.Enter) {
        val field = onNodeWithTag(PAGE_NUMBER_FIELD_TAG)
        field.assertIsFocused()
        field.performTextReplacement(number)
        field.performKeyInput { pressKey(key) }
        waitForIdle()
    }

    /**
     * P14 of 21c (asked by the user: "don't put the number of the page on the page, it is already
     * shown in the header"): the pages of the viewer have no number drawn on them.
     */
    @Test
    fun noNumberIsDrawnOnThePages() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            openCamp()
            onNodeWithTag(EDITOR_FILE_TAG + "reservation.pdf").performClick()
            awaitTag(PDF_VIEWER_TAG)
            awaitText("Page 1 sur 1")
            waitUntil(timeoutMillis = TIMEOUT) {
                onAllNodesWithContentDescription("Page 1").fetchSemanticsNodes().isNotEmpty()
            }
            val numbers =
                onAllNodes(
                        hasText("1") and hasAnyAncestor(hasTestTag(DOCUMENT_PAGE_TAG + 1)),
                        useUnmergedTree = true,
                    )
                    .fetchSemanticsNodes()
            assertTrue("the page shows its number", numbers.isEmpty())
        }

    @Test
    fun theChipOfAPdfHasTheIconOfTheDocuments() {
        assertEquals(NotesIcons.Document, iconOfMimeType("application/pdf"))
        assertEquals(NotesIcons.TextFile, iconOfMimeType("text/plain"))
    }
}

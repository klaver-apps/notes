package com.klaver.notes.desktop.editor.document

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.click
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.rightClick
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.test.withKeyDown
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.IntSize
import com.klaver.notes.desktop.APP_ROOT_TAG
import com.klaver.notes.desktop.ardoise.FocusRingShownKey
import com.klaver.notes.desktop.attachments.PickKind
import com.klaver.notes.desktop.attachments.PrivateTemp
import com.klaver.notes.desktop.editor.EDITOR_BODY_TAG
import com.klaver.notes.desktop.editor.EDITOR_TITLE_TAG
import com.klaver.notes.desktop.editor.FakeClipboard
import com.klaver.notes.desktop.editor.FakeFileOpener
import com.klaver.notes.desktop.editor.FakeFilePicker
import com.klaver.notes.desktop.editor.closeShownTab
import com.klaver.notes.desktop.editor.pngFile
import com.klaver.notes.desktop.main.IMPORT_DOCUMENTS_TAG
import com.klaver.notes.desktop.main.MainModel
import com.klaver.notes.desktop.main.MainTestData
import com.klaver.notes.desktop.main.NOTE_CARD_TAG
import com.klaver.notes.desktop.main.NavigationTags
import com.klaver.notes.desktop.main.TIMEOUT
import com.klaver.notes.desktop.main.WINDOW_HEIGHT
import com.klaver.notes.desktop.main.WINDOW_WIDTH
import com.klaver.notes.desktop.main.awaitCard
import com.klaver.notes.desktop.main.awaitText
import com.klaver.notes.desktop.main.showMainWindow
import com.klaver.notes.desktop.scan.DocumentExports
import com.klaver.notes.desktop.scan.DocumentImporter
import com.klaver.notes.desktop.scan.DocumentReworks
import com.klaver.notes.desktop.settings.SettingsStore
import com.klaver.notes.documentcrop.QuadCoordinateUtils
import com.klaver.notes.documentcrop.QuadEditingHandler
import com.klaver.notes.shared.model.NoteSpan
import com.klaver.notes.shared.model.NoteType
import com.klaver.notes.shared.model.PageColorMode
import com.klaver.notes.shared.sync.AttachmentKind
import java.io.File
import java.nio.file.Files
import java.util.Locale
import kotlin.math.abs
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * The gestures of the documents in the window, rendered off screen (21c, tour de correction 1): the
 * points of the final list of 21 that a test of the agents could not do on the real app (no mouse
 * nor keyboard on it): Ctrl+3, Ctrl+N and Ctrl+Shift+N, the wheel and the zoom down to 25 %, the
 * pencil under the pointer and with Tab, the copy of the recognized text, the text typed then the
 * tab reopened and Ctrl+Z, the arrows of the strip, the right click of a thumbnail, Ctrl+Shift+O
 * and "Open with the default app" of the dialog, the shortcuts of the tools, the colour menu, the
 * handles of "Rework the page" with the mouse and the keys, the previews that follow, "Move to
 * first", the drag of a thumbnail and Alt+↓ / ↑, and Enter / Delete in the title and the text.
 * Fakes of the file dialogs, of the default application and of the clipboard (never the real ones).
 */
@OptIn(ExperimentalTestApi::class)
class DocumentGesturesTest {
    private lateinit var defaultLocale: Locale
    private lateinit var data: MainTestData
    private lateinit var out: File
    private val picker = FakeFilePicker()
    private val opener = FakeFileOpener()
    private val clipboard = FakeClipboard()

    private val lease = MainTestData.id("Bail de l'appartement")
    private val insurance = MainTestData.id("Contrat d'assurance")

    @Before
    fun setUp() {
        defaultLocale = Locale.getDefault()
        Locale.setDefault(Locale.FRANCE)
        data = MainTestData()
        out = Files.createTempDirectory("notes-document-gestures").toFile()
    }

    @After
    fun tearDown() {
        Locale.setDefault(defaultLocale)
        data.close()
        out.deleteRecursively()
    }

    private fun ComposeUiTest.show(
        settings: SettingsStore = SettingsStore.inMemory(),
        type: NoteType = NoteType.DOCUMENT,
    ): MainModel =
        showMainWindow(
            data,
            settings = settings,
            filePicker = picker,
            fileOpener = opener,
            clipboard = clipboard,
            documentImporter = DocumentImporter(data.storage),
            documentExports =
                DocumentExports(data.storage, PrivateTemp(File(data.storage.dataDir, "t"))),
            documentReworks = DocumentReworks(data.storage),
            setUp = { it.showType(type) },
        )

    private fun ComposeUiTest.open(model: MainModel, id: String): DocumentViewerState {
        awaitCard(id)
        onNodeWithTag(NOTE_CARD_TAG + id).performClick()
        waitUntil(timeoutMillis = TIMEOUT) { model.editors.active.value?.noteId == id }
        onNodeWithTag(DOCUMENT_VIEWER_TAG).assertIsDisplayed()
        waitUntil(timeoutMillis = TIMEOUT) {
            onAllNodesWithContentDescription("Page 1").isNotEmpty()
        }
        return model.editors.active.value!!.viewer!!
    }

    private fun ComposeUiTest.onAllNodesWithContentDescription(text: String) =
        onAllNodes(hasContentDescription(text)).fetchSemanticsNodes()

    private fun ComposeUiTest.edit(viewer: DocumentViewerState) {
        onNodeWithTag(DOCUMENT_EDIT_TAG).performClick()
        waitForIdle()
        assertEquals(ViewerMode.EDIT, viewer.shownMode)
    }

    private fun pages(id: String) = data.storage.documents.pages(id)!!

    private fun ComposeUiTest.keys(tag: String, block: KeysScope.() -> Unit) =
        onNodeWithTag(tag).performKeyInput { KeysScope(this).block() }

    private class KeysScope(val scope: androidx.compose.ui.test.KeyInjectionScope) {
        fun press(key: Key) = scope.pressKey(key)

        fun ctrl(key: Key) = scope.withKeyDown(Key.CtrlLeft) { pressKey(key) }

        fun ctrlShift(key: Key) =
            scope.withKeyDown(Key.CtrlLeft) { withKeyDown(Key.ShiftLeft) { pressKey(key) } }

        fun alt(key: Key) = scope.withKeyDown(Key.AltLeft) { pressKey(key) }

        fun shift(key: Key) = scope.withKeyDown(Key.ShiftLeft) { pressKey(key) }
    }

    /** Point 62 and 66: Ctrl+3 from the notes, then Ctrl+N asks the files, Ctrl+Shift+N a note. */
    @Test
    fun ctrl3LeadsToTheDocumentsWhereCtrlNImportsAndCtrlShiftNWritesANote() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val model = show(type = NoteType.NOTE)
            waitUntil(timeoutMillis = TIMEOUT) { model.overviewType.value == NoteType.NOTE }
            onNodeWithTag(NavigationTags.DOCUMENTS).assertIsNotSelected()
            keys(APP_ROOT_TAG) { ctrl(Key.Three) }
            waitUntil(timeoutMillis = TIMEOUT) { model.overviewType.value == NoteType.DOCUMENT }
            onNodeWithTag(NavigationTags.DOCUMENTS).assertIsSelected()
            awaitCard(lease)

            // Ctrl+N: the file dialog of the import (closed without a file: nothing)
            keys(APP_ROOT_TAG) { ctrl(Key.N) }
            waitUntil(timeoutMillis = TIMEOUT) { picker.asked.isNotEmpty() }
            assertEquals(PickKind.DOCUMENTS, picker.asked.single().second)
            waitForIdle()
            assertNull(model.editors.active.value)

            // Ctrl+Shift+N: a new note
            keys(APP_ROOT_TAG) { ctrlShift(Key.N) }
            waitUntil(timeoutMillis = TIMEOUT) { model.editors.active.value != null }
            assertEquals(NoteType.NOTE, model.editors.active.value!!.note.type)
        }

    /**
     * Point 71: the wheel scrolls the pages; "+" twice makes them bigger, a click on the value fits
     * them again; "−" down to 25 % greys itself.
     */
    @Test
    fun theWheelScrollsAndTheZoomGoesDownTo25() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val model = show()
            val viewer = open(model, lease)
            assertEquals(0, viewer.readerScroll.firstVisibleItemScrollOffset)
            onNodeWithTag(DOCUMENT_READER_TAG).performMouseInput {
                moveTo(center)
                scroll(5f)
            }
            waitUntil(timeoutMillis = TIMEOUT) {
                viewer.readerScroll.firstVisibleItemIndex > 0 ||
                    viewer.readerScroll.firstVisibleItemScrollOffset > 0
            }

            val fitWidth = width(onNodeWithTag(DOCUMENT_PAGE_TAG + 1, useUnmergedTree = true))
            repeat(2) { onNodeWithTag(DOCUMENT_ZOOM_IN_TAG).performClick() }
            waitForIdle()
            assertTrue(viewer.zoom != null)
            assertTrue(
                width(onNodeWithTag(DOCUMENT_PAGE_TAG + 1, useUnmergedTree = true)) > fitWidth
            )
            onNodeWithTag(DOCUMENT_ZOOM_VALUE_TAG).performClick()
            waitForIdle()
            assertNull(viewer.zoom)

            var clicks = 0
            while (viewer.zoom != DocumentViewerState.ZOOM_STEPS.first() && clicks < 20) {
                onNodeWithTag(DOCUMENT_ZOOM_OUT_TAG).assertIsEnabled().performClick()
                waitForIdle()
                clicks++
            }
            assertEquals(25, viewer.zoom)
            onNodeWithTag(DOCUMENT_ZOOM_OUT_TAG).assertIsNotEnabled()
            onNodeWithTag(DOCUMENT_ZOOM_IN_TAG).assertIsEnabled()
        }

    private fun width(node: SemanticsNodeInteraction): Float =
        node.getBoundsInRoot().let { (it.right - it.left).value }

    /** Point 72: the pencil shows "Edit pages" under the pointer, and reached by Tab, its ring. */
    @Test
    fun thePencilShowsItsWordsUnderThePointerAndWithTab() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val model = show()
            open(model, lease)
            fun words() = onAllNodesWithText("Modifier les pages").fetchSemanticsNodes()
            assertTrue(words().isEmpty())
            onNodeWithTag(DOCUMENT_EDIT_TAG).performMouseInput { moveTo(center) }
            waitUntil(timeoutMillis = TIMEOUT) { words().isNotEmpty() }
            onNodeWithTag(DOCUMENT_READER_TAG).performMouseInput { moveTo(Offset(10f, 10f)) }
            waitUntil(timeoutMillis = TIMEOUT) { words().isEmpty() }

            val edit = onNodeWithTag(DOCUMENT_EDIT_TAG)
            fun focused() = edit.fetchSemanticsNode().config.getOrNull(SemanticsProperties.Focused)
            var tabs = 0
            while (focused() != true && tabs < 40) {
                onNodeWithTag(APP_ROOT_TAG).performKeyInput { pressKey(Key.Tab) }
                waitForIdle()
                tabs++
            }
            assertEquals(true, focused())
            waitUntil(timeoutMillis = TIMEOUT) { words().isNotEmpty() }
            assertEquals(true, edit.fetchSemanticsNode().config.getOrNull(FocusRingShownKey))
            // Enter on it: the edition mode
            onNodeWithTag(APP_ROOT_TAG).performKeyInput { pressKey(Key.Enter) }
            waitUntil(timeoutMillis = TIMEOUT) {
                model.editors.active.value!!.viewer!!.shownMode == ViewerMode.EDIT
            }
        }

    /** Point 73: "Recognized text of the pages" unfolded, "Copy": the text, "Text copied". */
    @Test
    fun theRecognizedTextIsCopied() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val model = show()
            open(model, lease)
            onNodeWithTag(DOCUMENT_RECOGNIZED_TAG).performClick()
            waitUntil(timeoutMillis = TIMEOUT) {
                onAllNodes(hasTestTag(DOCUMENT_RECOGNIZED_TEXT_TAG))
                    .fetchSemanticsNodes()
                    .isNotEmpty()
            }
            onNode(hasText("Copier") and hasAnyAncestor(hasTestTag(DOCUMENT_RECOGNIZED_TEXT_TAG)))
                .performClick()
            awaitText("Texte copié")
            val copied = clipboard.text.orEmpty()
            assertTrue(copied, copied.startsWith("Contrat de location"))
            assertTrue(copied, copied.contains("Dépôt de garantie"))
        }

    /** Point 74: a text typed in the panel comes back with the tab reopened; Ctrl+Z undoes it. */
    @Test
    fun theTextTypedComesBackInTheTabReopenedAndCtrlZUndoes() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val model = show()
            open(model, lease)
            val body =
                onNode(
                    hasTestTag(EDITOR_BODY_TAG) and hasAnyAncestor(hasTestTag(DOCUMENT_PANEL_TAG))
                )
            body.performTextInput("Clés rendues")
            waitForIdle()
            assertEquals("Clés rendues", model.editors.active.value!!.state.note.body)
            body.performKeyInput { withKeyDown(Key.CtrlLeft) { pressKey(Key.Z) } }
            waitForIdle()
            assertEquals("", model.editors.active.value!!.state.note.body)
            body.performTextInput("Clés rendues le 3")
            waitForIdle()

            closeShownTab()
            waitUntil(timeoutMillis = TIMEOUT) { model.editors.active.value == null }
            waitUntil(timeoutMillis = TIMEOUT) {
                runBlocking { data.database.note(lease)!!.note.body } == "Clés rendues le 3"
            }
            open(model, lease)
            onNode(
                    hasTestTag(EDITOR_BODY_TAG) and
                        hasAnyAncestor(hasTestTag(DOCUMENT_PANEL_TAG)) and
                        hasText("Clés rendues le 3")
                )
                .assertIsDisplayed()
        }

    /** Point 75: in the strip, ↓ chooses the next page, ↑ the one before. */
    @Test
    fun theArrowsOfTheStripChooseThePage() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val model = show()
            val viewer = open(model, lease)
            edit(viewer)
            assertEquals(0, viewer.selected)
            onNodeWithTag(DOCUMENT_THUMB_TAG + 1).performClick()
            keys(DOCUMENT_STRIP_TAG) { press(Key.DirectionDown) }
            waitForIdle()
            assertEquals(1, viewer.selected)
            onNodeWithTag(DOCUMENT_THUMB_TAG + 2).assertIsSelected()
            onNodeWithTag(DOCUMENT_TEXT_TAB_TAG + DocumentTextTab.RECOGNIZED.name)
                .assertIsDisplayed()
            awaitText("Texte reconnu · page 2")
            keys(DOCUMENT_STRIP_TAG) { press(Key.DirectionUp) }
            waitForIdle()
            assertEquals(0, viewer.selected)
        }

    /**
     * Point 77: the right click of a scanned page: "Copy the recognized text" (the text of that
     * page), "Save the image…" (the name proposed, the file is the image of the page).
     */
    @Test
    fun theRightClickOfAThumbnailCopiesItsTextAndSavesItsImage() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val model = show()
            var viewer = open(model, lease)
            edit(viewer)
            onNodeWithTag(DOCUMENT_THUMB_TAG + 2).performMouseInput { rightClick() }
            waitForIdle()
            assertEquals(1, viewer.selected)
            onNodeWithText("Copier le texte reconnu").performClick()
            awaitText("Texte copié")
            assertTrue(clipboard.text.orEmpty().contains("Dépôt de garantie"))
            assertTrue(!clipboard.text.orEmpty().startsWith("Contrat de location"))
            closeShownTab()
            waitUntil(timeoutMillis = TIMEOUT) { model.editors.active.value == null }

            viewer = open(model, insurance)
            edit(viewer)
            val target = File(out, "page.jpg")
            picker.save += target
            onNodeWithTag(DOCUMENT_THUMB_TAG + 4).performScrollTo().performMouseInput {
                rightClick()
            }
            waitForIdle()
            onNodeWithText("Enregistrer l’image…").performClick()
            waitUntil(timeoutMillis = TIMEOUT) { target.isFile }
            assertEquals("Contrat d'assurance - 04.jpg", picker.asked.last().first)
            val expected = File(out, "expected")
            runBlocking {
                data.storage.attachments.export(
                    AttachmentKind.IMAGE,
                    pages(insurance)[1].processed!!,
                    expected,
                )
            }
            assertArrayEquals(expected.readBytes(), target.readBytes())
        }

    /**
     * Point 78 and 79: Ctrl+Shift+O opens the PDF with the default app; "Open with the default app"
     * of the dialog "Export as PDF" opens it too, in the quality chosen.
     */
    @Test
    fun ctrlShiftOAndTheDialogOpenThePdfWithTheDefaultApp() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val model = show()
            val viewer = open(model, lease)
            keys(DOCUMENT_VIEWER_TAG) { ctrlShift(Key.O) }
            waitUntil(timeoutMillis = TIMEOUT) { opener.opened.isNotEmpty() && !viewer.busy }
            assertEquals("Bail de l'appartement.pdf", opener.opened.single().first)
            val balanced = opener.opened.single().second

            keys(DOCUMENT_VIEWER_TAG) { ctrlShift(Key.E) }
            waitUntil(timeoutMillis = TIMEOUT) { viewer.exportRequest != null }
            onNode(hasText("Basse") and hasAnyAncestor(hasTestTag(EXPORT_QUALITY_TAG)))
                .performClick()
            onNode(
                    hasText("Ouvrir avec l’app par défaut") and
                        !hasAnyAncestor(hasTestTag(DOCUMENT_VIEWER_TAG))
                )
                .performClick()
            waitUntil(timeoutMillis = TIMEOUT) { opener.opened.size == 2 && !viewer.busy }
            val low = opener.opened.last().second
            assertEquals("%PDF-", String(low.copyOf(5)))
            assertTrue("${low.size} < ${balanced.size}", low.size < balanced.size)
            assertNull(viewer.exportRequest)
        }

    /**
     * 18.4 of 21e: in the text of a document, Ctrl+E is the monospace, as in a note (it exported
     * the PDF); Ctrl+Shift+E exports, from the text too.
     */
    @Test
    fun ctrlEInTheTextIsTheMonospaceAndCtrlShiftEExports() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val model = show()
            val viewer = open(model, lease)
            val body =
                onNode(
                    hasTestTag(EDITOR_BODY_TAG) and hasAnyAncestor(hasTestTag(DOCUMENT_PANEL_TAG))
                )
            body.performTextInput("Clés rendues")
            body.performTextInputSelection(TextRange(0, 4))
            body.performKeyInput { withKeyDown(Key.CtrlLeft) { pressKey(Key.E) } }
            waitForIdle()
            assertNull(viewer.exportRequest)
            assertEquals(
                listOf(NoteSpan(0, 4, monospace = true)),
                model.editors.active.value!!.state.note.spans,
            )
            body.performKeyInput {
                withKeyDown(Key.CtrlLeft) { withKeyDown(Key.ShiftLeft) { pressKey(Key.E) } }
            }
            waitUntil(timeoutMillis = TIMEOUT) { viewer.exportRequest != null }
        }

    /** Point 86: the tools of the page say their shortcuts, in their tooltip and their name. */
    @Test
    fun theToolsOfThePageSayTheirShortcuts() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val model = show()
            val viewer = open(model, lease)
            edit(viewer)
            for (name in
                listOf(
                    "Pivoter à gauche (Ctrl+Maj+←)",
                    "Pivoter à droite (Ctrl+Maj+→)",
                    "Retravailler la page… (Entrée)",
                    "Mode de couleur",
                    "Supprimer la page (Suppr)",
                )) {
                assertTrue(name, onAllNodesWithContentDescription(name).isNotEmpty())
            }
            onNodeWithTag(DOCUMENT_ROTATE_RIGHT_TAG).performMouseInput { moveTo(center) }
            waitUntil(timeoutMillis = TIMEOUT) {
                onAllNodesWithText("Pivoter à droite (Ctrl+Maj+→)")
                    .fetchSemanticsNodes()
                    .isNotEmpty()
            }
        }

    /** Point 88: the colour menu checks the mode of the page; B&W, then Auto again. */
    @Test
    fun theColourMenuChecksTheModeOfThePage() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val model = show()
            val viewer = open(model, lease)
            edit(viewer)
            onNodeWithTag(DOCUMENT_COLOR_TAG).performClick()
            onNodeWithText("Auto").assertIsSelected()
            onNodeWithText("N&B").assertIsNotSelected().performClick()
            waitUntil(timeoutMillis = TIMEOUT) {
                pages(lease)[0].settings!!.colorMode == PageColorMode.BLACK_AND_WHITE &&
                    viewer.working.value.isEmpty()
            }
            onNodeWithTag(DOCUMENT_COLOR_TAG).performClick()
            onNodeWithText("N&B").assertIsSelected()
            onNodeWithText("Auto").assertIsNotSelected().performClick()
            waitUntil(timeoutMillis = TIMEOUT) {
                pages(lease)[0].settings!!.colorMode == null && viewer.working.value.isEmpty()
            }
        }

    /**
     * Point 91 and 92: in "Rework the page", a corner dragged with the mouse moves (the loupe while
     * it is held, gone when let go), the middle of an edge moves the whole edge; a handle clicked
     * then the arrows: a pixel of the photo, ten with Shift; "Left" turns the photo and the
     * previews follow.
     */
    @Test
    fun theHandlesOfTheReworkWithTheMouseAndTheKeys() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val model = show()
            val viewer = open(model, lease)
            edit(viewer)
            onNodeWithTag(DOCUMENT_THUMB_TAG + 1).performClick()
            keys(DOCUMENT_STRIP_TAG) { press(Key.Enter) }
            waitUntil(timeoutMillis = TIMEOUT) {
                viewer.rework?.photo != null && viewer.rework?.previewsUpToDate == true
            }
            val rework = viewer.rework!!
            val state = rework.frame.state
            onNodeWithTag(REWORK_WHOLE_TAG).performClick()
            waitForIdle()
            // The canvas of the frame: the stage less its padding
            val canvas =
                onNode(
                    hasContentDescription("Retravailler la page 1", substring = true) and
                        hasAnyAncestor(hasTestTag(REWORK_STAGE_TAG))
                )
            val node = canvas.fetchSemanticsNode()
            val container = IntSize(node.size.width, node.size.height)
            val shown = rework.shownSize!!
            val display =
                QuadCoordinateUtils.calculateDisplaySize(shown.width, shown.height, container)
            fun handle(index: Int): Offset =
                QuadCoordinateUtils.normalizedToScreen(
                    QuadEditingHandler.handlePoint(state.editableQuad!!, index)!!,
                    container,
                    display,
                )

            // The first corner dragged inwards, the loupe while it is held
            val before = state.editableQuad!!
            val start = handle(0)
            canvas.performMouseInput {
                moveTo(start)
                press()
                repeat(10) { moveBy(Offset(6f, 4f)) }
            }
            waitForIdle()
            assertTrue(state.draggedCornerIndex == 0 && state.dragPosition != null)
            canvas.performMouseInput { release() }
            waitForIdle()
            assertEquals(-1, state.draggedCornerIndex)
            val dragged = state.editableQuad!!
            assertNotEquals(before.topLeft, dragged.topLeft)
            assertEquals(before.bottomRight, dragged.bottomRight)
            assertEquals(0, rework.selectedHandle)

            // The middle of the top edge dragged down: both corners of the top
            val edge = QuadEditingHandler.FIRST_EDGE
            val top = handle(edge)
            canvas.performMouseInput {
                moveTo(top)
                press()
                repeat(5) { moveBy(Offset(0f, 8f)) }
                release()
            }
            waitForIdle()
            val moved = state.editableQuad!!
            assertTrue(moved.topLeft.y > dragged.topLeft.y && moved.topRight.y > dragged.topRight.y)
            assertEquals(dragged.bottomLeft, moved.bottomLeft)

            // The first corner clicked (the edge was the handle chosen), then the arrows: a pixel,
            // ten with Shift
            canvas.performMouseInput { click(handle(0)) }
            waitForIdle()
            assertEquals(0, rework.selectedHandle)
            val corner = state.editableQuad!!.topLeft
            keys(REWORK_TAG) { press(Key.DirectionLeft) }
            waitForIdle()
            // The frame is kept in fractions of the photo
            val x = 1.0 / shown.width
            val y = 1.0 / shown.height
            assertEquals(corner.x - x, state.editableQuad!!.topLeft.x, x / 10)
            keys(REWORK_TAG) { shift(Key.DirectionUp) }
            waitForIdle()
            assertEquals(corner.y - 10 * y, state.editableQuad!!.topLeft.y, y / 10)

            // "Left": the photo and the frame turned, the previews made again for them
            waitUntil(timeoutMillis = TIMEOUT) { rework.previewsUpToDate }
            val preview = rework.previews[null]!!
            onNodeWithTag(REWORK_LEFT_TAG).performClick()
            waitUntil(timeoutMillis = TIMEOUT) { rework.previewsUpToDate }
            val turned = rework.previews[null]!!
            assertTrue(
                "${preview.width}×${preview.height} → ${turned.width}×${turned.height}",
                abs(turned.width - preview.height) <= 2 && abs(turned.height - preview.width) <= 2,
            )
            keys(REWORK_TAG) { press(Key.Escape) }
            waitForIdle()
            assertNull(viewer.rework)
        }

    /**
     * Point 94 and 95: "Move to first" of the right click (the page chosen follows it), a thumbnail
     * dragged, Alt+↓ / ↑; a scanned page dragged between two pages of an imported PDF goes after
     * it.
     */
    @Test
    fun theOrderByTheMenuTheDragAndAltArrows() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val model = show()
            var viewer = open(model, lease)
            edit(viewer)
            val (first, second) = pages(lease).map { it.id }
            onNodeWithTag(DOCUMENT_THUMB_TAG + 2).performMouseInput { rightClick() }
            onNodeWithText("Placer en premier").performClick()
            waitUntil(timeoutMillis = TIMEOUT) {
                pages(lease).map { it.id } == listOf(second, first)
            }
            waitForIdle()
            assertEquals(0, viewer.selected)
            assertEquals(second, viewer.selectedPage!!.entryId)

            // Alt+↓ then Alt+↑ in the strip
            onNodeWithTag(DOCUMENT_THUMB_TAG + 1).performClick()
            keys(DOCUMENT_STRIP_TAG) { alt(Key.DirectionDown) }
            waitUntil(timeoutMillis = TIMEOUT) {
                pages(lease).map { it.id } == listOf(first, second)
            }
            waitForIdle()
            assertEquals(second, viewer.selectedPage!!.entryId)
            keys(DOCUMENT_STRIP_TAG) { alt(Key.DirectionUp) }
            waitUntil(timeoutMillis = TIMEOUT) {
                pages(lease).map { it.id } == listOf(second, first)
            }

            // The first thumbnail dragged below the second
            drag(DOCUMENT_THUMB_TAG + 1, below = DOCUMENT_THUMB_TAG + 2)
            waitUntil(timeoutMillis = TIMEOUT) {
                pages(lease).map { it.id } == listOf(first, second)
            }
            closeShownTab()
            waitUntil(timeoutMillis = TIMEOUT) { model.editors.active.value == null }

            // The contract: its scanned page put first, then dragged between pages 2 and 3 of the
            // PDF: after the PDF
            viewer = open(model, insurance)
            edit(viewer)
            val (pdf, scanned) = pages(insurance).map { it.id }
            onNodeWithTag(DOCUMENT_THUMB_TAG + 4).performScrollTo().performMouseInput {
                rightClick()
            }
            onNodeWithText("Placer en premier").performClick()
            waitUntil(timeoutMillis = TIMEOUT) {
                pages(insurance).map { it.id } == listOf(scanned, pdf)
            }
            waitForIdle()
            drag(DOCUMENT_THUMB_TAG + 1, between = DOCUMENT_THUMB_TAG + 3 to DOCUMENT_THUMB_TAG + 4)
            waitUntil(timeoutMillis = TIMEOUT) {
                pages(insurance).map { it.id } == listOf(pdf, scanned)
            }
        }

    /**
     * Point 67: "Import…" given a text, a broken PDF and an image: both said, the document holds
     * only the image (21c P2).
     */
    @Test
    fun filesThatCantBeImportedAreSaidAndTheDocumentHoldsTheOthers() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val model = show()
            awaitCard(lease)
            picker.open +=
                listOf(
                    File(out, "notes.txt").apply { writeText("texte") },
                    File(out, "abime.pdf").apply { writeText("%PDF-1.4 abîmé") },
                    pngFile(out, "page-paysage.png", 170, 120),
                )
            onNodeWithTag(IMPORT_DOCUMENTS_TAG).performClick()
            waitUntil(timeoutMillis = 3 * TIMEOUT) { model.editors.active.value?.noteId != null }
            // 21c P2: both said in the same message (a second message replaced the first at once)
            awaitText(
                "1 fichier n’a pas pu être importé · 1 fichier laissé de côté : un document prend " +
                    "des images et des PDF"
            )
            val id = model.editors.active.value!!.noteId!!
            // Titled after the first file given, even one left out (as Android)
            assertEquals("notes.txt", model.editors.active.value!!.note.title)
            assertEquals(1, pages(id).size)
        }

    /** Point 80: ⋮ › "Save the pages as JPEG…", a folder: one image a page, never over a file. */
    @Test
    fun thePagesAsJpegFromTheMenu() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val model = show()
            val viewer = open(model, insurance)
            repeat(2) {
                picker.folders += out
                onNode(
                        hasContentDescription("Plus d’options") and
                            hasAnyAncestor(hasTestTag(DOCUMENT_VIEWER_TAG))
                    )
                    .performClick()
                onNodeWithText("Enregistrer les pages en JPEG…").performClick()
                waitUntil(timeoutMillis = TIMEOUT) {
                    out.list()!!.size == 4 * (it + 1) && !viewer.busy
                }
            }
            awaitText("4 images enregistrées")
            assertEquals(
                ((1..4).map { "Contrat d'assurance - 0$it.jpg" } +
                        (1..4).map { "Contrat d'assurance (1) - 0$it.jpg" })
                    .sorted(),
                out.list()!!.sorted(),
            )
        }

    /**
     * Point 73: a word of the recognized text chosen with the mouse (double click), Ctrl+C: the
     * word in the clipboard.
     */
    @Test
    fun aWordOfTheRecognizedTextIsChosenAndCopied() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val model = show()
            open(model, lease)
            onNodeWithTag(DOCUMENT_RECOGNIZED_TAG).performClick()
            waitUntil(timeoutMillis = TIMEOUT) {
                onAllNodes(hasTestTag(DOCUMENT_RECOGNIZED_TEXT_TAG))
                    .fetchSemanticsNodes()
                    .isNotEmpty()
            }
            val text =
                onNode(
                    hasText("Contrat de location", substring = true) and
                        hasAnyAncestor(hasTestTag(DOCUMENT_RECOGNIZED_TEXT_TAG)),
                    useUnmergedTree = true,
                )
            text.performMouseInput { doubleClick(Offset(4f, 4f)) }
            waitForIdle()
            text.performKeyInput { withKeyDown(Key.CtrlLeft) { pressKey(Key.C) } }
            waitUntil(timeoutMillis = TIMEOUT) { clipboard.text != null }
            assertEquals("Contrat", clipboard.text!!.trim())
        }

    /**
     * Drags the thumbnail [tag] with the mouse until its middle is past the one of [below] (or
     * between the middles of [between]), in pixels of the window (bounds not clipped by the strip).
     */
    private fun ComposeUiTest.drag(
        tag: String,
        below: String? = null,
        between: Pair<String, String>? = null,
    ) {
        onNodeWithTag(tag).performScrollTo()
        fun middle(of: String): Float {
            val node = onNodeWithTag(of).fetchSemanticsNode()
            return node.positionInRoot.y + node.size.height / 2f
        }
        val density = onNodeWithTag(tag).fetchSemanticsNode().layoutInfo.density.density
        val from = middle(tag)
        val to =
            when {
                // Past the middle of [below], which the line of the drop pushes down
                below != null -> middle(below) + 40f * density
                between != null -> (middle(between.first) + middle(between.second)) / 2
                else -> error("where")
            }
        onNodeWithTag(tag).performMouseInput {
            moveTo(center)
            press()
            val steps = 20
            repeat(steps) { moveBy(Offset(0f, (to - from) / steps)) }
        }
        waitForIdle()
        // Held: the line in the accent shows where it will go
        onNodeWithTag(DOCUMENT_DROP_LINE_TAG).assertExists()
        onNodeWithTag(tag).performMouseInput { release() }
        waitForIdle()
        onNodeWithTag(DOCUMENT_DROP_LINE_TAG).assertDoesNotExist()
    }

    /**
     * Point 96: in the title and the text of the edition mode, Enter and Delete write: no tool of
     * the page starts (neither "Rework the page" nor the deletion).
     */
    @Test
    fun enterAndDeleteInTheTitleAndTheTextWrite() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val model = show()
            val viewer = open(model, lease)
            edit(viewer)
            val state = model.editors.active.value!!.state
            val title =
                onNode(
                    hasTestTag(EDITOR_TITLE_TAG) and hasAnyAncestor(hasTestTag(DOCUMENT_VIEWER_TAG))
                )
            title.performClick()
            title.performKeyInput {
                pressKey(Key.MoveEnd)
                pressKey(Key.Delete)
                pressKey(Key.Backspace)
                pressKey(Key.Enter)
            }
            waitForIdle()
            assertNull(viewer.rework)
            assertNull(viewer.deleteRequest)
            assertEquals("Bail de l'appartemen", state.note.title)

            val body =
                onNode(
                    hasTestTag(EDITOR_BODY_TAG) and hasAnyAncestor(hasTestTag(DOCUMENT_VIEWER_TAG))
                )
            body.performTextInput("ab")
            body.performKeyInput {
                pressKey(Key.DirectionLeft)
                pressKey(Key.Delete)
                pressKey(Key.Enter)
                pressKey(Key.Enter)
            }
            waitForIdle()
            assertNull(viewer.rework)
            assertNull(viewer.deleteRequest)
            assertEquals("a\n\n", state.note.body)
            assertEquals(2, pages(lease).size)
        }
}

package com.klaver.notes.desktop.editor.document

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.test.withKeyDown
import androidx.compose.ui.text.TextLayoutResult
import com.klaver.notes.desktop.ardoise.ArdoiseDimens
import com.klaver.notes.desktop.attachments.PickKind
import com.klaver.notes.desktop.attachments.PrivateTemp
import com.klaver.notes.desktop.editor.EDITOR_BODY_TAG
import com.klaver.notes.desktop.editor.FakeFileOpener
import com.klaver.notes.desktop.editor.FakeFilePicker
import com.klaver.notes.desktop.main.MainModel
import com.klaver.notes.desktop.main.MainTestData
import com.klaver.notes.desktop.main.NOTE_CARD_TAG
import com.klaver.notes.desktop.main.NavigationTags
import com.klaver.notes.desktop.main.Screen
import com.klaver.notes.desktop.main.TIMEOUT
import com.klaver.notes.desktop.main.WINDOW_HEIGHT
import com.klaver.notes.desktop.main.WINDOW_WIDTH
import com.klaver.notes.desktop.main.awaitCard
import com.klaver.notes.desktop.main.showMainWindow
import com.klaver.notes.desktop.scan.DocumentExports
import com.klaver.notes.desktop.scan.DocumentReworks
import com.klaver.notes.desktop.scan.DocumentSettings
import com.klaver.notes.desktop.settings.DOCUMENT_QUALITY_TAG
import com.klaver.notes.desktop.settings.SettingsStore
import com.klaver.notes.scancore.ScanQuality
import com.klaver.notes.scancore.WHOLE_IMAGE
import com.klaver.notes.shared.model.NoteType
import com.klaver.notes.shared.model.PageColorMode
import java.io.File
import java.nio.file.Files
import java.util.Locale
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * The tab of a document with the mouse and the keyboard, rendered off screen (sous-étape 18 of
 * `archive/document-scanning`): a card opens it to read, "Edit pages" and "Done", the text typed in
 * the panel saved, "Open with the default app" and "Export as PDF…" with the fakes of the default
 * application and of the file dialogs (never a real one), Ctrl+E, and the default quality in the
 * settings. The tools of the pages and "Rework the page" (sous-étape 19).
 */
@OptIn(ExperimentalTestApi::class)
class DocumentViewerScreenTest {
    private lateinit var defaultLocale: Locale
    private lateinit var data: MainTestData
    private lateinit var out: File
    private val picker = FakeFilePicker()
    private val opener = FakeFileOpener()

    private val lease = MainTestData.id("Bail de l'appartement")

    @Before
    fun setUp() {
        defaultLocale = Locale.getDefault()
        Locale.setDefault(Locale.FRANCE)
        data = MainTestData()
        out = Files.createTempDirectory("notes-viewer-screen").toFile()
    }

    @After
    fun tearDown() {
        Locale.setDefault(defaultLocale)
        data.close()
        out.deleteRecursively()
    }

    private fun ComposeUiTest.show(settings: SettingsStore = SettingsStore.inMemory()): MainModel =
        showMainWindow(
            data,
            settings = settings,
            filePicker = picker,
            fileOpener = opener,
            documentExports =
                DocumentExports(data.storage, PrivateTemp(File(data.storage.dataDir, "t"))),
            documentReworks = DocumentReworks(data.storage),
            setUp = { it.showType(NoteType.DOCUMENT) },
        )

    private fun pages() = data.storage.documents.pages(lease)!!

    /**
     * The tools of the page in the bar of the edition mode and "Rework the page" in the tab
     * (sous-étape 19, P2 É, P3 A), with the mouse and the keyboard: "Rotate right", Ctrl+Shift+←,
     * Enter opens the rework, "Whole image" with B&W then "Apply", Escape cancels, Delete asks then
     * deletes.
     */
    @Test
    fun theToolsOfThePageAndTheReworkInTheTab() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val model = show()
            val viewer = openLease(model)
            onNodeWithTag(DOCUMENT_EDIT_TAG).performClick()
            waitForIdle()
            val first = pages()[0]

            onNodeWithTag(DOCUMENT_ROTATE_RIGHT_TAG).performClick()
            waitUntil(timeoutMillis = TIMEOUT) { pages()[0].settings!!.rotation == 90 }
            onNodeWithTag(DOCUMENT_VIEWER_TAG).performKeyInput {
                withKeyDown(Key.CtrlLeft) {
                    withKeyDown(Key.ShiftLeft) { pressKey(Key.DirectionLeft) }
                }
            }
            waitUntil(timeoutMillis = TIMEOUT) {
                pages()[0].settings!!.rotation == 0 && viewer.working.value.isEmpty()
            }
            assertTrue(pages()[0].processed != first.processed)

            // A page clicked in the strip, Enter: "Rework the page"; Escape: cancelled
            onNodeWithTag(DOCUMENT_THUMB_TAG + 1).performClick()
            onNodeWithTag(DOCUMENT_STRIP_TAG).performKeyInput { pressKey(Key.Enter) }
            waitUntil(timeoutMillis = TIMEOUT) { viewer.rework?.photo != null }
            onNodeWithTag(REWORK_TAG).assertIsDisplayed()
            val before = pages()[0]
            onNodeWithTag(REWORK_LEFT_TAG).performClick()
            onNodeWithTag(REWORK_TAG).performKeyInput { pressKey(Key.Escape) }
            waitForIdle()
            assertEquals(null, viewer.rework)
            assertEquals(before, pages()[0])

            // The crop button of the bar; "Detect", B&W, "Apply"
            onNodeWithTag(DOCUMENT_REWORK_TAG).performClick()
            waitUntil(timeoutMillis = TIMEOUT) { viewer.rework?.photo != null }
            onNodeWithTag(REWORK_DETECT_TAG).performClick()
            waitUntil(timeoutMillis = TIMEOUT) {
                viewer.rework?.frame?.let { !it.detecting && it.quad != WHOLE_IMAGE } == true
            }
            onNodeWithTag(REWORK_COLOR_TAG + PageColorMode.BLACK_AND_WHITE.name).performClick()
            onNodeWithTag(REWORK_APPLY_TAG).performClick()
            waitUntil(timeoutMillis = TIMEOUT) {
                pages()[0].settings!!.colorMode == PageColorMode.BLACK_AND_WHITE
            }
            assertTrue(pages()[0].settings!!.quad != null)
            assertTrue(pages()[0].needsText)
            waitForIdle()
            onNodeWithTag(DOCUMENT_STRIP_TAG).assertIsDisplayed()

            // Delete: asked first
            onNodeWithTag(DOCUMENT_THUMB_TAG + 1).performClick()
            onNodeWithTag(DOCUMENT_STRIP_TAG).performKeyInput { pressKey(Key.Delete) }
            waitForIdle()
            assertEquals(viewer.pages[0], viewer.deleteRequest)
            onNodeWithText("Supprimer").performClick()
            waitUntil(timeoutMillis = TIMEOUT) { pages().size == 1 }
        }

    private fun ComposeUiTest.openLease(model: MainModel): DocumentViewerState {
        awaitCard(lease)
        onNodeWithTag(NOTE_CARD_TAG + lease).performClick()
        waitUntil(timeoutMillis = TIMEOUT) { model.editors.active.value?.noteId == lease }
        onNodeWithTag(DOCUMENT_VIEWER_TAG).assertIsDisplayed()
        return model.editors.active.value!!.viewer!!
    }

    @Test
    fun aCardOpensTheDocumentToReadEditPagesThenDone() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val model = show()
            val viewer = openLease(model)
            onNodeWithTag(DOCUMENT_READER_TAG).assertIsDisplayed()
            onNodeWithTag(DOCUMENT_PANEL_TAG).assertIsDisplayed()
            waitUntil(timeoutMillis = TIMEOUT) {
                onAllNodesWithTag(DOCUMENT_PAGE_TAG + 1).fetchSemanticsNodes().isNotEmpty()
            }
            onNodeWithTag(DOCUMENT_EDIT_TAG).performClick()
            waitForIdle()
            assertEquals(ViewerMode.EDIT, viewer.shownMode)
            onNodeWithTag(DOCUMENT_STRIP_TAG).assertIsDisplayed()
            onNodeWithTag(DOCUMENT_THUMB_TAG + 2).performClick()
            waitForIdle()
            assertEquals(1, viewer.selected)
            onNodeWithTag(DOCUMENT_TEXT_TAB_TAG + DocumentTextTab.RECOGNIZED.name).performClick()
            waitUntil(timeoutMillis = TIMEOUT) {
                onAllNodesWithTag(DOCUMENT_RECOGNIZED_TEXT_TAG).fetchSemanticsNodes().isNotEmpty()
            }
            onNode(
                    hasText("Dépôt de garantie", substring = true) and
                        hasTestTag(DOCUMENT_RECOGNIZED_TEXT_TAG)
                )
                .assertIsDisplayed()
            onNodeWithTag(DOCUMENT_DONE_TAG).performClick()
            waitForIdle()
            assertEquals(ViewerMode.READ, viewer.shownMode)

            // The zoom: "+", then a click on its value fits the width again
            onNodeWithTag(DOCUMENT_ZOOM_IN_TAG).performClick()
            waitForIdle()
            assertTrue(viewer.zoom != null)
            onNodeWithTag(DOCUMENT_ZOOM_VALUE_TAG).performClick()
            waitForIdle()
            assertEquals(null, viewer.zoom)
        }

    /**
     * 21c P1: at the default size of the window (three columns, the editor about 628 dp wide), the
     * bar of the edition mode ends with "Add pages…", "Done" and the menu ⋮, whole and inside the
     * tab (`ebar` of the maquette), and the menu opens.
     */
    @Test
    fun theMenuIsInTheBarOfTheEditionModeAtTheDefaultSize() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            theWholeBarOfTheEditionMode()
            assertFalse("« Add pages… » cut", addPagesCut())
        }

    /** 21c P1, point 84: the same in a narrow window (P6), the menu folded. */
    @Test
    fun theMenuIsInTheBarOfTheEditionModeInANarrowWindow() =
        runDesktopComposeUiTest(NARROW_WIDTH, WINDOW_HEIGHT) {
            theWholeBarOfTheEditionMode()
            assertFalse("« Add pages… » cut", addPagesCut())
        }

    /**
     * 21c.1 of 21e: narrower still, "Add pages…" is its icon alone (it was cut, "Ajou…"), with its
     * name in its tooltip, and still asks the files; "Done" and ⋮ stay whole.
     */
    @Test
    fun inAnEditorTooNarrowAddPagesIsItsIconAlone() =
        runDesktopComposeUiTest(NARROWER_WIDTH, WINDOW_HEIGHT) {
            theWholeBarOfTheEditionMode(openMenu = false)
            val words =
                onAllNodes(
                        hasText("Ajouter des pages…") and
                            hasAnyAncestor(hasTestTag(DOCUMENT_ADD_PAGES_TAG)),
                        useUnmergedTree = true,
                    )
                    .fetchSemanticsNodes()
            assertTrue("« Add pages… » written: ${words.size}", words.isEmpty())
            onNodeWithTag(DOCUMENT_ADD_PAGES_TAG)
                .assertContentDescriptionEquals("Ajouter des pages…")
            val (tooltip, _) = hoverTooltip(DOCUMENT_ADD_PAGES_TAG, "Ajouter des pages…")
            assertTrue("no tooltip", tooltip != null)
            onNodeWithTag(DOCUMENT_ADD_PAGES_TAG).performClick()
            waitUntil(timeoutMillis = TIMEOUT) { picker.asked.isNotEmpty() }
            assertEquals(PickKind.DOCUMENTS, picker.asked.single().second)
        }

    /** Whether the words of "Add pages…" are cut ("Ajou…") for lack of room. */
    private fun ComposeUiTest.addPagesCut(): Boolean {
        val results = mutableListOf<TextLayoutResult>()
        onNode(
                hasText("Ajouter des pages…") and
                    hasAnyAncestor(hasTestTag(DOCUMENT_ADD_PAGES_TAG)),
                useUnmergedTree = true,
            )
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
        val layout = results.single()
        return layout.getLineEnd(0, visibleEnd = true) < layout.layoutInput.text.length
    }

    private fun ComposeUiTest.theWholeBarOfTheEditionMode(openMenu: Boolean = true) {
        val model = show()
        openLease(model)
        onNodeWithTag(DOCUMENT_EDIT_TAG).performClick()
        waitForIdle()
        val viewer = onNodeWithTag(DOCUMENT_VIEWER_TAG).getBoundsInRoot()
        val more = moreInTheViewer()
        val bounds = more.getBoundsInRoot()
        assertTrue("⋮ cut: $bounds in $viewer", bounds.right <= viewer.right)
        assertEquals(ArdoiseDimens.controlSm, bounds.right - bounds.left)
        val done = onNodeWithTag(DOCUMENT_DONE_TAG).getBoundsInRoot()
        assertTrue("« Done » before ⋮", done.right <= bounds.left)
        val add = onNodeWithTag(DOCUMENT_ADD_PAGES_TAG).assertIsDisplayed().getBoundsInRoot()
        assertTrue("« Add pages… » before « Done »", add.right <= done.left)
        if (!openMenu) return
        more.performClick()
        // Its shortcut said (18.4 of 21e)
        onNodeWithText("Exporter en PDF… (Ctrl+Maj+E)").assertIsDisplayed()
    }

    private fun ComposeUiTest.moreInTheViewer() =
        onNode(
            hasContentDescription("Plus d’options") and
                hasAnyAncestor(hasTestTag(DOCUMENT_VIEWER_TAG))
        )

    @Test
    fun theTextOfTheDocumentIsTypedInThePanelAndSaved() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val model = show()
            openLease(model)
            onNode(hasTestTag(EDITOR_BODY_TAG) and hasAnyAncestor(hasTestTag(DOCUMENT_PANEL_TAG)))
                .performTextInput("Clés rendues")
            val tab = model.editors.active.value!!
            runOnIdle { runBlocking { tab.state.save() } }
            assertEquals("Clés rendues", runBlocking { data.database.note(lease)!!.note.body })
        }

    @Test
    fun openWithTheDefaultAppAndExportAsPdf() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val model = show(SettingsStore.inMemory(DocumentSettings.AskQuality to false))
            val viewer = openLease(model)
            onNodeWithTag(DOCUMENT_OPEN_TAG).performClick()
            waitUntil(timeoutMillis = TIMEOUT) { opener.opened.isNotEmpty() }
            assertEquals("Bail de l'appartement.pdf", opener.opened.single().first)

            // ⋮ > "Export as PDF…", without the question: the file dialog at once
            val target = File(out, "bail.pdf")
            picker.save += target
            onNodeWithContentDescription("Plus d’options").performClick()
            onNodeWithText("Exporter en PDF…", substring = true).performClick()
            waitUntil(timeoutMillis = TIMEOUT) { target.isFile && !viewer.busy }
            assertTrue(String(target.readBytes().copyOf(5)) == "%PDF-")
        }

    @Test
    fun ctrlShiftEAsksTheQualityThenTheFile() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val model = show()
            val viewer = openLease(model)
            // 18.4 of 21e: Ctrl+Shift+E (Ctrl+E is the monospace of the text)
            onNodeWithTag(DOCUMENT_VIEWER_TAG).performKeyInput {
                withKeyDown(Key.CtrlLeft) { withKeyDown(Key.ShiftLeft) { pressKey(Key.E) } }
            }
            waitUntil(timeoutMillis = TIMEOUT) { viewer.exportRequest != null }
            onNode(hasText("Haute") and hasAnyAncestor(hasTestTag(EXPORT_QUALITY_TAG)))
                .performClick()
            waitForIdle()
            assertEquals(ScanQuality.HIGH, viewer.exportRequest!!.quality)
            val target = File(out, "haute.pdf")
            picker.save += target
            onNodeWithText("Exporter…").performClick()
            waitUntil(timeoutMillis = TIMEOUT) { target.isFile && !viewer.busy }
            assertEquals(null, viewer.exportRequest)
        }

    @Test
    fun theDefaultQualityIsChosenInTheSettings() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val settings = SettingsStore.inMemory()
            val model = show(settings)
            onNodeWithTag(NavigationTags.SETTINGS).performClick()
            waitUntil(timeoutMillis = TIMEOUT) { model.screen.value == Screen.Settings }
            onNodeWithTag(DOCUMENT_QUALITY_TAG).performScrollTo()
            onNode(hasText("Haute") and hasAnyAncestor(hasTestTag(DOCUMENT_QUALITY_TAG)))
                .performClick()
            waitForIdle()
            assertEquals(ScanQuality.HIGH, settings[DocumentSettings.ExportQuality])
        }

    private companion object {
        /** A narrow window (P6), as the images of `DocumentViewerScreenshotTest`. */
        const val NARROW_WIDTH = 780

        /** A window narrower still: the editor is narrower than the whole bar. */
        const val NARROWER_WIDTH = 600
    }
}

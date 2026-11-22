package com.klaver.notes.desktop.editor.document

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.test.withKeyDown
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
import com.klaver.notes.desktop.scan.DocumentSettings
import com.klaver.notes.desktop.settings.DOCUMENT_QUALITY_TAG
import com.klaver.notes.desktop.settings.SettingsStore
import com.klaver.notes.scancore.ScanQuality
import com.klaver.notes.shared.model.NoteType
import java.io.File
import java.nio.file.Files
import java.util.Locale
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * The tab of a document with the mouse and the keyboard, rendered off screen (sous-étape 18 of
 * `feat/document-scanning`): a card opens it to read, "Edit pages" and "Done", the text typed in
 * the panel saved, "Open with the default app" and "Export as PDF…" with the fakes of the default
 * application and of the file dialogs (never a real one), Ctrl+E, and the default quality in the
 * settings.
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
            setUp = { it.showType(NoteType.DOCUMENT) },
        )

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
    fun ctrlEAsksTheQualityThenTheFile() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val model = show()
            val viewer = openLease(model)
            onNodeWithTag(DOCUMENT_VIEWER_TAG).performKeyInput {
                withKeyDown(Key.CtrlLeft) { pressKey(Key.E) }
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
}

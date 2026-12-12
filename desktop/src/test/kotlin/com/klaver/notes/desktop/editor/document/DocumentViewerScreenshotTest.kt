package com.klaver.notes.desktop.editor.document

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import com.klaver.notes.desktop.APP_ROOT_TAG
import com.klaver.notes.desktop.attachments.PrivateTemp
import com.klaver.notes.desktop.editor.awaitTag
import com.klaver.notes.desktop.lock.FakeAuthenticator
import com.klaver.notes.desktop.lock.LockSettingsStore
import com.klaver.notes.desktop.lock.NotesLock
import com.klaver.notes.desktop.main.MainModel
import com.klaver.notes.desktop.main.MainTestData
import com.klaver.notes.desktop.main.Screen
import com.klaver.notes.desktop.main.TIMEOUT
import com.klaver.notes.desktop.main.WINDOW_HEIGHT
import com.klaver.notes.desktop.main.WINDOW_WIDTH
import com.klaver.notes.desktop.main.showMainWindow
import com.klaver.notes.desktop.scan.DocumentExports
import com.klaver.notes.desktop.scan.DocumentReworks
import com.klaver.notes.desktop.settings.AppSettings
import com.klaver.notes.scancore.WHOLE_IMAGE
import com.klaver.notes.shared.model.Note
import com.klaver.notes.shared.model.NoteType
import com.klaver.notes.shared.model.PageColorMode
import io.github.takahirom.roborazzi.captureRoboImage
import java.io.File
import java.util.Locale
import java.util.TimeZone
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Test

/**
 * Images of the tab of a document (sous-étape 18 of `archive/document-scanning`, design P2, P5, P6,
 * P7), on the sample documents, in French, light and dark (desktop/src/screenshots/
 * DocumentViewer_*): the reading mode (pages, zoom, "Edit pages", the panel of the note), the edit
 * button open, the recognized text unfolded, the edition mode (strip grouped PDF / Scanned, page in
 * big, text in tabs), the dialog "Export as PDF", a narrow window, an empty document, a hidden one.
 */
@OptIn(ExperimentalTestApi::class)
class DocumentViewerScreenshotTest {
    private lateinit var defaultLocale: Locale
    private lateinit var defaultZone: TimeZone
    private lateinit var data: MainTestData

    @Before
    fun setUp() {
        defaultLocale = Locale.getDefault()
        defaultZone = TimeZone.getDefault()
        Locale.setDefault(Locale.FRANCE)
        TimeZone.setDefault(TimeZone.getTimeZone("Europe/Paris"))
        data = MainTestData()
    }

    @After
    fun tearDown() {
        Locale.setDefault(defaultLocale)
        TimeZone.setDefault(defaultZone)
        data.close()
    }

    private val lease = MainTestData.id("Bail de l'appartement")
    private val insurance = MainTestData.id("Contrat d'assurance")
    private val health = MainTestData.id("Carnet de santé de Moka")

    @Test fun readLight() = capture("DocumentViewer_read_light", lease, dark = false)

    @Test fun readDark() = capture("DocumentViewer_read_dark", lease, dark = true)

    /** The pointer on "Edit pages": the icon shows its words. */
    @Test
    fun editButtonLight() =
        capture("DocumentViewer_edit_button_light", lease, dark = false) {
            onNodeWithTag(DOCUMENT_EDIT_TAG).performMouseInput { moveTo(center) }
        }

    /** "Recognized text of the pages" unfolded, the zoom at 75 %. */
    @Test
    fun recognizedLight() =
        capture("DocumentViewer_recognized_light", lease, dark = false) { viewer ->
            runOnIdle {
                viewer.toggleRecognized()
                viewer.zoomOut(90)
            }
        }

    /**
     * The recognized text of an invoice (a line of garbage among its lines) and of a page of
     * handwriting, unfolded: the readable lines of the invoice only, "5 lignes illisibles masquées"
     * and "Tout afficher".
     */
    @Test
    fun hiddenLinesLight() =
        capture(
            "DocumentViewer_hidden_lines_light",
            DocumentHiddenLinesTest.invoiceAndNotes(data),
            dark = false,
        ) { viewer ->
            runOnIdle { viewer.toggleRecognized() }
            waitUntil(timeoutMillis = TIMEOUT) {
                onAllNodesWithText("Tout afficher").fetchSemanticsNodes().isNotEmpty()
            }
        }

    /** The edition mode, the recognized text of the invoice: "Tout afficher" beside it. */
    @Test
    fun hiddenLinesEditDark() =
        capture(
            "DocumentViewer_hidden_lines_edit_dark",
            DocumentHiddenLinesTest.invoiceAndNotes(data),
            dark = true,
        ) { viewer ->
            runOnIdle {
                viewer.startEditing()
                viewer.select(0)
                viewer.showText(DocumentTextTab.RECOGNIZED)
            }
            waitUntil(timeoutMillis = TIMEOUT) {
                onAllNodesWithText("Tout afficher").fetchSemanticsNodes().isNotEmpty()
            }
        }

    /** The edition mode on the PDF imported then a page scanned: the strip grouped (P7). */
    @Test
    fun editLight() =
        capture("DocumentViewer_edit_light", insurance, dark = false) { viewer ->
            runOnIdle {
                viewer.startEditing()
                viewer.select(1)
            }
        }

    @Test
    fun editDark() =
        capture("DocumentViewer_edit_dark", insurance, dark = true) { viewer ->
            runOnIdle {
                viewer.startEditing()
                viewer.select(3)
                viewer.showText(DocumentTextTab.RECOGNIZED)
            }
        }

    /**
     * "Page X of N" opened as a field at the left of the zoom (P13 of 21c), its number selected:
     * reading, then editing.
     */
    @Test
    fun goToPageLight() =
        capture("DocumentViewer_go_to_page_light", insurance, dark = false) { viewer ->
            runOnIdle { viewer.openPageJump() }
            awaitTag(PAGE_NUMBER_FIELD_TAG)
        }

    @Test
    fun goToPageEditDark() =
        capture("DocumentViewer_go_to_page_edit_dark", insurance, dark = true) { viewer ->
            runOnIdle {
                viewer.startEditing()
                viewer.select(2)
                viewer.openPageJump()
            }
            awaitTag(PAGE_NUMBER_FIELD_TAG)
        }

    /**
     * The pointer on the value of the zoom, then on "Page X of N" when editing: their tooltip above
     * them, over none of the zoom (P17 of 21c).
     */
    @Test
    fun zoomTooltipLight() =
        capture("DocumentViewer_zoom_tooltip_light", insurance, dark = false) {
            hoverTooltip(DOCUMENT_ZOOM_VALUE_TAG, "Ajuster à la largeur")
        }

    @Test
    fun pageTooltipEditDark() =
        capture("DocumentViewer_page_tooltip_edit_dark", insurance, dark = true) { viewer ->
            runOnIdle {
                viewer.startEditing()
                viewer.select(2)
            }
            waitForIdle()
            hoverTooltip(PAGE_NUMBER_TAG, "Aller à la page (Ctrl+G)")
        }

    /** The text read from the PDF, page 2, in its tab. */
    @Test
    fun editRecognizedLight() =
        capture("DocumentViewer_edit_recognized_light", insurance, dark = false) { viewer ->
            runOnIdle {
                viewer.startEditing()
                viewer.select(1)
                viewer.showText(DocumentTextTab.RECOGNIZED)
            }
        }

    @Test
    fun exportDialogLight() =
        capture("DocumentViewer_export_light", lease, dark = false) { viewer ->
            runOnIdle { viewer.openExportDialog() }
            waitUntil(timeoutMillis = TIMEOUT) { viewer.exportRequest?.sizes?.size == 3 }
        }

    @Test
    fun exportDialogDark() =
        capture("DocumentViewer_export_dark", insurance, dark = true) { viewer ->
            runOnIdle { viewer.openExportDialog() }
            waitUntil(timeoutMillis = TIMEOUT) { viewer.exportRequest?.sizes?.size == 3 }
        }

    /**
     * "Rework the page" (P3 A, sous-étape 19): the photo of the page 1 on its dark stage, its frame
     * (the whole photo: the sample page has none), the panel with the previews of the colours.
     */
    @Test
    fun reworkLight() =
        capture("DocumentViewer_rework_light", lease, dark = false) { viewer -> openRework(viewer) }

    @Test
    fun reworkDark() =
        capture("DocumentViewer_rework_dark", lease, dark = true) { viewer ->
            openRework(viewer)
            runOnIdle {
                viewer.rework!!.chooseColor(PageColorMode.GRAYSCALE)
                viewer.rework!!.rotate(clockwise = true)
            }
            waitUntil(timeoutMillis = TIMEOUT) { viewer.rework!!.previewsUpToDate }
        }

    /** "Detect" found the sheet; its bottom left corner held: the loupe near the pointer. */
    @Test
    fun reworkLoupeLight() =
        capture("DocumentViewer_rework_loupe_light", lease, dark = false) { viewer ->
            openRework(viewer)
            val rework = viewer.rework!!
            runOnIdle { rework.detect() }
            waitUntil(timeoutMillis = TIMEOUT) {
                !rework.frame.detecting && rework.frame.quad != WHOLE_IMAGE
            }
            runOnIdle {
                rework.frame.state.startCornerDrag(3)
                rework.frame.state.dragPosition = Offset(140f, 560f)
            }
        }

    /** The bar of the edition mode with the tools of an image page (P2 É). */
    @Test
    fun editToolsLight() =
        capture("DocumentViewer_edit_tools_light", lease, dark = false) { viewer ->
            runOnIdle {
                viewer.startEditing()
                viewer.select(1)
            }
        }

    /** Deleting a page of an imported PDF deletes the PDF whole, asked first. */
    @Test
    fun deletePdfLight() =
        capture("DocumentViewer_delete_pdf_light", insurance, dark = false) { viewer ->
            runOnIdle {
                viewer.startEditing()
                viewer.select(1)
                viewer.requestDelete(viewer.selectedPage!!)
            }
        }

    private fun ComposeUiTest.openRework(viewer: DocumentViewerState) {
        runOnIdle {
            viewer.startEditing()
            viewer.select(0)
            viewer.startRework(viewer.selectedPage!!)
        }
        waitUntil(timeoutMillis = TIMEOUT) {
            viewer.rework?.photo != null && viewer.rework?.previewsUpToDate == true
        }
    }

    /** A narrow window (P6): the menu folded, the editor in place of the column. */
    /**
     * A wide window (P15 of 21c): the page no wider than an A4 page at 100 % at first, no number
     * drawn on it (P14).
     */
    @Test fun wideLight() = capture("DocumentViewer_wide_light", lease, dark = false, width = WIDE)

    /** A wide window, the panel of the note widened by its edge, the pages at the whole width. */
    @Test
    fun wideFullWidthDark() =
        capture("DocumentViewer_wide_full_width_dark", insurance, dark = true, width = WIDE) {
            viewer ->
            runOnIdle {
                viewer.keepPanelWidth(520)
                viewer.fitWidth()
            }
        }

    @Test
    fun narrowLight() = capture("DocumentViewer_narrow_light", lease, dark = false, width = 780)

    @Test
    fun narrowEditLight() =
        capture("DocumentViewer_narrow_edit_light", lease, dark = false, width = 780) { viewer ->
            runOnIdle { viewer.startEditing() }
        }

    /** 21c.1 of 21e: narrower still, "Add pages…" is its icon alone. */
    @Test
    fun narrowerEditLight() =
        capture("DocumentViewer_narrower_edit_light", lease, dark = false, width = 600) { viewer ->
            runOnIdle { viewer.startEditing() }
            // The thumbnail of the second page drawn too: a stable image
            waitUntil(timeoutMillis = TIMEOUT) {
                onAllNodesWithContentDescription("Page 2").fetchSemanticsNodes().isNotEmpty()
            }
        }

    /** A document without pages (P7): the zone of the drop and "Import…". */
    @Test
    fun emptyLight() {
        val empty = runBlocking {
            data.database
                .createNote(
                    Note(
                        type = NoteType.DOCUMENT,
                        title = "Garantie du lave-linge",
                        timestamp = data.now,
                        modifiedTimestamp = data.now,
                    )
                )
                .id
        }
        capture("DocumentViewer_empty_light", empty, dark = false, pages = 0)
    }

    /** A hidden document, opened among the hidden notes (P7). */
    @Test
    fun hiddenDark() {
        val lock = NotesLock(FakeAuthenticator(), LockSettingsStore.inMemory())
        capture("DocumentViewer_hidden_dark", health, dark = true, lock = lock, hidden = true)
    }

    private companion object {
        /** A window as wide as a screen of 21:9 in full screen, at the scale of the user. */
        const val WIDE = 2200
    }

    private fun capture(
        name: String,
        id: String,
        dark: Boolean,
        width: Int = WINDOW_WIDTH,
        pages: Int = 1,
        lock: NotesLock = NotesLock.unavailable(),
        hidden: Boolean = false,
        then: ComposeUiTest.(DocumentViewerState) -> Unit = {},
    ) =
        runDesktopComposeUiTest(width, WINDOW_HEIGHT) {
            val exports =
                DocumentExports(data.storage, PrivateTemp(File(data.storage.dataDir, "temp")))
            val reworks = DocumentReworks(data.storage)
            val model: MainModel =
                showMainWindow(
                    data,
                    darkTheme = dark,
                    lock = lock,
                    documentExports = exports,
                    documentReworks = reworks,
                    setUp = {
                        it.showType(NoteType.DOCUMENT)
                        if (hidden)
                            it.settings.set(AppSettings.HiddenOverviewTab, NoteType.DOCUMENT)
                    },
                )
            if (hidden) {
                runOnIdle { model.openHiddenNotes() }
                waitUntil(timeoutMillis = TIMEOUT) { model.screen.value == Screen.HiddenNotes() }
            }
            runOnIdle { runBlocking { model.openNote(id) } }
            waitUntil(timeoutMillis = TIMEOUT) { model.editors.active.value?.noteId == id }
            val viewer = model.editors.active.value!!.viewer!!
            if (pages > 0) {
                waitUntil(timeoutMillis = TIMEOUT) {
                    onAllNodesWithContentDescription("Page 1").fetchSemanticsNodes().isNotEmpty()
                }
            }
            then(viewer)
            waitForIdle()
            if (viewer.shownMode == ViewerMode.EDIT && viewer.rework == null) {
                val page = viewer.selectedPage!!.number
                waitUntil(timeoutMillis = TIMEOUT) {
                    onAllNodesWithContentDescription("Page $page").fetchSemanticsNodes().size >= 2
                }
            }
            // Every page on screen drawn (not only the first one): stable images
            waitForIdle()
            waitUntil(timeoutMillis = TIMEOUT) {
                viewer.pages.all { page ->
                    onAllNodesWithTag(DOCUMENT_PAGE_TAG + page.number)
                        .fetchSemanticsNodes()
                        .isEmpty() ||
                        onAllNodesWithContentDescription("Page ${page.number}")
                            .fetchSemanticsNodes()
                            .isNotEmpty()
                }
            }
            waitForIdle()
            onNodeWithTag(APP_ROOT_TAG).captureRoboImage("$name.png")
        }
}

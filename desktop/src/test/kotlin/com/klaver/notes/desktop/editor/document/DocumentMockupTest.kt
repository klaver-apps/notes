package com.klaver.notes.desktop.editor.document

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.test.withKeyDown
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import com.klaver.notes.desktop.ardoise.ArdoiseDimens
import com.klaver.notes.desktop.ardoise.DefaultArdoiseAccent
import com.klaver.notes.desktop.ardoise.ardoiseColors
import com.klaver.notes.desktop.attachments.PrivateTemp
import com.klaver.notes.desktop.editor.EDITOR_ADD_LABEL_TAG
import com.klaver.notes.desktop.editor.EDITOR_BODY_TAG
import com.klaver.notes.desktop.main.MainModel
import com.klaver.notes.desktop.main.MainTestData
import com.klaver.notes.desktop.main.TIMEOUT
import com.klaver.notes.desktop.main.WINDOW_HEIGHT
import com.klaver.notes.desktop.main.WINDOW_WIDTH
import com.klaver.notes.desktop.main.showMainWindow
import com.klaver.notes.desktop.scan.DocumentExports
import com.klaver.notes.desktop.scan.DocumentReworks
import com.klaver.notes.shared.model.Note
import com.klaver.notes.shared.model.NoteType
import java.io.File
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * The tab of a document against the design (`design/maquette.html`, P2, P3, P5, P7), off screen:
 * the gaps of the PC found by 21d (`21d-ecarts-pc.md`, MP3 to MP15), each one with the value of the
 * design it asks for. In French, as the images.
 */
@OptIn(ExperimentalTestApi::class)
class DocumentMockupTest {
    private lateinit var defaultLocale: Locale
    private lateinit var data: MainTestData

    private val lease = MainTestData.id("Bail de l'appartement")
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

    /** [id] opened in its tab, its pages drawn, then [then]. */
    private fun open(
        id: String,
        dark: Boolean = false,
        pages: Boolean = true,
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
            runOnIdle { runBlocking { model.openNote(id) } }
            waitUntil(timeoutMillis = TIMEOUT) { model.editors.active.value?.noteId == id }
            if (pages) {
                waitUntil(timeoutMillis = TIMEOUT) {
                    onAllNodesWithContentDescription("Page 1").fetchSemanticsNodes().isNotEmpty()
                }
            }
            waitForIdle()
            then(model.editors.active.value!!.viewer!!)
        }

    private fun ComposeUiTest.edit(viewer: DocumentViewerState) {
        runOnIdle { viewer.startEditing() }
        waitUntil(timeoutMillis = TIMEOUT) {
            onAllNodesWithContentDescription("Page 1").fetchSemanticsNodes().isNotEmpty()
        }
        waitForIdle()
    }

    // --- MP3: the dialog "Export as PDF" (P5 B) ---

    @Test
    fun theExportDialogHasTheButtonsAndTheFieldOfTheDesign() {
        for (dark in listOf(false, true)) {
            open(lease, dark) {
                onNodeWithTag(DOCUMENT_VIEWER_TAG).performKeyInput {
                    withKeyDown(Key.CtrlLeft) { withKeyDown(Key.ShiftLeft) { pressKey(Key.E) } }
                }
                waitUntil(timeoutMillis = TIMEOUT) {
                    onAllNodesWithTag(EXPORT_DIALOG_TAG).fetchSemanticsNodes().isNotEmpty()
                }
                waitForIdle()
                // "Export…" filled in the accent, "Cancel" and "Open with the default app" in ink
                val export = inDialog("Exporter…")
                assertTrue("« Exporter… » not filled (dark = $dark)", coloured(export) > 0.5f)
                assertTrue("« Annuler » in a colour", saturation(inDialog("Annuler")) < 0.12f)
                val open = inDialog("Ouvrir avec l’app par défaut")
                assertTrue("« Ouvrir avec… » in a colour", saturation(open) < 0.12f)
                // … with its icon `open_in_new` before its words
                val button = open.getBoundsInRoot()
                val words = textBounds("Ouvrir avec l’app par défaut")
                assertTrue(
                    "no icon before « Ouvrir avec… »: $words in $button",
                    words.left - button.left >= ArdoiseDimens.iconXs + 8.dp,
                )
                // The name of the file in a field with its label, 520 wide in all
                onNode(
                        SemanticsMatcher.keyIsDefined(SemanticsProperties.EditableText) and
                            hasText("Bail de l'appartement.pdf")
                    )
                    .assertIsDisplayed()
                onNodeWithText("Nom du fichier").assertIsDisplayed()
                val dialog = onNodeWithTag(EXPORT_DIALOG_TAG).getBoundsInRoot()
                assertNear("width of the dialog", 520.dp, dialog.right - dialog.left)
            }
        }
    }

    private fun ComposeUiTest.inDialog(text: String) =
        onNode(hasText(text) and hasClickAction() and hasAnyAncestor(hasTestTag(EXPORT_DIALOG_TAG)))

    private fun ComposeUiTest.textBounds(text: String): DpRect =
        onNode(
                hasText(text) and
                    SemanticsMatcher.keyNotDefined(SemanticsActions.OnClick) and
                    hasAnyAncestor(hasTestTag(EXPORT_DIALOG_TAG)),
                useUnmergedTree = true,
            )
            .getBoundsInRoot()

    // --- MP5: "PDF" red with white words in both themes (strip of the edition mode) ---

    @Test
    fun thePdfTagOfTheStripIsRedInTheDarkTheme() =
        open(insurance, dark = true) { viewer ->
            edit(viewer)
            val tag = onAllNodesWithTag(DOCUMENT_PDF_TAG_TAG, useUnmergedTree = true)[0]
            assertRedWithWhite(tag)
        }

    // --- MP7, then P14 of 21c: no number drawn on the pages ---

    /**
     * P14 of 21c (asked by the user: "don't put the number of the page on the page, it is already
     * shown"): the pages of the reader and the page in big of the edition mode have no number drawn
     * on them; "Page X of N" next to the zoom says it.
     */
    @Test
    fun noNumberIsDrawnOnThePages() =
        open(insurance) { viewer ->
            assertNoNumberOnThePages(viewer)
            edit(viewer)
            assertNoNumberOnThePages(viewer)
        }

    private fun ComposeUiTest.assertNoNumberOnThePages(viewer: DocumentViewerState) {
        for (page in viewer.pages) {
            val shown = onAllNodesWithTag(DOCUMENT_PAGE_TAG + page.number).fetchSemanticsNodes()
            if (shown.isEmpty()) continue
            val numbers =
                onAllNodes(
                        hasText(page.number.toString()) and
                            hasAnyAncestor(hasTestTag(DOCUMENT_PAGE_TAG + page.number)),
                        useUnmergedTree = true,
                    )
                    .fetchSemanticsNodes()
            assertTrue(
                "page ${page.number} (${viewer.shownMode}) shows its number",
                numbers.isEmpty(),
            )
        }
    }

    // --- MP8: "Recognized text of the pages" at the foot of the panel ---

    @Test
    fun theRecognizedTextIsAtTheFootOfThePanel() =
        open(lease) {
            val viewer = onNodeWithTag(DOCUMENT_VIEWER_TAG).getBoundsInRoot()
            val row = onNodeWithTag(DOCUMENT_RECOGNIZED_TAG).getBoundsInRoot()
            assertTrue("$row not at the foot of $viewer", row.bottom >= viewer.bottom - 30.dp)
        }

    // --- MP9: "N pages · modified …" right after the labels ---

    @Test
    fun theDatesFollowTheLabelsInTheEditionMode() =
        open(lease) { viewer ->
            edit(viewer)
            val dates =
                onNode(
                    hasText("2 pages ·", substring = true) and
                        hasAnyAncestor(hasTestTag(DOCUMENT_VIEWER_TAG)),
                    useUnmergedTree = true,
                )
            val text = dates.fetchSemanticsNode().config[SemanticsProperties.Text].joinToString()
            assertTrue("« $text »: « modifié » after the bullet", "· modifié" in text)
            val add = onNodeWithTag(EDITOR_ADD_LABEL_TAG).getBoundsInRoot()
            val bounds = dates.getBoundsInRoot()
            assertTrue(
                "$bounds far from the labels $add",
                bounds.left >= add.right && bounds.left - add.right <= 24.dp,
            )
        }

    // --- MP10: the zone of text of the edition mode ---

    @Test
    fun theZoneOfTextIsLowFoldsAndItsTabIsUnderlinedStraight() =
        open(lease) { viewer ->
            edit(viewer)
            val window = onNodeWithTag(DOCUMENT_VIEWER_TAG).getBoundsInRoot()
            val tab = onNodeWithTag(DOCUMENT_TEXT_TAB_TAG + DocumentTextTab.DOCUMENT.name)
            val tabTop = tab.getBoundsInRoot().top
            assertTrue("zone too high: ${window.bottom - tabTop}", window.bottom - tabTop <= 96.dp)
            // The underline of the tab chosen, straight to its ends
            val pixels = tab.captureToImage().toPixelMap()
            val corner = pixels[0, pixels.height - 1]
            assertTrue("underline cut at its end: $corner", saturationOf(corner) > 0.3f)
            // The chevron folds the zone, the page gets the room
            val stage = onNodeWithTag(DOCUMENT_STAGE_TAG).getBoundsInRoot()
            onNode(hasContentDescription("Masquer le texte")).performClick()
            waitForIdle()
            onNode(hasTestTag(EDITOR_BODY_TAG) and hasAnyAncestor(hasTestTag(DOCUMENT_VIEWER_TAG)))
                .assertDoesNotExist()
            val taller = onNodeWithTag(DOCUMENT_STAGE_TAG).getBoundsInRoot()
            assertTrue("$taller not taller than $stage", taller.bottom > stage.bottom + 30.dp)
            onNode(hasContentDescription("Afficher le texte")).performClick()
            waitForIdle()
            onNode(hasTestTag(EDITOR_BODY_TAG) and hasAnyAncestor(hasTestTag(DOCUMENT_VIEWER_TAG)))
                .assertIsDisplayed()
        }

    // --- MP11: a document without pages ---

    @Test
    fun anEmptyDocumentHasNoPanelAndItsZoneInTheMiddleOfTheTab() {
        val empty = runBlocking {
            data.database
                .createNote(
                    Note(
                        type = NoteType.DOCUMENT,
                        title = "",
                        timestamp = data.now,
                        modifiedTimestamp = data.now,
                    )
                )
                .id
        }
        open(empty, pages = false) {
            onNodeWithTag(DOCUMENT_PANEL_TAG).assertDoesNotExist()
            val window = onNodeWithTag(DOCUMENT_VIEWER_TAG).getBoundsInRoot()
            val zone = onNodeWithTag(DOCUMENT_EMPTY_TAG).getBoundsInRoot()
            assertNear("zone centred in the tab", window.centerX, zone.centerX)
            onNode(
                    hasText("0 page", substring = true) and
                        hasAnyAncestor(hasTestTag(DOCUMENT_VIEWER_TAG)),
                    useUnmergedTree = true,
                )
                .assertIsDisplayed()
            onNodeWithTag(EDITOR_ADD_LABEL_TAG).assertIsDisplayed()
        }
    }

    // --- MP12: the zoom, 32 high (buttons of 28) ---

    @Test
    fun theZoomIsAsLowAsTheDesign() =
        open(lease) {
            val plus = onNodeWithTag(DOCUMENT_ZOOM_IN_TAG).getBoundsInRoot()
            assertNear("height of « + »", 28.dp, plus.bottom - plus.top)
        }

    // --- MP13: the panel of "Rework the page" ---

    @Test
    fun theReworkPanelHasCapitalsSmallButtonsSideBySideAndItsStage() =
        open(lease) { viewer ->
            edit(viewer)
            runOnIdle { viewer.startRework(viewer.selectedPage!!) }
            waitUntil(timeoutMillis = TIMEOUT) { viewer.rework?.photo != null }
            waitForIdle()
            for (caption in listOf("CADRE", "ROTATION", "COULEUR", "RÉSULTAT")) {
                onNodeWithText(caption).assertIsDisplayed()
            }
            val detect = onNodeWithTag(REWORK_DETECT_TAG).getBoundsInRoot()
            val whole = onNodeWithTag(REWORK_WHOLE_TAG).getBoundsInRoot()
            assertNear("« Image entière » beside « Détecter »", detect.top, whole.top)
            assertNear(
                "height of « Détecter »",
                ArdoiseDimens.controlSm,
                detect.bottom - detect.top,
            )
            val left = onNodeWithTag(REWORK_LEFT_TAG).getBoundsInRoot()
            assertNear("height of « Gauche »", ArdoiseDimens.controlSm, left.bottom - left.top)
            val stage = onNodeWithTag(REWORK_STAGE_TAG).captureToImage().toPixelMap()
            val expected = ardoiseColors(true, false, DefaultArdoiseAccent).surface
            assertTrue("stage ${stage[1, 1]}", close(stage[1, 1], expected))
        }

    // --- MP23 (21c P3): "Cancel" and "Apply" of the bar of the rework, small as "Done" ---

    @Test
    fun theButtonsOfTheReworkBarAreSmall() =
        open(lease) { viewer ->
            edit(viewer)
            runOnIdle { viewer.startRework(viewer.selectedPage!!) }
            waitUntil(timeoutMillis = TIMEOUT) { viewer.rework?.photo != null }
            waitForIdle()
            for ((name, tag) in
                listOf("Annuler" to REWORK_CANCEL_TAG, "Appliquer" to REWORK_APPLY_TAG)) {
                val button = onNodeWithTag(tag).getBoundsInRoot()
                assertNear(
                    "height of « $name »",
                    ArdoiseDimens.controlSm,
                    button.bottom - button.top,
                )
            }
        }

    // --- MP14: pages with square corners, thumbnails of 76, captions of the groups ---

    @Test
    fun thePagesHaveSquareCorners() =
        open(lease, dark = true) {
            // Rounded, the corner would show the reader behind the page
            val page = onNodeWithTag(DOCUMENT_PAGE_TAG + 1).captureToImage().toPixelMap()
            val reader = ardoiseColors(true, false, DefaultArdoiseAccent).surfaceHigh
            assertTrue("corner ${page[0, 0]} rounded", !close(page[0, 0], reader))
        }

    @Test
    fun theThumbnailsAre76WideUnderCapitalCaptions() =
        open(insurance) { viewer ->
            edit(viewer)
            val thumb = onNodeWithTag(DOCUMENT_THUMB_PAGE_TAG + 1, useUnmergedTree = true)
            val bounds = thumb.getBoundsInRoot()
            assertNear("width of a thumbnail", 76.dp, bounds.right - bounds.left)
            onNodeWithText("SCANNÉES").assertExists()
        }

    // --- MP15: the line of a document that holds a PDF ---

    @Test
    fun theLineOfADocumentWithAPdfNamesItAndCountsTheScannedPages() =
        open(insurance) { viewer ->
            edit(viewer)
            onNode(
                    hasText("4 pages · contrat-assurance.pdf (3 pages) et 1 page scannée") and
                        hasAnyAncestor(hasTestTag(DOCUMENT_VIEWER_TAG)),
                    useUnmergedTree = true,
                )
                .assertIsDisplayed()
        }

    // --- Helpers ---

    private fun assertNear(what: String, expected: Dp, actual: Dp) =
        assertTrue("$what: $actual instead of $expected", abs((expected - actual).value) <= 1.5f)

    private val DpRect.centerX: Dp
        get() = (left + right) / 2

    private fun saturationOf(color: Color): Float =
        max(color.red, max(color.green, color.blue)) - min(color.red, min(color.green, color.blue))

    /** The most coloured pixel of [node] (0: grey; the accent is far from it). */
    private fun saturation(node: SemanticsNodeInteraction): Float {
        val pixels = node.captureToImage().toPixelMap()
        var most = 0f
        for (y in 0 until pixels.height) for (x in 0 until pixels.width) {
            most = max(most, saturationOf(pixels[x, y]))
        }
        return most
    }

    /** The share of the pixels of [node] in a strong colour (a button filled with the accent). */
    private fun coloured(node: SemanticsNodeInteraction): Float {
        val pixels = node.captureToImage().toPixelMap()
        var count = 0
        for (y in 0 until pixels.height) for (x in 0 until pixels.width) {
            if (saturationOf(pixels[x, y]) > 0.3f) count++
        }
        return count.toFloat() / (pixels.width * pixels.height)
    }

    private fun close(a: Color, b: Color) =
        abs(a.red - b.red) < 0.02f && abs(a.green - b.green) < 0.02f && abs(a.blue - b.blue) < 0.02f
}

package com.klaver.notes.desktop.main

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import com.klaver.notes.desktop.attachments.PickKind
import com.klaver.notes.desktop.editor.FakeFilePicker
import com.klaver.notes.desktop.editor.pngFile
import com.klaver.notes.desktop.scan.DocumentImporter
import com.klaver.notes.shared.model.NoteType
import java.io.File
import java.nio.file.Files
import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * The documents in the window (sous-étape 17 of `archive/document-scanning`), rendered off screen:
 * the entry of the menu and its count, the column ("Documents", "Import…", its search), the card
 * (pages, "PDF", the text read in grey), "Import…" with a fake file dialog (never a real one).
 */
@OptIn(ExperimentalTestApi::class)
class DocumentsScreenTest {
    private lateinit var defaultLocale: Locale
    private lateinit var data: MainTestData
    private lateinit var files: File

    @Before
    fun setUp() {
        defaultLocale = Locale.getDefault()
        Locale.setDefault(Locale.FRANCE)
        data = MainTestData()
        files = Files.createTempDirectory("notes-documents-screen").toFile()
    }

    @After
    fun tearDown() {
        Locale.setDefault(defaultLocale)
        data.close()
        files.deleteRecursively()
    }

    private val lease = MainTestData.id("Bail de l'appartement")
    private val insurance = MainTestData.id("Contrat d'assurance")

    @Test
    fun theMenuLeadsToTheDocumentsWithTheirCountTheirButtonAndTheirCards() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val model = showMainWindow(data, documentImporter = DocumentImporter(data.storage))
            // Its count, after Lists
            onNodeWithTag(NavigationTags.DOCUMENTS).assertIsDisplayed()
            awaitText("2")
            onNodeWithTag(NavigationTags.DOCUMENTS).performClick()
            awaitCard(lease)
            awaitCard(insurance)
            assertEquals(NoteType.DOCUMENT, model.overviewType.value)
            onNodeWithTag(IMPORT_DOCUMENTS_TAG).assertIsDisplayed()
            awaitText("Rechercher dans vos documents")
            // The card: pages and "PDF" on the first page, the text read from the pages in grey
            onNodeWithContentDescription("4 pages").assertIsDisplayed()
            onNodeWithContentDescription("Contient un PDF").assertIsDisplayed()
            waitUntil(timeoutMillis = TIMEOUT) {
                onAllNodesWithTag(RECOGNIZED_TEXT_TAG, useUnmergedTree = true)
                    .fetchSemanticsNodes()
                    .isNotEmpty()
            }
            awaitText("Contrat de location", substring = true)
            // Ctrl+3 from elsewhere leads there too
            onNodeWithTag(NavigationTags.NOTES).performClick()
            waitUntil(timeoutMillis = TIMEOUT) { model.overviewType.value == NoteType.NOTE }
        }

    @Test
    fun importOpensTheFileDialogOfImagesAndPdfsThenTheNewDocument() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val picker = FakeFilePicker()
            picker.open += listOf(pngFile(files, "releve.png", 120, 170))
            val model =
                showMainWindow(
                    data,
                    filePicker = picker,
                    documentImporter = DocumentImporter(data.storage),
                    setUp = { it.showType(NoteType.DOCUMENT) },
                )
            awaitCard(lease)
            onNodeWithTag(IMPORT_DOCUMENTS_TAG).performClick()
            waitUntil(timeoutMillis = TIMEOUT) { model.editors.active.value?.noteId != null }
            assertEquals(PickKind.DOCUMENTS, picker.asked.single().second)
            assertEquals("Importer des images et des PDF", picker.asked.single().first)
            val id = model.editors.active.value!!.noteId!!
            awaitCard(id)
            assertEquals("releve", model.editors.active.value!!.note.title)
        }

    @Test
    fun aDialogClosedWithoutFilesImportsNothing() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val picker = FakeFilePicker()
            val model =
                showMainWindow(
                    data,
                    filePicker = picker,
                    documentImporter = DocumentImporter(data.storage),
                    setUp = { it.showType(NoteType.DOCUMENT) },
                )
            awaitCard(lease)
            onNodeWithTag(IMPORT_DOCUMENTS_TAG).performClick()
            waitUntil(timeoutMillis = TIMEOUT) { picker.asked.isNotEmpty() }
            waitForIdle()
            assertEquals(null, model.editors.active.value)
            assertEquals(2, model.notes.value!!.size)
        }

    /** The texts the card of the document [id] shows. */
    private fun ComposeUiTest.cardTexts(id: String): List<String> =
        onAllNodes(
                hasAnyAncestor(hasTestTag(NOTE_CARD_TAG + id)) and hasText("", substring = true),
                useUnmergedTree = true,
            )
            .fetchSemanticsNodes()
            .flatMap { node -> node.config.getOrNull(SemanticsProperties.Text).orEmpty() }
            .map { it.text }

    /**
     * The cards of documents of garbage (handwriting, a photo): a title and nothing more; without
     * title, the name of its PDF, else when it was scanned ("Scanné le 3 nov.", with its year when
     * it is not this one) or imported, in grey; the readable lines of a page that has some. Never a
     * line of garbage.
     */
    @Test
    fun theCardsOfDocumentsOfGarbageShowTheirTitleTheirNameOrWhenTheyWereScanned() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val ids = GarbageDocuments.fill(data.storage)
            showMainWindow(data, setUp = { it.showType(NoteType.DOCUMENT) })
            awaitText("Scanné le 3 nov.")
            awaitText("Importé le 28 nov. 2025")
            awaitText("releve-compteur.pdf")
            awaitText(GarbageDocuments.INVOICE_READABLE)
            assertEquals(
                listOf("Cours de physique"),
                cardTexts(ids.titled).filter { it.length > 2 },
            )
            val shown =
                onAllNodes(hasText("", substring = true))
                    .fetchSemanticsNodes()
                    .flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty() }
                    .map { it.text }
            assertTrue(shown.toString(), shown.none { "ﬁ||" in it || "| | |" in it })
            onAllNodesWithTag(RECOGNIZED_TEXT_TAG, useUnmergedTree = true)
                .fetchSemanticsNodes()
                .let { assertTrue(it.size >= 4) }
        }

    /** A word of a line of garbage finds its document: its card shows that line around the word. */
    @Test
    fun aWordOfALineOfGarbageIsFoundAndShownAroundIt() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val ids = GarbageDocuments.fill(data.storage)
            showMainWindow(
                data,
                setUp = {
                    it.showType(NoteType.NOTE)
                    it.setKeyword("Lidox")
                },
            )
            awaitCard(ids.titled)
            waitUntil(timeoutMillis = TIMEOUT) { cardTexts(ids.titled).any { "Lidox" in it } }
        }
}

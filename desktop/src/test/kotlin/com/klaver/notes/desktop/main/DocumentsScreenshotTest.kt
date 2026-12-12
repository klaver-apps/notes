package com.klaver.notes.desktop.main

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import com.klaver.notes.desktop.APP_ROOT_TAG
import com.klaver.notes.desktop.lock.FakeAuthenticator
import com.klaver.notes.desktop.lock.LockSettingsStore
import com.klaver.notes.desktop.lock.NotesLock
import com.klaver.notes.desktop.scan.DocumentImporter
import com.klaver.notes.desktop.settings.AppSettings
import com.klaver.notes.shared.model.NoteType
import io.github.takahirom.roborazzi.captureRoboImage
import java.util.Locale
import java.util.TimeZone
import org.junit.After
import org.junit.Before
import org.junit.Test

/**
 * Images of the documents in the main window (sous-étape 17 of `archive/document-scanning`, design
 * P1, P4 A, P7), on the sample notes, in French, light and dark (desktop/src/screenshots/
 * Documents_*): the grid (carte A: top of the first page, pages, "PDF", the text read in grey), the
 * rows of the list (lines C), the zones of a drop, the hidden documents, the search by the text of
 * a page.
 */
@OptIn(ExperimentalTestApi::class)
class DocumentsScreenshotTest {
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
    private val meeting = MainTestData.id("Réunion d'équipe")

    @Test fun gridLight() = capture("Documents_grid_light", dark = false)

    @Test fun gridDark() = capture("Documents_grid_dark", dark = true)

    @Test
    fun listLight() =
        capture("Documents_list_light", dark = false) {
            it.showType(NoteType.DOCUMENT)
            it.setView(NotesView.LIST)
        }

    @Test
    fun listDark() =
        capture("Documents_list_dark", dark = true) {
            it.showType(NoteType.DOCUMENT)
            it.setView(NotesView.LIST)
        }

    /** Files dragged over the window, a document open: two zones, the one under the pointer lit. */
    @Test
    fun dropLight() =
        capture(
            "Documents_drop_light",
            dark = false,
            afterLoad = { model ->
                model.startDrag(model.dropZones(), 3)
                model.hoverDrop(DropZone.NEW_DOCUMENT, true)
            },
            openFirst = true,
        )

    @Test
    fun dropDark() =
        capture(
            "Documents_drop_dark",
            dark = true,
            afterLoad = { model ->
                model.startDrag(model.dropZones(), 2)
                model.hoverDrop(DropZone.OPEN_DOCUMENT, true)
            },
            openFirst = true,
        )

    /**
     * 17.1 of 21e: files dragged over the screen Notes, a note open: the zone "New document" on the
     * column (the note keeps its own drop, its attachments).
     */
    @Test fun dropNotesLight() = dropOnTheNotes("Documents_drop_notes_light", dark = false)

    @Test fun dropNotesDark() = dropOnTheNotes("Documents_drop_notes_dark", dark = true)

    private fun dropOnTheNotes(name: String, dark: Boolean) =
        capture(
            name,
            dark,
            cards = listOf(meeting),
            recognized = 0,
            setUp = { it.showType(NoteType.NOTE) },
            then = { model ->
                runOnIdle { model.openNote(model.notes.value!!.first { it.id == meeting }) }
                waitUntil(timeoutMillis = TIMEOUT) { model.editors.active.value?.noteId == meeting }
                runOnIdle {
                    model.startDrag(model.dropZones(), 2)
                    model.hoverDrop(DropZone.NEW_DOCUMENT, true)
                }
            },
        )

    /** The search among the notes finds a document by the text of a page, shown around the word. */
    @Test
    fun searchLight() =
        capture(
            "Documents_search_light",
            dark = false,
            cards = listOf(lease),
            recognized = 1,
            setUp = {
                it.showType(NoteType.NOTE)
                it.setKeyword("garantie")
            },
        )

    /**
     * Documents of garbage (handwriting, a photo) among the sample ones: a title and nothing more;
     * without title, the name of the PDF or when it was scanned or imported, in grey; the readable
     * lines of an invoice, its line of garbage left out.
     */
    @Test fun garbageLight() = captureGarbage("Documents_garbage_light", dark = false)

    @Test fun garbageDark() = captureGarbage("Documents_garbage_dark", dark = true)

    @Test
    fun garbageListLight() =
        captureGarbage("Documents_garbage_list_light", dark = false, view = NotesView.LIST)

    private fun captureGarbage(name: String, dark: Boolean, view: NotesView = NotesView.GRID) {
        val ids = GarbageDocuments.fill(data.storage)
        // The rows of the list are not all in the window: the first ones
        val list = view == NotesView.LIST
        capture(
            name,
            dark,
            cards =
                if (list) listOf(ids.titled, ids.scanned, ids.named)
                else listOf(ids.titled, ids.scanned, ids.named, ids.unnamed, ids.invoice),
            // Without title, and the lease
            recognized = if (list) 2 else 5,
            setUp = {
                it.showType(NoteType.DOCUMENT)
                it.setView(view)
            },
        )
    }

    /** The documents of the hidden notes (P7: listed only there, with the same card). */
    @Test fun hiddenLight() = captureHidden("Documents_hidden_light", dark = false)

    @Test fun hiddenDark() = captureHidden("Documents_hidden_dark", dark = true)

    private fun captureHidden(name: String, dark: Boolean) {
        val auth = FakeAuthenticator()
        val lock = NotesLock(auth, LockSettingsStore.inMemory())
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val model =
                showMainWindow(
                    data,
                    darkTheme = dark,
                    lock = lock,
                    setUp = { it.settings.set(AppSettings.HiddenOverviewTab, NoteType.DOCUMENT) },
                )
            runOnIdle { model.openHiddenNotes() }
            waitUntil(timeoutMillis = TIMEOUT) { model.screen.value == Screen.HiddenNotes() }
            awaitCard(health)
            // Its first page, never kept: read now
            waitUntil(timeoutMillis = TIMEOUT) {
                onAllNodesWithTag(CARD_IMAGE_TAG, useUnmergedTree = true)
                    .fetchSemanticsNodes()
                    .isNotEmpty()
            }
            waitForIdle()
            onNodeWithTag(APP_ROOT_TAG).captureRoboImage("$name.png")
        }
    }

    private fun capture(
        name: String,
        dark: Boolean,
        cards: List<String> = listOf(lease, insurance),
        /** Cards whose text is the one read from the pages, shown once read. */
        recognized: Int = 1,
        openFirst: Boolean = false,
        afterLoad: (MainModel) -> Unit = {},
        then: ComposeUiTest.(MainModel) -> Unit = {},
        setUp: (MainModel) -> Unit = { it.showType(NoteType.DOCUMENT) },
    ) =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val model =
                showMainWindow(
                    data,
                    darkTheme = dark,
                    documentImporter = DocumentImporter(data.storage),
                    setUp = setUp,
                )
            cards.forEach { awaitCard(it) }
            if (openFirst) {
                runOnIdle { model.openNote(model.notes.value!!.first { it.id == lease }) }
                waitUntil(timeoutMillis = TIMEOUT) { model.editors.active.value?.noteId == lease }
            }
            waitUntil(timeoutMillis = TIMEOUT) {
                onAllNodesWithTag(RECOGNIZED_TEXT_TAG, useUnmergedTree = true)
                    .fetchSemanticsNodes()
                    .size >= recognized
            }
            runOnIdle { afterLoad(model) }
            then(model)
            waitForIdle()
            onNodeWithTag(APP_ROOT_TAG).captureRoboImage("$name.png")
        }
}

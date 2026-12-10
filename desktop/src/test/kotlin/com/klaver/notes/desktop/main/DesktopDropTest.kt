package com.klaver.notes.desktop.main

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SkikoComposeUiTest
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import com.klaver.notes.desktop.ardoise.ArdoiseDimens
import com.klaver.notes.desktop.editor.EDITOR_FILE_TAG
import com.klaver.notes.desktop.editor.EDITOR_TITLE_TAG
import com.klaver.notes.desktop.editor.awaitTag
import com.klaver.notes.desktop.editor.pngFile
import com.klaver.notes.desktop.editor.showEditorWindow
import com.klaver.notes.desktop.scan.DocumentImporter
import com.klaver.notes.shared.model.NoteType
import java.awt.dnd.DnDConstants
import java.io.File
import java.nio.file.Files
import java.util.Locale
import kotlin.math.abs
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Files dragged from the file manager over the window (P6 of 21c, `archive/document-scanning`):
 * real AWT events, with the actions and the data Dolphin offers on Plasma Wayland (through KWin and
 * XWayland) and in an X11 session, given to the drop target of Compose ([DesktopDrag]). The zones
 * of the documents (`DocumentDropZones`) and a note (its attachments) accept the files while they
 * are over them, a drop is a copy, and its files are added; the badge "N files" follows the pointer
 * at the scale of the desktop (1.15 here).
 */
@OptIn(ExperimentalTestApi::class)
class DesktopDropTest {
    private lateinit var defaultLocale: Locale
    private lateinit var data: MainTestData
    private lateinit var files: File

    @Before
    fun setUp() {
        defaultLocale = Locale.getDefault()
        Locale.setDefault(Locale.FRANCE)
        data = MainTestData()
        files = Files.createTempDirectory("notes-desktop-drop").toFile()
    }

    @After
    fun tearDown() {
        Locale.setDefault(defaultLocale)
        data.close()
        files.deleteRecursively()
    }

    private val lease = MainTestData.id("Bail de l'appartement")

    @Test
    fun filesFromDolphinOnWaylandAreTakenByTheTabOfADocument() =
        dropOnTheTabOfADocument(DragSource.DOLPHIN_WAYLAND)

    @Test
    fun filesFromDolphinOnX11AreTakenByTheTabOfADocumentAsACopy() =
        dropOnTheTabOfADocument(DragSource.DOLPHIN_X11)

    @Test
    fun filesFromDolphinOnWaylandMakeANewDocumentOnTheColumn() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val model = showDocuments()
            val drag =
                DesktopDrag(this, listOf(pngFile(files, "depose.png")), DragSource.DOLPHIN_WAYLAND)
            drag.enter(EDGE)
            val zone = zoneCenter(DropZone.NEW_DOCUMENT)
            hover(drag, zone)
            drag.drop(zone)
            assertEquals(true, drag.dropSucceeded)
            assertEquals(DnDConstants.ACTION_COPY, drag.dropAction)
            waitUntil(timeoutMillis = TIMEOUT) {
                model.editors.active.value?.note?.title == "depose"
            }
            assertEquals(null, model.drag.value)
        }

    @Test
    fun aFileFromDolphinJoinsTheNoteItIsDroppedOn() {
        for (source in DragSource.entries) {
            runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
                val meeting = MainTestData.id("Réunion d'équipe")
                val note = runBlocking { data.database.note(meeting)!! }
                showEditorWindow(data) { it.openNote(note) }
                awaitTag(EDITOR_TITLE_TAG)
                val name = "compte-rendu-${source.name.lowercase()}.txt"
                val file = File(files, name).apply { writeText("Compte rendu") }
                val drag = DesktopDrag(this, listOf(file), source)
                drag.enter(EDGE)
                val title = onNodeWithTag(EDITOR_TITLE_TAG).fetchSemanticsNode().boundsInRoot
                val over = Offset(title.center.x, title.bottom + OVER_THE_TEXT)
                hover(drag, over)
                drag.drop(over)
                assertEquals("$source", true, drag.dropSucceeded)
                assertEquals("$source", DnDConstants.ACTION_COPY, drag.dropAction)
                awaitTag(EDITOR_FILE_TAG + name)
            }
        }
    }

    /**
     * 17.1 of 21e: on the screen Notes, a note open, files dragged over the window show the zone
     * "New document" on the column; dropped on the note they are its attachments, as before, and
     * dropped on the column they make a new document.
     */
    @Test
    fun onTheNotesFilesFromDolphinJoinTheNoteOpenOrMakeANewDocumentOnTheColumn() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val meeting = MainTestData.id("Réunion d'équipe")
            val note = runBlocking { data.database.note(meeting)!! }
            val model =
                showEditorWindow(data, documentImporter = DocumentImporter(data.storage)) {
                    it.showType(NoteType.NOTE)
                    it.openNote(note)
                }
            awaitTag(EDITOR_TITLE_TAG)
            val tab = model.editors.active.value!!
            val images = note.note.images.size
            val onNote = DesktopDrag(this, listOf(pngFile(files, "schema.png")), DRAG_SOURCE)
            onNote.enter(EDGE)
            awaitTag(DROP_ZONE_TAG + DropZone.NEW_DOCUMENT)
            // No zone over the note: its own drop
            assertTrue(
                onAllNodesWithTag(DROP_ZONE_TAG + DropZone.OPEN_DOCUMENT)
                    .fetchSemanticsNodes()
                    .isEmpty()
            )
            val title = onNodeWithTag(EDITOR_TITLE_TAG).fetchSemanticsNode().boundsInRoot
            val over = Offset(title.center.x, title.bottom + OVER_THE_TEXT)
            hover(onNote, over)
            onNote.drop(over)
            assertEquals(true, onNote.dropSucceeded)
            waitUntil(timeoutMillis = TIMEOUT) { tab.note.images.size == images + 1 }
            waitUntil(timeoutMillis = TIMEOUT) { model.drag.value == null }

            val onColumn = DesktopDrag(this, listOf(pngFile(files, "facture.png")), DRAG_SOURCE)
            onColumn.enter(EDGE)
            val zone = zoneCenter(DropZone.NEW_DOCUMENT)
            hover(onColumn, zone)
            onColumn.drop(zone)
            assertEquals(true, onColumn.dropSucceeded)
            assertEquals(DnDConstants.ACTION_COPY, onColumn.dropAction)
            waitUntil(timeoutMillis = TIMEOUT) {
                model.editors.active.value?.note?.title == "facture"
            }
            assertEquals(NoteType.DOCUMENT, model.editors.active.value!!.note.type)
            // The note kept only its image
            assertEquals(images + 1, tab.note.images.size)
        }

    @Test
    fun theBadgeOfTheFilesFollowsThePointerAtTheScaleOfTheDesktop() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            showDocuments(uiScale = DESKTOP_SCALE)
            val drag =
                DesktopDrag(
                    this,
                    listOf(pngFile(files, "a.png"), pngFile(files, "b.png")),
                    DragSource.DOLPHIN_WAYLAND,
                )
            drag.enter(EDGE)
            val at = zoneCenter(DropZone.OPEN_DOCUMENT)
            drag.moveTo(at)
            awaitTag(DROP_BADGE_TAG)
            val badge = onNodeWithTag(DROP_BADGE_TAG).fetchSemanticsNode().boundsInRoot
            // Below and to the right of the pointer, by the gap of the badge (density of the
            // window: that of the desktop)
            val gap = ArdoiseDimens.space4.value * DESKTOP_SCALE
            assertTrue(
                "badge at ${badge.topLeft}, pointer at $at (gap $gap)",
                abs(badge.left - (at.x + gap)) <= 1f && abs(badge.top - (at.y + gap)) <= 1f,
            )
            drag.exit()
        }

    private fun dropOnTheTabOfADocument(source: DragSource) =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val model = showDocuments()
            val before = runBlocking { data.database.note(lease)!! }.note.pages.size
            val drag =
                DesktopDrag(
                    this,
                    listOf(pngFile(files, "page-paysage.png", 170, 120), pngFile(files, "b.png")),
                    source,
                )
            drag.enter(EDGE)
            // Both zones show as soon as the files are over the window
            awaitTag(DROP_ZONE_TAG + DropZone.NEW_DOCUMENT)
            val zone = zoneCenter(DropZone.OPEN_DOCUMENT)
            hover(drag, zone)
            assertEquals(DropZone.OPEN_DOCUMENT, model.drag.value?.over)
            drag.drop(zone)
            assertEquals(true, drag.dropSucceeded)
            // A copy: the file manager keeps its files, whatever it asked
            assertEquals(DnDConstants.ACTION_COPY, drag.dropAction)
            waitUntil(timeoutMillis = TIMEOUT) {
                runBlocking { data.database.note(lease)!! }.note.pages.size == before + 2
            }
            waitUntil(timeoutMillis = TIMEOUT) {
                onAllNodesWithTag(DROP_ZONE_TAG + DropZone.NEW_DOCUMENT)
                    .fetchSemanticsNodes()
                    .isEmpty()
            }
        }

    /**
     * Moves the files to [at], then a little further (the desktop sends a position at each move of
     * the pointer): the window must accept them each time, after the frame that showed them over it
     * too.
     */
    private fun ComposeUiTest.hover(drag: DesktopDrag, at: Offset) {
        drag.moveTo(at)
        assertTrue("refused when it came over ($at)", drag.answer != 0)
        drag.moveTo(at + Offset(STEP, STEP))
        assertTrue("refused once shown over it ($at)", drag.answer != 0)
        drag.moveTo(at)
        assertTrue("refused at the next move ($at)", drag.answer != 0)
    }

    private fun SkikoComposeUiTest.showDocuments(uiScale: Float = 1f): MainModel {
        val model =
            showMainWindow(
                data,
                documentImporter = DocumentImporter(data.storage),
                uiScale = uiScale,
                setUp = { it.showType(NoteType.DOCUMENT) },
            )
        awaitCard(lease)
        val note = runBlocking { data.database.note(lease)!! }
        runOnIdle { model.openNote(note) }
        waitUntil(timeoutMillis = TIMEOUT) { model.editors.active.value?.noteId == lease }
        waitForIdle()
        return model
    }

    private fun ComposeUiTest.zoneCenter(zone: DropZone): Offset {
        awaitTag(DROP_ZONE_TAG + zone)
        return onNodeWithTag(DROP_ZONE_TAG + zone).fetchSemanticsNode().boundsInRoot.center
    }

    private companion object {
        /** Where the files come in: the left edge of the window, over the menu. */
        val EDGE = Offset(2f, 300f)
        const val STEP = 12f
        const val OVER_THE_TEXT = 60f
        const val DESKTOP_SCALE = 1.15f
        val DRAG_SOURCE = DragSource.DOLPHIN_WAYLAND
    }
}

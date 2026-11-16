package com.klaver.notes.desktop.editor

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performMultiModalInput
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.test.withKeyDown
import androidx.compose.ui.text.TextRange
import com.klaver.notes.desktop.data.StoredNote
import com.klaver.notes.desktop.main.MainModel
import com.klaver.notes.desktop.main.MainTestData
import com.klaver.notes.desktop.main.NEW_NOTE_TAG
import com.klaver.notes.desktop.main.Screen
import com.klaver.notes.desktop.main.TIMEOUT
import com.klaver.notes.desktop.main.WINDOW_HEIGHT
import com.klaver.notes.desktop.main.WINDOW_WIDTH
import com.klaver.notes.desktop.main.awaitCard
import com.klaver.notes.desktop.main.awaitNoCard
import com.klaver.notes.desktop.main.awaitText
import com.klaver.notes.shared.model.Note
import com.klaver.notes.shared.model.NoteFolder
import com.klaver.notes.shared.model.NoteSpan
import java.util.Locale
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * The editor with the mouse and the keyboard, rendered off screen on the sample notes, in French:
 * formatting by the panel and the shortcuts, undo, links, paste, labels, actions of the menu, a
 * change of the database shown, the note that doesn't jump when clicked.
 */
@OptIn(ExperimentalTestApi::class)
class NoteEditorScreenTest {
    private lateinit var defaultLocale: Locale
    private lateinit var data: MainTestData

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

    private val meeting = MainTestData.id("Réunion d'équipe")
    private val readings = MainTestData.id("Lectures")

    private fun note(id: String): StoredNote? = runBlocking { data.database.note(id) }

    /** Opens the note [id] in the editor of the main window. */
    private fun ComposeUiTest.open(
        id: String,
        clipboard: FakeClipboard = FakeClipboard(),
        links: LinkOpener = FakeLinkOpener(),
    ): MainModel {
        val model =
            showEditorWindow(data, clipboard = clipboard, links = links) { it.openNote(note(id)!!) }
        awaitTag(EDITOR_TITLE_TAG)
        return model
    }

    /** Leaves the editor and waits for its last save. */
    private fun ComposeUiTest.leave(model: MainModel) {
        onNodeWithContentDescription("Retour").performClick()
        waitForIdle()
        assertTrue(model.writes.awaitAll(TIMEOUT))
    }

    private fun ComposeUiTest.ctrl(key: Key, shift: Boolean = false) =
        onNodeWithTag(EDITOR_BODY_TAG).performKeyInput {
            withKeyDown(Key.CtrlLeft) {
                if (shift) withKeyDown(Key.ShiftLeft) { pressKey(key) } else pressKey(key)
            }
        }

    @Test
    fun theShortcutsFormatTheSelectionAndUndoTakesItBack() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val id = runBlocking {
                data.database.createNote(Note(body = "un deux trois quatre")).id
            }
            val model = open(id)
            val body = onNodeWithTag(EDITOR_BODY_TAG)
            body.performTextInputSelection(TextRange(0, 2))
            ctrl(Key.B)
            body.performTextInputSelection(TextRange(3, 7))
            ctrl(Key.I)
            body.performTextInputSelection(TextRange(8, 13))
            ctrl(Key.X, shift = true)
            body.performTextInputSelection(TextRange(14, 20))
            ctrl(Key.E)
            waitForIdle()
            // Ctrl+Z takes back the last one, Ctrl+Shift+Z makes it again
            ctrl(Key.Z)
            ctrl(Key.Z, shift = true)
            ctrl(Key.Z)
            leave(model)
            assertEquals(
                listOf(
                    NoteSpan(0, 2, bold = true),
                    NoteSpan(3, 7, italic = true),
                    NoteSpan(8, 13, strikethrough = true),
                ),
                note(id)!!.note.spans,
            )
        }

    @Test
    fun thePanelFormatsTheSelectionAndMakesALink() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val id = runBlocking { data.database.createNote(Note(body = "Voir le site")).id }
            val model = open(id)
            onNodeWithContentDescription("Mise en forme").performClick()
            awaitTag(EDITOR_FORMAT_PANEL_TAG)
            // Without a selection, the styles are off and "Select word" is offered
            onNodeWithContentDescription("Gras").assertIsNotEnabled()
            onNodeWithTag(EDITOR_BODY_TAG).performTextInputSelection(TextRange(8))
            onNodeWithText("Sélectionner le mot").performClick()
            waitForIdle()
            onNodeWithContentDescription("Gras").assertIsEnabled().assertIsOff()
            onNodeWithContentDescription("Gras").performClick()
            onNodeWithContentDescription("Gras").assertIsOn()
            // "Link…": the selected text with an address
            onNodeWithText("Lien…").performClick()
            onNodeWithText("Éditer le lien").assertIsDisplayed()
            onNodeWithTag(LINK_URL_FIELD_TAG).performTextInput("https://example.org")
            onNodeWithText("Enregistrer").performClick()
            waitForIdle()
            leave(model)
            assertEquals(
                listOf(NoteSpan(8, 12, bold = true, link = true, linkData = "https://example.org")),
                note(id)!!.note.spans,
            )
        }

    @Test
    fun aLinkOpensFromItsBubbleOrByCtrlClick() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val links = FakeLinkOpener()
            val clipboard = FakeClipboard()
            open(meeting, clipboard = clipboard, links = links)
            val body = note(meeting)!!.note.body
            val start = body.indexOf("https://")
            onNodeWithTag(EDITOR_BODY_TAG).performTextInputSelection(TextRange(start + 4))
            awaitTag(EDITOR_LINK_BUBBLE_TAG)
            onNodeWithContentDescription("Ouvrir le lien").performClick()
            waitUntil(timeoutMillis = TIMEOUT) { links.opened.isNotEmpty() }
            assertEquals(listOf("https://example.org/budget"), links.opened)
            onNodeWithContentDescription("Copier").performClick()
            waitUntil(timeoutMillis = TIMEOUT) { clipboard.text != null }
            assertEquals("https://example.org/budget", clipboard.text)
            awaitText("Lien copié dans le presse-papier")
            // Ctrl+click on the link (third line of the text): opened at once
            links.opened.clear()
            onNodeWithTag(EDITOR_BODY_TAG).performMultiModalInput {
                key { keyDown(Key.CtrlLeft) }
                mouse { click(Offset(LINK_X, LINE_HEIGHT * 2.5f)) }
                key { keyUp(Key.CtrlLeft) }
            }
            waitUntil(timeoutMillis = TIMEOUT) { links.opened.isNotEmpty() }
            assertEquals("https://example.org/budget", links.opened.single())
        }

    @Test
    fun aLinkToANoteOpensTheNote() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val target = runBlocking { data.database.note(readings)!! }
            val id = runBlocking {
                data.database
                    .createNote(
                        Note(
                            body = "Voir Lectures",
                            spans =
                                listOf(
                                    NoteSpan(
                                        5,
                                        13,
                                        link = true,
                                        linkData = noteUrl(readings, target.note.type),
                                    )
                                ),
                        )
                    )
                    .id
            }
            val model = open(id)
            onNodeWithTag(EDITOR_BODY_TAG).performTextInputSelection(TextRange(8))
            awaitTag(EDITOR_LINK_BUBBLE_TAG)
            onNodeWithContentDescription("Ouvrir la note").performClick()
            // In a tab of its own, shown; the first note stays open
            waitUntil(timeoutMillis = TIMEOUT) { model.editors.active.value?.noteId == readings }
            assertEquals(listOf(id, readings), model.editors.tabs.value.map { it.noteId })
            // Back closes it: the first note again
            onNodeWithContentDescription("Retour").performClick()
            waitUntil(timeoutMillis = TIMEOUT) { model.editors.active.value?.noteId == id }
            assertEquals(listOf(id), model.editors.tabs.value.map { it.noteId })
        }

    @Test
    fun linkNoteMakesALinkToTheNoteChosen() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val id = runBlocking { data.database.createNote(Note(body = "Voir ")).id }
            val model = open(id)
            onNodeWithTag(EDITOR_BODY_TAG).performTextInputSelection(TextRange(5))
            onNodeWithContentDescription("Mise en forme").performClick()
            onNodeWithText("Lier une note").performClick()
            onNodeWithText("Sélectionnez une note").assertIsDisplayed()
            onNode(hasSetTextAction() and hasText("Rechercher")).performTextInput("Lectures")
            awaitTag(NOTE_PICKER_TAG + readings)
            onNodeWithTag(NOTE_PICKER_TAG + readings).performClick()
            waitForIdle()
            leave(model)
            val saved = note(id)!!.note
            assertEquals("Voir Lectures", saved.body)
            assertEquals(
                listOf(NoteSpan(5, 13, link = true, linkData = "note://$readings/NOTE")),
                saved.spans,
            )
        }

    @Test
    fun aPasteKeepsTheFormattingCopiedAndMakesLinksOfAddresses() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val clipboard = FakeClipboard()
            val id = runBlocking { data.database.createNote(Note(body = "Gras puis")).id }
            val model = open(id, clipboard = clipboard)
            val body = onNodeWithTag(EDITOR_BODY_TAG)
            body.performTextInputSelection(TextRange(0, 4))
            ctrl(Key.B)
            ctrl(Key.C)
            waitUntil(timeoutMillis = TIMEOUT) { clipboard.text == "Gras" }
            body.performTextInputSelection(TextRange(9))
            ctrl(Key.V)
            waitForIdle()
            // An address copied elsewhere
            clipboard.text = " https://example.org"
            ctrl(Key.V)
            waitForIdle()
            leave(model)
            assertEquals("Gras puisGras https://example.org", note(id)!!.note.body)
            assertEquals(
                listOf(
                    NoteSpan(0, 4, bold = true),
                    NoteSpan(9, 13, bold = true),
                    NoteSpan(14, 33, link = true, linkData = "https://example.org"),
                ),
                note(id)!!.note.spans,
            )
        }

    @Test
    fun undoAndRedoButtonsFollowTheHistory() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            open(meeting)
            onNodeWithContentDescription("Annuler (Ctrl+Z)").assertIsNotEnabled()
            onNodeWithTag(EDITOR_BODY_TAG).performTextInputSelection(TextRange(0))
            onNodeWithTag(EDITOR_BODY_TAG).performTextInput("1. ")
            onNodeWithContentDescription("Annuler (Ctrl+Z)").assertIsEnabled().performClick()
            waitForIdle()
            assertTrue(
                onAllNodesWithText("1. Ordre", substring = true).fetchSemanticsNodes().isEmpty()
            )
            onNodeWithContentDescription("Rétablir (Ctrl+Maj+Z)").assertIsEnabled().performClick()
            awaitText("1. Ordre du jour", substring = true)
        }

    @Test
    fun pinLabelsAndUndoOfALabelTakenAway() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val model = open(meeting)
            // Pinned: "Unpin"
            onNodeWithContentDescription("Désépingler").performClick()
            onNodeWithContentDescription("Épingler").assertIsDisplayed()
            // "+ Label": the labels dialog, a label given
            onNodeWithTag(EDITOR_ADD_LABEL_TAG).performClick()
            // In the dialog (the menu of the window has a row of this label too)
            onNode(hasText("Voyage") and hasAnyAncestor(isDialog())).performClick()
            onNodeWithText("Fermer").performClick()
            awaitTag(EDITOR_LABEL_TAG + "Voyage")
            // A tag clicked: "Remove", then "Undo" of the snackbar
            onNodeWithTag(EDITOR_LABEL_TAG + "Travail").performClick()
            onNodeWithText("Retirer").performClick()
            awaitText("« Travail » retiré de la note")
            waitUntil(timeoutMillis = TIMEOUT) {
                onAllNodesWithTag(EDITOR_LABEL_TAG + "Travail").fetchSemanticsNodes().isEmpty()
            }
            onNodeWithText("Annuler").performClick()
            awaitTag(EDITOR_LABEL_TAG + "Travail")
            leave(model)
            val saved = note(meeting)!!.note
            assertFalse(saved.pinned)
            assertEquals(listOf("Travail", "Voyage"), saved.labels)
        }

    @Test
    fun archivedFromTheMenuWithUndo() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val before = note(meeting)!!.note
            val model = open(meeting)
            onNodeWithContentDescription("Plus d’options").performClick()
            onNodeWithText("Archiver").performClick()
            waitUntil(timeoutMillis = TIMEOUT) { model.editors.active.value == null }
            assertEquals(Screen.Overview, model.screen.value)
            waitForIdle()
            assertTrue(model.writes.awaitAll(TIMEOUT))
            awaitNoCard(meeting)
            assertEquals(NoteFolder.ARCHIVED, note(meeting)!!.note.folder)
            // Only moved: its date stays
            assertEquals(before.modifiedTimestamp, note(meeting)!!.note.modifiedTimestamp)
            awaitText("1 note archivée", substring = true)
            onNodeWithText("Annuler").performClick()
            awaitCard(meeting)
            assertEquals(NoteFolder.NOTES, note(meeting)!!.note.folder)
        }

    @Test
    fun deletedForeverFromTheBinAfterAQuestion() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val binned = MainTestData.id("Brouillon à jeter")
            val model = open(binned)
            onNodeWithContentDescription("Plus d’options").performClick()
            onNodeWithText("Supprimer définitivement…").performClick()
            onNodeWithText("Supprimer la note définitivement ?").assertIsDisplayed()
            onNodeWithText("Supprimer").performClick()
            waitUntil(timeoutMillis = TIMEOUT) { model.editors.active.value == null }
            waitForIdle()
            assertTrue(model.writes.awaitAll(TIMEOUT))
            assertNull(note(binned))
        }

    @Test
    fun aChangeOfTheDatabaseShowsInTheOpenEditor() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val model = open(meeting)
            onNodeWithTag(EDITOR_BODY_TAG).performTextInputSelection(TextRange(0))
            onNodeWithTag(EDITOR_BODY_TAG).performTextInput("1. ")
            // The label renamed in every note, while the note is open
            runBlocking { data.database.renameLabel("Travail", "Bureau") }
            awaitTag(EDITOR_LABEL_TAG + "Bureau")
            leave(model)
            val saved = note(meeting)!!.note
            assertEquals(listOf("Bureau"), saved.labels)
            assertTrue(saved.body.startsWith("1. Ordre du jour"))
        }

    @Test
    fun aClickInALongNoteDoesNotMoveIt() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            open(readings)
            onNodeWithTag(EDITOR_CONTENT_TAG).performMouseInput {
                moveTo(center)
                scroll(10f)
            }
            waitForIdle()
            val before = onNodeWithTag(EDITOR_BODY_TAG).fetchSemanticsNode().positionInRoot
            assertTrue(before.y < 0f)
            // The title went away: it is in the top bar
            awaitTag(EDITOR_COMPACT_TITLE_TAG)
            onNodeWithTag(EDITOR_BODY_TAG).performMouseInput { click(Offset(100f, 200f)) }
            mainClock.advanceTimeBy(1_000)
            waitForIdle()
            assertEquals(before, onNodeWithTag(EDITOR_BODY_TAG).fetchSemanticsNode().positionInRoot)
        }

    @Test
    fun escapeClosesThePanelThenTheEditor() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val model = open(meeting)
            onNodeWithContentDescription("Mise en forme").performClick()
            awaitTag(EDITOR_FORMAT_PANEL_TAG)
            onNodeWithTag(EDITOR_BODY_TAG).performTextInputSelection(TextRange(0))
            onNodeWithTag(EDITOR_BODY_TAG).performKeyInput { pressKey(Key.Escape) }
            waitUntil(timeoutMillis = TIMEOUT) {
                onAllNodesWithTag(EDITOR_FORMAT_PANEL_TAG).fetchSemanticsNodes().isEmpty()
            }
            assertEquals(meeting, model.editors.active.value?.noteId)
            onNodeWithTag(EDITOR_BODY_TAG).performKeyInput { pressKey(Key.Escape) }
            waitUntil(timeoutMillis = TIMEOUT) { model.editors.active.value == null }
            assertEquals(Screen.Overview, model.screen.value)
        }

    @Test
    fun aNewNoteTypedIsCreatedAndItsTitleIsTrimmed() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val model = showEditorWindow(data)
            awaitCard(meeting)
            onNodeWithTag(NEW_NOTE_TAG).performClick()
            awaitTag(EDITOR_BODY_TAG)
            // Ready to be written: the text has the focus
            onNodeWithTag(EDITOR_BODY_TAG).assertIsFocused()
            onNodeWithTag(EDITOR_BODY_TAG).performTextInput("a")
            onNodeWithTag(EDITOR_TITLE_TAG).performTextReplacement("Idée  ")
            leave(model)
            awaitText("Idée")
            val created = runBlocking {
                data.database.read { allNotes() }
            }
                .single { it.note.title == "Idée" }
            assertEquals("a", created.note.body)
            assertEquals(data.now, created.note.modifiedTimestamp)
        }

    private companion object {
        /** Where the link of the meeting is on its line, and the height of a line of text. */
        const val LINK_X = 200f
        const val LINE_HEIGHT = 24f
    }
}

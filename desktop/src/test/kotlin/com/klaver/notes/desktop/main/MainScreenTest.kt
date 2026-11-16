package com.klaver.notes.desktop.main

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.rightClick
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.test.withKeyDown
import com.klaver.notes.desktop.APP_ROOT_TAG
import com.klaver.notes.desktop.data.NoteSortBy
import com.klaver.notes.desktop.data.SampleData
import com.klaver.notes.desktop.editor.EDITOR_TITLE_TAG
import com.klaver.notes.desktop.editor.awaitTag
import com.klaver.notes.shared.model.NoteFolder
import com.klaver.notes.shared.model.NoteType
import java.util.Locale
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * The main window with the mouse and the keyboard, rendered off screen on the sample notes: chips,
 * search, selection and its actions, "Undo", confirmations, creation, labels, shortcuts, size.
 */
@OptIn(ExperimentalTestApi::class)
class MainScreenTest {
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
    private val memo = MainTestData.id("Mémo vocal")
    private val beach = MainTestData.id("Week-end à la mer")
    private val shopping = MainTestData.id("Courses de la semaine")

    @Test
    fun aLabelOfTheMenuShowsItsNotesThenNotesShowsThemAll() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val model = showMainWindow(data)
            awaitCard(meeting)
            onNodeWithTag(NavigationTags.LABEL_PREFIX + SampleData.LABEL_TRAVEL).performClick()
            awaitNoCard(meeting)
            awaitCard(beach)
            assertEquals(Screen.LabelNotes(SampleData.LABEL_TRAVEL), model.screen.value)
            onNodeWithTag(NavigationTags.LABEL_PREFIX + SampleData.LABEL_TRAVEL).assertIsSelected()
            onNodeWithTag(NavigationTags.NOTES).assertIsNotSelected()
            // Its archived note under "Archived"
            awaitText("Valise d'été")
            onNodeWithTag(NavigationTags.NOTES).performClick()
            awaitCard(meeting)
            assertEquals(Screen.Overview, model.screen.value)
        }

    /**
     * As Android since its drawer is gone (`3dc2b212`) and its start view is no longer a setting
     * (preferences schema 4): no entry for the notes without label, though some have none.
     */
    @Test
    fun noEntryForTheNotesWithoutLabel() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            showMainWindow(data)
            awaitCard(meeting)
            onNodeWithTag(NavigationTags.LABEL_PREFIX + SampleData.LABEL_TRAVEL).assertIsDisplayed()
            assertTrue(onAllNodesWithText("Sans libellé").fetchSemanticsNodes().isEmpty())
            onNodeWithTag(NavigationTags.LISTS).performClick()
            awaitCard(shopping)
            assertTrue(onAllNodesWithText("Sans libellé").fetchSemanticsNodes().isEmpty())
        }

    /**
     * As Android (`MainActivity.rootFilters`): the entry "Reminders" only once a note of the folder
     * Notes has a reminder, upcoming or elapsed, and while the screen of the reminders is shown.
     */
    @Test
    fun theEntryOfTheRemindersOnlyOnceANoteHasOne() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val dentist = MainTestData.id("Rendez-vous dentiste")
            val reminders = runBlocking { data.database.note(dentist)!! }.note.reminders
            runBlocking {
                data.database.write { updateNote(dentist) { it.copy(reminders = emptyList()) } }
            }
            val model = showMainWindow(data)
            awaitCard(meeting)
            waitForIdle()
            onAllNodesWithTag(NavigationTags.REMINDERS).assertCountEquals(0)
            // A reminder (from the editor, or received from the phone): the entry appears, counted
            runBlocking { model.setReminders(dentist, reminders) }
            awaitTag(NavigationTags.REMINDERS)
            onNodeWithTag(NavigationTags.REMINDERS).assert(hasText("1"))
            onNodeWithTag(NavigationTags.REMINDERS).performClick()
            waitUntil(timeoutMillis = TIMEOUT) { model.screen.value == Screen.Reminders }
            onNodeWithTag(NavigationTags.REMINDERS).assertIsSelected()
            // Its last reminder deleted, the entry stays while its screen is shown (Android too)
            runBlocking { model.setReminders(dentist, emptyList()) }
            waitForIdle()
            onNodeWithTag(NavigationTags.REMINDERS).assertIsDisplayed()
            onNodeWithTag(NavigationTags.NOTES).performClick()
            waitUntil(timeoutMillis = TIMEOUT) { model.screen.value == Screen.Overview }
            waitUntil(timeoutMillis = TIMEOUT) {
                onAllNodesWithTag(NavigationTags.REMINDERS).fetchSemanticsNodes().isEmpty()
            }
        }

    @Test
    fun notesAndListsOfTheMenuShowTheNotesOrTheLists() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val model = showMainWindow(data)
            awaitCard(meeting)
            onNodeWithTag(NavigationTags.LISTS).performClick()
            awaitCard(shopping)
            awaitNoCard(meeting)
            assertEquals(NoteType.LIST, model.overviewType.value)
            onNodeWithTag(NavigationTags.LISTS).assertIsSelected()
            onNodeWithTag(NavigationTags.NOTES).assertIsNotSelected()
            onNodeWithTag(NEW_NOTE_TAG).assertIsDisplayed()
            onNodeWithText("Nouvelle liste", useUnmergedTree = true).assertIsDisplayed()
            onNodeWithTag(NavigationTags.NOTES).performClick()
            awaitCard(meeting)
            assertEquals(NoteType.NOTE, model.overviewType.value)
        }

    @Test
    fun theSearchShowsTheMatchingNotesOfTheChosenFolder() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            showMainWindow(data)
            awaitCard(meeting)
            onNodeWithTag(SEARCH_FIELD_TAG).performClick()
            onNodeWithTag(SEARCH_FIELD_TAG).performTextInput("plage")
            awaitNoCard(meeting)
            onNodeWithTag(FOLDER_CHIP_TAG + NoteFolder.DELETED).performClick()
            awaitText("Aucun résultat", substring = true)
            onNodeWithTag(FOLDER_CHIP_TAG + NoteFolder.NOTES).performClick()
            onNodeWithTag(SEARCH_FIELD_TAG).performKeyInput { pressKey(Key.Escape) }
            awaitCard(meeting)
        }

    @Test
    fun rightClickSelectsThenArchiveAndUndo() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val model = showMainWindow(data)
            awaitCard(memo)
            onNodeWithTag(NOTE_CARD_TAG + memo).performMouseInput { rightClick() }
            onNodeWithTag(SELECTION_BAR_TAG).assertIsDisplayed()
            onNodeWithContentDescription("1 sélectionnée", substring = true).assertExists()
            // In selection, a click selects too
            onNodeWithTag(NOTE_CARD_TAG + beach).performClick()
            waitUntil(timeoutMillis = TIMEOUT) { model.selection.value.size == 2 }
            onNodeWithContentDescription("Archiver").performClick()
            awaitNoCard(memo)
            awaitNoCard(beach)
            awaitText("2 notes archivées")
            onNodeWithText("Annuler").performClick()
            awaitCard(memo)
            awaitCard(beach)
            assertEquals(
                NoteFolder.NOTES,
                runBlocking { data.database.note(memo)!!.note.folder },
            )
        }

    @Test
    fun deleteAsksFirstThenTheNoteIsInTheBin() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val model = showMainWindow(data)
            awaitCard(memo)
            onNodeWithTag(NOTE_CARD_TAG + memo).performMouseInput { rightClick() }
            onNodeWithTag(APP_ROOT_TAG).performKeyInput { pressKey(Key.Delete) }
            onNodeWithText("Supprimer cette note ?").assertIsDisplayed()
            onNodeWithText("Annuler").performClick()
            assertEquals(null, model.confirmation.value)
            onNodeWithContentDescription("Supprimer").performClick()
            onNodeWithText("Supprimer cette note ?").assertIsDisplayed()
            onNodeWithText("Supprimer").performClick()
            awaitNoCard(memo)
            assertEquals(
                NoteFolder.DELETED,
                runBlocking { data.database.note(memo)!!.note.folder },
            )
        }

    @Test
    fun theFabCreatesANoteInTheEditorAndBackShowsIt() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val model = showMainWindow(data)
            awaitCard(meeting)
            onNodeWithTag(NEW_NOTE_TAG).performClick()
            onNodeWithTag(EDITOR_TITLE_TAG).performTextInput("Nouvelle idée")
            onNodeWithContentDescription("Retour").performClick()
            awaitText("Nouvelle idée")
            val created = runBlocking {
                data.database.read { allNotes() }
            }
                .single { it.note.title == "Nouvelle idée" }
            assertEquals(NoteType.NOTE, created.note.type)
            assertEquals(Screen.Overview, model.screen.value)
            assertNull(model.editors.active.value)
        }

    @Test
    fun anEmptyNewNoteIsNotSaved() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            showMainWindow(data)
            awaitCard(meeting)
            val count = runBlocking { data.database.read { noteCount() } }
            onNodeWithTag(NEW_NOTE_TAG).performClick()
            onNodeWithTag(EDITOR_TITLE_TAG).assertIsDisplayed()
            onNodeWithContentDescription("Retour").performClick()
            awaitCard(meeting)
            waitForIdle()
            assertEquals(count, runBlocking { data.database.read { noteCount() } })
        }

    @Test
    fun shortcuts() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val model = showMainWindow(data)
            awaitCard(meeting)
            val root = onNodeWithTag(APP_ROOT_TAG)
            // Ctrl+2: the lists (from another screen too); Ctrl+Shift+N: a new note of the other
            // type
            runOnIdle { model.navigate(Screen.Archived) }
            root.performKeyInput { withKeyDown(Key.CtrlLeft) { pressKey(Key.Two) } }
            waitUntil(timeoutMillis = TIMEOUT) { model.screen.value == Screen.Overview }
            waitUntil(timeoutMillis = TIMEOUT) { model.overviewType.value == NoteType.LIST }
            root.performKeyInput {
                withKeyDown(Key.CtrlLeft) { withKeyDown(Key.ShiftLeft) { pressKey(Key.N) } }
            }
            assertEquals(NoteType.NOTE, model.editors.active.value!!.note.type)
            root.performKeyInput { pressKey(Key.Escape) }
            waitUntil(timeoutMillis = TIMEOUT) { model.editors.active.value == null }
            assertEquals(Screen.Overview, model.screen.value)
            // Ctrl+A selects every list, Escape ends the selection
            awaitCard(shopping)
            root.performKeyInput { withKeyDown(Key.CtrlLeft) { pressKey(Key.A) } }
            waitUntil(timeoutMillis = TIMEOUT) { model.selection.value.size == 3 }
            root.performKeyInput { pressKey(Key.Escape) }
            waitUntil(timeoutMillis = TIMEOUT) { model.selection.value.isEmpty() }
            // Ctrl+F on the bin: the search of the bin
            runOnIdle { model.open(Screen.Deleted) }
            root.performKeyInput { withKeyDown(Key.CtrlLeft) { pressKey(Key.F) } }
            waitUntil(timeoutMillis = TIMEOUT) { model.screen.value == Screen.Overview }
            assertEquals(NoteFolder.DELETED, model.searchFolder.value)
        }

    @Test
    fun theLargeTitleFoldsWhenTheNotesScrollAndUnfoldsAtTheirTop() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            showMainWindow(data)
            awaitCard(meeting)
            // The search bar stays, the title above it folds
            val search = onNodeWithTag(SEARCH_FIELD_TAG)
            val unfolded = search.getBoundsInRoot().top
            assertTrue(unfolded.value > 40f)
            onNodeWithTag(NOTES_LIST_TAG).performMouseInput {
                moveTo(center)
                scroll(WHEEL_STEPS)
            }
            waitForIdle()
            val folded = search.getBoundsInRoot().top.value
            val card = onNodeWithTag(NOTE_CARD_TAG + meeting).getBoundsInRoot().top.value
            assertTrue("search $folded (was $unfolded), card $card", folded < 20f)
            onNodeWithTag(NOTES_LIST_TAG).performMouseInput {
                moveTo(center)
                scroll(-WHEEL_STEPS * 4)
            }
            waitForIdle()
            assertEquals(unfolded.value, search.getBoundsInRoot().top.value, 0.5f)
        }

    @Test
    fun theViewMenuSwitchesToOneColumnAndChangesTheSort() =
        runDesktopComposeUiTest(WINDOW_WIDTH, TALL_WINDOW) {
            val model = showMainWindow(data)
            awaitCard(meeting)
            onNodeWithTag(VIEW_MENU_TAG).performClick()
            onNodeWithText("Liste").performClick()
            waitUntil(timeoutMillis = TIMEOUT) { model.display.value.view == NotesView.LIST }
            onNodeWithTag(VIEW_MENU_TAG).performClick()
            onNodeWithText("Titre").performClick()
            waitUntil(timeoutMillis = TIMEOUT) { model.display.value.sort.by == NoteSortBy.TITLE }
            awaitText("Autres · par titre")
            // One column: the cards are one above the other
            awaitCard(memo)
            val first = onNodeWithTag(NOTE_CARD_TAG + beach).getBoundsInRoot()
            val second = onNodeWithTag(NOTE_CARD_TAG + memo).getBoundsInRoot()
            assertEquals(first.left, second.left)
        }

    @Test
    fun aNarrowWindowHasOneColumnAndAWideOneSeveral() {
        fun columns(width: Int): Int {
            var count = 0
            runDesktopComposeUiTest(width, TALL_WINDOW) {
                showMainWindow(data) { it.selectType(NoteType.LIST) }
                awaitCard(shopping)
                awaitCard(MainTestData.id("Travaux du jardin"))
                val lefts =
                    listOf(MainTestData.id("Travaux du jardin"), MainTestData.id("Liste vide"))
                        .map { onNodeWithTag(NOTE_CARD_TAG + it).getBoundsInRoot().left }
                count = lefts.distinct().size
            }
            return count
        }
        assertEquals(1, columns(420))
        assertEquals(2, columns(WINDOW_WIDTH))
    }

    private companion object {
        /** Every list of the set on screen, one above the other. */
        const val TALL_WINDOW = 1600

        /** Turns of the mouse wheel: enough to fold the title. */
        const val WHEEL_STEPS = 5f
    }

    @Test
    fun labelsAreCreatedRenamedAndDeletedFromTheirScreen() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val model = showMainWindow(data)
            awaitCard(meeting)
            onNodeWithTag(NavigationTags.EDIT_LABELS).performClick()
            onNodeWithTag(LABEL_ROW_TAG + SampleData.LABEL_WORK).assertIsDisplayed()
            onNodeWithTag(NEW_LABEL_TAG).performClick()
            onNodeWithText("Ajouter un libellé").assertIsDisplayed()
            onNode(hasSetTextAction()).performTextInput("Lecture")
            onNodeWithText("Enregistrer").performClick()
            waitUntil(timeoutMillis = TIMEOUT) { model.labels.value.any { it.value == "Lecture" } }
            // In the menu at once
            awaitTag(NavigationTags.LABEL_PREFIX + "Lecture")
            // A label that exists: refused, the dialog stays
            onNodeWithTag(NEW_LABEL_TAG).performClick()
            onNode(hasSetTextAction()).performTextInput(SampleData.LABEL_WORK)
            onNodeWithText("Enregistrer").performClick()
            awaitText("Le libellé existe déjà")
            onNodeWithText("Annuler").performClick()
            // Rename by a click on the row
            onNodeWithTag(LABEL_ROW_TAG + SampleData.LABEL_IDEAS).performClick()
            onNodeWithText("Modifier le libellé").assertIsDisplayed()
            onNode(hasSetTextAction()).performTextReplacement("Pensées")
            onNodeWithText("Enregistrer").performClick()
            waitUntil(timeoutMillis = TIMEOUT) { model.labels.value.any { it.value == "Pensées" } }
            assertTrue("Pensées" in runBlocking { data.database.note(memo)!! }.note.labels)
            awaitTag(NavigationTags.LABEL_PREFIX + "Pensées")
            // Delete from its menu, once confirmed
            onNode(
                    hasContentDescription("Plus d’options") and
                        hasAnyAncestor(hasTestTag(LABEL_ROW_TAG + "Pensées"))
                )
                .performClick()
            onNodeWithText("Supprimer").performClick()
            onNodeWithText("Supprimer « Pensées » ?").assertIsDisplayed()
            onNodeWithText("Supprimer").performClick()
            waitUntil(timeoutMillis = TIMEOUT) { model.labels.value.none { it.value == "Pensées" } }
            waitUntil(timeoutMillis = TIMEOUT) {
                onAllNodesWithTag(NavigationTags.LABEL_PREFIX + "Pensées")
                    .fetchSemanticsNodes()
                    .isEmpty()
            }
        }
}

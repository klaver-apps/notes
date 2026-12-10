package com.klaver.notes.desktop.main

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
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
import androidx.compose.ui.test.isHeading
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.width
import com.klaver.notes.desktop.APP_ROOT_TAG
import com.klaver.notes.desktop.ardoise.ArdoiseDimens
import com.klaver.notes.desktop.data.NoteSortBy
import com.klaver.notes.desktop.data.SampleData
import com.klaver.notes.desktop.editor.EDITOR_TITLE_TAG
import com.klaver.notes.desktop.editor.awaitTag
import com.klaver.notes.desktop.editor.closeShownTab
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
    private val dentist = MainTestData.id("Rendez-vous dentiste")
    private val bivouac = MainTestData.id("Bivouac : matériel")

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
     * As Android since its drawer is gone (`ebc74a48`) and its start view is no longer a setting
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

    /**
     * The bin says "bin" (B2 of 21f, as Android A5): "Mettre à la corbeille", its question and its
     * message; deleting for good keeps "Supprimer".
     */
    @Test
    fun deleteAsksFirstThenTheNoteIsInTheBin() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val model = showMainWindow(data)
            awaitCard(memo)
            onNodeWithTag(NOTE_CARD_TAG + memo).performMouseInput { rightClick() }
            onNodeWithTag(APP_ROOT_TAG).performKeyInput { pressKey(Key.Delete) }
            onNodeWithText("Mettre cette note à la corbeille ?").assertIsDisplayed()
            onNodeWithText("Annuler").performClick()
            assertEquals(null, model.confirmation.value)
            onNodeWithContentDescription("Mettre à la corbeille").performClick()
            onNodeWithText("Mettre cette note à la corbeille ?").assertIsDisplayed()
            onNodeWithText("Les notes restent dans la corbeille jusqu'à ce que vous la vidiez.")
                .assertIsDisplayed()
            onNodeWithText("Mettre à la corbeille").performClick()
            awaitNoCard(memo)
            awaitText("1 note mise à la corbeille")
            assertEquals(
                NoteFolder.DELETED,
                runBlocking { data.database.note(memo)!!.note.folder },
            )
            // From the bin, for good: "Supprimer"
            runOnIdle { model.open(Screen.Deleted) }
            awaitCard(memo)
            onNodeWithTag(NOTE_CARD_TAG + memo).performMouseInput { rightClick() }
            onNodeWithContentDescription("Supprimer définitivement").performClick()
            onNodeWithText("Supprimer").performClick()
            awaitText("1 note supprimée")
        }

    @Test
    fun theFabCreatesANoteInTheEditorAndBackShowsIt() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val model = showMainWindow(data)
            awaitCard(meeting)
            onNodeWithTag(NEW_NOTE_TAG).performClick()
            onNodeWithTag(EDITOR_TITLE_TAG).performTextInput("Nouvelle idée")
            closeShownTab()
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
            closeShownTab()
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
            root.performKeyInput { withKeyDown(Key.CtrlLeft) { pressKey(Key.W) } }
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

    /** The header of the maquette doesn't fold: its name and its search stay where they are. */
    @Test
    fun theHeaderStaysWhileTheNotesScroll() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            showMainWindow(data)
            awaitCard(meeting)
            val search = onNodeWithTag(SEARCH_FIELD_TAG)
            val title = onNode(isHeading() and hasText("Notes"), useUnmergedTree = true)
            val searchTop = search.getBoundsInRoot().top.value
            val titleTop = title.getBoundsInRoot().top.value
            val card = onNodeWithTag(NOTE_CARD_TAG + meeting).getBoundsInRoot().top.value
            onNodeWithTag(NOTES_LIST_TAG).performMouseInput {
                moveTo(center)
                scroll(WHEEL_STEPS)
            }
            waitForIdle()
            assertEquals(searchTop, search.getBoundsInRoot().top.value, 0.5f)
            assertEquals(titleTop, title.getBoundsInRoot().top.value, 0.5f)
            // The cards did scroll, under the header
            val scrolled = onNodeWithTag(NOTE_CARD_TAG + meeting).getBoundsInRoot().top.value
            assertTrue("card $scrolled (was $card)", scrolled < card)
        }

    @Test
    fun theViewSwitchAndTheSortMenuChangeTheDisplay() =
        runDesktopComposeUiTest(WINDOW_WIDTH, TALL_WINDOW) {
            val model = showMainWindow(data)
            awaitCard(meeting)
            assertEquals(NotesView.GRID, model.display.value.view)
            onNodeWithContentDescription("Liste").performClick()
            waitUntil(timeoutMillis = TIMEOUT) { model.display.value.view == NotesView.LIST }
            onNodeWithContentDescription("Liste").assertIsSelected()
            onNodeWithContentDescription("Grille").assertIsNotSelected()
            onNodeWithTag(VIEW_MENU_TAG).performClick()
            onNodeWithText("Titre").performClick()
            waitUntil(timeoutMillis = TIMEOUT) { model.display.value.sort.by == NoteSortBy.TITLE }
            awaitText("AUTRES · PAR TITRE")
            // One column: the cards are one above the other
            awaitCard(memo)
            val first = onNodeWithTag(NOTE_CARD_TAG + beach).getBoundsInRoot()
            val second = onNodeWithTag(NOTE_CARD_TAG + memo).getBoundsInRoot()
            assertEquals(first.left, second.left)
            onNodeWithContentDescription("Grille").performClick()
            waitUntil(timeoutMillis = TIMEOUT) { model.display.value.view == NotesView.GRID }
        }

    /** The grid (`.cards.grid`): one column in a list, four at most when the column is alone. */
    @Test
    fun theColumnsOfCardsFollowTheViewAndTheRoom() {
        // A list: one column, whatever the room
        assertEquals(1, gridColumns(ArdoiseDimens.readingMaxWidth, NotesView.LIST, beside = false))
        // Beside the editor (the column of 420 dp): two columns
        assertEquals(2, gridColumns(ArdoiseDimens.listPaneWidth, NotesView.GRID, beside = true))
        // Alone: as many as fit at `cardColumnMinWidth`, up to four
        assertEquals(1, gridColumns(348.dp, NotesView.GRID, beside = false))
        assertEquals(1, gridColumns(ArdoiseDimens.listPaneWidth, NotesView.GRID, beside = false))
        assertEquals(2, gridColumns(460.dp, NotesView.GRID, beside = false))
        assertEquals(3, gridColumns(700.dp, NotesView.GRID, beside = false))
        assertEquals(4, gridColumns(1_048.dp, NotesView.GRID, beside = false))
        assertEquals(4, gridColumns(GRID_MAX_WIDTH, NotesView.GRID, beside = false))
    }

    /** Beside the editor the column has two columns of cards, in its 420 dp. */
    @Test
    fun besideTheEditorTheCardsAreInTwoColumns() =
        runDesktopComposeUiTest(WINDOW_WIDTH, TALL_WINDOW) {
            val model = showMainWindow(data)
            val notes = listOf(memo, beach, dentist, bivouac)
            notes.forEach { awaitCard(it) }
            // Alone: the cards of the section are on several columns of the width of the window
            assertTrue(notes.map { left(it) }.distinct().size >= 3)
            runOnIdle { model.openNote(runBlocking { data.database.note(meeting)!! }) }
            awaitTag(EDITOR_TITLE_TAG)
            waitForIdle()
            notes.forEach { awaitCard(it) }
            val list = onNodeWithTag(NOTES_LIST_TAG).getBoundsInRoot()
            assertEquals(ArdoiseDimens.listPaneWidth.value, list.width.value, 1f)
            assertEquals(2, notes.map { left(it) }.distinct().size)
        }

    private fun androidx.compose.ui.test.ComposeUiTest.left(id: String) =
        onNodeWithTag(NOTE_CARD_TAG + id).getBoundsInRoot().left

    /** The card of the note of the tab shown is the open one (accent outline). */
    @Test
    fun theCardOfTheNoteOfTheTabShownIsMarkedOpen() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val model = showMainWindow(data)
            awaitCard(meeting)
            val open = SemanticsMatcher.expectValue(OpenNoteKey, true)
            onAllNodes(open).assertCountEquals(0)
            onNodeWithTag(NOTE_CARD_TAG + meeting).performClick()
            awaitTag(EDITOR_TITLE_TAG)
            onNodeWithTag(NOTE_CARD_TAG + meeting).assert(open)
            assertEquals(1, onAllNodes(open).fetchSemanticsNodes().size)
            // Another card: its tab is shown, the mark follows
            awaitCard(memo)
            onNodeWithTag(NOTE_CARD_TAG + memo).performClick()
            waitUntil(timeoutMillis = TIMEOUT) { model.editors.activeNoteId.value == memo }
            waitUntil(timeoutMillis = TIMEOUT) {
                onAllNodes(open).fetchSemanticsNodes().map { it.id } ==
                    onAllNodesWithTag(NOTE_CARD_TAG + memo).fetchSemanticsNodes().map { it.id }
            }
            // The tab closed: no card marked
            runOnIdle {
                model.editors.closeActive()
                model.editors.closeActive()
            }
            waitUntil(timeoutMillis = TIMEOUT) { onAllNodes(open).fetchSemanticsNodes().isEmpty() }
        }

    /** The selection bar is in place of the search; the name of the screen stays. */
    @Test
    fun theSelectionBarTakesThePlaceOfTheSearchAndHidesTheNewNoteButton() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            showMainWindow(data)
            awaitCard(memo)
            onNodeWithTag(SEARCH_FIELD_TAG).assertIsDisplayed()
            onNodeWithTag(NEW_NOTE_TAG).assertIsDisplayed()
            onNodeWithTag(NOTE_CARD_TAG + memo).performMouseInput { rightClick() }
            onNodeWithTag(SELECTION_BAR_TAG).assertIsDisplayed()
            onAllNodesWithTag(SEARCH_FIELD_TAG).assertCountEquals(0)
            onAllNodesWithTag(NEW_NOTE_TAG).assertCountEquals(0)
            onNode(isHeading() and hasText("Notes"), useUnmergedTree = true).assertIsDisplayed()
            // The actions are those of the bar before
            listOf(
                    "Épingler",
                    "Modifier la couleur",
                    "Libellés",
                    "Archiver",
                    "Mettre à la corbeille",
                )
                .forEach { onNodeWithContentDescription(it).assertIsDisplayed() }
            onNodeWithContentDescription("Fermer").performClick()
            onNodeWithTag(SEARCH_FIELD_TAG).assertIsDisplayed()
            onNodeWithTag(NEW_NOTE_TAG).assertIsDisplayed()
        }

    /** The button of the header creates what the screen is about, in a tab. */
    @Test
    fun theButtonOfTheHeaderCreatesTheNoteOfItsScreen() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val model = showMainWindow(data)
            awaitCard(meeting)
            // The lists: a list
            onNodeWithTag(NavigationTags.LISTS).performClick()
            awaitCard(shopping)
            onNodeWithText("Nouvelle liste", useUnmergedTree = true).assertIsDisplayed()
            onNodeWithTag(NEW_NOTE_TAG).performClick()
            waitUntil(timeoutMillis = TIMEOUT) { model.editors.active.value != null }
            assertEquals(NoteType.LIST, model.editors.active.value!!.note.type)
            runOnIdle { model.editors.closeActive() }
            // A label: a note that has it
            onNodeWithTag(NavigationTags.LABEL_PREFIX + SampleData.LABEL_TRAVEL).performClick()
            awaitCard(beach)
            onNodeWithText("Nouvelle note", useUnmergedTree = true).assertIsDisplayed()
            onNodeWithTag(NEW_NOTE_TAG).performClick()
            waitUntil(timeoutMillis = TIMEOUT) { model.editors.active.value != null }
            assertEquals(NoteType.NOTE, model.editors.active.value!!.note.type)
            assertEquals(listOf(SampleData.LABEL_TRAVEL), model.editors.active.value!!.note.labels)
        }

    /** The archived notes have no button; the bin has "Empty bin…", which asks first. */
    @Test
    fun theArchivedNotesAndTheBinHaveTheirOwnHeader() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val model = showMainWindow(data)
            awaitCard(meeting)
            onNodeWithTag(NavigationTags.ARCHIVED).performClick()
            awaitText("Archivées", substring = false)
            onAllNodesWithTag(NEW_NOTE_TAG).assertCountEquals(0)
            onAllNodesWithTag(EMPTY_BIN_TAG).assertCountEquals(0)
            onNodeWithTag(SEARCH_FIELD_TAG).assertIsDisplayed()
            onNodeWithTag(NavigationTags.DELETED).performClick()
            awaitCard(MainTestData.id("Brouillon à jeter"))
            onAllNodesWithTag(NEW_NOTE_TAG).assertCountEquals(0)
            onNodeWithTag(EMPTY_BIN_TAG).performClick()
            waitUntil(timeoutMillis = TIMEOUT) { model.confirmation.value is Confirmation.EmptyBin }
            onNodeWithText("Annuler").performClick()
            assertNull(model.confirmation.value)
        }

    /** Typing in the search of the archived notes searches them, in the overview. */
    @Test
    fun typingInTheSearchOfTheArchivedNotesSearchesThem() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val model = showMainWindow(data)
            awaitCard(meeting)
            onNodeWithTag(NavigationTags.ARCHIVED).performClick()
            awaitCard(MainTestData.id("Déclaration d'impôts 2025"))
            onNodeWithTag(SEARCH_FIELD_TAG).performTextInput("impôts")
            waitUntil(timeoutMillis = TIMEOUT) { model.keyword.value == "impôts" }
            assertEquals(Screen.Overview, model.screen.value)
            assertEquals(NoteFolder.ARCHIVED, model.searchFolder.value)
            awaitCard(MainTestData.id("Déclaration d'impôts 2025"))
        }

    /** The pills of a card: the length of a recording, the files; the reminder of another. */
    @Test
    fun theCardsShowTheirPills() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            showMainWindow(data)
            awaitCard(memo)
            fun pill(id: String, description: String) =
                onNode(
                    hasContentDescription(description, substring = true) and
                        hasAnyAncestor(hasTestTag(NOTE_CARD_TAG + id)),
                    useUnmergedTree = true,
                )
            pill(memo, "Enregistrements audio 0:02").assertExists()
            pill(dentist, "Rappel : ").assertExists()
            onNodeWithTag(NOTE_CARD_TAG + bivouac)
                .assert(hasText("2 pièces jointes", substring = true))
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

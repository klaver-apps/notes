package com.klaver.notes.desktop.main

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.KeyInjectionScope
import androidx.compose.ui.test.MouseButton
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.rightClick
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.test.withKeyDown
import com.klaver.notes.desktop.APP_ROOT_TAG
import com.klaver.notes.desktop.NotesApp
import com.klaver.notes.desktop.data.SampleData
import com.klaver.notes.desktop.data.StoredNote
import com.klaver.notes.desktop.editor.EDITOR_ACTIVE_TAB_TAG
import com.klaver.notes.desktop.editor.EDITOR_BODY_TAG
import com.klaver.notes.desktop.editor.EDITOR_COLOR_ROW_TAG
import com.klaver.notes.desktop.editor.EDITOR_LABEL_TAG
import com.klaver.notes.desktop.editor.EDITOR_TAB_TAG
import com.klaver.notes.desktop.editor.EDITOR_TITLE_TAG
import com.klaver.notes.desktop.editor.awaitTag
import com.klaver.notes.desktop.lock.FakeAuthenticator
import com.klaver.notes.desktop.lock.LockSettingsStore
import com.klaver.notes.desktop.lock.NotesLock
import com.klaver.notes.desktop.settings.AppSettings
import com.klaver.notes.desktop.settings.SettingsStore
import com.klaver.notes.shared.model.NoteFolder
import com.klaver.notes.shared.model.NoteType
import java.util.Locale
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * The buttons and the shortcuts of the window (nouveau design, sous-étape 07), rendered off screen
 * on the sample notes: the buttons of the menu on the left (new label, fold, the menu of a label),
 * the shortcuts of the tabs of the editor, where the focus goes, and the notes opened from outside
 * the window (system tray, second launch, notification of a reminder).
 */
@OptIn(ExperimentalTestApi::class)
class ButtonsAndShortcutsTest {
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
    private val weekend = MainTestData.id("Week-end à la mer")
    private val codes = MainTestData.id("Codes de la maison")

    private fun note(id: String): StoredNote = runBlocking { data.database.note(id) }!!

    /** Presses [key] with Ctrl and Shift held as asked, on the window (the focus gets it). */
    private fun ComposeUiTest.press(key: Key, ctrl: Boolean = false, shift: Boolean = false) {
        onNodeWithTag(APP_ROOT_TAG).performKeyInput {
            fun KeyInjectionScope.withShift() {
                if (shift) withKeyDown(Key.ShiftLeft) { pressKey(key) } else pressKey(key)
            }
            if (ctrl) withKeyDown(Key.CtrlLeft) { withShift() } else withShift()
        }
    }

    private fun ComposeUiTest.openThree(model: MainModel) {
        runOnIdle {
            model.openNote(note(meeting))
            model.openNote(note(readings))
            model.openNote(note(weekend))
        }
        awaitTag(EDITOR_TITLE_TAG)
        assertEquals(listOf(meeting, readings, weekend), model.editors.tabs.value.map { it.noteId })
        assertEquals(weekend, model.editors.active.value!!.noteId)
    }

    // --- The shortcuts of the tabs ---

    /** Ctrl+Tab and Ctrl+Page down: the next tab, around the ends; the others: the previous. */
    @Test
    fun theTabsAreShownOneAfterTheOtherByTheKeyboard() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val model = showMainWindow(data)
            awaitCard(meeting)
            openThree(model)
            fun active() = model.editors.active.value!!.noteId
            press(Key.Tab, ctrl = true)
            assertEquals(meeting, active())
            press(Key.Tab, ctrl = true, shift = true)
            assertEquals(weekend, active())
            press(Key.PageUp, ctrl = true)
            assertEquals(readings, active())
            press(Key.PageDown, ctrl = true)
            assertEquals(weekend, active())
            // The tab chosen has its text ready to be typed in
            waitUntil(timeoutMillis = TIMEOUT) { bodyFocused() }
        }

    private fun ComposeUiTest.bodyFocused(): Boolean = runCatching {
        onNodeWithTag(EDITOR_BODY_TAG).assertIsFocused()
    }
        .isSuccess

    /** Ctrl+W closes the tab shown; the tab shown before it comes back. */
    @Test
    fun ctrlWClosesTheTabShown() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val model = showMainWindow(data)
            awaitCard(meeting)
            openThree(model)
            press(Key.W, ctrl = true)
            assertEquals(listOf(meeting, readings), model.editors.tabs.value.map { it.noteId })
            assertEquals(readings, model.editors.active.value!!.noteId)
            // From the text of the note too
            awaitTag(EDITOR_BODY_TAG)
            press(Key.W, ctrl = true)
            press(Key.W, ctrl = true)
            assertTrue(model.editors.tabs.value.isEmpty())
            // No tab: nothing happens
            press(Key.W, ctrl = true)
            press(Key.Tab, ctrl = true)
            assertTrue(model.editors.tabs.value.isEmpty())
        }

    /**
     * "Move to bin" of the menu of the editor puts the note in the bin and closes its tab, saved
     * (the user did it: 11, décision de l'utilisateur); the other tabs stay.
     */
    @Test
    fun deleteInTheMenuOfTheEditorClosesItsTab() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val model = showMainWindow(data)
            awaitCard(meeting)
            runOnIdle {
                model.openNote(note(readings))
                model.openNote(note(meeting))
            }
            awaitTag(EDITOR_TITLE_TAG)
            onNodeWithContentDescription("Plus d’options").performClick()
            // "Mettre à la corbeille", as Android (B2 of 21f)
            onNodeWithText("Mettre à la corbeille").performClick()
            waitUntil(timeoutMillis = TIMEOUT) { model.editors.tabs.value.size == 1 }
            assertEquals(listOf(readings), model.editors.tabs.value.map { it.noteId })
            waitUntil(timeoutMillis = TIMEOUT) { note(meeting).note.folder == NoteFolder.DELETED }
        }

    /** The shortcuts of the tabs belong to the screens of notes: the settings have none. */
    @Test
    fun theShortcutsOfTheTabsLeaveTheScreensWithoutNotesAlone() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val model = showMainWindow(data)
            awaitCard(meeting)
            openThree(model)
            runOnIdle { model.navigate(Screen.Settings) }
            waitForIdle()
            press(Key.W, ctrl = true)
            press(Key.Tab, ctrl = true)
            assertEquals(3, model.editors.tabs.value.size)
            assertEquals(weekend, model.editors.active.value!!.noteId)
        }

    /** A click of the middle button on a tab closes it, shown or not. */
    @Test
    fun aMiddleClickOnATabClosesIt() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val model = showMainWindow(data)
            awaitCard(meeting)
            openThree(model)
            // The first tab, not shown
            onAllNodesWithTag(EDITOR_TAB_TAG)[0].performMouseInput {
                moveTo(center)
                press(MouseButton.Tertiary)
                release(MouseButton.Tertiary)
            }
            waitUntil(timeoutMillis = TIMEOUT) { model.editors.tabs.value.size == 2 }
            assertEquals(listOf(readings, weekend), model.editors.tabs.value.map { it.noteId })
            // The tab shown
            onNodeWithTag(EDITOR_ACTIVE_TAB_TAG).performMouseInput {
                moveTo(center)
                press(MouseButton.Tertiary)
                release(MouseButton.Tertiary)
            }
            waitUntil(timeoutMillis = TIMEOUT) { model.editors.tabs.value.size == 1 }
            assertEquals(readings, model.editors.active.value!!.noteId)
        }

    /**
     * Escape in the editor closes the colours, then takes the keyboard out of the text; it never
     * closes the tab (the "×" and Ctrl+W do).
     */
    @Test
    fun escapeInTheEditorNeverClosesTheTab() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val model = showMainWindow(data)
            awaitCard(meeting)
            runOnIdle { model.openNote(note(meeting)) }
            awaitTag(EDITOR_TITLE_TAG)
            onNodeWithTag(EDITOR_BODY_TAG).performClick()
            onNodeWithTag(EDITOR_BODY_TAG).assertIsFocused()
            onNodeWithContentDescription("Modifier la couleur").performClick()
            onNodeWithTag(EDITOR_COLOR_ROW_TAG).assertIsDisplayed()
            press(Key.Escape)
            onAllNodesWithTag(EDITOR_COLOR_ROW_TAG).assertCountEquals(0)
            onNodeWithTag(EDITOR_BODY_TAG).assertIsFocused()
            // The text lets go of the keyboard: what is typed is not written in the note
            press(Key.Escape)
            waitUntil(timeoutMillis = TIMEOUT) { !bodyFocused() }
            onNodeWithTag(EDITOR_BODY_TAG).assertIsNotFocused()
            assertEquals(1, model.editors.tabs.value.size)
            // And again: still there
            press(Key.Escape)
            waitForIdle()
            assertNotNull(model.editors.active.value)
            onNodeWithTag(EDITOR_TITLE_TAG).assertIsDisplayed()
        }

    // --- Where the focus goes ---

    @Test
    fun aNewNoteStartsAtItsTitleAndANewListAtItsFirstItem() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val model = showMainWindow(data)
            awaitCard(meeting)
            press(Key.N, ctrl = true)
            awaitTag(EDITOR_TITLE_TAG)
            waitUntil(timeoutMillis = TIMEOUT) {
                runCatching { onNodeWithTag(EDITOR_TITLE_TAG).assertIsFocused() }.isSuccess
            }
            // Ctrl+Shift+N: the other type, a list: its first item takes the focus
            press(Key.N, ctrl = true, shift = true)
            waitUntil(timeoutMillis = TIMEOUT) {
                model.editors.active.value?.state?.list?.focusedId != null
            }
            assertEquals(NoteType.LIST, model.editors.active.value!!.note.type)
            // (a new note still empty gives its place to the next one: no tab piles up)
            assertEquals(1, model.editors.tabs.value.size)
        }

    // --- The buttons of the column ---

    @Test
    fun theButtonNewNoteTellsItsShortcutAndOpensATab() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val model = showMainWindow(data)
            awaitCard(meeting)
            onNodeWithContentDescription("Nouvelle note (Ctrl+N)").performClick()
            waitUntil(timeoutMillis = TIMEOUT) { model.editors.active.value != null }
            awaitTag(EDITOR_TITLE_TAG)
            onNodeWithContentDescription("Fermer « Nouvelle note »").assertExists()
        }

    /** The label of a note, in its document: a right click offers to take it away, with "Undo". */
    @Test
    fun aLabelOfTheDocumentIsTakenAwayByItsMenuAndPutBackByUndo() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val model = showMainWindow(data)
            awaitCard(meeting)
            runOnIdle { model.openNote(note(meeting)) }
            awaitTag(EDITOR_TITLE_TAG)
            val label = note(meeting).note.labels.first()
            onNodeWithTag(EDITOR_LABEL_TAG + label).performMouseInput { rightClick() }
            onNodeWithText("Retirer").performClick()
            waitUntil(timeoutMillis = TIMEOUT) {
                label !in model.editors.active.value!!.note.labels
            }
            awaitText("Annuler")
            onNodeWithText("Annuler").performClick()
            waitUntil(timeoutMillis = TIMEOUT) { label in model.editors.active.value!!.note.labels }
        }

    // --- The buttons of the menu ---

    @Test
    fun thePlusOfTheLabelsCreatesALabel() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val model = showMainWindow(data)
            awaitCard(meeting)
            onNodeWithTag(NavigationTags.NEW_LABEL).performClick()
            onNodeWithText("Ajouter un libellé").assertIsDisplayed()
            onNode(hasSetTextAction() and !hasTestTag(SEARCH_FIELD_TAG)).performTextInput("Lecture")
            onNodeWithText("Enregistrer").performClick()
            waitUntil(timeoutMillis = TIMEOUT) { model.labels.value.any { it.value == "Lecture" } }
            awaitTag(NavigationTags.LABEL_PREFIX + "Lecture")
            // Still on the same screen: nothing was left for the management of the labels
            assertEquals(Screen.Overview, model.screen.value)
        }

    @Test
    fun theLabelsFoldToTheirHeaderAndTheChoiceIsKept() {
        val settings = SettingsStore.inMemory()
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val model = showMainWindow(data, settings = settings)
            awaitCard(meeting)
            val travel = NavigationTags.LABEL_PREFIX + SampleData.LABEL_TRAVEL
            val work = NavigationTags.LABEL_PREFIX + SampleData.LABEL_WORK
            onNodeWithTag(travel).assertIsDisplayed()
            onNodeWithContentDescription("Replier les libellés").performClick()
            waitUntil(timeoutMillis = TIMEOUT) { settings[AppSettings.LabelsFolded] }
            waitUntil(timeoutMillis = TIMEOUT) {
                onAllNodesWithTag(travel).fetchSemanticsNodes().isEmpty()
            }
            onAllNodesWithTag(work).assertCountEquals(0)
            // The rest of the menu stays; the label of the screen shown stays too
            onNodeWithTag(NavigationTags.ARCHIVED).assertIsDisplayed()
            runOnIdle { model.navigate(Screen.LabelNotes(SampleData.LABEL_WORK)) }
            awaitTag(work)
            onAllNodesWithTag(travel).assertCountEquals(0)
            onNodeWithContentDescription("Déplier les libellés").performClick()
            awaitTag(travel)
            assertFalse(settings[AppSettings.LabelsFolded])
            onNodeWithContentDescription("Replier les libellés").performClick()
            waitUntil(timeoutMillis = TIMEOUT) { settings[AppSettings.LabelsFolded] }
        }
        // A window opened later: folded from the start
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            showMainWindow(data, settings = settings)
            awaitCard(meeting)
            onAllNodesWithTag(NavigationTags.LABEL_PREFIX + SampleData.LABEL_TRAVEL)
                .assertCountEquals(0)
            onNodeWithContentDescription("Déplier les libellés").assertIsDisplayed()
        }
    }

    @Test
    fun theMenuOfALabelRenamesHidesDeletesAndLeadsToTheManagement() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val model = showMainWindow(data)
            awaitCard(meeting)
            val ideas = NavigationTags.LABEL_PREFIX + SampleData.LABEL_IDEAS
            // Rename
            onNodeWithTag(ideas).performMouseInput { rightClick() }
            onNodeWithText("Renommer").performClick()
            onNodeWithText("Modifier le libellé").assertIsDisplayed()
            onNode(hasSetTextAction() and !hasTestTag(SEARCH_FIELD_TAG))
                .performTextReplacement(SampleData.LABEL_IDEAS + " 2")
            onNodeWithText("Enregistrer").performClick()
            waitUntil(timeoutMillis = TIMEOUT) {
                model.labels.value.any { it.value == SampleData.LABEL_IDEAS + " 2" }
            }
            awaitTag(NavigationTags.LABEL_PREFIX + SampleData.LABEL_IDEAS + " 2")
            // Hide from home
            val travel = NavigationTags.LABEL_PREFIX + SampleData.LABEL_TRAVEL
            onNodeWithTag(travel).performMouseInput { rightClick() }
            onNodeWithText("Masquer de l'accueil").performClick()
            waitUntil(timeoutMillis = TIMEOUT) {
                SampleData.LABEL_TRAVEL in model.hiddenLabels.value
            }
            waitUntil(timeoutMillis = TIMEOUT) {
                onAllNodesWithTag(travel).fetchSemanticsNodes().isEmpty()
            }
            // Delete, once confirmed
            val work = NavigationTags.LABEL_PREFIX + SampleData.LABEL_WORK
            onNodeWithTag(work).performMouseInput { rightClick() }
            onNodeWithText("Supprimer").performClick()
            onNodeWithText("Supprimer « ${SampleData.LABEL_WORK} » ?").assertIsDisplayed()
            // Refused: the label stays
            onNodeWithText("Annuler").performClick()
            onNodeWithTag(work).assertIsDisplayed()
            onNodeWithTag(work).performMouseInput { rightClick() }
            onNodeWithText("Supprimer").performClick()
            onNodeWithText("Supprimer").performClick()
            waitUntil(timeoutMillis = TIMEOUT) {
                model.labels.value.none { it.value == SampleData.LABEL_WORK }
            }
            // The management of the labels
            onNodeWithTag(NavigationTags.LABEL_PREFIX + SampleData.LABEL_IDEAS + " 2")
                .performMouseInput { rightClick() }
            onNodeWithText("Modifier les libellés").performClick()
            waitUntil(timeoutMillis = TIMEOUT) { model.screen.value == Screen.Labels }
        }

    @Test
    fun theMenuKeyOpensTheMenuOfTheLabelWithTheFocus() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            showMainWindow(data)
            awaitCard(meeting)
            val travel = NavigationTags.LABEL_PREFIX + SampleData.LABEL_TRAVEL
            // Focused by a click; Shift+F10, as the menu key, opens its menu
            onNodeWithTag(travel).performSemanticsAction(SemanticsActions.RequestFocus)
            onNodeWithTag(travel).performKeyInput {
                withKeyDown(Key.ShiftLeft) { pressKey(Key.F10) }
            }
            onNodeWithText("Renommer").assertIsDisplayed()
            onNodeWithText("Modifier les libellés").assertIsDisplayed()
        }

    // --- Notes opened from outside the window ---

    /** The tray and a second launch with `--new-note`: a tab, on a screen of notes. */
    @Test
    fun aNewNoteFromOutsideOpensATabWhateverTheScreen() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val model = showMainWindow(data)
            awaitCard(meeting)
            runOnIdle { model.openNote(note(meeting)) }
            awaitTag(EDITOR_TITLE_TAG)
            val first = model.editors.active.value!!
            listOf(Screen.Settings, Screen.Labels, Screen.Archived, Screen.Deleted).forEach { screen
                ->
                runOnIdle { model.navigate(screen) }
                waitForIdle()
                val before = model.editors.tabs.value.size
                runOnIdle { model.newNoteFromOutside() }
                // A root screen (the overview), the tabs open stay
                waitUntil(timeoutMillis = TIMEOUT) { model.editors.tabs.value.size == before + 1 }
                assertEquals(Screen.Overview, model.screen.value)
                assertEquals(NoteType.NOTE, model.editors.active.value!!.note.type)
                awaitTag(EDITOR_TITLE_TAG)
                // Closed empty, the next one takes its place
                runOnIdle { model.editors.closeActive() }
            }
            assertTrue(first in model.editors.tabs.value)
        }

    /** On a label, the new note has the label, as Ctrl+N does (the screen is a root one). */
    @Test
    fun aNewNoteFromOutsideOnALabelHasTheLabel() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val model = showMainWindow(data)
            awaitCard(meeting)
            runOnIdle { model.navigate(Screen.LabelNotes(SampleData.LABEL_WORK)) }
            runOnIdle { model.newNoteFromOutside() }
            waitUntil(timeoutMillis = TIMEOUT) { model.editors.active.value != null }
            assertEquals(Screen.LabelNotes(SampleData.LABEL_WORK), model.screen.value)
            assertEquals(listOf(SampleData.LABEL_WORK), model.editors.active.value!!.note.labels)
        }

    /**
     * The notification of a reminder: the note in a tab, in front of the devices as of the notes.
     */
    @Test
    fun theNoteOfAReminderOpensInATabWhateverTheScreen() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val model = showMainWindow(data)
            awaitCard(meeting)
            runOnIdle { model.navigate(Screen.Settings) }
            waitForIdle()
            runOnIdle { model.openReminderNote(readings) }
            waitUntil(timeoutMillis = TIMEOUT) { model.editors.active.value?.noteId == readings }
            assertTrue(model.screen.value.hasNoteList)
            awaitTag(EDITOR_TITLE_TAG)
            // Another one, from the archived notes: the tabs add up
            runOnIdle { model.navigate(Screen.Archived) }
            runOnIdle { model.openReminderNote(meeting) }
            waitUntil(timeoutMillis = TIMEOUT) { model.editors.active.value?.noteId == meeting }
            assertEquals(listOf(readings, meeting), model.editors.tabs.value.map { it.noteId })
            // A note that doesn't exist: said, nothing opens
            runOnIdle { model.openReminderNote("n'existe-pas") }
            awaitText("Impossible de trouver la note", substring = true)
            assertEquals(2, model.editors.tabs.value.size)
        }

    /** A hidden note: its password first, then the hidden notes show its tab. */
    @Test
    fun theNoteOfAReminderThatIsHiddenAsksForThePasswordFirst() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val auth = FakeAuthenticator()
            val lock = NotesLock(auth, LockSettingsStore.inMemory())
            val model = showMainWindow(data, lock = lock)
            awaitCard(meeting)
            runOnIdle { model.navigate(Screen.Settings) }
            waitForIdle()
            runOnIdle { model.openReminderNote(codes) }
            waitUntil(timeoutMillis = TIMEOUT) { model.editors.active.value?.noteId == codes }
            assertEquals(Screen.HiddenNotes(), model.screen.value)
            assertEquals(1, auth.asked.size)
            awaitTag(EDITOR_TITLE_TAG)
        }

    /** The window of `--open-note` and `--new-note`, opened on a screen of the settings. */
    @Test
    fun theWindowOpenedOnTheSettingsShowsTheNoteAskedByItsLaunch() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val actions = Channel<(MainModel) -> Unit>(Channel.UNLIMITED)
            setContent {
                NotesApp(
                    darkTheme = false,
                    storage = data.storage,
                    showSettings = true,
                    openNote = readings,
                    actions = actions.receiveAsFlow(),
                )
            }
            awaitTag(EDITOR_TITLE_TAG)
            actions.trySend(MainModel::newNoteFromOutside)
            waitUntil(timeoutMillis = TIMEOUT) {
                onAllNodesWithTag(EDITOR_ACTIVE_TAB_TAG).fetchSemanticsNodes().isNotEmpty()
            }
            onAllNodesWithTag(EDITOR_TAB_TAG).assertCountEquals(1)
        }
}

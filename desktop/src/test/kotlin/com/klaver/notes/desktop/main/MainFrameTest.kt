package com.klaver.notes.desktop.main

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.test.withKeyDown
import androidx.compose.ui.unit.Dp
import com.klaver.notes.desktop.APP_ROOT_TAG
import com.klaver.notes.desktop.ardoise.ArdoiseDimens
import com.klaver.notes.desktop.data.SampleData
import com.klaver.notes.desktop.editor.EDITOR_TITLE_TAG
import com.klaver.notes.desktop.editor.awaitTag
import com.klaver.notes.desktop.settings.SETTINGS_SCREEN_TAG
import com.klaver.notes.shared.model.NoteType
import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * The frame of the window (nouveau design, sous-étape 04), rendered off screen on the sample notes:
 * the menu on the left and where each of its rows leads, the list of the notes and the editor of
 * the tab shown side by side, the screens in place of both, and what a narrower window does.
 */
@OptIn(ExperimentalTestApi::class)
class MainFrameTest {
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
    private val shopping = MainTestData.id("Courses de la semaine")
    private val suitcase = MainTestData.id("Valise d'été")

    /** The rows of the menu that show a screen, with it, and how many notes each one counts. */
    private val rows =
        listOf(
            NavigationTags.NOTES to Screen.Overview,
            NavigationTags.LISTS to Screen.Overview,
            NavigationTags.REMINDERS to Screen.Reminders,
            NavigationTags.LABEL_PREFIX + SampleData.LABEL_TRAVEL to
                Screen.LabelNotes(SampleData.LABEL_TRAVEL),
            NavigationTags.LABEL_PREFIX + SampleData.LABEL_WORK to
                Screen.LabelNotes(SampleData.LABEL_WORK),
            NavigationTags.ARCHIVED to Screen.Archived,
            NavigationTags.DELETED to Screen.Deleted,
            NavigationTags.SETTINGS to Screen.Settings,
        )

    @Test
    fun eachRowOfTheMenuShowsItsScreenAndIsTheOneSelected() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val model = showMainWindow(data)
            awaitCard(meeting)
            rows.forEach { (tag, screen) ->
                onNodeWithTag(tag).performClick()
                waitUntil(timeoutMillis = TIMEOUT) { model.screen.value == screen }
                if (tag == NavigationTags.LISTS) {
                    assertEquals(NoteType.LIST, model.overviewType.value)
                } else if (tag == NavigationTags.NOTES) {
                    assertEquals(NoteType.NOTE, model.overviewType.value)
                }
                onNodeWithTag(tag).assertIsSelected()
                rows
                    .filter { it.first != tag }
                    .forEach { onNodeWithTag(it.first).assertIsNotSelected() }
            }
            // "Back" only where the menu has no row: the management of the labels
            onNodeWithTag(NavigationTags.EDIT_LABELS).performClick()
            waitUntil(timeoutMillis = TIMEOUT) { model.screen.value == Screen.Labels }
            rows.forEach { onNodeWithTag(it.first).assertIsNotSelected() }
            onAllNodesWithContentDescription("Retour").assertCountEquals(1)
            rows.dropLast(1).forEach { (tag, screen) ->
                onNodeWithTag(tag).performClick()
                waitUntil(timeoutMillis = TIMEOUT) { model.screen.value == screen }
                onAllNodesWithContentDescription("Retour").assertCountEquals(0)
            }
        }

    @Test
    fun theRowsCountTheirNotes() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val model = showMainWindow(data)
            awaitCard(meeting)
            val summary = model.overview.value
            onNodeWithTag(NavigationTags.NOTES)
                .assertTextEquals("Notes", summary.counts.getValue(NoteType.NOTE).toString())
            onNodeWithTag(NavigationTags.LISTS)
                .assertTextEquals("Listes", summary.counts.getValue(NoteType.LIST).toString())
            assertTrue(summary.reminderCount > 0)
            onNodeWithTag(NavigationTags.REMINDERS)
                .assertTextEquals("Rappels", summary.reminderCount.toString())
            onNodeWithTag(NavigationTags.LABEL_PREFIX + SampleData.LABEL_TRAVEL)
                .assertTextEquals(
                    SampleData.LABEL_TRAVEL,
                    summary.labelCounts.getValue(SampleData.LABEL_TRAVEL).toString(),
                )
            // A label without notes: no count
            onNodeWithTag(NavigationTags.LABEL_PREFIX + SampleData.LABEL_UNUSED)
                .assertTextEquals(SampleData.LABEL_UNUSED)
        }

    @Test
    fun aWideWindowShowsTheMenuTheListAndTheEditorSideBySide() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val model = showMainWindow(data)
            awaitCard(meeting)
            assertWidth(ArdoiseDimens.sideWidth, onNodeWithTag(NavigationTags.MENU))
            // No tab: the list takes the whole width left
            val list = onNodeWithTag(NOTES_LIST_TAG).getBoundsInRoot()
            assertEquals(ArdoiseDimens.sideWidth.value, list.left.value, 1f)
            onNodeWithTag(NOTE_CARD_TAG + meeting).performClick()
            awaitTag(EDITOR_TITLE_TAG)
            // The list of the width of the maquette, the editor beside it
            assertWidth(ArdoiseDimens.listPaneWidth, onNodeWithTag(NOTES_LIST_TAG))
            awaitCard(meeting)
            val editor = onNodeWithTag(EDITOR_TITLE_TAG).getBoundsInRoot()
            assertTrue(editor.left >= ArdoiseDimens.sideWidth + ArdoiseDimens.listPaneWidth)
            assertNotNull(model.editors.active.value)
        }

    @Test
    fun theSettingsTakeThePlaceOfTheListAndTheEditorThenTheTabComesBack() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val model = showMainWindow(data)
            awaitCard(meeting)
            onNodeWithTag(NOTE_CARD_TAG + meeting).performClick()
            awaitTag(EDITOR_TITLE_TAG)
            val tab = model.editors.active.value!!
            onNodeWithTag(NavigationTags.SETTINGS).performClick()
            awaitTag(SETTINGS_SCREEN_TAG)
            onAllNodesWithTag(EDITOR_TITLE_TAG).assertCountEquals(0)
            onAllNodesWithTag(NOTES_LIST_TAG).assertCountEquals(0)
            onNodeWithTag(NavigationTags.MENU).assertIsDisplayed()
            assertEquals(tab, model.editors.active.value)
            onNodeWithTag(NavigationTags.NOTES).performClick()
            awaitTag(EDITOR_TITLE_TAG)
            awaitCard(meeting)
            assertEquals(tab, model.editors.active.value)
        }

    /** Ctrl+W closes the tab shown; "Back" (Alt+←) changes the screen only; Escape leaves it. */
    @Test
    fun ctrlWClosesTheTabShownAndBackAndEscapeLeaveItOpen() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val model = showMainWindow(data)
            awaitCard(meeting)
            onNodeWithTag(NavigationTags.LABEL_PREFIX + SampleData.LABEL_WORK).performClick()
            waitUntil(timeoutMillis = TIMEOUT) {
                model.screen.value == Screen.LabelNotes(SampleData.LABEL_WORK)
            }
            awaitCard(meeting)
            onNodeWithTag(NOTE_CARD_TAG + meeting).performClick()
            awaitTag(EDITOR_TITLE_TAG)
            val root = onNodeWithTag(APP_ROOT_TAG)
            root.performKeyInput { withKeyDown(Key.AltLeft) { pressKey(Key.DirectionLeft) } }
            waitUntil(timeoutMillis = TIMEOUT) { model.screen.value == Screen.Overview }
            assertNotNull(model.editors.active.value)
            onNodeWithTag(EDITOR_TITLE_TAG).assertIsDisplayed()
            // Escape: nothing to close, the tab stays
            root.performKeyInput { pressKey(Key.Escape) }
            waitForIdle()
            assertNotNull(model.editors.active.value)
            root.performKeyInput { withKeyDown(Key.CtrlLeft) { pressKey(Key.W) } }
            waitUntil(timeoutMillis = TIMEOUT) { model.editors.active.value == null }
            onAllNodesWithTag(EDITOR_TITLE_TAG).assertCountEquals(0)
            assertEquals(Screen.Overview, model.screen.value)
        }

    /**
     * Narrower than the menu and two columns of the width of the list: the menu folds to its icons
     * (names as tooltips and for the screen readers); the list and the editor stay side by side.
     */
    @Test
    fun aNarrowerWindowFoldsTheMenuToItsIcons() =
        runDesktopComposeUiTest(FOLDED_WIDTH, WINDOW_HEIGHT) {
            val model = showMainWindow(data)
            awaitCard(meeting)
            assertWidth(COMPACT_MENU_WIDTH, onNodeWithTag(NavigationTags.MENU))
            onNode(hasContentDescription("Listes") and hasTestTag(NavigationTags.LISTS))
                .performClick()
            awaitCard(shopping)
            assertEquals(NoteType.LIST, model.overviewType.value)
            onNodeWithTag(NavigationTags.LISTS).assertIsSelected()
            onNodeWithTag(NOTE_CARD_TAG + shopping).performClick()
            awaitTag(EDITOR_TITLE_TAG)
            awaitCard(shopping)
            assertWidth(ArdoiseDimens.listPaneWidth, onNodeWithTag(NOTES_LIST_TAG))
        }

    /**
     * Too narrow for the list and the editor side by side: the editor takes the place of the list;
     * a row of the menu puts the list in front (the tab stays open), a note opened gives the editor
     * back, and its tab closed gives the list back.
     */
    @Test
    fun aNarrowWindowShowsTheEditorInPlaceOfTheList() =
        runDesktopComposeUiTest(NARROW_WIDTH, WINDOW_HEIGHT) {
            val model = showMainWindow(data)
            awaitCard(meeting)
            onNodeWithTag(NOTE_CARD_TAG + meeting).performClick()
            awaitTag(EDITOR_TITLE_TAG)
            awaitNoCard(meeting)
            onNodeWithTag(NavigationTags.MENU).assertIsDisplayed()
            // The archived notes in front, the tab kept
            onNodeWithTag(NavigationTags.ARCHIVED).performClick()
            awaitCard(suitcase)
            onAllNodesWithTag(EDITOR_TITLE_TAG).assertCountEquals(0)
            assertNotNull(model.editors.active.value)
            // A note opened: its editor in front
            onNodeWithTag(NOTE_CARD_TAG + suitcase).performClick()
            awaitTag(EDITOR_TITLE_TAG)
            awaitNoCard(suitcase)
            assertEquals(2, model.editors.tabs.value.size)
            // Its tab closed: the one before it (in front); closed too, the list
            onNodeWithTag(APP_ROOT_TAG).performKeyInput {
                withKeyDown(Key.CtrlLeft) { pressKey(Key.W) }
            }
            waitUntil(timeoutMillis = TIMEOUT) { model.editors.tabs.value.size == 1 }
            awaitTag(EDITOR_TITLE_TAG)
            onNodeWithTag(APP_ROOT_TAG).performKeyInput {
                withKeyDown(Key.CtrlLeft) { pressKey(Key.W) }
            }
            waitUntil(timeoutMillis = TIMEOUT) { model.editors.active.value == null }
            awaitCard(suitcase)
            assertNull(model.editors.active.value)
        }

    /**
     * In a narrow window, the folded menu has a row for the open tabs, above Notes: it gives the
     * editor back on the tab shown before, and is the row selected while the editor is in front
     * (the menu says what is on screen, the list or the editor). None without a tab.
     */
    @Test
    fun aNarrowWindowHasARowOfTheMenuForTheTabs() =
        runDesktopComposeUiTest(NARROW_WIDTH, WINDOW_HEIGHT) {
            val model = showMainWindow(data)
            awaitCard(meeting)
            onAllNodesWithTag(NavigationTags.TABS).assertCountEquals(0)
            onNodeWithTag(NOTE_CARD_TAG + meeting).performClick()
            awaitTag(EDITOR_TITLE_TAG)
            // The editor in front: its row selected, not the one of the notes
            onNodeWithTag(NavigationTags.TABS).assertIsSelected()
            onNodeWithTag(NavigationTags.NOTES).assertIsNotSelected()
            // Back to the home screen: the list in front, the tab behind it
            onNodeWithTag(NavigationTags.NOTES).performClick()
            awaitCard(meeting)
            onAllNodesWithTag(EDITOR_TITLE_TAG).assertCountEquals(0)
            onNodeWithTag(NavigationTags.TABS).assertIsNotSelected()
            onNodeWithTag(NavigationTags.NOTES).assertIsSelected()
            onNodeWithTag(NavigationTags.TABS).performClick()
            awaitTag(EDITOR_TITLE_TAG)
            awaitNoCard(meeting)
            onNodeWithTag(NavigationTags.TABS).assertIsSelected()
            assertEquals(listOf(meeting), model.editors.tabs.value.map { it.noteId })
            // Its tab closed: no tab left, no row
            onNodeWithTag(APP_ROOT_TAG).performKeyInput {
                withKeyDown(Key.CtrlLeft) { pressKey(Key.W) }
            }
            awaitCard(meeting)
            onAllNodesWithTag(NavigationTags.TABS).assertCountEquals(0)
        }

    /** From a screen without a list (the settings), the row of the tabs leads to them too. */
    @Test
    fun theRowOfTheTabsLeadsToThemFromTheSettings() =
        runDesktopComposeUiTest(NARROW_WIDTH, WINDOW_HEIGHT) {
            val model = showMainWindow(data)
            awaitCard(meeting)
            onNodeWithTag(NOTE_CARD_TAG + meeting).performClick()
            awaitTag(EDITOR_TITLE_TAG)
            onNodeWithTag(NavigationTags.SETTINGS).performClick()
            awaitTag(SETTINGS_SCREEN_TAG)
            onNodeWithTag(NavigationTags.TABS).assertIsNotSelected().performClick()
            awaitTag(EDITOR_TITLE_TAG)
            assertEquals(Screen.Overview, model.screen.value)
            onNodeWithTag(NavigationTags.TABS).assertIsSelected()
        }

    /**
     * The list and the editor side by side, the menu folded or not: the tabs are on screen, no row
     * for them.
     */
    @Test
    fun noRowOfTheTabsWhileTheListAndTheEditorAreSideBySide() {
        for (width in listOf(WINDOW_WIDTH, FOLDED_WIDTH)) {
            runDesktopComposeUiTest(width, WINDOW_HEIGHT) {
                showMainWindow(data)
                awaitCard(meeting)
                onNodeWithTag(NOTE_CARD_TAG + meeting).performClick()
                awaitTag(EDITOR_TITLE_TAG)
                onNodeWithTag(NavigationTags.NOTES).performClick()
                awaitCard(meeting)
                onAllNodesWithTag(NavigationTags.TABS).assertCountEquals(0)
            }
        }
    }

    /**
     * Ctrl+W closes the tab that is on screen: in a narrow window with the list in front of the
     * editor, the tab behind it is not seen, so it stays open (11, rapport de revue, remarque 5).
     */
    @Test
    fun ctrlWLeavesTheTabAloneWhileTheListIsInFrontOfTheEditor() =
        runDesktopComposeUiTest(NARROW_WIDTH, WINDOW_HEIGHT) {
            val model = showMainWindow(data)
            awaitCard(meeting)
            onNodeWithTag(NOTE_CARD_TAG + meeting).performClick()
            awaitTag(EDITOR_TITLE_TAG)
            onNodeWithTag(NavigationTags.ARCHIVED).performClick()
            awaitCard(suitcase)
            onAllNodesWithTag(EDITOR_TITLE_TAG).assertCountEquals(0)
            onNodeWithTag(APP_ROOT_TAG).performKeyInput {
                withKeyDown(Key.CtrlLeft) { pressKey(Key.W) }
            }
            waitForIdle()
            assertEquals(listOf(meeting), model.editors.tabs.value.map { it.noteId })
            // The editor back in front (a note opened): Ctrl+W closes its tab again
            onNodeWithTag(NOTE_CARD_TAG + suitcase).performClick()
            awaitTag(EDITOR_TITLE_TAG)
            onNodeWithTag(APP_ROOT_TAG).performKeyInput {
                withKeyDown(Key.CtrlLeft) { pressKey(Key.W) }
            }
            waitUntil(timeoutMillis = TIMEOUT) { model.editors.tabs.value.size == 1 }
            assertEquals(listOf(meeting), model.editors.tabs.value.map { it.noteId })
        }

    private fun assertWidth(expected: Dp, node: SemanticsNodeInteraction) {
        val bounds = node.getBoundsInRoot()
        assertEquals(expected.value, (bounds.right - bounds.left).value, 1f)
    }

    private companion object {
        /** The menu folds, the list and the editor still side by side. */
        const val FOLDED_WIDTH = 960

        /** The editor in place of the list. */
        const val NARROW_WIDTH = 720
    }
}

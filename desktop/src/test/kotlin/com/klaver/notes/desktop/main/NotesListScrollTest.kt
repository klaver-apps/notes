package com.klaver.notes.desktop.main

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import com.klaver.notes.desktop.LocalWindowTitle
import com.klaver.notes.desktop.NotesWindow
import com.klaver.notes.desktop.editor.EDITOR_TITLE_TAG
import com.klaver.notes.desktop.editor.awaitTag
import com.klaver.notes.desktop.editor.closeShownTab
import com.klaver.notes.shared.model.Note
import java.util.Locale
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * The column of the notes keeps its scroll while a note is open in its place (narrow window) and
 * has a scrollbar; the title of the window names the note shown.
 */
@OptIn(ExperimentalTestApi::class)
class NotesListScrollTest {
    private lateinit var defaultLocale: Locale
    private lateinit var data: MainTestData

    @Before
    fun setUp() {
        defaultLocale = Locale.getDefault()
        Locale.setDefault(Locale.FRANCE)
        data = MainTestData()
        // Enough notes for the column to scroll a long way
        runBlocking {
            repeat(EXTRA_NOTES) {
                data.database.createNote(Note(title = "Note $it", body = "Texte"))
            }
        }
    }

    @After
    fun tearDown() {
        Locale.setDefault(defaultLocale)
        data.close()
    }

    private val meeting = MainTestData.id("Réunion d'équipe")

    private val isCard =
        SemanticsMatcher("is a card") {
            it.config.getOrNull(SemanticsProperties.TestTag)?.startsWith(NOTE_CARD_TAG) == true
        }

    /** The first card wholly in view, by its identity, and its top. */
    private fun ComposeUiTest.firstCardInView(): Pair<String, Float> {
        val list = onNodeWithTag(NOTES_LIST_TAG).getBoundsInRoot()
        return onAllNodes(isCard)
            .fetchSemanticsNodes()
            .map { it.config[SemanticsProperties.TestTag] to it.boundsInRoot }
            .filter { (_, bounds) -> bounds.top >= list.top.value && bounds.height > 0f }
            .minBy { (_, bounds) -> bounds.top }
            .let { (tag, bounds) -> tag.removePrefix(NOTE_CARD_TAG) to bounds.top }
    }

    /**
     * In a window where the editor takes the place of the list: a note opened from far down the
     * list, then the list back (its row of the menu), the list is where it was, not at the top.
     */
    @Test
    fun theListIsWhereItWasLeftAfterANoteOpenedInItsPlace() =
        runDesktopComposeUiTest(NARROW_WIDTH, WINDOW_HEIGHT) {
            showMainWindow(data)
            onNodeWithTag(NOTES_LIST_TAG).performSemanticsAction(SemanticsActions.ScrollBy) {
                it(0f, 2000f)
            }
            waitForIdle()
            val (id, top) = firstCardInView()
            onNodeWithTag(NOTE_CARD_TAG + id).performClick()
            awaitTag(EDITOR_TITLE_TAG)
            awaitNoCard(id)
            onNodeWithTag(NavigationTags.NOTES).performClick()
            waitForIdle()
            val shown = onAllNodesWithTag(NOTE_CARD_TAG + id).fetchSemanticsNodes()
            assertTrue(
                "The card of $id is not in the list any more: back at the top",
                shown.isNotEmpty(),
            )
            assertEquals(top, shown.single().boundsInRoot.top, 1f)
        }

    /** A column longer than the window has a scrollbar. */
    @Test
    fun aLongColumnHasAScrollbar() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            showMainWindow(data)
            awaitTag(NOTES_SCROLLBAR_TAG)
        }

    /**
     * The title of the window (the task bar, Alt+Tab) names the note of the editor shown, and only
     * the app without one.
     */
    @Test
    fun theTitleOfTheWindowNamesTheNoteShown() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            var title = ""
            lateinit var model: MainModel
            setContent {
                val scope = rememberCoroutineScope()
                model = remember { MainModel(data.database, scope, clock = { data.now }) }
                CompositionLocalProvider(LocalWindowTitle provides { title = it }) {
                    NotesWindow(false, model, thumbnails = null)
                }
            }
            waitUntil(timeoutMillis = TIMEOUT) { model.notes.value != null }
            waitForIdle()
            assertEquals("Notes", title)
            awaitCard(meeting)
            onNodeWithTag(NOTE_CARD_TAG + meeting).performClick()
            awaitTag(EDITOR_TITLE_TAG)
            waitUntil(timeoutMillis = TIMEOUT) { title == "Réunion d'équipe — Notes" }
            // Another screen in place of the editor: the app alone
            onNodeWithTag(NavigationTags.SETTINGS).performClick()
            waitUntil(timeoutMillis = TIMEOUT) { title == "Notes" }
            onNodeWithTag(NavigationTags.NOTES).performClick()
            waitUntil(timeoutMillis = TIMEOUT) { title == "Réunion d'équipe — Notes" }
            closeShownTab()
            waitUntil(timeoutMillis = TIMEOUT) { title == "Notes" }
        }

    private companion object {
        const val EXTRA_NOTES = 40

        /** The editor in place of the list (as `MainFrameTest`). */
        const val NARROW_WIDTH = 720
    }
}

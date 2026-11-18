package com.klaver.notes.desktop.editor

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import com.klaver.notes.desktop.main.MainTestData
import com.klaver.notes.desktop.main.TIMEOUT
import com.klaver.notes.desktop.main.WINDOW_HEIGHT
import com.klaver.notes.desktop.main.WINDOW_WIDTH
import com.klaver.notes.desktop.main.awaitText
import com.klaver.notes.shared.model.Note
import com.klaver.notes.shared.model.NoteItem
import com.klaver.notes.shared.model.NoteType
import java.util.Locale
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * The scroll of the editor: kept by each tab while another is shown, the progress of a list in the
 * toolbar once the one under the title scrolled away, the scrollbar of the note.
 */
@OptIn(ExperimentalTestApi::class)
class EditorScrollTest {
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

    private val readings = MainTestData.id("Lectures")

    private fun create(note: Note): String = runBlocking { data.database.createNote(note).id }

    private fun ComposeUiTest.editorScroll(): Float =
        onNodeWithTag(EDITOR_CONTENT_TAG)
            .fetchSemanticsNode()
            .config[SemanticsProperties.VerticalScrollAxisRange]
            .value()

    private fun ComposeUiTest.scrollEditorBy(pixels: Float) {
        onNodeWithTag(EDITOR_CONTENT_TAG).performSemanticsAction(SemanticsActions.ScrollBy) {
            it(0f, pixels)
        }
        waitForIdle()
    }

    /**
     * A tab shown again (clicked) is where it was left, not at the top: its text takes the focus,
     * but its cursor (at the start, never placed) doesn't bring the note back to it.
     */
    @Test
    fun aTabShownAgainKeepsItsScroll() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val long =
                create(Note(title = "Longue", body = (1..150).joinToString("\n") { "Ligne $it" }))
            val model =
                showEditorWindow(data) { it.openNote(runBlocking { data.database.note(long) }!!) }
            awaitTag(EDITOR_TITLE_TAG)
            scrollEditorBy(1500f)
            val scrolled = editorScroll()
            assertTrue("The note didn't scroll: $scrolled", scrolled > 1000f)
            // Another note in a tab, then the first tab clicked
            runOnIdle { model.openNote(runBlocking { data.database.note(readings) }!!) }
            waitUntil(timeoutMillis = TIMEOUT) { model.editors.active.value?.noteId == readings }
            awaitText("Lectures")
            onAllNodesWithTag(EDITOR_TAB_TAG)[0].performClick()
            waitUntil(timeoutMillis = TIMEOUT) { model.editors.active.value?.noteId == long }
            waitForIdle()
            assertEquals(scrolled, editorScroll(), 1f)
        }

    /**
     * As on Android (`updateCompactHeader`): the progress under the title scrolled away, the
     * toolbar shows it; scrolled back, it goes.
     */
    @Test
    fun theProgressOfAListGoesInTheToolbarOnceItScrolledAway() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val items = (1..40).map { NoteItem("Élément $it", checked = it <= 10) }
            val list = create(Note(type = NoteType.LIST, title = "Courses", items = items))
            showEditorWindow(data) { it.openNote(runBlocking { data.database.note(list) }!!) }
            awaitTag(EDITOR_TITLE_TAG)
            val inToolbar =
                hasContentDescription("10 éléments cochés sur 40") and
                    hasAnyAncestor(hasTestTag(EDITOR_TOOLBAR_TAG))
            waitForIdle()
            assertEquals(0, onAllNodes(inToolbar).fetchSemanticsNodes().size)
            scrollEditorBy(600f)
            waitUntil(timeoutMillis = TIMEOUT) {
                onAllNodes(inToolbar).fetchSemanticsNodes().size == 1
            }
            // With the name of the list on its left (the tab bar has it too, not the toolbar)
            onAllNodes(hasText("Courses") and hasAnyAncestor(hasTestTag(EDITOR_TOOLBAR_TAG)))
                .assertCountEquals(1)
            scrollEditorBy(-600f)
            waitUntil(timeoutMillis = TIMEOUT) {
                onAllNodes(inToolbar).fetchSemanticsNodes().isEmpty()
            }
        }

    /** A note longer than the panel has a scrollbar; a short one none. */
    @Test
    fun aLongNoteHasAScrollbar() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val long =
                create(Note(title = "Longue", body = (1..150).joinToString("\n") { "Ligne $it" }))
            val model =
                showEditorWindow(data) { it.openNote(runBlocking { data.database.note(long) }!!) }
            awaitTag(EDITOR_TITLE_TAG)
            awaitTag(EDITOR_SCROLLBAR_TAG)
            val short = create(Note(title = "Courte", body = "Une ligne"))
            runOnIdle { model.openNote(runBlocking { data.database.note(short) }!!) }
            waitUntil(timeoutMillis = TIMEOUT) { model.editors.active.value?.noteId == short }
            waitUntil(timeoutMillis = TIMEOUT) {
                onAllNodesWithTag(EDITOR_SCROLLBAR_TAG, useUnmergedTree = true)
                    .fetchSemanticsNodes()
                    .isEmpty()
            }
        }
}

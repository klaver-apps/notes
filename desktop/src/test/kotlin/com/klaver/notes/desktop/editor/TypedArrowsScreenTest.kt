package com.klaver.notes.desktop.editor

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.test.withKeyDown
import androidx.compose.ui.text.TextRange
import com.klaver.notes.desktop.editor.list.LIST_ITEM_TAG
import com.klaver.notes.desktop.editor.list.LIST_TAG
import com.klaver.notes.desktop.main.MainModel
import com.klaver.notes.desktop.main.MainTestData
import com.klaver.notes.desktop.main.TIMEOUT
import com.klaver.notes.desktop.main.WINDOW_HEIGHT
import com.klaver.notes.desktop.main.WINDOW_WIDTH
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
 * The aliases of the arrows typed with the keyboard in the editor (`TypedArrows` of :shared): in
 * the title, the text and an item of a list, `->` becomes `→` at the `>`; Ctrl+Z gives back what
 * was typed; a paste (Ctrl+V) keeps its aliases.
 */
@OptIn(ExperimentalTestApi::class)
class TypedArrowsScreenTest {
    private lateinit var defaultLocale: Locale
    private lateinit var data: MainTestData

    @Before
    fun setUp() {
        defaultLocale = Locale.getDefault()
        Locale.setDefault(Locale.FRANCE)
        data = MainTestData(empty = true)
    }

    @After
    fun tearDown() {
        Locale.setDefault(defaultLocale)
        data.close()
    }

    private fun create(note: Note): String = runBlocking { data.database.createNote(note).id }

    private fun stored(id: String): Note = runBlocking { data.database.note(id)!!.note }

    private fun ComposeUiTest.open(id: String, clipboard: FakeClipboard = FakeClipboard()) =
        showEditorWindow(data, clipboard = clipboard) {
                it.openNote(runBlocking { data.database.note(id) }!!)
            }
            .also { awaitTag(EDITOR_TITLE_TAG) }

    private fun ComposeUiTest.leave(model: MainModel) {
        closeShownTab()
        waitForIdle()
        assertTrue(model.writes.awaitAll(TIMEOUT))
    }

    private val MainModel.editor: NoteEditorState
        get() = editors.active.value!!.state

    /** [text] typed in the field, one key after the other. */
    private fun SemanticsNodeInteraction.type(text: String) {
        text.forEach { performTextInput(it.toString()) }
    }

    private fun SemanticsNodeInteraction.ctrl(key: Key) = performKeyInput {
        withKeyDown(Key.CtrlLeft) { pressKey(key) }
    }

    @Test
    fun anAliasTypedInTheTextBecomesItsArrowAndCtrlZGivesItBack() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val id = create(Note(title = "Trajet", body = "Paris"))
            val model = open(id)
            val body = onNodeWithTag(EDITOR_BODY_TAG)
            body.performTextInputSelection(TextRange(5))
            body.type(" -")
            assertEquals("Paris -", model.editor.body.text)
            body.type(">")
            waitForIdle()
            assertEquals("Paris →", model.editor.body.text)
            assertEquals(TextRange(7), model.editor.body.selection)
            body.ctrl(Key.Z)
            waitForIdle()
            assertEquals("Paris ->", model.editor.body.text)
            assertEquals(TextRange(8), model.editor.body.selection)
            body.ctrl(Key.Z)
            waitForIdle()
            // What was typed, as the editor groups it (after a space, a pause of a second makes
            // two steps)
            assertTrue(model.editor.body.text, model.editor.body.text in setOf("Paris ", "Paris -"))
            body.performTextInputSelection(TextRange(model.editor.body.text.length))
            body.type(" <-> Lyon <=>")
            waitForIdle()
            assertTrue(model.editor.body.text, model.editor.body.text.endsWith(" ↔ Lyon ⇔"))
            val shown = model.editor.body.text
            leave(model)
            assertEquals(shown, stored(id).body)
        }

    @Test
    fun anAliasTypedInTheTitleBecomesItsArrow() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val id = create(Note(title = "Aller", body = "Texte"))
            val model = open(id)
            val title = onNodeWithTag(EDITOR_TITLE_TAG)
            title.performTextInputSelection(TextRange(5))
            title.type(" => retour")
            waitForIdle()
            assertEquals("Aller ⇒ retour", model.editor.title.text)
            leave(model)
            assertEquals("Aller ⇒ retour", stored(id).title)
        }

    @Test
    fun anAliasTypedInAnItemBecomesItsArrowAndCtrlZGivesItBack() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val id =
                create(
                    Note(
                        type = NoteType.LIST,
                        title = "Courses",
                        items = listOf(NoteItem("Pain"), NoteItem("Lait")),
                    )
                )
            val model = open(id)
            awaitTag(LIST_TAG)
            val list = model.editor.list!!
            val bread = list.rows[0].id
            val item = onNodeWithTag(LIST_ITEM_TAG + bread)
            item.performClick()
            item.performKeyInput { pressKey(Key.MoveEnd) }
            item.type(" <-")
            waitForIdle()
            assertEquals("Pain ←", list.field(bread).text)
            item.type(">")
            waitForIdle()
            assertEquals("Pain ↔", list.field(bread).text)
            item.ctrl(Key.Z)
            waitForIdle()
            assertEquals("Pain ←>", list.rows[0].body)
            leave(model)
            assertEquals(listOf("Pain ←>", "Lait"), stored(id).items.map { it.body })
        }

    @Test
    fun aPasteKeepsItsAliases() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val clipboard = FakeClipboard()
            val id =
                create(
                    Note(
                        type = NoteType.LIST,
                        title = "a-",
                        items = listOf(NoteItem("Pain -")),
                    )
                )
            val model = open(id, clipboard)
            awaitTag(LIST_TAG)
            // One character pasted after "-", in the title and in an item
            clipboard.text = ">"
            val title = onNodeWithTag(EDITOR_TITLE_TAG)
            title.performTextInputSelection(TextRange(2))
            title.ctrl(Key.V)
            waitForIdle()
            assertEquals("a->", model.editor.title.text)
            val list = model.editor.list!!
            val bread = list.rows[0].id
            val item = onNodeWithTag(LIST_ITEM_TAG + bread)
            item.performClick()
            item.performKeyInput { pressKey(Key.MoveEnd) }
            item.ctrl(Key.V)
            waitForIdle()
            assertEquals("Pain ->", list.field(bread).text)
            // An alias pasted whole
            clipboard.text = " <=>"
            item.ctrl(Key.V)
            waitForIdle()
            assertEquals("Pain -> <=>", list.field(bread).text)
            leave(model)
            assertEquals("a->", stored(id).title)
            assertEquals(listOf("Pain -> <=>"), stored(id).items.map { it.body })
        }

    @Test
    fun aPasteInTheTextKeepsItsAliases() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val clipboard = FakeClipboard()
            val id = create(Note(title = "Trajet", body = "Paris -"))
            val model = open(id, clipboard)
            clipboard.text = ">"
            val body = onNodeWithTag(EDITOR_BODY_TAG)
            body.performTextInputSelection(TextRange(7))
            body.ctrl(Key.V)
            waitForIdle()
            assertEquals("Paris ->", model.editor.body.text)
            leave(model)
            assertEquals("Paris ->", stored(id).body)
        }
}

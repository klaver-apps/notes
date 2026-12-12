package com.klaver.notes.desktop.editor

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.klaver.notes.desktop.data.NotesStorage
import com.klaver.notes.desktop.data.TestDataDir
import com.klaver.notes.desktop.editor.list.ListEditorState
import com.klaver.notes.shared.model.Note
import com.klaver.notes.shared.model.NoteItem
import com.klaver.notes.shared.model.NoteSpan
import com.klaver.notes.shared.model.NoteType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

/**
 * The aliases of the arrows typed in the editor without its screen (`TypedArrows` of :shared): `->`
 * typed in the title, the text or an item becomes `→`, the longest alias winning; undo gives back
 * what was typed; nothing changes in monospace text, in a paste, in a composition, in a text
 * received.
 */
class TypedArrowsStateTest {
    private lateinit var data: TestDataDir
    private lateinit var storage: NotesStorage
    private lateinit var store: EditorStore

    /** The saves a moment after a change never run: the tests save when they want. */
    private val scope = CoroutineScope(SupervisorJob() + StandardTestDispatcher())

    @Before
    fun setUp() {
        data = TestDataDir("notes-typed-arrows-test")
        data.now = CREATED
        storage = data.open()
        store = EditorStore(storage.database)
    }

    @After
    fun tearDown() {
        scope.cancel()
        storage.close()
        data.delete()
    }

    private fun editor(note: Note, id: String? = null) =
        NoteEditorState(
            store,
            scope,
            id,
            note,
            writes = { block -> runBlocking { block() } },
            clock = { data.now },
        )

    /** [text] typed at the cursor of [value], one character after the other, in [change]. */
    private fun type(text: String, value: () -> TextFieldValue, change: (TextFieldValue) -> Unit) {
        text.forEach { char ->
            val field = value()
            change(
                TextFieldValue(
                    field.text.substring(0, field.selection.min) +
                        char +
                        field.text.substring(field.selection.max),
                    TextRange(field.selection.min + 1),
                )
            )
        }
    }

    private fun NoteEditorState.type(text: String) = type(text, { body }, ::onBodyChange)

    private fun NoteEditorState.typeTitle(text: String) = type(text, { title }, ::onTitleChange)

    private fun NoteEditorState.moveTo(cursor: Int) =
        onBodyChange(body.copy(selection = TextRange(cursor)))

    private val NoteEditorState.shown
        get() = body.text to body.selection

    @Test
    fun anAliasTypedInTheTextBecomesItsArrow() {
        val editor = editor(Note(body = "Paris"))
        editor.moveTo(5)
        editor.type(" -")
        assertEquals("Paris -" to TextRange(7), editor.shown)
        editor.type(">")
        assertEquals("Paris →" to TextRange(7), editor.shown)
        editor.type(" Lyon <-")
        assertEquals("Paris → Lyon ←" to TextRange(14), editor.shown)
        // "←" then ">": "↔"; "<=" has no arrow, then ">": "⇔", not "<⇒"
        editor.type("> a=> b<=> c")
        assertEquals("Paris → Lyon ↔ a⇒ b⇔ c", editor.body.text)
        assertEquals("Paris → Lyon ↔ a⇒ b⇔ c", editor.note.body)
    }

    @Test
    fun undoRightAfterTheArrowGivesBackTheAliasTyped() {
        val editor = editor(Note(body = "Paris"))
        editor.moveTo(5)
        editor.type(" ->")
        assertEquals("Paris →" to TextRange(7), editor.shown)
        assertEquals(EditorField.BODY, editor.undo())
        assertEquals("Paris ->" to TextRange(8), editor.shown)
        // Then what was typed, as one step (a word typed without a pause, after the space)
        editor.undo()
        assertEquals("Paris " to TextRange(6), editor.shown)
        editor.redo()
        assertEquals("Paris ->" to TextRange(8), editor.shown)
        editor.redo()
        assertEquals("Paris →" to TextRange(7), editor.shown)
        // What is typed after the arrow is a step of its own
        editor.type("x")
        editor.undo()
        assertEquals("Paris →" to TextRange(7), editor.shown)
    }

    @Test
    fun theFormattingAroundTheArrowStaysAndMonospaceTextKeepsItsAliases() {
        val editor =
            editor(
                Note(
                    body = "Paris Lyon code",
                    spans =
                        listOf(
                            NoteSpan(0, 10, bold = true),
                            NoteSpan(6, 10, link = true, linkData = "https://lyon.fr"),
                            NoteSpan(11, 15, monospace = true),
                        ),
                )
            )
        editor.moveTo(5)
        editor.type(" ->")
        assertEquals("Paris → Lyon code" to TextRange(7), editor.shown)
        assertEquals(
            listOf(
                StyleRun(0, 12, TextFormat.BOLD),
                StyleRun(8, 12, TextFormat.LINK, "https://lyon.fr"),
                StyleRun(13, 17, TextFormat.MONOSPACE),
            ),
            editor.runs,
        )
        // Inside the monospace text
        editor.moveTo(15)
        editor.type("->")
        assertEquals("Paris → Lyon co->de" to TextRange(17), editor.shown)
        // Right after it, the "-" still in it
        editor.moveTo(19)
        editor.type(">")
        assertEquals("Paris → Lyon co->de>" to TextRange(20), editor.shown)
    }

    @Test
    fun anAliasTypedInTheTitleBecomesItsArrow() {
        val editor = editor(Note(title = "Aller"))
        editor.onTitleChange(editor.title.copy(selection = TextRange(5)))
        editor.typeTitle(" -> retour <=>")
        assertEquals("Aller → retour ⇔", editor.title.text)
        assertEquals("Aller → retour ⇔", editor.note.title)
        assertEquals(EditorField.TITLE, editor.undo())
        assertEquals("Aller → retour <=>", editor.title.text)
        assertEquals(TextRange(18), editor.title.selection)
    }

    @Test
    fun aPasteACompositionAndATextReceivedKeepTheirAliases() = runBlocking {
        val editor = editor(Note(body = "a"))
        editor.moveTo(1)
        // Pasted at once
        editor.onBodyChange(TextFieldValue("a->", TextRange(3)))
        assertEquals("a->", editor.body.text)
        // A character being composed by an input method
        editor.onBodyChange(TextFieldValue("a->-", TextRange(4)))
        editor.onBodyChange(TextFieldValue("a->->", TextRange(5), composition = TextRange(3, 5)))
        assertEquals("a->->", editor.body.text)
        // A version received from the other device
        val id = storage.database.createNote(Note(body = "x")).id
        val opened = editor(storage.database.note(id)!!.note, id)
        storage.database.saveNote(id, storage.database.note(id)!!.note.copy(body = "x -> y"))
        opened.onStored(storage.database.note(id))
        assertEquals("x -> y", opened.body.text)
        opened.close()
    }

    private val NoteEditorState.items: ListEditorState
        get() = list!!

    /** [text] typed at the cursor of the item [id], one character after the other. */
    private fun ListEditorState.type(id: Int, text: String) {
        onFocusChanged(id, true)
        type(text, { field(id) }, { onTextChange(id, it) })
    }

    private fun ListEditorState.moveTo(id: Int, cursor: Int) {
        onFocusChanged(id, true)
        onTextChange(id, field(id).copy(selection = TextRange(cursor)))
    }

    @Test
    fun anAliasTypedInAnItemBecomesItsArrowAndUndoGivesItBack() {
        val editor =
            editor(Note(type = NoteType.LIST, items = listOf(NoteItem("Pain"), NoteItem("Lait"))))
        val items = editor.items
        val bread = items.rows[0].id
        val milk = items.rows[1].id
        items.moveTo(bread, 4)
        items.type(bread, " ->")
        assertEquals("Pain →" to TextRange(6), items.field(bread).let { it.text to it.selection })
        assertEquals(listOf("Pain →", "Lait"), editor.note.items.map { it.body })

        assertEquals(EditorField.ITEMS, editor.undo())
        assertEquals("Pain ->", items.rows[0].body)
        assertEquals(bread to 7, items.manager.items[0].id to items.focusRequest?.cursor)
        editor.undo()
        assertEquals("Pain ", items.rows[0].body)
        editor.redo()
        editor.redo()
        assertEquals("Pain →", items.rows[0].body)

        items.moveTo(milk, 4)
        items.type(milk, " <-> <=> =>")
        assertEquals("Lait ↔ ⇔ ⇒", items.field(milk).text)
        // Pasted at once
        items.onTextChange(milk, TextFieldValue("Lait ↔ ⇔ ⇒ ->", TextRange(14)))
        assertEquals(listOf("Pain →", "Lait ↔ ⇔ ⇒ ->"), editor.note.items.map { it.body })
    }

    private companion object {
        const val CREATED = 1_000_000L
    }
}

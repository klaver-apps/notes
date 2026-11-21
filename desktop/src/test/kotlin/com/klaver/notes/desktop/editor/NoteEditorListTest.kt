package com.klaver.notes.desktop.editor

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.klaver.notes.desktop.data.NotesStorage
import com.klaver.notes.desktop.data.TestDataDir
import com.klaver.notes.desktop.editor.list.ListEditorState
import com.klaver.notes.desktop.editor.list.ListItemSort
import com.klaver.notes.desktop.editor.list.ListRow
import com.klaver.notes.shared.model.Note
import com.klaver.notes.shared.model.NoteItem
import com.klaver.notes.shared.model.NoteType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * The editor of a list without its screen, on a real database: what it saves (the items in the
 * order of the list, as Android exchanges them) and with which dates, "Undo" of the items, the
 * folds kept with the note, a list changed in the database while it is open, the conversion to a
 * note and back, the search in the items.
 */
class NoteEditorListTest {
    private lateinit var data: TestDataDir
    private lateinit var storage: NotesStorage
    private lateinit var store: EditorStore

    /** The saves a moment after a change never run: the tests save when they want. */
    private val scope = CoroutineScope(SupervisorJob() + StandardTestDispatcher())

    private val database
        get() = storage.database

    @Before
    fun setUp() {
        data = TestDataDir("notes-editor-list-test")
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

    private fun editor(id: String?, note: Note, sorting: ListItemSort = ListItemSort.DEFAULT) =
        NoteEditorState(
            store,
            scope,
            id,
            note,
            writes = { block -> runBlocking { block() } },
            clock = { data.now },
            listSorting = sorting,
        )

    private fun create(note: Note): String = runBlocking { database.createNote(note).id }

    private fun stored(id: String): Note? = runBlocking { database.note(id)?.note }

    private val list =
        Note(
            type = NoteType.LIST,
            title = "Courses",
            timestamp = CREATED,
            modifiedTimestamp = CREATED,
            items =
                listOf(
                    NoteItem("Marché"),
                    NoteItem("Lait", isChild = true),
                    NoteItem("Œufs", checked = true, isChild = true, checkedTimestamp = 10),
                    NoteItem("Tomates", checked = true, checkedTimestamp = 20),
                    NoteItem("Banque"),
                ),
        )

    private val NoteEditorState.items: ListEditorState
        get() = list!!

    private fun ListEditorState.row(body: String): ListRow =
        (rows + checkedRows).first { it.body == body }

    /** The texts of the items, "x" before a checked one, ">" before a subtask. */
    private fun List<NoteItem>.texts() = map {
        (if (it.checked) "x" else "") + (if (it.isChild) ">" else "") + it.body
    }

    /** Types [text] at the end of the item [body], one character after the other. */
    private fun ListEditorState.type(body: String, text: String) {
        val id = row(body).id
        onFocusChanged(id, true)
        text.forEach { char ->
            val field = field(id)
            onTextChange(
                id,
                TextFieldValue(field.text + char, TextRange(field.text.length + 1)),
            )
        }
    }

    @Test
    fun aListOpenedIsShownAsOnAndroidAndNotSavedAgain() = runBlocking {
        val id = create(list)
        val editor = editor(id, stored(id)!!)
        val items = editor.items
        // The checked task in the checked section, the checked subtask at the bottom of its task
        assertEquals(listOf("Marché", "Lait", "Œufs", "Banque"), items.rows.map { it.body })
        assertEquals(listOf("Tomates"), items.checkedRows.map { it.body })
        assertEquals(Pair(2, 5), items.progress)
        // The items of the note are those of the database: nothing to save
        assertEquals(list.items, editor.note.items)
        assertFalse(editor.save())
        editor.close()
        assertEquals(CREATED, stored(id)!!.modifiedTimestamp)
    }

    @Test
    fun aNewListGetsAnItemAndIsCreatedOnceAnItemHasText() = runBlocking {
        val editor = editor(null, Note(type = NoteType.LIST, timestamp = CREATED))
        val items = editor.items
        assertEquals(1, items.rows.size)
        // The item has the focus, as on Android
        assertEquals(items.rows.single().id, items.focusRequest?.id)
        // An empty item is not content: nothing created
        assertFalse(editor.save())
        data.now = LATER
        items.type("", "Pain")
        assertTrue(editor.save())
        val id = editor.id!!
        assertEquals(listOf("Pain"), stored(id)!!.items.texts())
        assertEquals(LATER, stored(id)!!.modifiedTimestamp)
        editor.close()
    }

    @Test
    fun aListEmptiedAndClosedIsDeletedForGood() = runBlocking {
        val id = create(list.copy(title = "", items = listOf(NoteItem("Pain"))))
        val editor = editor(id, stored(id)!!)
        val items = editor.items
        items.onTextChange(items.row("Pain").id, TextFieldValue("", TextRange(0)))
        assertEquals("", items.rows.single().body)
        editor.close()
        assertNull(stored(id))
    }

    @Test
    fun theItemsAreSavedInTheOrderOfTheListWithTheDatesOfAndroid() = runBlocking {
        val id = create(list)
        val editor = editor(id, stored(id)!!)
        val items = editor.items
        data.now = LATER
        // Checked: a checked task, in the checked section; saved at its place in the list
        items.check(items.row("Marché"), true)
        assertEquals(listOf("Banque"), items.rows.map { it.body })
        assertEquals(listOf("Marché", "Lait", "Œufs", "Tomates"), items.checkedRows.map { it.body })
        editor.save()
        assertEquals(
            listOf("xMarché", "x>Lait", "x>Œufs", "xTomates", "Banque"),
            stored(id)!!.items.texts(),
        )
        assertEquals(LATER, stored(id)!!.modifiedTimestamp)
        // Unchecked: back at its place, its subtasks unchecked too
        items.check(items.row("Marché"), false)
        editor.save()
        assertEquals(
            listOf("Marché", ">Lait", ">Œufs", "xTomates", "Banque"),
            stored(id)!!.items.texts(),
        )
    }

    @Test
    fun foldingATaskIsKeptWithTheNoteWithoutDatingItNorBeingAStepOfUndo() = runBlocking {
        val id = create(list)
        val editor = editor(id, stored(id)!!)
        val items = editor.items
        data.now = LATER
        items.toggleFold(items.row("Marché"))
        assertTrue(items.row("Marché").collapsed)
        assertTrue(items.row("Lait").foldedAway)
        assertFalse(editor.history.canUndo)
        editor.save()
        assertTrue(stored(id)!!.items.first().collapsed)
        // The date of a fold only, as Android
        assertEquals(CREATED, stored(id)!!.modifiedTimestamp)
    }

    @Test
    fun undoAndRedoTakeBackTheChangesOfTheItemsAWordTypedAtATime() = runBlocking {
        val id = create(list)
        val editor = editor(id, stored(id)!!)
        val items = editor.items
        items.type("Banque", " appeler")
        items.check(items.row("Lait"), true)
        items.indent(items.row("Banque appeler").id, isChild = true)
        assertTrue(items.row("Banque appeler").isChild)
        assertEquals(EditorField.ITEMS, editor.undo())
        assertFalse(items.row("Banque appeler").isChild)
        editor.undo()
        assertFalse(items.row("Lait").checked)
        // The word, then the space before it
        editor.undo()
        assertEquals("Banque ", items.rows.last().body)
        editor.undo()
        assertEquals("Banque", items.rows.last().body)
        assertFalse(editor.history.canUndo)
        repeat(4) { editor.redo() }
        assertFalse(editor.history.canRedo)
        assertTrue(items.row("Banque appeler").isChild)
        assertTrue(items.row("Lait").checked)
        editor.save()
        // The unchecked subtask above the checked ones, the last checked first (auto-sort)
        assertEquals(
            listOf("Marché", ">Banque appeler", "x>Lait", "x>Œufs", "xTomates"),
            stored(id)!!.items.texts(),
        )
    }

    @Test
    fun aListChangedInTheDatabaseWhileOpenIsMergedIntoTheEditor() = runBlocking {
        val id = create(list)
        val editor = editor(id, stored(id)!!)
        val items = editor.items
        items.type("Banque", " !")
        // Meanwhile, another device adds an item
        database.write(origin = "phone") {
            updateNote(id) { it.copy(items = it.items + NoteItem("Poste")) }
        }
        editor.onStored(database.note(id))
        assertEquals(
            listOf("Marché", "Lait", "Œufs", "Banque !", "Poste"),
            items.rows.map { it.body },
        )
        editor.save()
        assertEquals(
            listOf("Marché", ">Lait", "x>Œufs", "xTomates", "Banque !", "Poste"),
            stored(id)!!.items.texts(),
        )
    }

    /**
     * Sous-étape 28: a version of another device shown while an item is being written (the note is
     * not held once saved, sous-étape 27): the cursor stays in the item it was in, wherever that
     * item is now, not at the place it had in the list.
     */
    @Test
    fun theCursorStaysInItsItemWhenAnotherDeviceAddsItemsAbove() = runBlocking {
        val id = create(list)
        val editor = editor(id, stored(id)!!)
        val items = editor.items
        items.type("Banque", " !")
        editor.save()
        // The other device adds two items at the top
        database.write(origin = "phone") {
            updateNote(id) {
                it.copy(items = listOf(NoteItem("Poste"), NoteItem("Pain")) + it.items)
            }
        }
        editor.onStored(database.note(id))
        assertEquals(
            listOf("Poste", "Pain", "Marché", "Lait", "Œufs", "Banque !"),
            items.rows.map { it.body },
        )
        // What is typed next goes on in the same item
        val request = items.focusRequest
        val focused = request?.id ?: items.focusedId
        assertEquals("Banque !", (items.rows + items.checkedRows).first { it.id == focused }.body)
        assertEquals(
            "the cursor where it was",
            8,
            request?.cursor ?: items.field(focused!!).selection.start,
        )
    }

    /**
     * Sous-étape 28: as on Android, an item just added and still empty is not an item of the note.
     * It is not saved (the open editor of the phone would take it away, and date the note), and it
     * stays on screen, with the cursor, when a version of another device is shown.
     */
    @Test
    fun anItemStillEmptyIsNotSavedAndStaysWhenAnotherDeviceChangesTheList() = runBlocking {
        val id = create(list)
        val editor = editor(id, stored(id)!!)
        val items = editor.items
        items.addTask()
        val empty = items.rows.last()
        assertEquals("", empty.body)
        items.onFocusChanged(empty.id, true)
        data.now = CREATED + 5_000
        editor.save()
        assertEquals(
            listOf("Marché", ">Lait", "x>Œufs", "xTomates", "Banque"),
            stored(id)!!.items.texts(),
        )
        assertEquals("nothing was saved", CREATED, stored(id)!!.modifiedTimestamp)
        // The other device adds an item at the top
        database.write(origin = "phone") {
            updateNote(id) { it.copy(items = listOf(NoteItem("Poste")) + it.items) }
        }
        editor.onStored(database.note(id))
        assertEquals(
            listOf("Poste", "Marché", "Lait", "Œufs", "Banque", ""),
            items.rows.map { it.body },
        )
        val focused = items.focusRequest?.id ?: items.focusedId
        assertEquals("the cursor is in the empty item", items.rows.last().id, focused)
        // Written then: saved with the rest
        items.type("", "Sel")
        editor.save()
        assertEquals(
            listOf("Poste", "Marché", ">Lait", "x>Œufs", "xTomates", "Banque", "Sel"),
            stored(id)!!.items.texts(),
        )
    }

    @Test
    fun aListBecomesANoteAndANoteAList() = runBlocking {
        val id = create(list)
        val editor = editor(id, stored(id)!!)
        editor.convert()
        assertNull(editor.list)
        assertEquals(NoteType.NOTE, editor.note.type)
        // The items as the editor shows them (the checked section last), as Android
        assertEquals("Marché\nLait\nŒufs\nBanque\nTomates", editor.body.text)
        assertTrue(editor.note.items.isEmpty())
        editor.save()
        assertEquals(NoteType.NOTE, stored(id)!!.type)
        // Back: the lines become items, the list syntax taken off them
        editor.onBodyChange(TextFieldValue("- [x] Pain\n- Lait\n  - Sel\nBeurre", TextRange(0)))
        editor.convert()
        assertEquals(NoteType.LIST, editor.note.type)
        assertEquals("", editor.note.body)
        assertEquals(listOf("xPain", "Lait", ">Sel", "Beurre"), editor.note.items.texts())
        assertFalse(editor.history.canUndo)
        editor.save()
        assertEquals(listOf("xPain", "Lait", ">Sel", "Beurre"), stored(id)!!.items.texts())
    }

    @Test
    fun aDocumentIsNeverConvertedAndItsMenuDoesNotOfferIt() = runBlocking {
        val document =
            Note(
                type = NoteType.DOCUMENT,
                title = "Facture",
                body = "Ligne 1\nLigne 2",
                timestamp = CREATED,
                modifiedTimestamp = CREATED,
            )
        val id = create(document)
        val editor = editor(id, stored(id)!!)
        assertFalse(editor.canConvert)
        editor.convert()
        assertEquals(NoteType.DOCUMENT, editor.note.type)
        assertNull(editor.list)
        assertEquals("Ligne 1\nLigne 2", editor.note.body)
        editor.save()
        assertEquals(NoteType.DOCUMENT, stored(id)!!.type)
        // A list and a note keep theirs
        assertTrue(editor(create(list), list).canConvert)
        assertTrue(editor(null, Note(title = "Note")).canConvert)
    }

    @Test
    fun theSearchFindsTheTextInTheItemsAndShowsTheFoldedOnes() = runBlocking {
        val id =
            create(
                list.copy(
                    items =
                        list.items.mapIndexed { i, it ->
                            if (i == 0) it.copy(collapsed = true) else it
                        }
                )
            )
        val editor = editor(id, stored(id)!!)
        val items = editor.items
        assertTrue(items.row("Lait").foldedAway)
        editor.openSearch()
        editor.setSearch("a")
        // Marché, Lait, Banque, then Tomates in the checked section
        assertEquals(4, editor.searchCount)
        assertEquals(0, editor.searchPosition)
        val lait = editor.listMatches[1]
        assertEquals(items.row("Lait").id, lait.id)
        items.reveal(lait.id)
        // Unfolded, kept so with the note (as Android)
        assertFalse(items.row("Lait").foldedAway)
        assertFalse(editor.note.items.first().collapsed)
        // In the checked section: expanded
        val tomates = editor.listMatches.first { it.id == items.row("Tomates").id }
        assertFalse(items.checkedSectionExpanded)
        items.reveal(tomates.id)
        assertTrue(items.checkedSectionExpanded)
    }

    @Test
    fun withoutAutoSortTheCheckedItemsStayInPlace() = runBlocking {
        val id = create(list)
        val editor = editor(id, stored(id)!!, ListItemSort.NO_AUTO_SORT)
        val items = editor.items
        assertFalse(items.hasCheckedSection)
        assertEquals(
            listOf("Marché", "Lait", "Œufs", "Tomates", "Banque"),
            items.rows.map { it.body },
        )
        items.check(items.row("Marché"), true)
        assertEquals(
            listOf("Marché", "Lait", "Œufs", "Tomates", "Banque"),
            items.rows.map { it.body },
        )
        items.deleteChecked()
        assertEquals(listOf("Banque"), items.rows.map { it.body })
        editor.save()
        assertEquals(listOf("Banque"), stored(id)!!.items.texts())
    }

    private companion object {
        const val CREATED = 1_000_000L
        const val LATER = 5_000_000L
    }
}

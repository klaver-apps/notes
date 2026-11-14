package com.klaver.notes.desktop.editor

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.klaver.notes.desktop.data.NotesStorage
import com.klaver.notes.desktop.data.TestDataDir
import com.klaver.notes.shared.model.MAX_NOTE_TEXT_LENGTH
import com.klaver.notes.shared.model.Note
import com.klaver.notes.shared.model.NoteColor
import com.klaver.notes.shared.model.NoteFolder
import com.klaver.notes.shared.model.NoteSpan
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Ignore
import org.junit.Test

/**
 * The editor of a note without its screen ([NoteEditorState]) on a real database: what it saves and
 * with which dates (as Android), the formatting typed, pasted, undone, the links, and a note
 * changed in the database while it is open (the synchronisation, a label renamed).
 */
class NoteEditorStateTest {
    private lateinit var data: TestDataDir
    private lateinit var storage: NotesStorage
    private lateinit var store: EditorStore

    /** The saves a moment after a change never run: the tests save when they want. */
    private val scope = CoroutineScope(SupervisorJob() + StandardTestDispatcher())
    private val events = mutableListOf<EditorEvent>()

    private val database
        get() = storage.database

    @Before
    fun setUp() {
        data = TestDataDir("notes-editor-test")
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

    private fun editor(id: String?, note: Note) =
        NoteEditorState(
            store,
            scope,
            id,
            note,
            writes = { block -> runBlocking { block() } },
            clock = { data.now },
            onEvent = { events += it },
        )

    private fun create(note: Note): String = runBlocking { database.createNote(note).id }

    private fun stored(id: String): Note? = runBlocking { database.note(id)?.note }

    private val opened =
        Note(
            title = "Réunion",
            body = "Ordre du jour",
            timestamp = CREATED,
            modifiedTimestamp = CREATED,
            labels = listOf("Travail"),
        )

    /** Types [text] at the cursor of the text, one character after the other. */
    private fun NoteEditorState.type(text: String) {
        text.forEach { char ->
            val body = body
            val cursor = body.selection.end
            onBodyChange(
                TextFieldValue(
                    body.text.substring(0, body.selection.min) +
                        char +
                        body.text.substring(body.selection.max),
                    TextRange(body.selection.min + 1),
                )
            )
            check(cursor >= 0)
        }
    }

    private fun NoteEditorState.select(start: Int, end: Int) =
        onBodyChange(body.copy(selection = TextRange(start, end)))

    private fun NoteEditorState.paste(text: String) {
        val body = body
        onBodyChange(
            TextFieldValue(
                body.text.substring(0, body.selection.min) +
                    text +
                    body.text.substring(body.selection.max),
                TextRange(body.selection.min + text.length),
            )
        )
    }

    // --- Saves and dates ---

    @Test
    fun aNewNoteIsCreatedOnceItHasSomeContentDatedOfItsSave() = runBlocking {
        val draft = Note(timestamp = CREATED, modifiedTimestamp = CREATED)
        val editor = editor(null, draft)
        assertFalse(editor.save())
        assertEquals(0, database.read { noteCount() })
        data.now = LATER
        editor.type("Idée")
        assertTrue(editor.save())
        val id = checkNotNull(editor.id)
        val note = checkNotNull(stored(id))
        assertEquals("Idée", note.body)
        assertEquals(CREATED, note.timestamp)
        assertEquals(LATER, note.modifiedTimestamp)
        assertEquals(listOf(EditorEvent.Created(id)), events)
        // Held for the synchronisation only while it has changes not saved (sous-étape 27)
        assertFalse(id in database.editing)
        editor.type(" neuve")
        assertTrue(id in database.editing)
        assertTrue(editor.save())
        assertFalse(id in database.editing)
        editor.close()
        assertFalse(id in database.editing)
        assertEquals(1, database.read { noteCount() })
    }

    @Test
    fun aNewNoteLeftEmptyIsNotCreated() = runBlocking {
        val editor = editor(null, Note(timestamp = CREATED))
        editor.onTitleChange(TextFieldValue("   ", TextRange(3)))
        editor.close()
        assertEquals(0, database.read { noteCount() })
    }

    @Test
    fun aChangeDatesTheNoteAndANoteOpenedOnlyIsNotSaved() = runBlocking {
        val id = create(opened)
        val editor = editor(id, stored(id)!!)
        // Opened only: not held, what the synchronisation receives for it is shown at once
        // (sous-étape 27)
        assertFalse(id in database.editing)
        val revision = database.read { revision() }
        data.now = LATER
        assertFalse(editor.save())
        assertEquals(revision, database.read { revision() })
        editor.onTitleChange(TextFieldValue("Réunion d'équipe ", TextRange(17)))
        // Changed: held until saved
        assertTrue(id in database.editing)
        assertTrue(editor.save())
        assertFalse(id in database.editing)
        // Saved trimmed, as Android
        assertEquals("Réunion d'équipe", stored(id)!!.title)
        assertEquals(LATER, stored(id)!!.modifiedTimestamp)
        // Pinned or coloured from the editor: a change too (as the editor of Android)
        data.now = LATER + 1
        editor.setPinned(true)
        editor.setColor(NoteColor.SAGE.light)
        editor.save()
        assertEquals(LATER + 1, stored(id)!!.modifiedTimestamp)
        assertTrue(stored(id)!!.pinned)
        editor.close()
        assertFalse(id in database.editing)
    }

    @Test
    fun aNoteArchivedKeepsItsDateAndUndoPutsItBack() = runBlocking {
        val id = create(opened)
        val editor = editor(id, stored(id)!!)
        data.now = LATER
        editor.moveTo(NoteFolder.ARCHIVED)
        editor.close()
        val note = stored(id)!!
        assertEquals(NoteFolder.ARCHIVED to CREATED, note.folder to note.modifiedTimestamp)
        assertEquals(
            listOf(EditorEvent.Moved(id, NoteFolder.NOTES, NoteFolder.ARCHIVED, CREATED)),
            events,
        )
    }

    /** Sous-étape 13: "Hide" in the menu of the editor, then "Unhide". */
    @Test
    fun aNoteHiddenFromTheEditorKeepsItsDateAndTellsIt() = runBlocking {
        val id = create(opened)
        val editor = editor(id, stored(id)!!)
        data.now = LATER
        editor.setHidden(true)
        editor.close()
        val note = stored(id)!!
        assertEquals(true to CREATED, note.hidden to note.modifiedTimestamp)
        assertEquals(listOf(EditorEvent.HiddenChanged(id, true)), events)

        events.clear()
        val again = editor(id, stored(id)!!)
        again.setHidden(false)
        again.close()
        assertFalse(stored(id)!!.hidden)
        assertEquals(listOf(EditorEvent.HiddenChanged(id, false)), events)
    }

    @Test
    fun aNoteMovedToTheBinIsDatedOfItsDeletion() = runBlocking {
        val id = create(opened)
        val editor = editor(id, stored(id)!!)
        data.now = LATER
        editor.moveTo(NoteFolder.DELETED)
        editor.close()
        assertEquals(
            NoteFolder.DELETED to LATER,
            stored(id)!!.let { it.folder to it.modifiedTimestamp },
        )
        // "Undo" gives back its date without the move
        assertEquals(
            listOf(EditorEvent.Moved(id, NoteFolder.NOTES, NoteFolder.DELETED, CREATED)),
            events,
        )
    }

    @Test
    fun aNoteEmptiedAndClosedIsDeletedForGoodAsOnAndroid() = runBlocking {
        val id = create(opened.copy(labels = emptyList()))
        val editor = editor(id, stored(id)!!)
        editor.onTitleChange(TextFieldValue(""))
        editor.onBodyChange(TextFieldValue(""))
        editor.close()
        assertNull(stored(id))
        assertNotNull(database.read { deletedNote(id) })
    }

    @Test
    fun deleteForeverDeletesTheNoteWhenTheEditorCloses() = runBlocking {
        val id = create(opened.copy(folder = NoteFolder.DELETED))
        val editor = editor(id, stored(id)!!)
        editor.deleteForever()
        editor.close()
        assertNull(stored(id))
        assertFalse(id in database.editing)
    }

    @Test
    fun aTextTooLongIsCut() = runBlocking {
        val editor = editor(null, Note())
        editor.paste("a".repeat(MAX_NOTE_TEXT_LENGTH + 10))
        assertEquals(MAX_NOTE_TEXT_LENGTH, editor.body.text.length)
        assertEquals(listOf(EditorEvent.TextTruncated(MAX_NOTE_TEXT_LENGTH)), events)
    }

    // --- Formatting, undo, paste ---

    @Test
    fun eachFormatIsAppliedToTheSelectionAndSaved() = runBlocking {
        val id = create(opened.copy(body = "un deux trois quatre cinq"))
        val editor = editor(id, stored(id)!!)
        val expected =
            mapOf(
                TextFormat.BOLD to NoteSpan(0, 2, bold = true),
                TextFormat.ITALIC to NoteSpan(3, 7, italic = true),
                TextFormat.STRIKETHROUGH to NoteSpan(8, 13, strikethrough = true),
                TextFormat.MONOSPACE to NoteSpan(14, 20, monospace = true),
            )
        expected.forEach { (format, span) ->
            editor.select(span.start, span.end)
            assertFalse(editor.hasFormat(format))
            editor.toggleFormat(format)
            assertTrue(editor.hasFormat(format))
        }
        editor.select(21, 25)
        editor.addLink("cinq", "https://example.org")
        editor.save()
        assertEquals(
            expected.values.toList() +
                NoteSpan(21, 25, link = true, linkData = "https://example.org"),
            stored(id)!!.spans,
        )
        // Toggled again: off
        editor.select(0, 2)
        editor.toggleFormat(TextFormat.BOLD)
        assertFalse(editor.hasFormat(TextFormat.BOLD))
        // Clear formatting: every style of the selection, links included
        editor.select(0, 25)
        editor.clearFormatting()
        assertEquals(emptyList<Any>(), editor.note.spans)
    }

    @Test
    fun undoAndRedoAfterAFormatting() = runBlocking {
        val editor = editor(null, Note())
        editor.type("Hello world")
        editor.select(6, 11)
        editor.toggleFormat(TextFormat.BOLD)
        assertEquals(listOf(NoteSpan(6, 11, bold = true)), editor.note.spans)
        assertEquals(EditorField.BODY, editor.undo())
        assertEquals(emptyList<Any>(), editor.note.spans)
        assertEquals("Hello world", editor.body.text)
        assertEquals(EditorField.BODY, editor.redo())
        assertEquals(listOf(NoteSpan(6, 11, bold = true)), editor.note.spans)
        // Typing in the bold word, then undo: the text and the run as before
        editor.select(8, 8)
        editor.type("xx")
        assertEquals(listOf(NoteSpan(6, 13, bold = true)), editor.note.spans)
        editor.undo()
        assertEquals("Hello world", editor.body.text)
        assertEquals(listOf(NoteSpan(6, 11, bold = true)), editor.note.spans)
        // Back to the start: a word typed is one step
        editor.undo()
        assertEquals("Hello world", editor.body.text)
        assertEquals(emptyList<Any>(), editor.note.spans)
        editor.undo()
        assertEquals("Hello ", editor.body.text)
        editor.undo()
        assertEquals("", editor.body.text)
        assertFalse(editor.history.canUndo)
        assertNull(editor.undo())
        editor.redo()
        assertEquals("Hello ", editor.body.text)
    }

    @Test
    fun theTitleHasItsOwnStepsAndOneLine() = runBlocking {
        val editor = editor(null, Note())
        editor.onTitleChange(TextFieldValue("Courses\nsemaine", TextRange(15)))
        assertEquals("Courses semaine", editor.title.text)
        editor.type("Pain")
        editor.undo()
        assertEquals("", editor.body.text)
        assertEquals(EditorField.TITLE, editor.undo())
        assertEquals("", editor.title.text)
    }

    @Test
    fun aPasteKeepsTheFormattingCopiedOrMakesLinksOfItsAddresses() = runBlocking {
        val editor = editor(null, Note())
        editor.type("Gras et rien")
        editor.select(0, 4)
        editor.toggleFormat(TextFormat.BOLD)
        // Copied with its formatting (Ctrl+C), pasted at the end
        editor.select(0, 7)
        editor.onCopy()
        editor.select(12, 12)
        editor.paste("Gras et")
        assertEquals("Gras et rienGras et", editor.body.text)
        assertEquals(
            listOf(NoteSpan(0, 4, bold = true), NoteSpan(12, 16, bold = true)),
            editor.note.spans,
        )
        // A text from elsewhere: its web addresses are links
        editor.paste(" voir https://example.org.")
        assertEquals(
            NoteSpan(25, 44, link = true, linkData = "https://example.org"),
            editor.note.spans.last(),
        )
    }

    @Test
    fun linksAreAddedEditedAndRemoved() = runBlocking {
        val editor = editor(null, Note())
        editor.type("Voir le site")
        editor.select(8, 12)
        editor.addLink("site", "https://example.org")
        val link = checkNotNull(editor.selectedLink)
        assertEquals("site", editor.textOf(link))
        // Its text and its address changed
        editor.editLink(link, "le site web", "https://example.com")
        assertEquals("Voir le le site web", editor.body.text)
        val edited = checkNotNull(editor.runs.linkAt(10))
        assertEquals(StyleRun(8, 19, TextFormat.LINK, "https://example.com"), edited)
        // Removed: the text stays
        editor.removeLink(edited)
        assertEquals("Voir le le site web", editor.body.text)
        assertEquals(emptyList<Any>(), editor.note.spans)
        // A link that shows its address: removed with its text, as Android
        editor.select(19, 19)
        editor.addLink("", "https://example.net")
        assertEquals("Voir le le site webhttps://example.net", editor.body.text)
        editor.removeLink(editor.runs.single())
        assertEquals("Voir le le site web", editor.body.text)
    }

    // --- The note changed in the database while it is open ---

    @Test
    fun aChangeOfTheDatabaseIsMergedIntoTheEditorAndNeverWrittenOver() = runBlocking {
        database.addLabel("Travail")
        val id = create(opened.copy(body = "Ordre du jour\nBudget"))
        val editor = editor(id, stored(id)!!)
        editor.select(0, 0)
        editor.type("1. ")
        // Meanwhile, the label is renamed (in every note) and the note changed by another device
        database.renameLabel("Travail", "Bureau")
        database.write(origin = "phone") {
            updateNote(id) { it.copy(body = it.body + "\nCafé", pinned = true) }
        }
        editor.onStored(database.note(id))
        assertEquals("1. Ordre du jour\nBudget\nCafé", editor.body.text)
        assertEquals(listOf("Bureau"), editor.note.labels)
        assertTrue(editor.note.pinned)
        // The cursor follows its text
        assertEquals(TextRange(3), editor.body.selection)
        editor.save()
        assertEquals("1. Ordre du jour\nBudget\nCafé", stored(id)!!.body)
        assertEquals(listOf("Bureau"), stored(id)!!.labels)
    }

    @Test
    fun aSaveAfterAChangeOfTheDatabaseMergesInsteadOfWritingOver() = runBlocking {
        val id = create(opened.copy(body = "A\nB"))
        val editor = editor(id, stored(id)!!)
        editor.select(0, 0)
        editor.type("0")
        // Changed in the database, the editor not told yet
        database.write(origin = "phone") { updateNote(id) { it.copy(body = "A\nB\nC") } }
        editor.save()
        assertEquals("0A\nB\nC", stored(id)!!.body)
        // The editor has what was merged
        assertEquals("0A\nB\nC", editor.body.text)
        // Its own save told by the database changes nothing
        editor.onStored(database.note(id))
        assertEquals("0A\nB\nC", editor.body.text)
    }

    /**
     * Sous-étape 28: the editor is told of the versions of the database one after the other, on its
     * own thread, some time after they were written. A version written before a save of the editor
     * that merged it, and told after that save, is an older version than the one the editor comes
     * from: it changes nothing.
     */
    @Ignore("Relecture 28, défaut 6")
    @Test
    fun anOlderVersionOfTheDatabaseToldAfterASaveThatMergedItChangesNothing() = runBlocking {
        val id = create(opened.copy(body = "A\nB"))
        val editor = editor(id, stored(id)!!)
        editor.select(0, 0)
        editor.type("0")
        // Written by the synchronisation, and read for the editor, which is not told yet
        database.write(origin = "phone") { updateNote(id) { it.copy(body = "A\nB\nC") } }
        val told = database.note(id)
        // The save comes first: it merges that version
        editor.save()
        assertEquals("0A\nB\nC", stored(id)!!.body)
        // Typed since, not saved yet
        editor.type("1")
        assertEquals("01A\nB\nC", editor.body.text)
        // Now the editor is told of the version of before its save, then of its own save
        editor.onStored(told)
        assertEquals("01A\nB\nC", editor.body.text)
        editor.onStored(database.note(id))
        assertEquals("01A\nB\nC", editor.body.text)
        editor.save()
        assertEquals("01A\nB\nC", stored(id)!!.body)
    }

    @Test
    fun theFormattingOfAChangeOfTheDatabaseIsKept() = runBlocking {
        val id = create(opened.copy(body = "Hello world"))
        val editor = editor(id, stored(id)!!)
        database.write(origin = "phone") {
            updateNote(id) { it.copy(spans = listOf(NoteSpan(6, 11, bold = true))) }
        }
        editor.onStored(database.note(id))
        assertEquals(listOf(StyleRun(6, 11, TextFormat.BOLD)), editor.runs)
        // Typing in the bold word goes on with its formatting
        editor.select(8, 8)
        editor.type("o")
        assertEquals(listOf(NoteSpan(6, 12, bold = true)), editor.note.spans)
    }

    @Test
    fun aNoteDeletedWhileOpenClosesTheEditor() = runBlocking {
        val id = create(opened)
        val editor = editor(id, stored(id)!!)
        database.deleteNotes(listOf(id))
        editor.onStored(database.note(id))
        assertEquals(listOf<EditorEvent>(EditorEvent.NoteGone), events)
        // Its last save doesn't bring it back
        editor.type("x")
        editor.close()
        assertNull(stored(id))
    }

    @Test
    fun theStaleNoteOfAScreenTakesTheOneOfTheDatabase() = runBlocking {
        val id = create(opened)
        val stale = stored(id)!!
        database.write { updateNote(id) { it.copy(title = "Changée ailleurs") } }
        val editor = editor(id, stale)
        editor.onStored(database.note(id))
        assertEquals("Changée ailleurs", editor.title.text)
        editor.close()
        assertEquals("Changée ailleurs", stored(id)!!.title)
    }

    @Test
    fun aLabelTakenAwayComesBackByUndo() = runBlocking {
        val id = create(opened)
        val editor = editor(id, stored(id)!!)
        editor.removeLabel("Travail")
        assertEquals(emptyList<Any>(), editor.note.labels)
        val removed = events.single() as EditorEvent.LabelRemoved
        removed.undo()
        assertEquals(listOf("Travail"), editor.note.labels)
        // Undone after the editor closed: given back in the database
        editor.removeLabel("Travail")
        editor.close()
        assertEquals(emptyList<Any>(), stored(id)!!.labels)
        (events.last() as EditorEvent.LabelRemoved).undo()
        assertEquals(listOf("Travail"), stored(id)!!.labels)
    }

    @Test
    fun theSearchFindsTheOccurrencesOfTheText() {
        val editor = editor(null, Note(body = "Le lac, le pont, LE port"))
        editor.openSearch()
        editor.setSearch("le")
        assertEquals(listOf(0 until 2, 8 until 10, 17 until 19), editor.searchResults)
        assertEquals(0, editor.searchPosition)
        editor.moveSearch(-1)
        assertEquals(2, editor.searchPosition)
        editor.moveSearch(1)
        assertEquals(0, editor.searchPosition)
        editor.closeSearch()
        assertEquals(emptyList<Any>(), editor.searchResults)
    }

    private companion object {
        const val CREATED = 1_000_000L
        const val LATER = 5_000_000L
    }
}

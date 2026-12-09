package com.klaver.notes.desktop.data

import com.klaver.notes.desktop.cancelAndWait
import com.klaver.notes.shared.model.Note
import com.klaver.notes.shared.model.NoteFolder
import java.awt.EventQueue
import java.io.File
import java.nio.file.Files
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** What the interface uses: flows kept up to date and suspend functions, off its thread. */
class NotesObservationTest {
    private val dir: File = Files.createTempDirectory("notes-observation-test").toFile()
    private val database = NotesDatabase.open(File(dir, "notes.db"), TEST_KEY)
    private val scope = CoroutineScope(Dispatchers.Default)

    @After
    fun cleanUp() {
        scope.cancelAndWait()
        database.close()
        check(dir.deleteRecursively())
    }

    /** What [flow] gives, one value after the other. */
    private fun <T> collect(flow: Flow<T>): Channel<T> {
        val values = Channel<T>(Channel.UNLIMITED)
        scope.launch { flow.collect { values.send(it) } }
        return values
    }

    private suspend fun <T> Channel<T>.next(): T = withTimeout(TIMEOUT_MILLIS) { receive() }

    private suspend fun <T> Channel<T>.nothingMore() =
        assertNull(withTimeoutOrNull(QUIET_MILLIS) { receive() })

    @Test
    fun aListOfNotesFollowsTheChanges() = runBlocking {
        val notes = collect(database.observeNotes(NoteQuery()))
        assertTrue(notes.next().isEmpty())

        val first = database.createNote(Note(title = "First", timestamp = 1))
        assertEquals(listOf("First"), notes.next().map { it.note.title })

        database.createNote(Note(title = "Second", timestamp = 2))
        assertEquals(listOf("Second", "First"), notes.next().map { it.note.title })

        assertTrue(database.saveNote(first.id, first.note.copy(pinned = true)))
        assertEquals(listOf("First", "Second"), notes.next().map { it.note.title })

        // What doesn't change this list is not given again: another folder, a label, a base
        database.createNote(Note(title = "Archived", folder = NoteFolder.ARCHIVED))
        database.addLabel("Label")
        database.write { setNoteBase("device-0000000000001", first.id, first.note) }
        notes.nothingMore()

        database.updateNotes(listOf(first.id)) { it.copy(folder = NoteFolder.DELETED) }
        assertEquals(listOf("Second"), notes.next().map { it.note.title })
    }

    @Test
    fun aNoteItsLabelsAndTheCounterAreObserved() = runBlocking {
        val stored = database.createNote(Note(title = "Note"))
        val note = collect(database.observeNote(stored.id))
        val labels = collect(database.observeLabels())
        val revision = collect(database.observeRevision())
        val hiddenFolders = collect(database.observeFoldersOfHiddenNotes())
        assertEquals("Note", note.next()!!.note.title)
        assertTrue(labels.next().isEmpty())
        assertEquals(1L, revision.next())
        assertTrue(hiddenFolders.next().isEmpty())

        assertTrue(database.addLabel("Work"))
        assertEquals(listOf("Work"), labels.next().map { it.value })
        assertEquals(2L, revision.next())

        assertTrue(database.renameLabel("Work", "Job"))
        assertEquals(listOf("Job"), labels.next().map { it.value })

        database.updateNotes(listOf(stored.id)) { it.copy(hidden = true) }
        assertEquals(true, note.next()!!.note.hidden)
        assertEquals(setOf(NoteFolder.NOTES), hiddenFolders.next())

        // Deleted for good, then put back ("Undo")
        val deleted = database.deleteNotes(listOf(stored.id))
        assertNull(note.next())
        database.restoreNotes(deleted)
        assertEquals(stored.id, note.next()!!.id)
        assertEquals(stored.id, database.note(stored.id)!!.id)
        assertTrue(database.deleteLabel("Job"))
        assertTrue(labels.next().isEmpty())
    }

    @Test
    fun flowsEndWhenTheDatabaseIsClosed() = runBlocking {
        val other = NotesDatabase.open(File(dir, "other.db"), TEST_KEY)
        other.createNote(Note(title = "Note"))
        val counts = Channel<Int>(Channel.UNLIMITED)
        scope.launch {
            other.observe { noteCount() }.collect { counts.send(it) }
            counts.close()
        }
        assertEquals(1, counts.next())

        other.close()

        // Nothing more is given, and the collection is over
        assertTrue(withTimeout(TIMEOUT_MILLIS) { counts.receiveCatching() }.isClosed)
    }

    @Test
    fun theBlockingFormsRefuseTheThreadOfTheInterface() {
        val failure = AtomicReference<Throwable?>()
        EventQueue.invokeAndWait {
            try {
                database.readBlocking { noteCount() }
            } catch (e: IllegalStateException) {
                failure.set(e)
            }
        }
        assertTrue(failure.get()?.message.orEmpty().contains("thread of the interface"))
        // The suspend forms can be called from it
        val count = AtomicReference<Int?>()
        EventQueue.invokeAndWait { count.set(runBlocking { database.read { noteCount() } }) }
        assertEquals(0, count.get())
    }

    private companion object {
        const val TIMEOUT_MILLIS = 10_000L
        const val QUIET_MILLIS = 300L
    }
}

package com.klaver.notes.desktop.editor

import com.klaver.notes.desktop.data.NotesStorage
import com.klaver.notes.desktop.data.TestDataDir
import com.klaver.notes.shared.model.Note
import com.klaver.notes.shared.model.NoteAudio
import com.klaver.notes.shared.model.NoteFile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * The attachments of the note of the editor ([NoteEditorState]) on a real database: added and taken
 * away as Android saves them (the note is dated), an attachment received from another device while
 * the note is open kept with those of the editor, a note with only an attachment not empty.
 */
class NoteEditorAttachmentsTest {
    private lateinit var data: TestDataDir
    private lateinit var storage: NotesStorage
    private val scope = CoroutineScope(SupervisorJob() + StandardTestDispatcher())

    @Before
    fun setUp() {
        data = TestDataDir("notes-editor-attachments")
        data.now = CREATED
        storage = data.open()
    }

    @After
    fun tearDown() {
        scope.cancel()
        storage.close()
        data.delete()
    }

    private fun editor(id: String?, note: Note) =
        NoteEditorState(
            EditorStore(storage.database),
            scope,
            id,
            note,
            writes = { block -> runBlocking { block() } },
            clock = { data.now },
        )

    private fun stored(id: String): Note = runBlocking { storage.database.note(id) }!!.note

    private val image = NoteFile("a.png", "plage.png", "image/png")
    private val file = NoteFile("b.pdf", "plan.pdf", "application/pdf")
    private val audio = NoteAudio("c.m4a", 2_000, CREATED)

    @Test
    fun attachmentsAreSavedAndDateTheNote() {
        val id = runBlocking {
            storage.database.createNote(Note(title = "Vacances", modifiedTimestamp = CREATED)).id
        }
        val editor = editor(id, stored(id))
        data.now = CREATED + 1_000
        editor.addImages(listOf(image))
        editor.addFiles(listOf(file))
        editor.addAudio(audio)
        // Added twice (a double click): once
        editor.addImages(listOf(image))
        runBlocking { editor.save() }
        val saved = stored(id)
        assertEquals(listOf(image), saved.images)
        assertEquals(listOf(file), saved.files)
        assertEquals(listOf(audio), saved.audios)
        assertEquals(CREATED + 1_000, saved.modifiedTimestamp)

        data.now = CREATED + 2_000
        editor.removeImage(image)
        editor.removeFile(file)
        editor.removeAudio(audio)
        editor.close()
        val emptied = stored(id)
        assertEquals(emptyList<Any>(), emptied.images + emptied.files + emptied.audios)
        assertEquals(CREATED + 2_000, emptied.modifiedTimestamp)
    }

    @Test
    fun anAttachmentReceivedMeanwhileIsKept() {
        val id = runBlocking { storage.database.createNote(Note(title = "Partagée")).id }
        val editor = editor(id, stored(id))
        editor.addImages(listOf(image))
        // The phone adds a file to the same note while it is open here
        val received = stored(id).copy(files = listOf(file))
        runBlocking { storage.database.write { putNote(id, received) } }
        runBlocking { editor.onStored(storage.database.note(id)) }
        assertEquals(listOf(file), editor.note.files)
        assertEquals(listOf(image), editor.note.images)
        runBlocking { editor.save() }
        val saved = stored(id)
        assertEquals(listOf(image), saved.images)
        assertEquals(listOf(file), saved.files)
    }

    @Test
    fun aNewNoteWithOnlyARecordingIsCreated() {
        val editor = editor(null, Note())
        editor.addAudio(audio)
        runBlocking { editor.save() }
        val id = checkNotNull(editor.id)
        assertEquals(listOf(audio), stored(id).audios)
        assertTrue(stored(id).title.isEmpty())
        editor.close()
    }

    private companion object {
        const val CREATED = 1_700_000_000_000L
    }
}

package com.klaver.notes.desktop.editor

import com.klaver.notes.desktop.data.NotesDatabase
import com.klaver.notes.desktop.data.StoredNote
import com.klaver.notes.desktop.main.isEmpty
import com.klaver.notes.shared.merge.canonical
import com.klaver.notes.shared.merge.mergeNote
import com.klaver.notes.shared.model.Note
import kotlinx.coroutines.flow.Flow

/**
 * What the editor reads and writes of the database. A save never writes over what changed in the
 * database since the editor read the note: the editor gives the version its note comes from
 * (`base`), and a note changed since (a label renamed, a change received by the synchronisation, an
 * action of the main window) is merged with the note of the editor, as the synchronisation merges
 * two devices (`mergeNote`), in the same transaction.
 */
class EditorStore(private val database: NotesDatabase) {

    /** The note [id] now and after each change, `null` once it is deleted for good. */
    fun observe(id: String): Flow<StoredNote?> = database.observeNote(id)

    /** Creates [note]; returns its identity. */
    suspend fun create(note: Note): String = database.createNote(note).id

    /**
     * Writes [note], the note of the editor made from [base], over the note [id]; returns the note
     * written: [note] itself, or [note] merged with what changed in the database since [base].
     * `null` if the note was deleted for good meanwhile: it is not written again (it would come
     * back on every device).
     */
    suspend fun save(id: String, base: Note, note: Note): Note? = saveStored(id, base, note)?.note

    /** [save], with the revision the note written has in the database. */
    suspend fun saveStored(id: String, base: Note, note: Note): StoredNote? = database.write {
        val current = note(id)?.note ?: return@write null
        val written =
            if (current.canonical() == base.canonical()) note.canonical()
            else mergeNote(id, base, note, localDeleted = false, current).note ?: current
        putNote(id, written)
        // (the revision it has now: a note written as it was keeps its revision)
        note(id)?.copy(note = written)
    }

    /**
     * Deletes for good the note [id] emptied in the editor (as the editor of Notes Android, which
     * deletes a note closed empty), unless something was written in it meanwhile in the database
     * (it is then saved merged). Returns whether it was deleted.
     */
    suspend fun deleteEmptied(id: String, base: Note, note: Note): Boolean = database.write {
        val current = note(id)?.note ?: return@write false
        if (current.canonical() == base.canonical() || current.isEmpty()) {
            deleteNote(id)
            true
        } else {
            mergeNote(id, base, note, localDeleted = false, current).note?.let { putNote(id, it) }
            false
        }
    }

    /**
     * Gives [label] back to the note [id], at [index] of its labels ("Undo" of a label taken away,
     * the editor closed).
     */
    suspend fun addLabel(id: String, label: String, index: Int) {
        database.write { updateNote(id) { it.copy(labels = it.labels.withLabelAt(label, index)) } }
    }

    /** Deletes the note [id] for good ("Delete forever" of a note of the bin). */
    suspend fun deleteForever(id: String) {
        database.deleteNotes(listOf(id))
    }

    /**
     * The editor holds the note [id] from now on: what the synchronisation receives for it waits
     * until [endEditing] (see `EditingNotes`).
     */
    fun beginEditing(id: String) = database.editing.begin(id)

    fun endEditing(id: String) = database.editing.end(id)
}

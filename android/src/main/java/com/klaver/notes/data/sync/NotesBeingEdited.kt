package com.klaver.notes.data.sync

import androidx.annotation.VisibleForTesting
import java.util.concurrent.CopyOnWriteArrayList

/**
 * The notes open in an editor. An editor holds the note it shows and saves it whole: a version
 * received from another device meanwhile would be written over by the next save, and lost for every
 * device. So the synchronisation leaves such a note alone, and merges what it received for it once
 * the editor has closed it (`SyncStore.isEditing`).
 *
 * The editor ([com.klaver.notes.presentation.viewmodel.edit.NoteModel]) calls [begin] with the id
 * of the note it holds, and [end] after its last save. Safe to call from any thread.
 */
object NotesBeingEdited {
    private val open = HashMap<Long, Int>()
    private val listeners = CopyOnWriteArrayList<() -> Unit>()

    fun begin(noteId: Long) {
        if (noteId == 0L) return
        synchronized(open) { open[noteId] = (open[noteId] ?: 0) + 1 }
    }

    fun end(noteId: Long) {
        synchronized(open) {
            val count = open[noteId] ?: return
            if (count <= 1) open.remove(noteId) else open[noteId] = count - 1
        }
        listeners.forEach { it() }
    }

    operator fun contains(noteId: Long): Boolean = synchronized(open) { noteId in open }

    /**
     * Forgets every note held: for the tests, where an editor of a test before (its model never
     * cleared) would still hold a note of the same id.
     */
    @VisibleForTesting fun clear() = synchronized(open) { open.clear() }

    /** [listener] is called each time a note is closed, on the thread that closed it. */
    fun addListener(listener: () -> Unit) {
        listeners += listener
    }

    fun removeListener(listener: () -> Unit) {
        listeners -= listener
    }
}

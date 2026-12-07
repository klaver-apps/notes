package com.klaver.notes.data

import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.annotation.VisibleForTesting
import androidx.room.withTransaction
import com.klaver.notes.data.model.BaseNote
import com.klaver.notes.presentation.widget.WidgetProvider
import com.klaver.notes.utils.cancelPinAndReminders
import java.io.File
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The new notes an editor created in the database when it opened (a note, a list or a document:
 * `EditActivity.createsNoteInDatabase`), until it is closed. The editor deletes such a note when it
 * is closed empty (`EditActivity.checkSave`); killed by the system with the app before, it never
 * is, and the note stayed in the lists, empty ("Empty note", A5 of 21b). Such a note left empty is
 * deleted at the next start of the app ([deleteEmptyLeft], A6 of 21e, 21b.5), with the same rule as
 * the editor: no title, text, item with text, attachment nor page.
 *
 * The ids are kept in a small file of the app (`noBackupFilesDir`, the ids only), written and read
 * one at a time, in order. The editors of this process are known in memory: the note of an editor
 * open (restored after the process was killed, opened from a widget…) is never deleted.
 */
object EditorNewNotes {

    private const val TAG = "EditorNewNotes"
    private const val FILE_NAME = "editor-new-notes.txt"

    /** The file is written and read one operation at a time, in order. */
    private val dispatcher = Dispatchers.IO.limitedParallelism(1)
    private val scope = CoroutineScope(SupervisorJob() + dispatcher)

    /** The notes of the editors open in this process. */
    private val inUse: MutableSet<Long> = ConcurrentHashMap.newKeySet()

    /** Whether the notes left were looked for in this process (once, at its first start). */
    private val cleaned = AtomicBoolean(false)

    private fun file(context: Context) = File(context.noBackupFilesDir, FILE_NAME)

    /** An editor created the note [id] in the database: kept until it is [closed]. */
    suspend fun created(context: Context, id: Long) {
        inUse += id
        val file = file(context)
        withContext(dispatcher) { write(file, read(file) + id) }
    }

    /** An editor of this process shows the note [id] (created, or restored after a kill). */
    fun opened(id: Long) {
        if (id != 0L) inUse += id
    }

    /** The editor of the note [id] is closed (the note saved, or deleted when empty). */
    fun closed(context: Context, id: Long) {
        if (id == 0L) return
        inUse -= id
        val file = file(context)
        scope.launch { read(file).let { ids -> if (id in ids) write(file, ids - id) } }
    }

    /**
     * Deletes the notes left empty by editors that were never closed (the app killed with them),
     * once in the process, from its first main screen; nothing if the database is not there yet.
     * The note of an editor open in this process is kept for later.
     */
    fun deleteEmptyLeft(context: ContextWrapper): Job? {
        val database = NotesDatabase.getDatabase(context).value ?: return null
        if (!cleaned.compareAndSet(false, true)) return null
        val app = context.applicationContext as ContextWrapper
        val file = file(app)
        return scope.launch {
            val ids = read(file)
            if (ids.isEmpty()) return@launch
            val left = ids.filter { it !in inUse }
            val deleted =
                try {
                    left.mapNotNull { id -> deleteIfEmpty(database, id) }
                } catch (e: Exception) {
                    Log.w(TAG, "Deleting the notes left empty by editors failed", e)
                    return@launch
                }
            // The notes of the editors still open stay listed until they are closed
            write(file, ids - left.toSet())
            if (deleted.isNotEmpty()) app.cancelPinAndReminders(deleted)
            if (deleted.isNotEmpty()) {
                WidgetProvider.sendBroadcast(app, deleted.map { it.id }.toLongArray())
            }
        }
    }

    /**
     * Deletes the note [id] if it is empty, in one transaction (a version received meanwhile from
     * another device is never deleted): returns it then.
     */
    private suspend fun deleteIfEmpty(database: NotesDatabase, id: Long): BaseNote? =
        database.withTransaction {
            val dao = database.getBaseNoteDao()
            val note =
                dao.get(id)?.takeIf { it.isEmptyAsInTheEditor() } ?: return@withTransaction null
            dao.delete(id)
            note
        }

    /** Empty as the editor tells it when it is closed (`NoteModel.isEmpty`). */
    private fun BaseNote.isEmptyAsInTheEditor() =
        title.isEmpty() &&
            body.isEmpty() &&
            items.none { it.body.isNotEmpty() } &&
            files.isEmpty() &&
            images.isEmpty() &&
            audios.isEmpty() &&
            pages.isEmpty()

    private fun read(file: File): List<Long> =
        try {
            if (file.exists()) file.readLines().mapNotNull { it.trim().toLongOrNull() }
            else emptyList()
        } catch (e: IOException) {
            Log.w(TAG, "Reading the new notes of the editors failed", e)
            emptyList()
        }

    private fun write(file: File, ids: List<Long>) {
        try {
            if (ids.isEmpty()) file.delete()
            else file.writeText(ids.distinct().joinToString("\n", postfix = "\n"))
        } catch (e: IOException) {
            Log.w(TAG, "Writing the new notes of the editors failed", e)
        }
    }

    /** A new process, for the tests: no editor open, the notes left looked for again. */
    @VisibleForTesting
    fun forgetThisProcess() {
        inUse.clear()
        cleaned.set(false)
    }
}

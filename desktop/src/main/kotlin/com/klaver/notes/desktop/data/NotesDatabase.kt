package com.klaver.notes.desktop.data

import com.klaver.notes.shared.model.Note
import com.klaver.notes.shared.model.NoteFolder
import java.awt.EventQueue
import java.io.File
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.transformWhile
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext

/**
 * The database of the desktop app: the notes, the labels, the tracking of their changes for the
 * synchronisation, and what is kept for each paired device. One encrypted file ([Sql]).
 *
 * How to use it:
 * - **The interface** reads with the `observe…` functions (a [Flow] that gives the result again
 *   after each change, computed off the thread of the interface) and writes with the `suspend`
 *   functions ([write] and the shortcuts under it), from any coroutine.
 * - **The synchronisation**, which runs on threads of its own, uses the blocking forms
 *   ([readBlocking], [writeBlocking]) and gives the device the changes come from (`origin`).
 *
 * Everything goes through one connection, one block at a time; a block of [write] is one
 * transaction. The blocking forms refuse to run on the thread of the interface.
 */
class NotesDatabase
internal constructor(
    private val sql: Sql,
    val file: File,
    private val clock: () -> Long = System::currentTimeMillis,
) : AutoCloseable {
    private val lock = ReentrantLock()
    private var writer: NotesWriter? = null
    @Volatile private var closed = false

    /** The notes open in an editor: what the synchronisation receives for them waits. */
    val editing = EditingNotes()

    private val _changes = MutableStateFlow(0L)

    /** Grows after each block of [write] that wrote something. */
    val changes: StateFlow<Long> = _changes.asStateFlow()

    private val _hiddenImages =
        MutableSharedFlow<List<String>>(
            extraBufferCapacity = HIDDEN_IMAGES_BUFFER,
            onBufferOverflow = BufferOverflow.DROP_OLDEST,
        )

    /**
     * The names of the images of each hidden note written (hidden just now, or changed while
     * hidden; by anything: a screen, the editor, the synchronisation): what keeps images in memory
     * forgets these ([com.klaver.notes.desktop.main.Thumbnails.forget]).
     */
    val hiddenImages: SharedFlow<List<String>> = _hiddenImages.asSharedFlow()

    // --- Blocking forms (synchronisation, tests, start and stop of the app) ---

    /** Reads in one consistent state. Blocks: never on the thread of the interface. */
    fun <T> readBlocking(block: NotesReader.() -> T): T {
        checkThread()
        return lock.withLock {
            check(!closed) { "Database closed" }
            (writer ?: NotesReader(sql)).block()
        }
    }

    /**
     * Writes in one transaction: all of [block], or nothing if it throws. Blocks: never on the
     * thread of the interface.
     *
     * @param origin the device the changes were received from, `null` for the changes made on this
     *   computer (see [NotesWriter.origin])
     */
    fun <T> writeBlocking(origin: String? = null, block: NotesWriter.() -> T): T {
        checkThread()
        val result = lock.withLock {
            check(!closed) { "Database closed" }
            val outer = writer
            if (outer != null) {
                // Called from a block of write: part of its transaction
                check(outer.origin == origin) { "A block of another origin is being written" }
                return outer.block()
            }
            val inner = NotesWriter(sql, origin, clock)
            writer = inner
            try {
                sql.transaction { inner.block() }
                    .also {
                        if (inner.hiddenImages.isNotEmpty()) {
                            _hiddenImages.tryEmit(inner.hiddenImages.toList())
                        }
                        if (inner.changed) _changes.update { it + 1 }
                    }
            } finally {
                writer = null
            }
        }
        return result
    }

    private fun checkThread() {
        check(!EventQueue.isDispatchThread()) {
            "The database is never used on the thread of the interface: use the suspend functions"
        }
    }

    // --- For the interface: suspend functions and flows ---

    suspend fun <T> read(block: NotesReader.() -> T): T =
        withContext(Dispatchers.IO) { readBlocking(block) }

    /** See [writeBlocking]. */
    suspend fun <T> write(origin: String? = null, block: NotesWriter.() -> T): T =
        withContext(Dispatchers.IO) { writeBlocking(origin, block) }

    /**
     * What [block] reads, now and again after each change of the database, when the result is not
     * the same as before. Read off the thread of the interface; ends when the database is closed.
     */
    fun <T> observe(block: NotesReader.() -> T): Flow<T> =
        changes
            .transformWhile {
                // Closed between two changes: nothing more to read
                val value = lock.withLock {
                    if (closed) null else Result.success(readBlocking(block))
                }
                if (value != null) emit(value.getOrThrow())
                value != null
            }
            .distinctUntilChanged()
            .flowOn(Dispatchers.IO)

    /** The notes of a list ([NotesReader.notes]), kept up to date. */
    fun observeNotes(query: NoteQuery): Flow<List<StoredNote>> = observe { notes(query) }

    /** A note, kept up to date; `null` once it is deleted for good. */
    fun observeNote(id: String): Flow<StoredNote?> = observe { note(id) }

    fun observeLabels(): Flow<List<StoredLabel>> = observe { labels() }

    fun observeFoldersOfHiddenNotes(): Flow<Set<NoteFolder>> = observe { foldersOfHiddenNotes() }

    /**
     * The counter of changes, each time it changes: something to send to the other devices (a note
     * or a label changed or deleted, by anything), or just received from one of them.
     */
    fun observeRevision(): Flow<Long> = observe { revision() }

    suspend fun note(id: String): StoredNote? = read { note(id) }

    /** Adds a note; returns it with its new identity. */
    suspend fun createNote(note: Note): StoredNote = write { createNote(note) }

    /** Saves the note [id] ([NotesWriter.putNote]); `false` if nothing changed. */
    suspend fun saveNote(id: String, note: Note): Boolean = write { putNote(id, note) }

    /**
     * Changes several notes at once (move, pin, colour, labels, hide…), in one transaction:
     * `updateNotes(ids) { it.copy(folder = NoteFolder.ARCHIVED) }`.
     */
    suspend fun updateNotes(ids: Collection<String>, transform: (Note) -> Note): Int = write {
        updateNotes(ids, transform)
    }

    /**
     * Deletes notes for good. Returns them: given back to [restoreNotes] ("Undo"), they are the
     * same notes again. Their files are left in place ([AttachmentStore.delete]).
     */
    suspend fun deleteNotes(ids: Collection<String>): List<StoredNote> = write { deleteNotes(ids) }

    /** Puts back notes deleted for good by [deleteNotes]. */
    suspend fun restoreNotes(notes: Collection<StoredNote>) = write {
        notes.forEach { putNote(it.id, it.note) }
    }

    suspend fun addLabel(value: String): Boolean = write { addLabel(value) }

    suspend fun renameLabel(oldValue: String, newValue: String): Boolean = write {
        renameLabel(oldValue, newValue)
    }

    suspend fun deleteLabel(value: String): Boolean = write { deleteLabel(value) }

    // --- File ---

    /**
     * Writes everything in the main file (empties the write-ahead log): before the file is copied
     * (backup). Blocks.
     */
    fun checkpoint() {
        lock.withLock {
            check(!closed) { "Database closed" }
            sql.query("PRAGMA wal_checkpoint(TRUNCATE)") {}
        }
    }

    override fun close() {
        lock.withLock {
            if (closed) return
            closed = true
            sql.close()
        }
        // Lets the flows end
        _changes.update { it + 1 }
    }

    companion object {
        /** The file of the database, relative to the data folder. */
        const val FILE = "notes.db"

        private const val HIDDEN_IMAGES_BUFFER = 64

        /**
         * Opens the database [file] with [key], making or migrating it as needed.
         *
         * @throws DatabaseUnreadableException if the file exists and this key doesn't open it
         * @throws DatabaseTooNewException if a newer version of the app wrote it
         */
        fun open(
            file: File,
            key: ByteArray,
            clock: () -> Long = System::currentTimeMillis,
        ): NotesDatabase = open(file, key, clock, Schema.MIGRATIONS)

        internal fun open(
            file: File,
            key: ByteArray,
            clock: () -> Long,
            migrations: List<Migration>,
        ): NotesDatabase {
            file.absoluteFile.parentFile.mkdirs()
            val sql = Sql.open(file, key)
            try {
                Schema.migrate(sql, file, migrations)
                // The single row of the state, made with the database and never replaced
                sql.execute(
                    "INSERT INTO SyncState (id, revision, databaseId) SELECT 0, 0, ? " +
                        "WHERE NOT EXISTS (SELECT 1 FROM SyncState WHERE id = 0)",
                    newSyncId(),
                )
            } catch (e: Throwable) {
                sql.close()
                throw e
            }
            return NotesDatabase(sql, file, clock)
        }
    }
}

/**
 * The notes open in an editor. An editor holds the note it shows and saves it whole: a version
 * received from another device meanwhile would be written over by the next save, and lost for every
 * device. So the synchronisation leaves such a note alone and merges what it received once the
 * editor has closed it (`SyncStore.isEditing`).
 *
 * An editor calls [begin] when it opens a note that exists (or once it has created it), and [end]
 * after its last save. Safe to call from any thread.
 */
class EditingNotes {
    private val open = HashMap<String, Int>()
    private val listeners = java.util.concurrent.CopyOnWriteArrayList<() -> Unit>()

    fun begin(id: String) {
        synchronized(open) { open[id] = (open[id] ?: 0) + 1 }
    }

    fun end(id: String) {
        synchronized(open) {
            val count = open[id] ?: return
            if (count <= 1) open.remove(id) else open[id] = count - 1
        }
        listeners.forEach { it() }
    }

    operator fun contains(id: String): Boolean = synchronized(open) { id in open }

    /** [listener] is called each time a note is closed, on the thread that closed it. */
    fun addListener(listener: () -> Unit) {
        listeners += listener
    }

    fun removeListener(listener: () -> Unit) {
        listeners -= listener
    }
}

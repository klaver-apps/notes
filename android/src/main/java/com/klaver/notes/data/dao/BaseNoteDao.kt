package com.klaver.notes.data.dao

import android.content.ContextWrapper
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.RawQuery
import androidx.room.Transaction
import androidx.room.Update
import androidx.sqlite.db.SupportSQLiteQuery
import com.klaver.notes.R
import com.klaver.notes.data.model.Audio
import com.klaver.notes.data.model.BaseNote
import com.klaver.notes.data.model.FileAttachment
import com.klaver.notes.data.model.Folder
import com.klaver.notes.data.model.LabelsInBaseNote
import com.klaver.notes.data.model.ListItem
import com.klaver.notes.data.model.Reminder
import com.klaver.notes.data.model.Type
import com.klaver.notes.data.model.jsonEscaped
import com.klaver.notes.data.sync.PageTextIndex
import com.klaver.notes.presentation.getQuantityString
import com.klaver.notes.presentation.showToast
import com.klaver.notes.shared.model.NotePage
import com.klaver.notes.shared.model.textFiles
import com.klaver.notes.utils.charLimit
import com.klaver.notes.utils.log
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

data class NoteIdReminder(val id: Long, val reminders: List<Reminder>)

/** The pages of a document, with its id. */
data class NoteIdPages(val id: Long, val pages: List<NotePage>)

data class NoteReminder(
    val id: Long,
    val title: String,
    val type: Type,
    val reminders: List<Reminder>,
)

/** Maximum allowed size of a note body in MB (~340,000 characters) */
const val MAX_BODY_SIZE_MB = 1.5

@Dao
interface BaseNoteDao {

    @RawQuery fun query(query: SupportSQLiteQuery): Int

    /**
     * Saves [baseNote]: over the note of its id if there is one, else as a new note (with a new id
     * if its id is 0). Returns its id.
     *
     * A note that exists is updated, not replaced (`INSERT OR REPLACE` deletes the row and inserts
     * it again): the tracking of the changes ([com.klaver.notes.data.sync.SyncTracking]) sees what
     * changed, and a note saved as it was is not seen as changed.
     */
    @Transaction
    suspend fun insert(baseNote: BaseNote): Long {
        if (baseNote.id != 0L && update(baseNote) > 0) return baseNote.id
        return insertNew(baseNote)
    }

    @Insert suspend fun insertNew(baseNote: BaseNote): Long

    @Update suspend fun update(baseNote: BaseNote): Int

    private fun BaseNote.truncated(): Pair<Boolean, BaseNote> {
        return if (body.length > MAX_BODY_CHAR_LENGTH) {
            Pair(
                true,
                copy(
                    body = body.take(MAX_BODY_CHAR_LENGTH),
                    spans = spans.filter { it.isInsideBounds() },
                ),
            )
        } else Pair(false, this)
    }

    suspend fun insertSafe(context: ContextWrapper, baseNote: BaseNote): Long {
        val (truncated, note) = baseNote.truncated()
        if (truncated) {
            context.log(
                TAG,
                "Note (id: ${note.id}, title: '${note.title}') is too big to insert. Truncating to ${note.body.length} characters (was: ${baseNote.body.length})",
            )
            context.showToast(
                context.getString(
                    R.string.note_too_big_truncating,
                    note.body.length,
                    baseNote.body.length,
                )
            )
        }
        return insert(note)
    }

    suspend fun insertSafe(context: ContextWrapper, baseNotes: List<BaseNote>): List<Long> {
        val truncatedNotes = mutableListOf<BaseNote>()
        var truncatedCharacterSize = 0
        val notes = baseNotes.map { baseNote ->
            val (truncated, note) = baseNote.truncated()
            if (truncated) {
                truncatedCharacterSize += baseNote.body.length
                truncatedNotes.add(note)
            }
            note
        }
        if (truncatedNotes.isNotEmpty()) {
            context.log(
                TAG,
                "${truncatedNotes.size} Notes are too big to save, they were truncated to $truncatedCharacterSize characters",
            )
            context.showToast(
                context.getQuantityString(
                    R.plurals.notes_too_big_truncating,
                    truncatedNotes.size,
                    truncatedCharacterSize,
                )
            )
        }
        return insert(notes)
    }

    @Insert suspend fun insert(baseNotes: List<BaseNote>): List<Long>

    @Update suspend fun updateAll(baseNotes: List<BaseNote>)

    @Update(entity = BaseNote::class) suspend fun update(labelsInBaseNotes: List<LabelsInBaseNote>)

    @Query("SELECT COUNT(*) FROM BaseNote") fun count(): Int

    @Query("DELETE FROM BaseNote WHERE id = :id") suspend fun delete(id: Long)

    @Query("DELETE FROM BaseNote WHERE id IN (:ids)") suspend fun delete(ids: LongArray)

    /** Deletes the notes of [folder] among the hidden notes ([hidden]) or the others. */
    @Query("DELETE FROM BaseNote WHERE folder = :folder AND hidden = :hidden")
    suspend fun deleteFrom(folder: Folder, hidden: Boolean)

    /** The notes of [folder] outside of the hidden notes. */
    fun getByFolder(folder: Folder): Flow<List<BaseNote>> = getByFolder(folder, hidden = false)

    /** The notes of [folder] among the hidden notes ([hidden]) or the others. */
    @Query(
        "SELECT * FROM BaseNote WHERE folder = :folder AND hidden = :hidden ORDER BY pinned DESC, timestamp DESC"
    )
    fun getByFolder(folder: Folder, hidden: Boolean): Flow<List<BaseNote>>

    /** The folders that have hidden notes (chips of the hidden notes: archived, deleted). */
    @Query("SELECT DISTINCT folder FROM BaseNote WHERE hidden = 1")
    fun getFoldersOfHiddenNotes(): Flow<List<Folder>>

    @Query("UPDATE BaseNote SET hidden = :hidden WHERE id IN (:ids)")
    suspend fun updateHidden(ids: LongArray, hidden: Boolean)

    /** Whether the note [id] is hidden, `null` if it doesn't exist. */
    @Query("SELECT hidden FROM BaseNote WHERE id = :id") fun isHidden(id: Long): Boolean?

    /** All the notes of the folder NOTES, the hidden ones included. */
    @Query("SELECT * FROM BaseNote WHERE folder = 'NOTES' ORDER BY pinned DESC, timestamp DESC")
    suspend fun getAllNotes(): List<BaseNote>

    // A hidden note is never pinned in the notifications, its content would be shown
    @Query(
        "SELECT * FROM BaseNote WHERE folder = 'NOTES' AND isPinnedToStatus = 1 AND hidden = 0 ORDER BY timestamp DESC"
    )
    suspend fun getAllPinnedToStatusNotes(): List<BaseNote>

    @Query("SELECT * FROM BaseNote") fun getAll(): List<BaseNote>

    @Query("SELECT * FROM BaseNote WHERE id IN (:ids)") fun getByIds(ids: LongArray): List<BaseNote>

    @Query("SELECT B.id FROM BaseNote B") fun getAllIds(): List<Long>

    @Query("SELECT * FROM BaseNote WHERE id = :id") fun get(id: Long): BaseNote?

    /**
     * The note [id] now and after each change of the notes (`null` once deleted): the editor
     * follows the note it shows (sous-étape 27).
     */
    @Query("SELECT * FROM BaseNote WHERE id = :id") fun observe(id: Long): Flow<BaseNote?>

    /**
     * The note [id] for an editor that has just declared it holds it
     * ([com.klaver.notes.data.sync.NotesBeingEdited]). Read in a transaction of its own, which
     * waits for the one that may be writing: a version the synchronisation was writing when the
     * note was declared held is read, never missed (the editor would save its older note over it),
     * and the synchronisation writes none after it (it looks at the notes held in its own
     * transaction, `AndroidSyncStore.applyIncoming`).
     */
    @Transaction suspend fun getForEditing(id: Long): BaseNote? = get(id)

    @Query("SELECT * FROM BaseNote WHERE title = :title")
    fun getByTitle(title: String): List<BaseNote>

    @Query("SELECT images FROM BaseNote WHERE id = :id") fun getImages(id: Long): String

    @Query("SELECT images FROM BaseNote WHERE id IN (:ids)")
    fun getImages(ids: LongArray): List<String>

    @Query("SELECT files FROM BaseNote WHERE id IN (:ids)")
    fun getFiles(ids: LongArray): List<String>

    @Query("SELECT audios FROM BaseNote WHERE id IN (:ids)")
    fun getAudios(ids: LongArray): List<String>

    @Query("SELECT images FROM BaseNote") fun getAllImages(): List<String>

    @Query("SELECT files FROM BaseNote") fun getAllFiles(): List<String>

    @Query("SELECT audios FROM BaseNote") fun getAllAudios(): List<String>

    /** The pages of the documents (JSON, `Converters.jsonToPages`): the notes that have some. */
    @Query("SELECT pages FROM BaseNote WHERE pages != '[]'") fun getAllPages(): List<String>

    @Query("SELECT pages FROM BaseNote WHERE id IN (:ids) AND pages != '[]'")
    fun getPages(ids: LongArray): List<String>

    /**
     * The documents out of the bin that have pages, with their pages: those whose text the phone
     * reads (`PageTextReader`).
     */
    @Query(
        "SELECT id, pages FROM BaseNote WHERE type = 'DOCUMENT' AND folder != 'DELETED' " +
            "AND pages != '[]'"
    )
    suspend fun getDocumentPages(): List<NoteIdPages>

    @Query("SELECT pages FROM BaseNote WHERE folder = 'DELETED' AND hidden = :hidden")
    suspend fun getDeletedNotePages(hidden: Boolean): List<String>

    /**
     * Writes the pages of the document [id] and nothing else of it: to call in the transaction that
     * read them (`DocumentPages`), as [updateChecked].
     */
    @Query("UPDATE BaseNote SET pages = :pages WHERE id = :id")
    suspend fun updatePages(id: Long, pages: List<NotePage>)

    /** [updatePages], the document dated of this change. */
    @Query(
        "UPDATE BaseNote SET pages = :pages, modifiedTimestamp = :modifiedTimestamp WHERE id = :id"
    )
    suspend fun updatePages(id: Long, pages: List<NotePage>, modifiedTimestamp: Long)

    // The text of the pages, for the search (derived from the files of the texts, see PageTexts)

    @Query("SELECT * FROM PageTextIndex") fun observePageTexts(): Flow<List<PageTextIndex>>

    @Query("SELECT DISTINCT name FROM PageTextIndex") suspend fun getPageTextNames(): List<String>

    @Query("SELECT * FROM PageTextIndex WHERE name IN (:names) ORDER BY name, page")
    suspend fun getPageTexts(names: List<String>): List<PageTextIndex>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPageTexts(texts: List<PageTextIndex>)

    @Query("DELETE FROM PageTextIndex WHERE name = :name") suspend fun deletePageTexts(name: String)

    @Query("SELECT id, reminders FROM BaseNote WHERE reminders IS NOT NULL AND reminders != '[]'")
    suspend fun getAllReminders(): List<NoteIdReminder>

    @Query(
        "SELECT * FROM BaseNote WHERE folder = 'NOTES' AND ((reminders IS NOT NULL AND reminders != '[]') OR isPinnedToStatus == 1)"
    )
    suspend fun getAllWithRemindersOrPinned(): List<BaseNote>

    @Query("SELECT color FROM BaseNote WHERE id = :id ") fun getColorOfNote(id: Long): String?

    /** The type of the note [id], `null` if it doesn't exist. */
    @Query("SELECT type FROM BaseNote WHERE id = :id") fun getTypeOfNote(id: Long): Type?

    /** The notes with reminders (screen of the reminders), outside of the hidden notes. */
    @Query(
        "SELECT * FROM BaseNote WHERE reminders IS NOT NULL AND reminders != '[]' AND folder = 'NOTES' AND hidden = 0"
    )
    fun getAllWithReminders(): Flow<List<BaseNote>>

    /** The deleted notes among the hidden notes ([hidden]) or the others (empty the bin). */
    @Query("SELECT id FROM BaseNote WHERE folder = 'DELETED' AND hidden = :hidden")
    suspend fun getDeletedNoteIds(hidden: Boolean): LongArray

    @Query("SELECT id FROM BaseNote WHERE folder = 'DELETED' AND modifiedTimestamp < :before")
    suspend fun getDeletedNoteIdsOlderThan(before: Long): LongArray

    @Query("SELECT images FROM BaseNote WHERE folder = 'DELETED' AND hidden = :hidden")
    suspend fun getDeletedNoteImages(hidden: Boolean): List<String>

    @Query("SELECT files FROM BaseNote WHERE folder = 'DELETED' AND hidden = :hidden")
    suspend fun getDeletedNoteFiles(hidden: Boolean): List<String>

    @Query("SELECT audios FROM BaseNote WHERE folder = 'DELETED' AND hidden = :hidden")
    suspend fun getDeletedNoteAudios(hidden: Boolean): List<String>

    @Query("UPDATE BaseNote SET folder = :folder WHERE id IN (:ids)")
    suspend fun move(ids: LongArray, folder: Folder)

    @Query(
        "UPDATE BaseNote SET folder = :folder, modifiedTimestamp = :timestamp WHERE id IN (:ids)"
    )
    suspend fun move(ids: LongArray, folder: Folder, timestamp: Long)

    @Query(
        "UPDATE BaseNote SET folder = :folder, modifiedTimestamp = :modifiedTimestamp WHERE id = :id"
    )
    suspend fun move(id: Long, folder: Folder, modifiedTimestamp: Long)

    @Query("SELECT DISTINCT color FROM BaseNote") suspend fun getAllColors(): List<String>

    @Query("UPDATE BaseNote SET color = :color WHERE id IN (:ids)")
    suspend fun updateColor(ids: LongArray, color: String)

    @Query("UPDATE BaseNote SET color = :newColor WHERE color = :oldColor")
    suspend fun updateColor(oldColor: String, newColor: String)

    @Query("UPDATE BaseNote SET pinned = :pinned WHERE id IN (:ids)")
    suspend fun updatePinned(ids: LongArray, pinned: Boolean)

    @Query("UPDATE BaseNote SET isPinnedToStatus = :isPinnedToStatus WHERE id = :id")
    fun updatePinnedToStatus(id: Long, isPinnedToStatus: Boolean)

    @Query("UPDATE BaseNote SET isPinnedToStatus = :isPinnedToStatus WHERE id IN (:ids)")
    fun updatePinnedToStatus(ids: LongArray, isPinnedToStatus: Boolean)

    @Query("UPDATE BaseNote SET labels = :labels WHERE id = :id")
    suspend fun updateLabels(id: Long, labels: List<String>)

    @Query("UPDATE BaseNote SET items = :items WHERE id = :id")
    suspend fun updateItems(id: Long, items: List<ListItem>)

    @Query("UPDATE BaseNote SET images = :images WHERE id = :id")
    suspend fun updateImages(id: Long, images: List<FileAttachment>)

    @Query("UPDATE BaseNote SET files = :files WHERE id = :id")
    suspend fun updateFiles(id: Long, files: List<FileAttachment>)

    @Query("UPDATE BaseNote SET audios = :audios WHERE id = :id")
    suspend fun updateAudios(id: Long, audios: List<Audio>)

    @Query("UPDATE BaseNote SET reminders = :reminders WHERE id = :id")
    suspend fun updateReminders(id: Long, reminders: List<Reminder>)

    @Query("UPDATE BaseNote SET spans = :spans WHERE id = :id")
    suspend fun updateSpans(
        id: Long,
        spans: List<com.klaver.notes.data.model.SpanRepresentation>,
    )

    // Truncate body at DB level without loading the row, to resolve oversized rows safely
    @Query("UPDATE BaseNote SET body = substr(body, 1, :limit) WHERE id = :id")
    suspend fun truncateBody(id: Long, limit: Int)

    /**
     * Both id and position can be invalid.
     *
     * Example of id being invalid - User adds a widget, then goes to Settings and clears app data.
     * Now the widget refers to a list which doesn't exist.
     *
     * Example of position being invalid - User adds a widget, goes to Settings, clears app data and
     * then imports a backup. Even if the backup contains the same list and it is inserted with the
     * same id, it may not be of the safe size.
     *
     * In this case, an exception will be thrown. It is the caller's responsibility to handle it.
     *
     * The list is read, then written: to call in a transaction (`WidgetProvider.checkItem`), else a
     * version received from another device in between is written over (sous-étape 25).
     */
    suspend fun updateChecked(id: Long, position: Int, checked: Boolean) =
        updateChecked(id, listOf(position), checked, touched = position)

    /**
     * see [updateChecked]. Unchecked, the item at [touched] (its box touched) is in progress, since
     * it was started or else since now; the item at [keepStarted] (the task unchecked because of
     * it) keeps when it was started; the others are not started (`design/listes-en-cours-plan.md`).
     */
    suspend fun updateChecked(
        id: Long,
        positions: List<Int>,
        checked: Boolean,
        touched: Int? = null,
        keepStarted: Int? = null,
    ) {
        val items =
            requireNotNull(get(id), { "updateChecked: Note with id '$id' does not exist" }).items
        positions.forEach { position ->
            val item = items[position]
            item.checked = checked
            if (!checked) {
                item.startedTimestamp =
                    when (position) {
                        touched -> item.startedTimestamp ?: System.currentTimeMillis()
                        keepStarted -> item.startedTimestamp
                        else -> null
                    }
            }
        }
        updateItems(id, items)
    }

    /**
     * Since we store the labels as a JSON Array, it is not possible to perform operations on it.
     * Thus, we use the 'Like' query which can return false positives sometimes.
     *
     * For example, a request for all base notes having the label 'Important' will also return base
     * notes with the label 'Unimportant'. To prevent this, we use the extension function `map`
     * directly on the FLow to filter the results accordingly.
     *
     * JSON escapes some characters ('/' is written '\/', a lone surrogate '\ud83d'): the label is
     * looked for as it is and as the JSON of the labels writes it ([jsonEscaped], the same escape),
     * else a label with such a character finds no note.
     */
    fun getByLabel(label: String): Flow<List<BaseNote>> {
        val result = getByLabel(label, label.jsonEscaped(), setOf(Folder.NOTES, Folder.ARCHIVED))
        return result.map { list -> list.filter { baseNote -> baseNote.labels.contains(label) } }
    }

    @Query(
        "SELECT * FROM BaseNote WHERE folder IN (:folders) AND hidden = 0 AND (labels LIKE '%' || :label || '%' OR labels LIKE '%' || :jsonLabel || '%') ORDER BY folder DESC, pinned DESC, timestamp DESC"
    )
    fun getByLabel(
        label: String,
        jsonLabel: String,
        folders: Collection<Folder>,
    ): Flow<List<BaseNote>>

    @Query(
        "SELECT * FROM BaseNote WHERE folder = :folder AND hidden = 0 AND labels == '[]' ORDER BY pinned DESC, timestamp DESC"
    )
    fun getWithoutLabel(folder: Folder): Flow<List<BaseNote>>

    suspend fun getListByLabel(label: String): List<BaseNote> {
        val result = getListByLabelImpl(label, label.jsonEscaped())
        return result.filter { baseNote -> baseNote.labels.contains(label) }
    }

    @Query(
        "SELECT * FROM BaseNote WHERE labels LIKE '%' || :label || '%' OR labels LIKE '%' || :jsonLabel || '%'"
    )
    suspend fun getListByLabelImpl(label: String, jsonLabel: String): List<BaseNote>

    /**
     * The notes of [folder] that contain [keyword] (title, text, items, and the labels among all
     * the notes), among all the notes ([label] empty), the notes without label ([label] null), or
     * the notes of [label]. Among the hidden notes if [hidden] (all of them, they have no view of a
     * label), else outside of them.
     *
     * The keyword is looked for in Kotlin, ignoring the case of every letter: the SQLite of Android
     * and SQLCipher, built without ICU, ignore in LIKE the case of the ASCII letters only ("école"
     * would not find "École"). Only the label is looked for by the query (exact, see [getByLabel]).
     *
     * A document is also found by the text read from its pages, up to date or to read again
     * ([PageTextIndex], by the files of the texts its pages name). The notes are narrowed first:
     * the text of the pages of a hidden document never brings it out of the hidden notes.
     */
    fun getByKeyword(
        keyword: String,
        folder: Folder,
        label: String?,
        hidden: Boolean = false,
    ): Flow<List<BaseNote>> {
        val result =
            when {
                hidden -> getByFolder(folder, hidden = true)
                label == null -> getWithoutLabel(folder)
                label == "" -> getByFolder(folder)
                else -> getByLabelImpl(folder, label, label.jsonEscaped())
            }
        // LIKE also finds the notes of the labels that contain this one ('Homework', 'work' for
        // 'Work'): only the notes of the label are kept, as in the view of the label. The text of
        // the labels is searched among all the notes only.
        return result.combine(observePageTexts()) { list, texts ->
            val found: Set<String> by lazy {
                texts.filter { it.text.contains(keyword, true) }.mapTo(HashSet()) { it.name }
            }
            list.filter { baseNote ->
                (hidden || label.isNullOrEmpty() || baseNote.labels.contains(label)) &&
                    (matchesKeyword(baseNote, keyword, searchLabels = hidden || label == "") ||
                        baseNote.pages.textFiles().any { it in found })
            }
        }
    }

    @Query(
        "SELECT * FROM BaseNote WHERE folder = :folder AND hidden = 0 AND (labels LIKE '%' || :label || '%' OR labels LIKE '%' || :jsonLabel || '%') ORDER BY pinned DESC, timestamp DESC"
    )
    fun getByLabelImpl(folder: Folder, label: String, jsonLabel: String): Flow<List<BaseNote>>

    private fun matchesKeyword(
        baseNote: BaseNote,
        keyword: String,
        searchLabels: Boolean,
    ): Boolean {
        if (baseNote.title.contains(keyword, true)) {
            return true
        }
        if (baseNote.body.contains(keyword, true)) {
            return true
        }
        if (searchLabels) {
            for (label in baseNote.labels) {
                if (label.contains(keyword, true)) {
                    return true
                }
            }
        }
        for (item in baseNote.items) {
            if (item.body.contains(keyword, true)) {
                return true
            }
        }
        return false
    }

    companion object {
        private const val TAG = "BaseNoteDao"

        val MAX_BODY_CHAR_LENGTH = MAX_BODY_SIZE_MB.charLimit()
    }
}

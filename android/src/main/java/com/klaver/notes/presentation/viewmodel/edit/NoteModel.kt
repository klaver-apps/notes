package com.klaver.notes.presentation.viewmodel.edit

import android.app.Application
import android.content.Intent
import android.graphics.Typeface
import android.net.Uri
import android.text.Editable
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.CharacterStyle
import android.text.style.StrikethroughSpan
import android.text.style.StyleSpan
import android.text.style.TypefaceSpan
import android.text.style.URLSpan
import android.util.Log
import androidx.core.text.getSpans
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.withTransaction
import com.klaver.notes.R
import com.klaver.notes.data.EditorNewNotes
import com.klaver.notes.data.NotesDatabase
import com.klaver.notes.data.dao.BaseNoteDao
import com.klaver.notes.data.document.DocumentPages
import com.klaver.notes.data.document.PageTexts
import com.klaver.notes.data.imports.txt.extractListItems
import com.klaver.notes.data.imports.txt.findListSyntaxRegex
import com.klaver.notes.data.model.Audio
import com.klaver.notes.data.model.BaseNote
import com.klaver.notes.data.model.FileAttachment
import com.klaver.notes.data.model.Folder
import com.klaver.notes.data.model.ListItem
import com.klaver.notes.data.model.NoteViewMode
import com.klaver.notes.data.model.Reminder
import com.klaver.notes.data.model.SpanRepresentation
import com.klaver.notes.data.model.Type
import com.klaver.notes.data.model.attachmentsDifferFrom
import com.klaver.notes.data.model.deepCopy
import com.klaver.notes.data.sync.NotesBeingEdited
import com.klaver.notes.data.sync.toBaseNote
import com.klaver.notes.data.sync.toNote
import com.klaver.notes.presentation.activity.note.reminders.ReminderReceiver
import com.klaver.notes.presentation.activity.note.reminders.RemindersActivity.Companion.NEW_REMINDER_ID
import com.klaver.notes.presentation.applySpans
import com.klaver.notes.presentation.showToast
import com.klaver.notes.presentation.view.misc.Progress
import com.klaver.notes.presentation.viewmodel.preference.NotesPreferences
import com.klaver.notes.presentation.viewmodel.preference.TextSizeSp
import com.klaver.notes.presentation.viewmodel.progress.AddFilesProgress
import com.klaver.notes.presentation.widget.WidgetProvider
import com.klaver.notes.shared.merge.canonical
import com.klaver.notes.shared.merge.mergeNote
import com.klaver.notes.shared.merge.outOfTheBinIfRewritten
import com.klaver.notes.shared.model.NoteFolder
import com.klaver.notes.shared.model.NotePage
import com.klaver.notes.shared.model.PageTextFile
import com.klaver.notes.shared.model.isSameAs
import com.klaver.notes.utils.DatabaseNotConnectedException
import com.klaver.notes.utils.Event
import com.klaver.notes.utils.FileError
import com.klaver.notes.utils.asAttachments
import com.klaver.notes.utils.backup.checkBackupOnSave
import com.klaver.notes.utils.backup.importAudio
import com.klaver.notes.utils.backup.importFile
import com.klaver.notes.utils.cancelPinAndReminders
import com.klaver.notes.utils.cancelReminder
import com.klaver.notes.utils.deleteAttachments
import com.klaver.notes.utils.getCurrentAudioDirectory
import com.klaver.notes.utils.getCurrentFilesDirectory
import com.klaver.notes.utils.getCurrentImagesDirectory
import com.klaver.notes.utils.getTempAudioFile
import com.klaver.notes.utils.scheduleReminder
import java.io.File
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

private const val TAG = "NoteModel"

data class BackupFile(val targetPath: String, val file: File)

/** Core ViewModel for note content editing, attachments, reminders, and auto-save logic. */
open class NoteModel(
    protected val app: Application,
    val preferences: NotesPreferences,
) : AndroidViewModel(app) {

    protected val database = NotesDatabase.getDatabase(app)
    protected var baseNoteDao: BaseNoteDao? = null

    /**
     * The lock of what is written to the database: the saves of the note ([saveNote]), its deletion
     * ([deleteBaseNote]), the changes of its attachments. It keeps the id the note gets when first
     * inserted ([SavedNote]). It reads nothing the main thread changes: a save writes the note as
     * it was taken when the save started (BUG-7-04).
     */
    private val attachmentMutex = Mutex()
    val textSize: TextSizeSp = preferences.textSizeNoteEditor.value

    var isNewNote = true

    var type = Type.NOTE

    /**
     * The note of the editor as it is in the database: its id once inserted, and whether it was
     * deleted. A new one for each note loaded ([setState]): a save started for the note before only
     * writes that note.
     */
    private class SavedNote(@Volatile var id: Long = 0L) {
        /**
         * Deleted (closed empty, deleted for good): a save that waits or comes after writes
         * nothing, it would bring the note back (BUG-7-03). Read and written under
         * [attachmentMutex].
         */
        var deleted = false

        /**
         * The note of the last save written, its order and when it was written ([epochs]): the
         * version a later save comes from when it is more recent than the version the editor showed
         * when that save started (sous-étape 27). Under [attachmentMutex].
         */
        var lastWritten: Triple<Long, BaseNote, Long>? = null

        /**
         * The order of the last save written ([saves]). Read and written under [attachmentMutex].
         */
        var written = 0L
    }

    @Volatile private var savedNote = SavedNote()

    /**
     * The order of the saves, given when a save takes the note: the saves wait for the lock on
     * other threads, and may take it in another order. A save that took the note before the one
     * last written doesn't write its older note over it.
     */
    private val saves = AtomicLong()

    var id: Long
        get() = savedNote.id
        set(value) {
            savedNote.id = value
        }

    /**
     * The note this editor holds for the synchronisation between devices ([NotesBeingEdited]): a
     * version received meanwhile waits, then is written and merged into the editor
     * ([storedChange]). Held while the editor opens ([prefetch], [setState]) and while it has
     * changes not saved yet ([holdWhileChanged] to [releaseIfSaved]): the text being written is not
     * changed under the cursor (sous-étape 27). Guarded by [holdLock].
     */
    private var heldId = 0L
    private val holdLock = Any()

    /** The saves started and not ended yet: the note is only given back once they are. */
    private val pendingSaves = AtomicInteger()
    @Volatile private var cleared = false

    private fun hold(noteId: Long) {
        synchronized(holdLock) {
            if (noteId == heldId) return
            if (heldId != 0L) NotesBeingEdited.end(heldId)
            heldId = noteId
            if (noteId != 0L) NotesBeingEdited.begin(noteId)
        }
    }

    private fun release() = hold(0L)

    /**
     * The editor changed the note (not saved yet): held until the save that writes the change
     * ([releaseIfSaved]), so that what the synchronisation receives meanwhile waits (sous-étape
     * 27). On the main thread.
     */
    fun holdWhileChanged() {
        if (cleared || id == 0L) return
        hold(id)
    }

    /**
     * Gives the note back to the synchronisation when the editor has nothing left to save: the note
     * as the model has it (the editor updates it first) is the one in the database, and no save is
     * running. What was received for it meanwhile is then written, and merged into the editor
     * ([storedChange]). On the main thread, where the saves start.
     */
    fun releaseIfSaved() {
        if (cleared || pendingSaves.get() > 0) return
        if (isModified()) return
        release()
    }

    override fun onCleared() {
        cleared = true
        // The editor is closed: its new note was saved, or deleted when empty
        EditorNewNotes.closed(app, id)
        // A save still running writes the note the editor shows: it gives it back when it ends
        if (pendingSaves.get() == 0) release()
        super.onCleared()
    }

    var folder = Folder.NOTES
    var color = preferences.defaultNoteColor.value

    var title = String()
    var pinned = false
    var isPinnedToStatus = false
    /** Hidden note, see [BaseNote.hidden]. A new note created among the hidden notes is hidden. */
    var hidden = false

    /**
     * The pages of a document ([BaseNote.pages]), as the database holds them: the editor saves the
     * note whole, they are saved with it. Changed through
     * [com.klaver.notes.data.document.DocumentPages] only, and followed here when the editor shows
     * a version written in the database ([takeMerged]). Observed by the editor of a document
     * ([shownPages]).
     */
    var pages: List<NotePage>
        get() = shownPages.value
        set(value) {
            shownPages.value = value
        }

    /** [pages], as the editor of a document shows them (sous-étape 09). */
    val shownPages: StateFlow<List<NotePage>>
        field = MutableStateFlow<List<NotePage>>(emptyList())

    /**
     * What writes the pages of the document ([pages]) in the database, in the files of the app the
     * editor reads; `null` while the database is not there.
     */
    val documentPages: DocumentPages?
        get() = database.value?.let { DocumentPages(app, it) }

    /** The file of the text of a page [name], read in the files of the app; off the main thread. */
    fun readPageText(name: String): PageTextFile? = PageTexts.read(app, name)

    var timestamp = System.currentTimeMillis()
    var modifiedTimestamp = System.currentTimeMillis()

    /** Replaced as a whole ([setLabels]), never changed in place: a save can keep it as it is. */
    var labels: List<String> = emptyList()
        private set

    var body: Editable = SpannableStringBuilder()

    /**
     * The items of a list. Replaced as a whole ([setItems]), never changed in place: a list read on
     * another thread doesn't change while it is read (BUG-7-04).
     */
    @Volatile
    var items: List<ListItem> = emptyList()
        private set

    val images: StateFlow<List<FileAttachment>>
        field = MutableStateFlow<List<FileAttachment>>(emptyList())
    val files: StateFlow<List<FileAttachment>>
        field = MutableStateFlow<List<FileAttachment>>(emptyList())
    val audios: StateFlow<List<Audio>>
        field = MutableStateFlow<List<Audio>>(emptyList())
    val reminders: StateFlow<List<Reminder>>
        field = MutableStateFlow<List<Reminder>>(emptyList())
    val viewMode: StateFlow<NoteViewMode>
        field = MutableStateFlow(NoteViewMode.EDIT)
    val addingFiles: StateFlow<Progress?>
        field = MutableStateFlow<Progress?>(null)
    val eventBus: StateFlow<Event<List<FileError>>?>
        field = MutableStateFlow<Event<List<FileError>>?>(null)

    fun setViewMode(mode: NoteViewMode) {
        viewMode.value = mode
    }

    var imageRoot = app.getCurrentImagesDirectory()
    var audioRoot = app.getCurrentAudioDirectory()
    var filesRoot = app.getCurrentFilesDirectory()

    /**
     * The note as it was loaded or last saved, or as the database had it when the editor merged it
     * ([rebased]): the version of the database the note shown comes from. Set with [setBase].
     */
    @Volatile
    var originalNote: BaseNote? = null
        private set

    /** When [originalNote] was set ([epochs]). */
    @Volatile private var baseEpoch = 0L

    /**
     * A counter of the versions the notes of the editor come from: [originalNote] and the notes
     * written by the saves ([SavedNote.lastWritten]). The higher, the more recent.
     */
    private val epochs = AtomicLong()
    private val baseLock = Any()

    private fun setBase(note: BaseNote?): Long =
        synchronized(baseLock) {
            originalNote = note?.deepCopy()
            epochs.incrementAndGet().also { baseEpoch = it }
        }

    /** [originalNote] with [baseEpoch], read together. */
    private fun base(): Pair<BaseNote?, Long> = synchronized(baseLock) { originalNote to baseEpoch }

    /** Whether a change of the note has been saved since the editor was opened. */
    @Volatile
    var isEdited = false
        private set

    init {
        viewModelScope.launch {
            database.collect { db -> db?.let { baseNoteDao = it.getBaseNoteDao() } }
        }
    }

    /**
     * Adds the recording just made ("Temp.m4a" of the external cache). A recording missing (cache
     * cleared while recording) or unreadable is told to the user: thrown out of this coroutine, it
     * crashed the app (BUG-9-04).
     */
    fun addAudio() {
        // Not cancelled by the editor closed meanwhile: once copied to the audios, the recording is
        // deleted, and the note must have its copy. Cancelled after the copy, the copy stayed
        // without a note and the recording was lost (BUG-10-07)
        viewModelScope.launch(Dispatchers.IO) { withContext(NonCancellable) { addRecording() } }
    }

    private suspend fun addRecording() {
        val audio =
            try {
                app.importAudio(app.getTempAudioFile(), true)
            } catch (e: IOException) {
                onAudioNotAdded(e)
                return
            } catch (e: RuntimeException) {
                // MediaMetadataRetriever on a file that is not an audio
                onAudioNotAdded(e)
                return
            }
        attachmentMutex.withLock { changeAudios { it + audio } }
    }

    private fun onAudioNotAdded(e: Exception) {
        Log.e(TAG, "Adding the recording failed", e)
        app.showToast(R.string.something_went_wrong)
    }

    fun deleteAudio(audio: Audio) {
        viewModelScope.launch(Dispatchers.IO) {
            attachmentMutex.withLock { changeAudios { it - audio } }
            app.deleteAttachments(arrayListOf(audio))
        }
    }

    fun addImages(uris: Array<Uri>) {
        /*
        Regenerate because the directory may have been deleted between the time of activity creation
        and image addition
         */
        imageRoot = app.getCurrentImagesDirectory()
        requireNotNull(imageRoot) { "imageRoot is null" }
        addFiles(uris, imageRoot!!, FileType.IMAGE)
    }

    fun addFiles(uris: Array<Uri>) {
        /*
        Regenerate because the directory may have been deleted between the time of activity creation
        and image addition
         */
        filesRoot = app.getCurrentFilesDirectory()
        requireNotNull(filesRoot) { "filesRoot is null" }
        addFiles(uris, filesRoot!!, FileType.ANY)
    }

    private fun addFiles(uris: Array<Uri>, directory: File, fileType: FileType) {
        val errorWhileRenaming =
            if (fileType == FileType.IMAGE) {
                R.string.error_while_renaming_image
            } else {
                R.string.error_while_renaming_file
            }
        viewModelScope.launch(Dispatchers.IO) {
            addingFiles.value = AddFilesProgress(0, uris.size)

            val successes = ArrayList<FileAttachment>()
            val errors = ArrayList<FileError>()

            uris.forEachIndexed { index, uri ->
                val (fileAttachment, error) =
                    app.importFile(uri, directory, fileType, errorWhileRenaming)
                fileAttachment?.let { successes.add(it) }
                error?.let { errors.add(it) }
                addingFiles.value = AddFilesProgress(index + 1, uris.size)
            }

            addingFiles.value = AddFilesProgress(inProgress = false)

            if (successes.isNotEmpty()) {
                attachmentMutex.withLock {
                    when (fileType) {
                        FileType.IMAGE -> changeImages { it + successes }
                        FileType.ANY -> changeFiles { it + successes }
                    }
                }
            }

            if (errors.isNotEmpty()) {
                eventBus.value = Event(errors)
            }
        }
    }

    fun deleteImages(list: ArrayList<FileAttachment>) {
        viewModelScope.launch(Dispatchers.IO) {
            attachmentMutex.withLock { changeImages { it - list.toSet() } }
            app.deleteAttachments(list)
        }
    }

    fun deleteFiles(list: ArrayList<FileAttachment>) {
        viewModelScope.launch(Dispatchers.IO) {
            attachmentMutex.withLock { changeFiles { it - list.toSet() } }
            app.deleteAttachments(list)
        }
    }

    fun setLabels(list: List<String>) {
        labels = ArrayList(list)
    }

    /** The note read ahead by [prefetch], with its id. */
    private var prefetchedNote: Pair<Long, Deferred<BaseNote?>>? = null

    /**
     * Starts reading the note [id] from the database, while the editor is being created: [setState]
     * then waits less for it.
     *
     * The note is held ([hold]) before it is read: a version received from another device between
     * the reading and the moment the editor is shown would be written without the editor knowing,
     * and the next save would write the older note over it (sous-étape 23).
     */
    fun prefetch(id: Long) {
        val dao = baseNoteDao ?: return
        hold(id)
        prefetchedNote = id to viewModelScope.async(Dispatchers.IO) { dao.getForEditing(id) }
    }

    suspend fun setState(id: Long, createInDb: Boolean = true) {
        // Another note (onNewIntent): the editor is done with the one before
        if (this.id != 0L && this.id != id) EditorNewNotes.closed(app, this.id)
        // Another note: the saves still running for the one before write that one
        savedNote = SavedNote()
        val prefetched = prefetchedNote?.takeIf { it.first == id }?.second
        prefetchedNote = null
        if (id != 0L) {
            isNewNote = false
            // Held before it is read, never after: see prefetch
            hold(id)

            val baseNote =
                prefetched?.await()
                    ?: withContext(Dispatchers.IO) { baseNoteDao?.getForEditing(id) }

            if (baseNote != null) {
                setBase(baseNote)

                this.id = id
                folder = baseNote.folder
                color = baseNote.color

                title = baseNote.title
                pinned = baseNote.pinned
                timestamp = baseNote.timestamp
                modifiedTimestamp = baseNote.modifiedTimestamp

                setLabels(baseNote.labels)

                body = baseNote.body.applySpans(baseNote.spans)

                setItems(baseNote.items)

                images.value = baseNote.images
                files.value = baseNote.files
                audios.value = baseNote.audios
                reminders.value = baseNote.reminders
                setViewMode(baseNote.viewMode)
                isPinnedToStatus = baseNote.isPinnedToStatus
                hidden = baseNote.hidden
                pages = baseNote.pages
                // A document stays one whatever editor opened it: saved with the type of the
                // editor of the notes, it would become a note that hides its pages. And a note
                // opened in the editor of the documents stays a note (never converted, D27)
                if (baseNote.type == Type.DOCUMENT || type == Type.DOCUMENT) type = baseNote.type
            } else {
                setBase(createBaseNote(createInDb))
                app.showToast(R.string.cant_find_note)
            }
        } else setBase(createBaseNote(createInDb))
        // Shown by an editor of this process: never taken for a note left by an editor killed
        EditorNewNotes.opened(this.id)
        hold(this.id)
    }

    private suspend fun createBaseNote(createInDb: Boolean = true): BaseNote {
        val baseNote = getBaseNote()
        if (createInDb) {
            id =
                withContext(Dispatchers.IO) {
                    baseNoteDao?.insertSafe(app, baseNote) ?: throw DatabaseNotConnectedException()
                }
            // Deleted at the next start if the app is killed with the editor and it stays empty
            EditorNewNotes.created(app, id)
        }
        return baseNote.copy(id = id)
    }

    suspend fun deleteBaseNote(checkAutoSave: Boolean = true) {
        val note = savedNote
        // Under the lock of the saves: a save that is writing the note ends first, and the note is
        // marked deleted, a save that waits or comes after doesn't write it again (BUG-7-03). Its
        // id read there: a new note inserted by a save meanwhile is the one deleted
        val (id, stored) =
            withContext(Dispatchers.IO) {
                attachmentMutex.withLock {
                    note.deleted = true
                    val dao = baseNoteDao ?: throw DatabaseNotConnectedException()
                    // The pages as the database holds them: a page added meanwhile (DocumentPages)
                    // goes with the document, its files too
                    val stored = dao.get(note.id)
                    dao.delete(note.id)
                    note.id to stored
                }
            }
        release()
        app.cancelPinAndReminders(id, reminders.value)
        WidgetProvider.sendBroadcast(app, longArrayOf(id))
        // The files of the pages of a document, as those of its attachments (a file another note
        // names is kept: deleteAttachments)
        val pageFiles = (pages + stored?.pages.orEmpty()).distinct().asAttachments()
        val attachments = ArrayList(images.value + files.value + audios.value + pageFiles)
        if (attachments.isNotEmpty()) {
            withContext(Dispatchers.IO) { app.deleteAttachments(attachments) }
        }
        if (checkAutoSave) {
            app.checkBackupOnSave(preferences, forceFullBackup = true)
        }
    }

    fun setItems(items: List<ListItem>) {
        this.items = ArrayList(items)
    }

    /**
     * The date of modification the note has without its move (archived, put in the trash, restored
     * from its editor): its date before the move when it was only moved, the date of its
     * modification otherwise. "Annuler" gives it back, see [keepDateOfMove]. `null` until the note
     * is saved moved.
     */
    var modifiedTimestampWithoutMove: Long? = null
        private set

    /**
     * A note only moved keeps its date of modification, as when a selection is moved
     * (moveBaseNotes): a move is not a modification. Except put in the trash: it is then dated of
     * its deletion, the start of its delay before being removed for good
     * (BaseNoteDao.getDeletedNoteIdsOlderThan).
     */
    private fun keepDateOfMove() {
        val original = originalNote ?: return
        // Hidden or shown again: a move too, to or from the hidden notes
        if (folder == original.folder && hidden == original.hidden) return
        val onlyMoved =
            getBaseNote().copy(folder = original.folder, hidden = original.hidden) == original
        modifiedTimestampWithoutMove =
            if (onlyMoved) original.modifiedTimestamp else modifiedTimestamp
        if (onlyMoved && folder != Folder.DELETED) modifiedTimestamp = original.modifiedTimestamp
    }

    /**
     * A note of the bin that the user writes in (title, text, items, attachments, pages) leaves the
     * bin, as one rewritten on another device does (B3 of 21f, `outOfTheBinIfRewritten`). Put in
     * the bin from this editor, it stays there.
     */
    private fun leaveTheBinIfWritten() {
        val original = originalNote ?: return
        if (folder != Folder.DELETED) return
        val note = getBaseNote().toNote().outOfTheBinIfRewritten(original.toNote())
        if (note.folder != NoteFolder.DELETED) folder = Folder.NOTES
    }

    /**
     * A list whose tasks were only folded or unfolded keeps its date of modification: folding is
     * not a modification, though the note is saved with it.
     */
    private fun keepDateOfFold() {
        val original = originalNote ?: return
        fun BaseNote.unfolded() = copy(items = items.map { it.copy(collapsed = false) })
        val note = getBaseNote()
        if (note != original && note.unfolded() == original.unfolded()) {
            modifiedTimestamp = original.modifiedTimestamp
        }
    }

    suspend fun saveNote(checkBackupOnSave: Boolean = true): Long {
        leaveTheBinIfWritten()
        keepDateOfFold()
        keepDateOfMove()
        val note = savedNote
        val order = saves.incrementAndGet()
        // The note as it is shown now, taken on the thread that changes it (the main thread, as
        // the editor saves): the save, on Dispatchers.IO, reads nothing the main thread may change
        // meanwhile, its text, its items or its labels (BUG-7-04)
        val shown = getBaseNote()
        // The version of the database the note shown comes from: a version written meanwhile (by
        // the synchronisation) is merged with it, never written over (sous-étape 27)
        val (base, baseEpoch) = base()
        pendingSaves.incrementAndGet()
        try {
            return writeNote(note, order, shown, base, baseEpoch, checkBackupOnSave)
        } finally {
            if (pendingSaves.decrementAndGet() == 0 && cleared) release()
        }
    }

    private suspend fun writeNote(
        note: SavedNote,
        order: Long,
        shown: BaseNote,
        base: BaseNote?,
        baseEpoch: Long,
        checkBackupOnSave: Boolean,
    ): Long {
        // Once started, a save writes its note even if the editor is closed meanwhile (its
        // transaction would otherwise be cancelled, and the note of the editor lost)
        return withContext(Dispatchers.IO + NonCancellable) {
            val (saved, original) =
                attachmentMutex.withLock {
                    // Closed empty or deleted meanwhile: written again, it would come back
                    if (note.deleted) return@withContext note.id
                    // A save started after this one has written the note already, as it was then
                    if (order < note.written) return@withContext note.id
                    val current = note === savedNote
                    val toSave =
                        shown.copy(
                            // A note not created yet in the database (a file edited in place,
                            // converted into a note) is inserted with a new id: it keeps it, saved
                            // again it is the same note, not one more (BUG-5-06). Kept before the
                            // lock is released: a save waiting for it would otherwise insert the
                            // note once more (BUG-6-12)
                            id = if (shown.id != 0L) shown.id else note.id,
                            // Its attachments and reminders as they are now (immutable values,
                            // changed under this lock for the attachments): a former list would
                            // be written over one added or removed meanwhile
                            images = if (current) images.value else shown.images,
                            files = if (current) files.value else shown.files,
                            audios = if (current) audios.value else shown.audios,
                            reminders = if (current) reminders.value else shown.reminders,
                        )
                    // The most recent version this note comes from: the one the editor showed when
                    // the save started, or the note of a save written since that started before
                    // this one (its note holds everything that one had)
                    val from =
                        (note.lastWritten
                                ?.takeIf { (written, _, epoch) ->
                                    written < order && epoch > baseEpoch
                                }
                                ?.second ?: base)
                            // With the attachments and reminders the note is saved with: the
                            // editor changed them in the database itself (changeInDatabase),
                            // maybe since this save started. Left as they were, the database
                            // looked changed by another device: merged, a note put in the bin
                            // by this save left it there, as rewritten elsewhere, and the editor
                            // didn't show it (A3 of the final review). A change of another device
                            // the editor doesn't show is still merged
                            ?.let { if (current) it.withAttachmentsOf(toSave) else it }
                    val (id, written) = write(toSave, from)
                    if (toSave.id == 0L) note.id = id
                    // A note just created is held from now on, until the editor gives it back
                    if (current && !cleared) hold(id)
                    note.written = order
                    val saved =
                        (written ?: toSave).let { if (it.id == 0L) it.copy(id = id) else it }
                    // In the order the saves write: the last one written is the one kept
                    val original = originalNote
                    if (current && toSave != original) isEdited = true
                    val epoch =
                        if (current && written == null) setBase(saved)
                        // Merged with a version written meanwhile: the editor doesn't show it
                        // yet, the base stays until the editor has merged it (storedChange)
                        else epochs.incrementAndGet()
                    note.lastWritten = Triple(order, toSave.copy(id = saved.id), epoch)
                    saved to original
                }
            if (checkBackupOnSave) {
                checkBackupOnSave(saved, original)
            }
            // Hidden or shown again: its notifications show its content, or no longer do
            if (!saved.equalContents(original) || saved.hidden != original?.hidden) {
                app.sendBroadcast(
                    Intent(app, ReminderReceiver::class.java).apply {
                        action = ReminderReceiver.ACTION_UPDATE_NOTIFICATIONS
                        putExtra(ReminderReceiver.EXTRA_NOTE_ID, saved.id)
                    }
                )
            }
            return@withContext saved.id
        }
    }

    /**
     * Writes [toSave], the note of the editor made from [base]; returns its id, and the note
     * written when it is not [toSave]: [toSave] merged with a version written in the database since
     * [base] (by the synchronisation, while the editor did not hold the note), in the same
     * transaction. A save never writes over what it has not seen (sous-étape 27).
     */
    private suspend fun write(toSave: BaseNote, base: BaseNote?): Pair<Long, BaseNote?> {
        val db = database.value ?: throw DatabaseNotConnectedException()
        val dao = baseNoteDao ?: throw DatabaseNotConnectedException()
        if (toSave.id == 0L || base == null) return dao.insertSafe(app, toSave) to null
        return db.withTransaction {
            val current = dao.get(toSave.id)
            if (current == null || current == base) {
                // Deleted meanwhile (for good, on another device): the note of the editor, changed
                // since, comes back, as a note changed on one device and deleted on the other
                dao.insertSafe(app, toSave) to null
            } else {
                val merged = merge(base, toSave, current)
                if (merged.copies.isEmpty() && sameNote(merged.note, toSave)) {
                    // Nothing the editor did not have (its own change of an attachment): written
                    // as it is shown
                    dao.insertSafe(app, toSave) to null
                } else {
                    merged.copies.forEach { dao.insertSafe(app, it) }
                    dao.insertSafe(app, merged.note) to merged.note
                }
            }
        }
    }

    private fun BaseNote.withAttachmentsOf(note: BaseNote) =
        copy(
            images = note.images,
            files = note.files,
            audios = note.audios,
            reminders = note.reminders,
        )

    /** A note merged by [merge], and the copies to add next to it. */
    class Merged(val note: BaseNote, val copies: List<BaseNote>)

    /**
     * [local], the note of the editor made from [base], merged with [stored], a version of the
     * database made from [base] too: what each one changed is kept (`mergeNote`, as the
     * synchronisation merges two devices). What belongs to the editor only (its id, the pin in the
     * status bar) is that of [local].
     */
    fun merge(base: BaseNote, local: BaseNote, stored: BaseNote): Merged {
        val sorting = preferences.listItemSorting.value
        val merge =
            mergeNote(local.id.toString(), base.toNote(), local.toNote(), false, stored.toNote())
        val note = merge.note?.toBaseNote(local, sorting) ?: stored.copy(id = local.id)
        // A note made a list on one side and changed on the other: the version not kept is a note
        // of its own (as the synchronisation does), its text and items; its files stay with the
        // note (a file belongs to one note)
        val copies =
            merge.copies.map { copy ->
                copy.note
                    .toBaseNote(sorting = sorting)
                    .copy(images = emptyList(), files = emptyList(), audios = emptyList())
            }
        return Merged(note, copies)
    }

    /**
     * Whether [a] and [b] are the same note for the devices (as they exchange it: not its id, nor
     * the date of its modification, nor how the items of a list are laid out).
     */
    fun sameNote(a: BaseNote, b: BaseNote): Boolean =
        a.toNote().canonical().isSameAs(b.toNote().canonical())

    /** Adds the [copies] of a merge (see [merge]) as notes of their own. */
    suspend fun insertCopies(copies: List<BaseNote>) {
        if (copies.isEmpty()) return
        val dao = baseNoteDao ?: throw DatabaseNotConnectedException()
        withContext(Dispatchers.IO) { copies.forEach { dao.insertSafe(app, it) } }
    }

    /** What changed the note in the database since [base], the version the editor shows. */
    class StoredChange(val base: BaseNote, val stored: BaseNote?)

    /** The id of the note the editor follows in the database, 0 for none. */
    private val followedId = MutableStateFlow(0L)

    /**
     * Each change of the database that may concern the note of the editor, to look at with
     * [storedChange] (sous-étape 27). Only a signal: the note is read again then.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    val storedSignals: Flow<Unit> =
        followedId
            .flatMapLatest { id ->
                if (id == 0L) emptyFlow()
                else database.filterNotNull().flatMapLatest { it.getBaseNoteDao().observe(id) }
            }
            .map {}
            .conflate()

    /** Starts following the note of the editor in the database (once it is loaded). */
    fun followStored() {
        followedId.value = id
    }

    /**
     * The change of the note in the database since the version the editor shows ([originalNote]),
     * `null` when there is none: a version received from another device while the editor did not
     * hold the note, a reminder changed on its screen. Read under the lock of the saves: a save
     * merged with a version written meanwhile keeps [originalNote], so the editor merges it here
     * too. To give to the editor, which merges it with what it shows ([merge]) then calls
     * [rebased].
     */
    suspend fun storedChange(): StoredChange? =
        withContext(Dispatchers.IO) {
            attachmentMutex.withLock {
                val note = savedNote
                val id = note.id
                if (id == 0L || note.deleted) return@withLock null
                val base = originalNote ?: return@withLock null
                val stored = baseNoteDao?.get(id)
                if (stored == base) null else StoredChange(base, stored)
            }
        }

    /**
     * The editor shows [change] merged: the version of the database it comes from is now
     * [StoredChange.stored]. Whether it still was [StoredChange.base] (otherwise nothing is
     * changed, the next look sees what changed since).
     */
    fun rebased(change: StoredChange): Boolean {
        val stored = change.stored ?: return false
        synchronized(baseLock) {
            if (originalNote !== change.base) return false
            setBase(stored)
        }
        return true
    }

    /**
     * The model takes the note [merged] (the editor shows it, see [storedChange]), but its id, its
     * date of modification (the editor dates it when saving) and its type.
     */
    fun takeMerged(merged: BaseNote) {
        folder = merged.folder
        color = merged.color
        title = merged.title
        pinned = merged.pinned
        timestamp = merged.timestamp
        setLabels(merged.labels)
        body = merged.body.applySpans(merged.spans)
        setItems(merged.items)
        images.value = merged.images
        files.value = merged.files
        audios.value = merged.audios
        reminders.value = merged.reminders
        hidden = merged.hidden
        pages = merged.pages
    }

    suspend fun checkBackupOnSave(
        note: BaseNote = getBaseNote(),
        original: BaseNote? = originalNote,
    ) {
        app.checkBackupOnSave(
            preferences,
            note = note,
            forceFullBackup = original?.attachmentsDifferFrom(note) == true,
        )
    }

    fun isEmpty(): Boolean {
        return title.isEmpty() &&
            body.isEmpty() &&
            items.none { item -> item.body.isNotEmpty() } &&
            files.value.isEmpty() &&
            images.value.isEmpty() &&
            audios.value.isEmpty() &&
            pages.isEmpty()
    }

    fun isModified(): Boolean {
        return getBaseNote() != originalNote
    }

    /**
     * Changes the attachments of a kind of the note: [change] is applied to those the database
     * holds now, in one transaction, so that a version received meanwhile (written while the editor
     * did not hold the note) keeps its own (sous-étape 27); the editor shows the result. Under
     * [attachmentMutex].
     */
    private suspend fun <T> changeInDatabase(
        shown: MutableStateFlow<List<T>>,
        read: (BaseNote) -> List<T>,
        write: suspend (BaseNoteDao, Long, List<T>) -> Unit,
        with: (BaseNote, List<T>) -> BaseNote,
        change: (List<T>) -> List<T>,
    ): List<T> {
        val db = database.value ?: throw DatabaseNotConnectedException()
        val dao = baseNoteDao ?: throw DatabaseNotConnectedException()
        val id = id
        val (stored, changed) =
            withContext(Dispatchers.IO) {
                db.withTransaction {
                    val stored = if (id != 0L) dao.get(id) else null
                    stored to
                        change(stored?.let(read) ?: shown.value).also {
                            if (stored != null) write(dao, id, it)
                        }
                }
            }
        shown.value = changed
        // The database had the version the editor shows: it still has it, with this change
        synchronized(baseLock) {
            val base = originalNote
            if (stored != null && base != null && stored == base) setBase(with(base, changed))
        }
        return changed
    }

    private suspend fun changeImages(change: (List<FileAttachment>) -> List<FileAttachment>) =
        changeInDatabase(
            images,
            { it.images },
            { dao, id, list -> dao.updateImages(id, list) },
            { note, list -> note.copy(images = list) },
            change,
        )

    private suspend fun changeFiles(change: (List<FileAttachment>) -> List<FileAttachment>) =
        changeInDatabase(
            files,
            { it.files },
            { dao, id, list -> dao.updateFiles(id, list) },
            { note, list -> note.copy(files = list) },
            change,
        )

    private suspend fun changeAudios(change: (List<Audio>) -> List<Audio>) =
        changeInDatabase(
            audios,
            { it.audios },
            { dao, id, list -> dao.updateAudios(id, list) },
            { note, list -> note.copy(audios = list) },
            change,
        )

    /**
     * The note as it is now, as a copy that doesn't change with the editor: its items are copies,
     * its lists are not those of the model. Taken on the main thread, where the note is changed.
     */
    fun getBaseNote(): BaseNote {
        val spans = getFilteredSpans(body)
        val body = this.body.toString()
        val nonEmptyItems = this.items.withoutEmptyItems().map { it.clone() as ListItem }
        return BaseNote(
            id,
            type,
            folder,
            color,
            title,
            pinned,
            timestamp,
            modifiedTimestamp,
            labels.toList(),
            body,
            spans,
            nonEmptyItems,
            images.value,
            files.value,
            audios.value,
            reminders.value,
            viewMode.value,
            isPinnedToStatus,
            hidden,
            pages,
        )
    }

    /**
     * The items without text are not saved, but a task without text that has subtasks with text:
     * without it, its subtasks would become those of the task above once the note is reopened.
     */
    private fun List<ListItem>.withoutEmptyItems(): List<ListItem> {
        return filterIndexed { index, item ->
            item.body.isNotEmpty() ||
                (!item.isChild &&
                    drop(index + 1).takeWhile { it.isChild }.any { it.body.isNotEmpty() })
        }
    }

    private fun getFilteredSpans(spanned: Spanned): ArrayList<SpanRepresentation> {
        val representations = LinkedHashSet<SpanRepresentation>()
        spanned.getSpans<CharacterStyle>().forEach { span ->
            val end = spanned.getSpanEnd(span)
            val start = spanned.getSpanStart(span)
            val representation =
                SpanRepresentation(start, end, false, false, null, false, false, false)

            when (span) {
                is StyleSpan -> {
                    // A bold italic span (BOLD_ITALIC, from a text pasted) is both
                    representation.bold = span.style and Typeface.BOLD != 0
                    representation.italic = span.style and Typeface.ITALIC != 0
                }

                is URLSpan -> {
                    representation.link = true
                    representation.linkData = span.url
                }
                is TypefaceSpan -> representation.monospace = span.family == "monospace"
                is StrikethroughSpan -> representation.strikethrough = true
            }

            if (representation.isNotUseless()) {
                representations.add(representation)
            }
        }
        return getFilteredRepresentations(ArrayList(representations))
    }

    private fun getFilteredRepresentations(
        representations: ArrayList<SpanRepresentation>
    ): ArrayList<SpanRepresentation> {
        representations.forEachIndexed { index, representation ->
            val match = representations.find { spanRepresentation ->
                spanRepresentation.isEqualInSize(representation)
            }
            if (match != null && representations.indexOf(match) != index) {
                if (match.bold) {
                    representation.bold = true
                }
                if (match.link) {
                    representation.link = true
                    representation.linkData = match.linkData
                }
                if (match.italic) {
                    representation.italic = true
                }
                if (match.monospace) {
                    representation.monospace = true
                }
                if (match.strikethrough) {
                    representation.strikethrough = true
                }
                val copy = ArrayList(representations)
                copy[index] = representation
                copy.remove(match)
                return getFilteredRepresentations(copy)
            }
        }
        return representations
    }

    suspend fun removeReminder(reminder: Reminder) {
        app.cancelReminder(this.id, reminder.id)
        changeReminders { reminders -> reminders.filter { it.id != reminder.id } }
    }

    suspend fun addReminder(reminder: Reminder) {
        var newReminder = reminder
        changeReminders { reminders ->
            newReminder = reminder.copy(id = (reminders.maxOfOrNull { it.id } ?: -1) + 1)
            reminders + newReminder
        }
        app.scheduleReminder(id, newReminder)
    }

    suspend fun updateReminder(updatedReminder: Reminder) {
        if (updatedReminder.id != NEW_REMINDER_ID) {
            app.cancelReminder(id, updatedReminder.id)
        }
        var found = false
        changeReminders { reminders ->
            val idx = reminders.indexOfFirst { it.id == updatedReminder.id }
            found = idx != -1
            if (found) reminders.toMutableList().apply { set(idx, updatedReminder) } else reminders
        }
        if (found) app.scheduleReminder(id, updatedReminder)
    }

    /** As [changeImages], for the reminders. */
    private suspend fun changeReminders(change: (List<Reminder>) -> List<Reminder>) =
        attachmentMutex.withLock {
            changeInDatabase(
                reminders,
                { it.reminders },
                { dao, id, list -> dao.updateReminders(id, list) },
                { note, list -> note.copy(reminders = list) },
                change,
            )
        }

    suspend fun convertTo(noteType: Type) {
        // A document is never converted, in any direction
        if (type == Type.DOCUMENT) return
        when (noteType) {
            Type.DOCUMENT -> return
            Type.NOTE -> {
                body = SpannableStringBuilder(items.joinToString(separator = "\n") { it.body })
                type = Type.NOTE
                setItems(ArrayList())
            }
            Type.LIST -> {
                val text = body.toString()
                val listSyntaxRegex =
                    text.findListSyntaxRegex(checkContains = true, plainNewLineAllowed = true)
                if (listSyntaxRegex != null) {
                    setItems(text.extractListItems(listSyntaxRegex))
                } else {
                    setItems(
                        text.lines().mapIndexed { idx, itemText ->
                            ListItem(itemText, false, false, idx, mutableListOf())
                        }
                    )
                }
                type = Type.LIST
                body = SpannableStringBuilder()
            }
        }
        saveNote(checkBackupOnSave = false)
    }

    enum class FileType {
        IMAGE,
        ANY,
    }
}

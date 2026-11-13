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
import com.klaver.notes.R
import com.klaver.notes.data.NotesDatabase
import com.klaver.notes.data.dao.BaseNoteDao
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
import com.klaver.notes.presentation.activity.note.reminders.ReminderReceiver
import com.klaver.notes.presentation.activity.note.reminders.RemindersActivity.Companion.NEW_REMINDER_ID
import com.klaver.notes.presentation.applySpans
import com.klaver.notes.presentation.showToast
import com.klaver.notes.presentation.view.misc.Progress
import com.klaver.notes.presentation.viewmodel.preference.NotesPreferences
import com.klaver.notes.presentation.viewmodel.preference.TextSizeSp
import com.klaver.notes.presentation.viewmodel.progress.AddFilesProgress
import com.klaver.notes.presentation.widget.WidgetProvider
import com.klaver.notes.utils.Cache
import com.klaver.notes.utils.DatabaseNotConnectedException
import com.klaver.notes.utils.Event
import com.klaver.notes.utils.FileError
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
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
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
     * The note this editor holds for the synchronisation between devices ([NotesBeingEdited]): the
     * editor saves the note whole, so a version received meanwhile waits until the editor has
     * closed the note and written its last save. Guarded by [holdLock].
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

    override fun onCleared() {
        cleared = true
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

    /** The note as it was loaded or last saved (written under [attachmentMutex]). */
    @Volatile var originalNote: BaseNote? = null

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
        attachmentMutex.withLock {
            val copy = ArrayList(audios.value)
            copy.add(audio)
            audios.value = copy
            updateAudios()
        }
    }

    private fun onAudioNotAdded(e: Exception) {
        Log.e(TAG, "Adding the recording failed", e)
        app.showToast(R.string.something_went_wrong)
    }

    fun deleteAudio(audio: Audio) {
        viewModelScope.launch(Dispatchers.IO) {
            attachmentMutex.withLock {
                val copy = ArrayList(audios.value)
                copy.remove(audio)
                audios.value = copy
                updateAudios()
            }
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
                    val copy =
                        when (fileType) {
                            FileType.IMAGE -> ArrayList(images.value)
                            FileType.ANY -> ArrayList(files.value)
                        }
                    copy.addAll(successes)
                    when (fileType) {
                        FileType.IMAGE -> {
                            images.value = copy
                            updateImages()
                        }

                        FileType.ANY -> {
                            files.value = copy
                            updateFiles()
                        }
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
            attachmentMutex.withLock {
                val copy = ArrayList(images.value)
                copy.removeAll(list)
                images.value = copy
                updateImages()
            }
            app.deleteAttachments(list)
        }
    }

    fun deleteFiles(list: ArrayList<FileAttachment>) {
        viewModelScope.launch(Dispatchers.IO) {
            attachmentMutex.withLock {
                val copy = ArrayList(files.value)
                copy.removeAll(list)
                files.value = copy
                updateFiles()
            }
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
        // Another note: the saves still running for the one before write that one
        savedNote = SavedNote()
        val prefetched = prefetchedNote?.takeIf { it.first == id }?.second
        prefetchedNote = null
        if (id != 0L) {
            isNewNote = false
            // Held before it is read, never after: see prefetch
            hold(id)

            val cachedNote = Cache.list.find { baseNote -> baseNote.id == id }
            val baseNote =
                cachedNote
                    ?: prefetched?.await()
                    ?: withContext(Dispatchers.IO) { baseNoteDao?.getForEditing(id) }

            if (baseNote != null) {
                originalNote = baseNote.deepCopy()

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
            } else {
                originalNote = createBaseNote(createInDb)
                app.showToast(R.string.cant_find_note)
            }
        } else originalNote = createBaseNote(createInDb)
        hold(this.id)
    }

    private suspend fun createBaseNote(createInDb: Boolean = true): BaseNote {
        val baseNote = getBaseNote()
        if (createInDb) {
            id =
                withContext(Dispatchers.IO) {
                    baseNoteDao?.insertSafe(app, baseNote) ?: throw DatabaseNotConnectedException()
                }
        }
        return baseNote.copy(id = id)
    }

    suspend fun deleteBaseNote(checkAutoSave: Boolean = true) {
        val note = savedNote
        // Under the lock of the saves: a save that is writing the note ends first, and the note is
        // marked deleted, a save that waits or comes after doesn't write it again (BUG-7-03). Its
        // id read there: a new note inserted by a save meanwhile is the one deleted
        val id =
            withContext(Dispatchers.IO) {
                attachmentMutex.withLock {
                    note.deleted = true
                    baseNoteDao?.delete(note.id) ?: throw DatabaseNotConnectedException()
                    note.id
                }
            }
        release()
        app.cancelPinAndReminders(id, reminders.value)
        WidgetProvider.sendBroadcast(app, longArrayOf(id))
        val attachments = ArrayList(images.value + files.value + audios.value)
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
        keepDateOfFold()
        keepDateOfMove()
        val note = savedNote
        val order = saves.incrementAndGet()
        // The note as it is shown now, taken on the thread that changes it (the main thread, as
        // the editor saves): the save, on Dispatchers.IO, reads nothing the main thread may change
        // meanwhile, its text, its items or its labels (BUG-7-04)
        val shown = getBaseNote()
        pendingSaves.incrementAndGet()
        try {
            return writeNote(note, order, shown, checkBackupOnSave)
        } finally {
            if (pendingSaves.decrementAndGet() == 0 && cleared) release()
        }
    }

    private suspend fun writeNote(
        note: SavedNote,
        order: Long,
        shown: BaseNote,
        checkBackupOnSave: Boolean,
    ): Long {
        return withContext(Dispatchers.IO) {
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
                    val id =
                        baseNoteDao?.insertSafe(app, toSave)
                            ?: throw DatabaseNotConnectedException()
                    if (toSave.id == 0L) note.id = id
                    // A note just created is held from now on
                    if (current && !cleared) hold(id)
                    note.written = order
                    val saved = if (toSave.id == 0L) toSave.copy(id = id) else toSave
                    // In the order the saves write: the last one written is the one kept
                    val original = originalNote
                    if (current) {
                        if (toSave != original) isEdited = true
                        originalNote = saved.deepCopy()
                    }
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
            audios.value.isEmpty()
    }

    fun isModified(): Boolean {
        return getBaseNote() != originalNote
    }

    private suspend fun updateImages() {
        withContext(Dispatchers.IO) {
            baseNoteDao?.updateImages(id, images.value) ?: throw DatabaseNotConnectedException()
        }
    }

    private suspend fun updateFiles() {
        withContext(Dispatchers.IO) {
            baseNoteDao?.updateFiles(id, files.value) ?: throw DatabaseNotConnectedException()
        }
    }

    private suspend fun updateAudios() {
        withContext(Dispatchers.IO) {
            baseNoteDao?.updateAudios(id, audios.value) ?: throw DatabaseNotConnectedException()
        }
    }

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
        val updatedReminders = reminders.value.filter { it.id != reminder.id }
        updateReminders(updatedReminders)
    }

    suspend fun addReminder(reminder: Reminder) {
        val updatedReminders = ArrayList(reminders.value)
        val newReminder = reminder.copy(id = (updatedReminders.maxOfOrNull { it.id } ?: -1) + 1)
        updatedReminders.add(newReminder)
        updateReminders(updatedReminders)
        app.scheduleReminder(id, newReminder)
    }

    suspend fun updateReminder(updatedReminder: Reminder) {
        if (updatedReminder.id != NEW_REMINDER_ID) {
            app.cancelReminder(id, updatedReminder.id)
        }
        val updatedReminders = reminders.value.toMutableList()
        val idx = updatedReminders.indexOfFirst { it.id == updatedReminder.id }
        if (idx != -1) {
            updatedReminders[idx] = updatedReminder
            updateReminders(updatedReminders)
            app.scheduleReminder(id, updatedReminder)
        }
    }

    private suspend fun updateReminders(updatedReminders: List<Reminder>) {
        reminders.value = updatedReminders
        withContext(Dispatchers.IO) {
            baseNoteDao?.updateReminders(id, updatedReminders)
                ?: throw DatabaseNotConnectedException()
        }
    }

    suspend fun convertTo(noteType: Type) {
        when (noteType) {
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
        Cache.list = ArrayList()
        saveNote(checkBackupOnSave = false)
    }

    suspend fun refreshOriginalNote() {
        if (id == 0L) return
        val baseNote =
            withContext(Dispatchers.IO) {
                baseNoteDao?.get(id) ?: throw DatabaseNotConnectedException()
            }
        if (baseNote == null) return
        originalNote = baseNote.deepCopy()
        reminders.value = baseNote.reminders
    }

    enum class FileType {
        IMAGE,
        ANY,
    }
}

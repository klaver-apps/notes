package com.klaver.notes.presentation.viewmodel.main.fragment

import android.app.Activity
import android.app.Application
import android.net.Uri
import android.print.PdfPrintListener
import android.view.View
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.klaver.commons.R as CommonsR
import com.klaver.notes.R
import com.klaver.notes.data.NotesDatabase
import com.klaver.notes.data.dao.hideBaseNotes
import com.klaver.notes.data.dao.hideBaseNotesBack
import com.klaver.notes.data.dao.moveBaseNoteBack
import com.klaver.notes.data.dao.moveBaseNotes
import com.klaver.notes.data.dao.moveBaseNotesBack
import com.klaver.notes.data.document.PageTexts
import com.klaver.notes.data.model.BaseNote
import com.klaver.notes.data.model.Folder
import com.klaver.notes.data.model.SearchResult
import com.klaver.notes.data.model.deepCopy
import com.klaver.notes.presentation.activity.note.refreshStatusBarPin
import com.klaver.notes.presentation.createItemsFromNotes
import com.klaver.notes.presentation.getQuantityString
import com.klaver.notes.presentation.showSnackbar
import com.klaver.notes.presentation.showToast
import com.klaver.notes.presentation.view.misc.Progress
import com.klaver.notes.presentation.viewmodel.BaseViewModel
import com.klaver.notes.presentation.viewmodel.ExportMimeType
import com.klaver.notes.presentation.viewmodel.preference.BasePreference
import com.klaver.notes.presentation.viewmodel.preference.NotesPreferences
import com.klaver.notes.presentation.viewmodel.progress.ExportNotesProgress
import com.klaver.notes.utils.ActionMode
import com.klaver.notes.utils.backup.exportPdfFile
import com.klaver.notes.utils.backup.exportPdfFileFolder
import com.klaver.notes.utils.backup.exportPlainTextFile
import com.klaver.notes.utils.backup.exportPlainTextFileFolder
import com.klaver.notes.utils.backup.pdfExportFailureMessage
import com.klaver.notes.utils.backup.showExportedSnackbar
import com.klaver.notes.utils.cancelPinAndReminders
import com.klaver.notes.utils.getCurrentImagesDirectory
import com.klaver.notes.utils.getDocumentFolder
import com.klaver.notes.utils.log
import com.klaver.notes.utils.toReadablePath
import com.klaver.notes.utils.viewFile
import com.klaver.notes.utils.withCopiedAttachmentFiles
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class NotesFragmentViewModel(
    app: Application,
    preferences: NotesPreferences,
    private val savedState: SavedStateHandle = SavedStateHandle(),
) : BaseViewModel(app, preferences) {

    /**
     * The format and the ids of the notes to export, while the picker of the system is open: in the
     * saved state, as the app may be killed meanwhile. The selection, only in this model, is then
     * gone when the answer of the picker comes back (BUG-10-04).
     */
    private var exportMimeType: ExportMimeType?
        get() =
            savedState.get<String>(KEY_EXPORT_MIME_TYPE)?.let { name ->
                ExportMimeType.entries.firstOrNull { it.name == name }
            }
        set(value) {
            savedState[KEY_EXPORT_MIME_TYPE] = value?.name
        }

    private var exportIds: LongArray?
        get() = savedState[KEY_EXPORT_IDS]
        set(value) {
            savedState[KEY_EXPORT_IDS] = value
        }

    val imageRoot
        get() = app.getCurrentImagesDirectory()

    val actionMode = ActionMode()
    val progress: StateFlow<Progress?>
        field = MutableStateFlow<Progress?>(null)

    val folder: StateFlow<Folder>
        field = MutableStateFlow(Folder.NOTES)

    /** Whether the screen displayed shows the hidden notes (of [folder]). */
    val hidden: StateFlow<Boolean>
        field = MutableStateFlow(false)

    /** The notes of [folder] displayed, among the hidden notes if [hidden]. */
    fun setFolder(folder: Folder, hidden: Boolean = false) {
        this.hidden.value = hidden
        this.folder.value = folder
    }

    var currentLabel: String? = CURRENT_LABEL_EMPTY

    var keyword = String()
        set(value) {
            if (field != value || searchResults?.value?.isEmpty() == true) {
                field = value
                searchResults?.fetch(keyword, folder.value, currentLabel, hidden.value)
            }
        }

    var searchResults: SearchResult? = null

    init {
        viewModelScope.launch {
            combine(folder, hidden) { newFolder, newHidden -> newFolder to newHidden }
                .collect { (newFolder, newHidden) ->
                    searchResults?.fetch(keyword, newFolder, currentLabel, newHidden)
                }
        }
    }

    override fun initDatabase(database: NotesDatabase?) {
        super.initDatabase(database)
        if (database == null) return
        val dao = baseNoteDao ?: return
        if (searchResults == null) {
            searchResults = SearchResult(app, viewModelScope, dao, app::createItemsFromNotes)
        } else {
            searchResults!!.baseNoteDao = dao
        }
    }

    fun moveBaseNotes(folder: Folder, callable: (() -> Unit)? = null): LongArray {
        val ids = actionMode.selectedIds.toLongArray()
        actionMode.close(false)
        moveBaseNotes(ids, folder, callable)
        return ids
    }

    fun moveBaseNotes(ids: LongArray, folder: Folder, callable: (() -> Unit)? = null) {
        val dao = baseNoteDao ?: return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                app.moveBaseNotes(dao, ids, folder)
            } finally {
                callable?.invoke()
            }
        }
    }

    /**
     * "Annuler" of a note moved from its editor: see [com.klaver.notes.data.dao.moveBaseNoteBack].
     */
    fun moveBaseNoteBack(id: Long, folderFrom: Folder, movedTo: Folder, modifiedTimestamp: Long?) {
        val dao = baseNoteDao ?: return
        viewModelScope.launch(Dispatchers.IO) {
            app.moveBaseNoteBack(dao, id, folderFrom, movedTo, modifiedTimestamp)
        }
    }

    /** "Annuler" of [moveBaseNotes]: see [com.klaver.notes.data.dao.moveBaseNotesBack]. */
    fun moveBaseNotesBack(notesBefore: Collection<BaseNote>, movedTo: Folder) {
        val dao = baseNoteDao ?: return
        viewModelScope.launch(Dispatchers.IO) { app.moveBaseNotesBack(dao, notesBefore, movedTo) }
    }

    /**
     * Hides the selected notes ([hidden]), or shows them again. They leave the screen displayed:
     * the selection is closed.
     *
     * @return the notes as they were, for "Annuler" ([hideBaseNotesBack]).
     */
    fun hideSelectedBaseNotes(hidden: Boolean): List<BaseNote> {
        val notesBefore = actionMode.selectedNotes.values.toList()
        val ids = actionMode.selectedIds.toLongArray()
        actionMode.close(false)
        hideBaseNotes(ids, hidden)
        return notesBefore
    }

    fun hideBaseNotes(ids: LongArray, hidden: Boolean) {
        val dao = baseNoteDao ?: return
        viewModelScope.launch(Dispatchers.IO) { app.hideBaseNotes(dao, ids, hidden) }
    }

    /** "Annuler" of [hideSelectedBaseNotes]: each note hidden or not, and pinned, as it was. */
    fun hideBaseNotesBack(notesBefore: Collection<BaseNote>) {
        val dao = baseNoteDao ?: return
        viewModelScope.launch(Dispatchers.IO) { app.hideBaseNotesBack(dao, notesBefore) }
    }

    fun pinBaseNotes(pinned: Boolean) {
        val dao = baseNoteDao ?: return
        val ids = actionMode.selectedIds.toLongArray()
        actionMode.close(true)
        viewModelScope.launch(Dispatchers.IO) { dao.updatePinned(ids, pinned) }
    }

    fun pinBaseNotesToStatusBar(activity: Activity, pinnedToStatusBar: Boolean) {
        val dao = baseNoteDao ?: return
        val ids = actionMode.selectedIds.toLongArray()
        actionMode.close(true)
        viewModelScope.launch {
            val updatedNotes =
                withContext(Dispatchers.IO) {
                    dao.updatePinnedToStatus(ids, pinnedToStatusBar)
                    dao.getByIds(ids)
                }
            updatedNotes.forEach { activity.refreshStatusBarPin(it) }
        }
    }

    fun colorBaseNote(color: String) {
        val dao = baseNoteDao ?: return
        val ids = actionMode.selectedIds.toLongArray()
        actionMode.close(true)
        viewModelScope.launch(Dispatchers.IO) { dao.updateColor(ids, color) }
    }

    fun changeColor(oldColor: String, newColor: String) {
        val dao = baseNoteDao ?: return
        val defaultColor = preferences.defaultNoteColor.value
        if (oldColor == defaultColor) {
            preferences.defaultNoteColor.save(newColor)
        }
        viewModelScope.launch(Dispatchers.IO) { dao.updateColor(oldColor, newColor) }
    }

    /** The labels sheet changed the labels of the selection: it closes when the sheet does. */
    private var selectionLabelsChanged = false

    /** Applies the labels of the labels sheet to the selected notes now, the selection stays. */
    fun setLabelsOfSelectedNotes(labelsById: Map<Long, List<String>>) {
        val dao = baseNoteDao ?: return
        labelsById.forEach { (id, labels) ->
            actionMode.selectedNotes[id]?.let {
                actionMode.selectedNotes[id] = it.copy(labels = labels)
            }
        }
        selectionLabelsChanged = true
        viewModelScope.launch(Dispatchers.IO) {
            labelsById.forEach { (id, labels) -> dao.updateLabels(id, labels) }
        }
    }

    fun onLabelsSheetClosed() {
        if (selectionLabelsChanged) {
            selectionLabelsChanged = false
            actionMode.close(true)
        }
    }

    suspend fun deleteSelectedBaseNotes(): Collection<BaseNote> {
        return deleteBaseNotes(actionMode.selectedIds.toLongArray())
    }

    private suspend fun deleteBaseNotes(ids: LongArray): Collection<BaseNote> {
        val dao = baseNoteDao ?: return emptyList()
        val notes = withContext(Dispatchers.IO) { dao.getByIds(ids) }
        actionMode.close(false)
        app.cancelPinAndReminders(notes)
        return withContext(Dispatchers.IO) {
            dao.delete(ids)
            return@withContext notes
        }
    }

    suspend fun duplicateNotes(notes: Collection<BaseNote>): List<Long> {
        val dao = baseNoteDao ?: return emptyList()
        val now = System.currentTimeMillis()
        val copies: List<BaseNote> = notes.map { original ->
            original
                .deepCopy()
                .copy(
                    id = 0L,
                    title =
                        if (original.title.isNotEmpty())
                            "${original.title} (${app.getString(CommonsR.string.copy)})"
                        else app.getString(CommonsR.string.copy),
                    timestamp = now,
                    modifiedTimestamp = now,
                )
        }
        return withContext(Dispatchers.IO) {
            // The copies get their own files: deleting one keeps the attachments of the other
            val copied = copies.map { app.withCopiedAttachmentFiles(it) }
            val ids = dao.insert(copied)
            // The texts of the pages of a document copied, for the search: as those it copies
            copied.forEach { PageTexts.index(app, it.pages) }
            ids
        }
    }

    fun duplicateSelectedBaseNotes() {
        if (actionMode.isEmpty()) return
        val selected = actionMode.selectedNotes.values.toList()
        viewModelScope.launch {
            duplicateNotes(selected)
            actionMode.close(true)
            app.showToast(app.getQuantityString(R.plurals.duplicates, selected.size))
        }
    }

    fun saveNotes(notes: List<BaseNote>) {
        val dao = baseNoteDao ?: return
        viewModelScope.launch(Dispatchers.IO) { dao.insert(notes) }
    }

    fun <T> savePreference(preference: BasePreference<T>, value: T) {
        viewModelScope.launch(Dispatchers.IO) { preference.save(value) }
    }

    /**
     * Before the picker of the system is opened to export the notes selected in [mimeType]: they
     * are kept, with the format, in the saved state ([exportMimeType]).
     *
     * @return the notes selected.
     */
    fun prepareExport(mimeType: ExportMimeType): Collection<BaseNote> {
        exportMimeType = mimeType
        exportIds = actionMode.selectedIds.toLongArray()
        return actionMode.selectedNotes.values
    }

    /**
     * The notes to export and their format, as kept by [prepareExport], read again from the
     * database: after the app was killed, the selection is gone. Then forgotten. `null` if there is
     * nothing to export: no export prepared, or its notes deleted since; the user is told, and the
     * document [created] by the picker for one note, still empty, is deleted.
     */
    private suspend fun takeNotesToExport(created: Uri?): Pair<List<BaseNote>, ExportMimeType>? {
        val mimeType = exportMimeType
        val ids = exportIds
        exportMimeType = null
        exportIds = null
        val dao = baseNoteDao
        val notes =
            if (mimeType == null || ids == null || dao == null) null
            else {
                val order = ids.withIndex().associate { (index, id) -> id to index }
                withContext(Dispatchers.IO) { dao.getByIds(ids) }.sortedBy { order[it.id] }
            }
        if (notes.isNullOrEmpty()) {
            app.log(TAG, "Nothing to export: ${ids?.size} notes to export, ${notes?.size} found")
            actionMode.close(true)
            created?.let { deleteEmptyDocument(it) }
            app.showToast(
                if (notes == null) R.string.something_went_wrong else R.string.cant_find_note
            )
            return null
        }
        return notes to mimeType!!
    }

    /** Deletes the document [uri] created by the picker, if it is still empty. */
    private suspend fun deleteEmptyDocument(uri: Uri) {
        withContext(Dispatchers.IO) {
            try {
                val document = DocumentFile.fromSingleUri(app, uri)
                if (document != null && document.exists() && document.length() == 0L) {
                    document.delete()
                }
            } catch (e: Exception) {
                // Any error of the provider of documents: the empty document is left
                app.log(TAG, "Could not delete the document '$uri' left empty", throwable = e)
            }
        }
    }

    fun exportNoteToFile(
        fileUri: Uri,
        note: BaseNote,
        selectedExportMimeType: ExportMimeType,
        snackbarView: View,
    ) {
        val exceptionHandler = CoroutineExceptionHandler { _, throwable ->
            app.log(TAG, throwable = throwable)
            actionMode.close(true)
            app.showToast(R.string.something_went_wrong)
        }
        viewModelScope.launch(exceptionHandler) {
            when (selectedExportMimeType) {
                ExportMimeType.PDF -> {
                    exportPdfFile(
                        app,
                        note,
                        // A file of the app too (tests): deleted if the export fails
                        app.getDocumentFolder(fileUri)
                            ?: DocumentFile.fromSingleUri(app, fileUri)!!,
                        scope = viewModelScope,
                        // Created by the picker for this export: no empty file left (A7 of 21b)
                        deleteOnFailure = true,
                        pdfPrintListener =
                            object : PdfPrintListener {
                                override fun onSuccess(file: DocumentFile) {
                                    actionMode.close(true)
                                    val message = app.getQuantityString(R.plurals.exported_notes, 1)
                                    snackbarView.showFileSnackbar(
                                        "$message to '${app.toReadablePath(fileUri)}'",
                                        fileUri,
                                        ExportMimeType.PDF,
                                    )
                                }

                                override fun onFailure(message: CharSequence?) {
                                    app.log(TAG, stackTrace = message?.toString())
                                    actionMode.close(true)
                                    app.showToast(pdfExportFailureMessage(message))
                                }
                            },
                    )
                }
                else -> {
                    exportPlainTextFile(
                        app,
                        note,
                        DocumentFile.fromSingleUri(app, fileUri)!!,
                        selectedExportMimeType,
                    )
                    actionMode.close(true)
                    val message = app.getQuantityString(R.plurals.exported_notes, 1)
                    snackbarView.showFileSnackbar(
                        "$message to '${app.toReadablePath(fileUri)}'",
                        fileUri,
                        selectedExportMimeType,
                    )
                }
            }
        }
    }

    fun exportNotesToFolder(
        folderUri: Uri,
        notes: Collection<BaseNote>,
        selectedExportMimeType: ExportMimeType,
        snackbarView: View,
    ) {
        val exceptionHandler = CoroutineExceptionHandler { _, throwable ->
            app.log(TAG, throwable = throwable)
            actionMode.close(true)
            progress.value = ExportNotesProgress(inProgress = false)
            app.showToast(R.string.something_went_wrong)
        }
        viewModelScope.launch(exceptionHandler) {
            val counter = AtomicInteger(0)
            progress.value = ExportNotesProgress(total = notes.size)
            when (selectedExportMimeType) {
                ExportMimeType.PDF -> {
                    val folder = app.getDocumentFolder(folderUri)!!
                    // The notes failed: counter counts the notes ended, printed or failed. The
                    // export ends once, at the end of the last note (BUG-9-06)
                    val failed = AtomicInteger(0)
                    // Among them, the documents whose PDF can't be made (A7 of 21b)
                    val documentFailures = AtomicInteger(0)
                    val listener =
                        object : PdfPrintListener {
                            override fun onSuccess(file: DocumentFile) {
                                actionMode.close(true)
                                progress.value = ExportNotesProgress(inProgress = false)
                                val message =
                                    app.getQuantityString(R.plurals.exported_notes, counter.get())
                                snackbarView.showSnackbar(
                                    "$message to '${app.toReadablePath(folderUri)}'"
                                )
                            }

                            override fun onFailure(message: CharSequence?) {
                                app.log(TAG, stackTrace = message?.toString())
                                actionMode.close(true)
                                progress.value = ExportNotesProgress(inProgress = false)
                                val exported = counter.get() - failed.get()
                                val exportedMessage =
                                    app.getQuantityString(R.plurals.exported_notes, exported)
                                if (documentFailures.get() == failed.get()) {
                                    // Only documents whose PDF can't be made: told why, as the
                                    // exports to text tell it
                                    snackbarView.showExportedSnackbar(
                                        if (exported > 0)
                                            "$exportedMessage to '${app.toReadablePath(folderUri)}'"
                                        else null,
                                        failed.get(),
                                    )
                                    return
                                }
                                if (exported > 0) snackbarView.showSnackbar(exportedMessage)
                                app.showToast(R.string.something_went_wrong)
                            }
                        }
                    for (note in notes) {
                        exportPdfFileFolder(
                            app,
                            note,
                            folder,
                            progress = progress,
                            counter = counter,
                            total = notes.size,
                            failed = failed,
                            pdfPrintListener = listener,
                            scope = viewModelScope,
                            documentFailures = documentFailures,
                        )
                    }
                }
                else -> {
                    // The PDF of a document beside its file (D29) not made: the text is there
                    val pdfFailures = AtomicInteger(0)
                    for (note in notes) {
                        exportPlainTextFileFolder(
                            app,
                            note,
                            selectedExportMimeType,
                            app.getDocumentFolder(folderUri)!!,
                            progress = progress,
                            counter = counter,
                            total = notes.size,
                            pdfFailures = pdfFailures,
                        )
                    }
                    actionMode.close(true)
                    progress.value = ExportNotesProgress(inProgress = false)
                    val message = app.getQuantityString(R.plurals.exported_notes, counter.get())
                    snackbarView.showExportedSnackbar(
                        "$message to '${app.toReadablePath(folderUri)}'",
                        pdfFailures.get(),
                    )
                }
            }
        }
    }

    /** The answer of the picker of a folder opened by [prepareExport]. */
    fun exportSelectedNotesToFolder(folderUri: Uri, snackbarView: View) {
        viewModelScope.launch {
            val (notes, mimeType) = takeNotesToExport(created = null) ?: return@launch
            exportNotesToFolder(folderUri, notes, mimeType, snackbarView)
        }
    }

    /** The answer of the picker of a document opened by [prepareExport], for one note. */
    fun exportSelectedNoteToFile(fileUri: Uri, snackbarView: View) {
        viewModelScope.launch {
            val (notes, mimeType) = takeNotesToExport(created = fileUri) ?: return@launch
            exportNoteToFile(fileUri, notes.first(), mimeType, snackbarView)
        }
    }

    private fun View.showFileSnackbar(msg: String, fileUri: Uri, mimeType: ExportMimeType) {
        showSnackbar(msg, R.string.open_link) { app.viewFile(fileUri, mimeType.mimeType) }
    }

    companion object {
        private const val TAG = "NotesFragmentViewModel"

        private const val KEY_EXPORT_MIME_TYPE = "exportMimeType"
        private const val KEY_EXPORT_IDS = "exportIds"

        const val CURRENT_LABEL_EMPTY = ""
        val CURRENT_LABEL_NONE: String? = null
    }
}

package com.klaver.notes.presentation.viewmodel.edit

import android.app.Application
import android.net.Uri
import android.print.PdfPrintListener
import android.view.View
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.klaver.commons.R as CommonsR
import com.klaver.notes.R
import com.klaver.notes.data.dao.CommonDao
import com.klaver.notes.data.dao.LabelDao
import com.klaver.notes.data.document.PageTexts
import com.klaver.notes.data.model.BaseNote
import com.klaver.notes.data.model.Label
import com.klaver.notes.data.model.deepCopy
import com.klaver.notes.presentation.getQuantityString
import com.klaver.notes.presentation.showSnackbar
import com.klaver.notes.presentation.showToast
import com.klaver.notes.presentation.viewmodel.ExportMimeType
import com.klaver.notes.presentation.viewmodel.executeAsyncWithCallback
import com.klaver.notes.presentation.viewmodel.preference.NotesPreferences
import com.klaver.notes.utils.backup.exportPdfFile
import com.klaver.notes.utils.backup.exportPlainTextFile
import com.klaver.notes.utils.backup.exportPlainTextFileFolder
import com.klaver.notes.utils.backup.pdfExportFailureMessage
import com.klaver.notes.utils.backup.showExportedSnackbar
import com.klaver.notes.utils.getDocumentFolder
import com.klaver.notes.utils.log
import com.klaver.notes.utils.toReadablePath
import com.klaver.notes.utils.viewFile
import com.klaver.notes.utils.withCopiedAttachmentFiles
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class EditActivityViewModel(
    app: Application,
    preferences: NotesPreferences,
    private val savedState: SavedStateHandle = SavedStateHandle(),
) : NoteModel(app, preferences) {

    private val labelDao: LabelDao by lazy { database.value!!.getLabelDao() }
    private val commonDao: CommonDao by lazy { database.value!!.getCommonDao() }

    /**
     * The format chosen for the export of the note, set before the picker of the system is opened:
     * never set, every export was a text file, a PDF too (BUG-10-06). In the saved state, as the
     * app may be killed while the picker is open.
     */
    var selectedExportMimeType: ExportMimeType
        get() =
            savedState.get<String>(KEY_EXPORT_MIME_TYPE)?.let { name ->
                ExportMimeType.entries.firstOrNull { it.name == name }
            } ?: ExportMimeType.TXT
        set(value) {
            savedState[KEY_EXPORT_MIME_TYPE] = value.name
        }

    val allLabels: StateFlow<List<Label>> by lazy {
        labelDao.getAll().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    }

    fun exportNoteToFile(fileUri: Uri, note: BaseNote, snackbarView: View) {
        val exceptionHandler = CoroutineExceptionHandler { _, throwable ->
            app.log(TAG, throwable = throwable)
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
                                    val message = app.getQuantityString(R.plurals.exported_notes, 1)
                                    snackbarView.showFileSnackbar(
                                        "$message to '${app.toReadablePath(fileUri)}'",
                                        fileUri,
                                        ExportMimeType.PDF,
                                    )
                                }

                                override fun onFailure(message: CharSequence?) {
                                    app.log(TAG, stackTrace = message?.toString())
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

    /**
     * Exports the document [note] in a text format to the folder [folderUri], its PDF beside its
     * file (D29, sous-étape 15 of `archive/document-scanning`).
     */
    fun exportNoteToFolder(folderUri: Uri, note: BaseNote, snackbarView: View) {
        val exceptionHandler = CoroutineExceptionHandler { _, throwable ->
            app.log(TAG, throwable = throwable)
            app.showToast(R.string.something_went_wrong)
        }
        viewModelScope.launch(exceptionHandler) {
            val pdfFailures = AtomicInteger(0)
            exportPlainTextFileFolder(
                app,
                note,
                selectedExportMimeType,
                app.getDocumentFolder(folderUri)!!,
                counter = AtomicInteger(0),
                total = 1,
                pdfFailures = pdfFailures,
            )
            val message = app.getQuantityString(R.plurals.exported_notes, 1)
            snackbarView.showExportedSnackbar(
                "$message to '${app.toReadablePath(folderUri)}'",
                pdfFailures.get(),
            )
        }
    }

    private fun View.showFileSnackbar(msg: String, fileUri: Uri, mimeType: ExportMimeType) {
        showSnackbar(msg, R.string.open_link) { app.viewFile(fileUri, mimeType.mimeType) }
    }

    fun changeColor(oldColor: String, newColor: String) {
        val defaultColor = preferences.defaultNoteColor.value
        if (oldColor == defaultColor) {
            preferences.defaultNoteColor.save(newColor)
        }
        viewModelScope.launch(Dispatchers.IO) { baseNoteDao?.updateColor(oldColor, newColor) }
    }

    suspend fun duplicateNote(note: BaseNote) = duplicateNotes(listOf(note)).first()

    suspend fun duplicateNotes(notes: Collection<BaseNote>): List<Long> {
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
            val ids = baseNoteDao!!.insert(copied)
            // The texts of the pages of a document copied, for the search: as those it copies
            copied.forEach { PageTexts.index(app, it.pages) }
            ids
        }
    }

    suspend fun getAllLabels(): Array<String> =
        withContext(Dispatchers.IO) { labelDao.getArrayOfAll() }

    fun insertLabel(label: String, onComplete: (success: Boolean) -> Unit) =
        executeAsyncWithCallback(
            { labelDao.insert(Label(label, (labelDao.getMaxOrder() ?: -1) + 1)) },
            onComplete,
        )

    fun updateLabel(oldValue: String, newValue: String, onComplete: (success: Boolean) -> Unit) {
        executeAsyncWithCallback({ commonDao.updateLabel(oldValue, newValue) }, onComplete)
        val labelsHiddenPreference = preferences.labelsHidden
        val labelsHidden = labelsHiddenPreference.value.toMutableSet()
        if (labelsHidden.contains(oldValue)) {
            labelsHidden.remove(oldValue)
            labelsHidden.add(newValue)
            viewModelScope.launch(Dispatchers.IO) { labelsHiddenPreference.save(labelsHidden) }
        }
    }

    companion object {
        private const val TAG = "EditActivityViewModel"
        private const val KEY_EXPORT_MIME_TYPE = "exportMimeType"
    }
}

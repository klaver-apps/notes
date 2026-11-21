package com.klaver.notes.presentation.viewmodel.main.fragment

import android.app.Application
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.klaver.notes.data.model.Attachment
import com.klaver.notes.data.model.Audio
import com.klaver.notes.data.model.Converters
import com.klaver.notes.data.model.FileAttachment
import com.klaver.notes.data.model.Folder
import com.klaver.notes.data.model.Item
import com.klaver.notes.presentation.createItemsFromNotes
import com.klaver.notes.presentation.viewmodel.BaseViewModel
import com.klaver.notes.presentation.viewmodel.preference.NotesPreferences
import com.klaver.notes.utils.deleteAttachments
import com.klaver.notes.utils.pagesAsAttachments
import com.klaver.notes.utils.security.HiddenNotes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class DeletedViewModel(
    app: Application,
    preferences: NotesPreferences,
    savedState: SavedStateHandle = SavedStateHandle(),
) : BaseViewModel(app, preferences) {

    /** Deleted hidden notes (argument of the screen), or the others: each has its own bin. */
    private val hidden: Boolean = savedState[HiddenNotes.EXTRA_HIDDEN] ?: false

    @OptIn(ExperimentalCoroutinesApi::class)
    val deletedNotes: StateFlow<List<Item>> =
        databaseStateFlow
            .flatMapLatest { database ->
                database?.getBaseNoteDao()?.getByFolder(Folder.DELETED, hidden)
                    ?: flowOf(emptyList())
            }
            .map { list -> app.createItemsFromNotes(list) }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000),
                initialValue = emptyList(),
            )

    fun deleteAllTrashedBaseNotes() {
        val dao = baseNoteDao ?: return
        viewModelScope.launch {
            val ids: LongArray
            val images = ArrayList<FileAttachment>()
            val files = ArrayList<FileAttachment>()
            val audios = ArrayList<Audio>()
            withContext(Dispatchers.IO) {
                ids = dao.getDeletedNoteIds(hidden)
                val imageStrings = dao.getDeletedNoteImages(hidden)
                val fileStrings = dao.getDeletedNoteFiles(hidden)
                val audioStrings = dao.getDeletedNoteAudios(hidden)
                imageStrings.flatMapTo(images) { json -> Converters.jsonToFiles(json) }
                fileStrings.flatMapTo(files) { json -> Converters.jsonToFiles(json) }
                audioStrings.flatMapTo(audios) { json -> Converters.jsonToAudios(json) }
                // The files of the pages of the documents go with them
                files += dao.getDeletedNotePages(hidden).pagesAsAttachments()
                dao.deleteFrom(Folder.DELETED, hidden)
            }
            val attachments = ArrayList<Attachment>(images.size + files.size + audios.size)
            attachments.addAll(images)
            attachments.addAll(files)
            attachments.addAll(audios)
            withContext(Dispatchers.IO) { app.deleteAttachments(attachments, ids) }
        }
    }
}

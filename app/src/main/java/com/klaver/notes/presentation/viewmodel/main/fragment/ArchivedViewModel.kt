package com.klaver.notes.presentation.viewmodel.main.fragment

import android.app.Application
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.klaver.notes.data.model.Folder
import com.klaver.notes.data.model.Item
import com.klaver.notes.presentation.createItemsFromNotes
import com.klaver.notes.presentation.viewmodel.BaseViewModel
import com.klaver.notes.presentation.viewmodel.preference.NotesPreferences
import com.klaver.notes.utils.security.HiddenNotes
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

class ArchivedViewModel(
    app: Application,
    preferences: NotesPreferences,
    savedState: SavedStateHandle = SavedStateHandle(),
) : BaseViewModel(app, preferences) {

    /** Archived hidden notes (argument of the screen), or the others. */
    private val hidden: Boolean = savedState[HiddenNotes.EXTRA_HIDDEN] ?: false

    @OptIn(ExperimentalCoroutinesApi::class)
    val archivedNotes: StateFlow<List<Item>> =
        databaseStateFlow
            .flatMapLatest { database ->
                database?.getBaseNoteDao()?.getByFolder(Folder.ARCHIVED, hidden)
                    ?: flowOf(emptyList())
            }
            .map { list -> app.createItemsFromNotes(list) }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000),
                initialValue = emptyList(),
            )
}

package com.klaver.notes.presentation.viewmodel.main.fragment

import android.app.Application
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.klaver.notes.data.model.BaseNote
import com.klaver.notes.data.model.Folder
import com.klaver.notes.data.model.Item
import com.klaver.notes.data.model.Type
import com.klaver.notes.presentation.createItemsFromNotes
import com.klaver.notes.presentation.viewmodel.BaseViewModel
import com.klaver.notes.presentation.viewmodel.preference.NotesPreferences
import com.klaver.notes.presentation.viewmodel.preference.infoResId
import com.klaver.notes.utils.security.HiddenNotes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class NotesViewModel(
    app: Application,
    preferences: NotesPreferences,
    savedState: SavedStateHandle = SavedStateHandle(),
) : BaseViewModel(app, preferences) {

    /** The hidden notes (argument of the screen), or the notes overview. */
    private val hidden: Boolean = savedState[HiddenNotes.EXTRA_HIDDEN] ?: false

    /** The tab of the hidden notes is their own, the overview keeps its tab. */
    private val tabPreference =
        if (hidden) preferences.hiddenOverviewTab else preferences.overviewTab

    /**
     * Currently selected tab of the overview: [Type.NOTE], [Type.LIST] or [Type.DOCUMENT] (the name
     * of the type is kept; a value not known, as an older or broken one, reads as the notes).
     */
    val selectedType: StateFlow<Type> =
        tabPreference.flow
            .map { it.toOverviewType() }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.Eagerly,
                initialValue = tabPreference.value.toOverviewType(),
            )

    /**
     * All notes of the overview (all types), without the ones having a hidden label. The hidden
     * notes: all of them, they are not filtered by label.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    private val overviewNotes: SharedFlow<List<BaseNote>> =
        combine(databaseStateFlow, preferences.labelsHidden.flow) { database, labelsHidden ->
                Pair(database, labelsHidden)
            }
            .flatMapLatest { (database, labelsHidden) ->
                database?.getBaseNoteDao()?.getByFolder(Folder.NOTES, hidden)?.map { list ->
                    if (hidden) list
                    else
                        list.filter { baseNote ->
                            baseNote.labels.none { labelsHidden.contains(it) }
                        }
                } ?: flowOf(emptyList())
            }
            .flowOn(Dispatchers.Default)
            .shareIn(viewModelScope, SharingStarted.WhileSubscribed(5000), replay = 1)

    /**
     * Notes of each [Type] (tab, page of the overview). `null` while loading, so that the empty
     * state is not displayed before the notes are known.
     */
    val notes: Map<Type, StateFlow<List<Item>?>> = Type.entries.associateWith { notesOf(it) }

    private fun notesOf(type: Type): StateFlow<List<Item>?> =
        combine(overviewNotes, preferences.notesSorting.flow) { list, sort ->
                // Filtering by type before creating the items ensures each tab gets its own
                // "Pinned" / "Others" sections. "Others" recalls the current sort
                app.createItemsFromNotes(
                    list.filter { baseNote -> baseNote.type == type },
                    othersInfo = app.getString(sort.sortedBy.infoResId),
                )
            }
            .flowOn(Dispatchers.Default)
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000),
                initialValue = null,
            )

    /** Amount of notes of each [Type], displayed in the tabs. */
    val counts: StateFlow<Map<Type, Int>> =
        overviewNotes
            .map { list -> list.groupingBy { it.type }.eachCount() }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000),
                initialValue = emptyMap(),
            )

    fun selectType(type: Type) {
        if (type == selectedType.value) return
        viewModelScope.launch(Dispatchers.IO) { tabPreference.save(type.name) }
    }

    private fun String.toOverviewType(): Type =
        Type.entries.firstOrNull { it.name == this } ?: Type.NOTE
}

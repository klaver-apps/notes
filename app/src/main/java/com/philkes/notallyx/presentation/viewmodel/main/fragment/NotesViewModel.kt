package com.philkes.notallyx.presentation.viewmodel.main.fragment

import android.app.Application
import androidx.lifecycle.viewModelScope
import com.philkes.notallyx.data.model.BaseNote
import com.philkes.notallyx.data.model.Folder
import com.philkes.notallyx.data.model.Item
import com.philkes.notallyx.data.model.Type
import com.philkes.notallyx.presentation.createItemsFromNotes
import com.philkes.notallyx.presentation.viewmodel.BaseViewModel
import com.philkes.notallyx.presentation.viewmodel.preference.NotallyXPreferences
import com.philkes.notallyx.presentation.viewmodel.preference.infoResId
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

class NotesViewModel(app: Application, preferences: NotallyXPreferences) :
    BaseViewModel(app, preferences) {

    /** Currently selected tab of the overview (either [Type.NOTE] or [Type.LIST]). */
    val selectedType: StateFlow<Type> =
        preferences.overviewTab.flow
            .map { it.toOverviewType() }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.Eagerly,
                initialValue = preferences.overviewTab.value.toOverviewType(),
            )

    /** All notes of the overview (both types), without the ones having a hidden label. */
    @OptIn(ExperimentalCoroutinesApi::class)
    private val overviewNotes: SharedFlow<List<BaseNote>> =
        combine(databaseStateFlow, preferences.labelsHidden.flow) { database, labelsHidden ->
                Pair(database, labelsHidden)
            }
            .flatMapLatest { (database, labelsHidden) ->
                database?.getBaseNoteDao()?.getByFolder(Folder.NOTES)?.map { list ->
                    list.filter { baseNote -> baseNote.labels.none { labelsHidden.contains(it) } }
                } ?: flowOf(emptyList())
            }
            .flowOn(Dispatchers.Default)
            .shareIn(viewModelScope, SharingStarted.WhileSubscribed(5000), replay = 1)

    /**
     * Notes of the overview, paired with the [Type] (tab) they belong to. `null` while loading, so
     * that the empty state is not displayed before the notes are known.
     */
    val baseNotes: StateFlow<Pair<Type, List<Item>>?> =
        combine(overviewNotes, selectedType, preferences.notesSorting.flow) { list, type, sort ->
                // Filtering by type before creating the items ensures each tab gets its own
                // "Pinned" / "Others" sections. "Others" recalls the current sort
                type to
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
        viewModelScope.launch(Dispatchers.IO) { preferences.overviewTab.save(type.name) }
    }

    private fun String.toOverviewType(): Type =
        Type.entries.firstOrNull { it.name == this } ?: Type.NOTE
}

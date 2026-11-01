package com.philkes.notallyx.presentation.viewmodel.main.fragment

import android.app.Application
import androidx.lifecycle.viewModelScope
import com.philkes.notallyx.data.model.Folder
import com.philkes.notallyx.data.model.Item
import com.philkes.notallyx.data.model.Type
import com.philkes.notallyx.presentation.createItemsFromNotes
import com.philkes.notallyx.presentation.viewmodel.BaseViewModel
import com.philkes.notallyx.presentation.viewmodel.preference.NotallyXPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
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

    @OptIn(ExperimentalCoroutinesApi::class)
    val baseNotes: StateFlow<List<Item>> =
        combine(databaseStateFlow, preferences.labelsHidden.flow, selectedType) {
                database,
                labelsHidden,
                type ->
                Triple(database, labelsHidden, type)
            }
            .flatMapLatest { (database, labelsHidden, type) ->
                database?.getBaseNoteDao()?.getByFolder(Folder.NOTES)?.map { list ->
                    // Filtering by type before creating the items ensures each tab gets its own
                    // "Pinned" / "Others" sections
                    val filtered = list.filter { baseNote ->
                        baseNote.type == type && baseNote.labels.none { labelsHidden.contains(it) }
                    }
                    app.createItemsFromNotes(filtered)
                } ?: flowOf(emptyList())
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000),
                initialValue = emptyList(),
            )

    fun selectType(type: Type) {
        if (type == selectedType.value) return
        viewModelScope.launch(Dispatchers.IO) { preferences.overviewTab.save(type.name) }
    }

    private fun String.toOverviewType(): Type =
        Type.entries.firstOrNull { it.name == this } ?: Type.NOTE
}

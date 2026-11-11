package com.klaver.notes.presentation.viewmodel.main.fragment

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.klaver.notes.data.NotesDatabase
import com.klaver.notes.data.dao.CommonDao
import com.klaver.notes.data.dao.LabelDao
import com.klaver.notes.data.model.Label
import com.klaver.notes.presentation.viewmodel.executeAsyncWithCallback
import com.klaver.notes.presentation.viewmodel.preference.BasePreference
import com.klaver.notes.presentation.viewmodel.preference.NotesPreferences
import com.klaver.notes.presentation.viewmodel.preference.NotesPreferences.Companion.START_VIEW_DEFAULT
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class LabelsViewModel(app: Application, val preferences: NotesPreferences) : AndroidViewModel(app) {

    private var database: NotesDatabase? = null
    private lateinit var labelDao: LabelDao
    private lateinit var commonDao: CommonDao

    @OptIn(ExperimentalCoroutinesApi::class)
    val labels: StateFlow<List<Label>> =
        NotesDatabase.getDatabase(app)
            .flatMapLatest { database -> database?.getLabelDao()?.getAll() ?: flowOf(emptyList()) }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000),
                initialValue = emptyList(),
            )

    /** [labels], `null` until they are read: "no label yet" is told apart from "not read yet". */
    @OptIn(ExperimentalCoroutinesApi::class)
    val loadedLabels: StateFlow<List<Label>?> =
        NotesDatabase.getDatabase(app)
            .filterNotNull()
            .flatMapLatest { database -> database.getLabelDao().getAll() }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000),
                initialValue = null,
            )

    init {
        viewModelScope.launch { NotesDatabase.getDatabase(app).collect { init(it) } }
    }

    private fun init(database: NotesDatabase?) {
        if (database == null) return
        this.database = database
        labelDao = database.getLabelDao()
        commonDao = database.getCommonDao()
    }

    fun <T> savePreference(preference: BasePreference<T>, value: T) {
        viewModelScope.launch(Dispatchers.IO) { preference.save(value) }
    }

    fun insertLabel(label: String, onComplete: (success: Boolean) -> Unit) =
        executeAsyncWithCallback(
            { labelDao.insert(Label(label, (labelDao.getMaxOrder() ?: -1) + 1)) },
            onComplete,
        )

    /** Amount of notes that have the label [value], e.g. to tell what deleting it changes. */
    suspend fun countNotesWithLabel(value: String): Int =
        withContext(Dispatchers.IO) { database?.getBaseNoteDao()?.getListByLabel(value)?.size ?: 0 }

    fun updateLabels(labels: List<Label>) {
        viewModelScope.launch(Dispatchers.IO) { labelDao.update(labels) }
    }

    fun deleteLabel(value: String) {
        viewModelScope.launch(Dispatchers.IO) { commonDao.deleteLabel(value) }
        val labelsHiddenPreference = preferences.labelsHidden
        val labelsHidden = labelsHiddenPreference.value.toMutableSet()
        if (labelsHidden.contains(value)) {
            labelsHidden.remove(value)
            savePreference(labelsHiddenPreference, labelsHidden)
        }
        if (preferences.startView.value == value) {
            savePreference(preferences.startView, START_VIEW_DEFAULT)
        }
    }

    fun updateLabel(oldValue: String, newValue: String, onComplete: (success: Boolean) -> Unit) {
        executeAsyncWithCallback({ commonDao.updateLabel(oldValue, newValue) }, onComplete)
        val labelsHiddenPreference = preferences.labelsHidden
        val labelsHidden = labelsHiddenPreference.value.toMutableSet()
        if (labelsHidden.contains(oldValue)) {
            labelsHidden.remove(oldValue)
            labelsHidden.add(newValue)
            savePreference(labelsHiddenPreference, labelsHidden)
        }
    }
}

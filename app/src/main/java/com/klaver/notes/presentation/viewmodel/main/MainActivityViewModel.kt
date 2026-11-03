package com.klaver.notes.presentation.viewmodel.main

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.klaver.notes.data.NotesDatabase
import com.klaver.notes.data.dao.BaseNoteDao
import com.klaver.notes.data.dao.LabelDao
import com.klaver.notes.data.model.BaseNote
import com.klaver.notes.data.model.ConverterErrorReporter
import com.klaver.notes.data.model.Folder
import com.klaver.notes.data.model.Label
import com.klaver.notes.data.model.findNextNotificationDate
import com.klaver.notes.presentation.view.misc.Progress
import com.klaver.notes.presentation.viewmodel.preference.NotesPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivityViewModel(app: Application, val preferences: NotesPreferences) :
    AndroidViewModel(app) {

    private var database: NotesDatabase? = null
    private lateinit var baseNoteDao: BaseNoteDao
    private lateinit var labelDao: LabelDao

    val progress: StateFlow<Progress?>
        field = MutableStateFlow<Progress?>(null)

    @OptIn(ExperimentalCoroutinesApi::class)
    val labels: StateFlow<List<Label>> =
        NotesDatabase.getDatabase(app)
            .flatMapLatest { database -> database?.getLabelDao()?.getAll() ?: flowOf(emptyList()) }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000),
                initialValue = emptyList(),
            )

    /** Counters displayed in the navigation drawer. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val navigationCounts: StateFlow<NavigationCounts> =
        NotesDatabase.getDatabase(app)
            .flatMapLatest { database ->
                if (database == null) {
                    flowOf(NavigationCounts())
                } else {
                    val dao = database.getBaseNoteDao()
                    combine(dao.getByFolder(Folder.NOTES), dao.getAllWithReminders()) {
                        notes,
                        notesWithReminders ->
                        notes.toNavigationCounts(notesWithReminders)
                    }
                }
            }
            .flowOn(Dispatchers.Default)
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000),
                initialValue = NavigationCounts(),
            )

    init {
        viewModelScope.launch { NotesDatabase.getDatabase(app).collect { init(it) } }
    }

    fun startObserving() {
        viewModelScope.launch { NotesDatabase.getDatabase(getApplication()).collect { init(it) } }
    }

    private fun init(database: NotesDatabase?) {
        if (database == null) return
        this.database = database
        baseNoteDao = database.getBaseNoteDao()
        labelDao = database.getLabelDao()
    }

    fun cleanupDatabase(onComplete: () -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            ConverterErrorReporter.enabled.set(false)
            try {
                val allNotes = baseNoteDao.getAll()
                baseNoteDao.updateAll(allNotes)
                withContext(Dispatchers.Main) { onComplete() }
            } finally {
                ConverterErrorReporter.enabled.set(true)
            }
        }
    }
}

data class NavigationCounts(
    /** Amount of notes (not archived nor deleted) per label. */
    val labels: Map<String, Int> = emptyMap(),
    val unlabeled: Int = 0,
    /** Amount of notes with an upcoming reminder. */
    val reminders: Int = 0,
    /** Whether any note (not deleted) has a reminder, upcoming or past. */
    val hasReminders: Boolean = false,
)

internal fun List<BaseNote>.toNavigationCounts(
    notesWithReminders: List<BaseNote>
): NavigationCounts {
    val labels = HashMap<String, Int>()
    var unlabeled = 0
    forEach { note ->
        if (note.labels.isEmpty()) {
            unlabeled++
        } else {
            note.labels.forEach { label -> labels[label] = (labels[label] ?: 0) + 1 }
        }
    }
    val notDeletedWithReminders = notesWithReminders.filter { it.folder != Folder.DELETED }
    val reminders = notDeletedWithReminders.count { note ->
        note.reminders.findNextNotificationDate() != null
    }
    return NavigationCounts(labels, unlabeled, reminders, notDeletedWithReminders.isNotEmpty())
}

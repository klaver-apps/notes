package com.klaver.notes.presentation.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.klaver.notes.data.NotesDatabase
import com.klaver.notes.presentation.viewmodel.preference.NotesPreferences
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

abstract class BaseViewModel(
    protected val app: Application,
    val preferences: NotesPreferences,
) : AndroidViewModel(app) {

    protected val databaseStateFlow: StateFlow<NotesDatabase?> = NotesDatabase.getDatabase(app)

    protected val database: NotesDatabase?
        get() = databaseStateFlow.value

    protected val baseNoteDao
        get() = database?.getBaseNoteDao()

    protected val labelDao
        get() = database?.getLabelDao()

    init {
        viewModelScope.launch { databaseStateFlow.collect { db -> initDatabase(db) } }
    }

    protected open fun initDatabase(database: NotesDatabase?) {}
}

package com.klaver.notes.utils.changehistory

import com.klaver.notes.presentation.view.note.listitem.ListManager
import com.klaver.notes.presentation.view.note.listitem.ListState

open class ListEditTextChange(old: ListState, new: ListState, listManager: ListManager) :
    ListBatchChange(old, new, listManager)

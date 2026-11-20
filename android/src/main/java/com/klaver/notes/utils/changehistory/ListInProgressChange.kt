package com.klaver.notes.utils.changehistory

import com.klaver.notes.presentation.view.note.listitem.ListManager
import com.klaver.notes.presentation.view.note.listitem.ListState

/** An item put in progress or back to not started ([ListManager.cycleInProgress]). */
class ListInProgressChange(old: ListState, new: ListState, listManager: ListManager) :
    ListBatchChange(old, new, listManager)

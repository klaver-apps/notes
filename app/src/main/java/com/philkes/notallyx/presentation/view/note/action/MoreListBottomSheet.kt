package com.philkes.notallyx.presentation.view.note.action

import com.philkes.notallyx.presentation.activity.note.NoteActionHandler
import com.philkes.notallyx.presentation.activity.note.NoteListActionHandler
import com.philkes.notallyx.presentation.viewmodel.edit.NoteModel
import com.philkes.notallyx.presentation.viewmodel.preference.EditListAction

/** "More options" sheet of list notes: note actions followed by the list-item actions. */
class MoreListBottomSheet(
    model: NoteModel,
    actionHandler: NoteActionHandler,
    listActionHandler: NoteListActionHandler,
) : MoreNoteBottomSheet(model, actionHandler, createListActions(listActionHandler)) {

    companion object {
        const val TAG = "MoreListBottomSheet"

        internal fun createListActions(listActionHandler: NoteListActionHandler) =
            EditListAction.entries.mapIndexed { index, editAction ->
                Action(
                    editAction.textResId,
                    editAction.drawableResId,
                    showDividerAbove = index == 0,
                    isDanger = editAction == EditListAction.DELETE_CHECKED,
                ) { _ ->
                    listActionHandler.handleAction(editAction)
                    true
                }
            }
    }
}

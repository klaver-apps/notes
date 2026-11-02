package com.philkes.notallyx.presentation.view.note.action

import com.philkes.notallyx.presentation.activity.note.NoteActionHandler
import com.philkes.notallyx.presentation.activity.note.NoteListActionHandler
import com.philkes.notallyx.presentation.viewmodel.edit.NoteModel
import com.philkes.notallyx.presentation.viewmodel.preference.EditListAction

/**
 * "More options" sheet of list notes: note actions followed by the list-item actions. When the
 * checked items have their own section, "uncheck all" and "delete checked" are buttons of that
 * section and are not repeated here.
 */
class MoreListBottomSheet(
    model: NoteModel,
    actionHandler: NoteActionHandler,
    listActionHandler: NoteListActionHandler,
    hasCheckedSection: Boolean,
) :
    MoreNoteBottomSheet(
        model,
        actionHandler,
        createListActions(listActionHandler, hasCheckedSection),
    ) {

    companion object {
        const val TAG = "MoreListBottomSheet"

        internal fun listActions(hasCheckedSection: Boolean) =
            if (hasCheckedSection) listOf(EditListAction.CHECK_ALL)
            else
                listOf(
                    EditListAction.CHECK_ALL,
                    EditListAction.UNCHECK_ALL,
                    EditListAction.DELETE_CHECKED,
                )

        internal fun createListActions(
            listActionHandler: NoteListActionHandler,
            hasCheckedSection: Boolean,
        ) =
            listActions(hasCheckedSection).mapIndexed { index, editAction ->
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

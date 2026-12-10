package com.klaver.notes.presentation.view.note.action

import com.klaver.notes.presentation.activity.note.EditListActivity
import com.klaver.notes.presentation.activity.note.NoteListActionHandler
import com.klaver.notes.presentation.viewmodel.preference.EditListAction

/**
 * "More options" sheet of list notes: note actions followed by the list-item actions. When the
 * checked items have their own section, "uncheck all" and "delete checked" are buttons of that
 * section and are not repeated here.
 */
class MoreListBottomSheet : MoreNoteBottomSheet() {

    override fun extraActions(): List<Action> =
        // The list of the editor is read at the click: it may not be shown yet when the editor is
        // recreated
        createListActions({ listEditor.listActionHandler }, listEditor.hasCheckedSection)

    private val listEditor: EditListActivity
        get() = editor as EditListActivity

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
            listActionHandler: () -> NoteListActionHandler,
            hasCheckedSection: Boolean,
        ) =
            listActions(hasCheckedSection).mapIndexed { index, editAction ->
                Action(
                    editAction.textResId,
                    editAction.drawableResId,
                    showDividerAbove = index == 0,
                    isDanger = editAction == EditListAction.DELETE_CHECKED,
                ) { _ ->
                    listActionHandler().handleAction(editAction)
                    true
                }
            }
    }
}

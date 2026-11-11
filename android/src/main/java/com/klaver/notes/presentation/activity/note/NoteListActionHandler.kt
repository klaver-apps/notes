package com.klaver.notes.presentation.activity.note

import com.klaver.notes.presentation.view.note.listitem.ListManager
import com.klaver.notes.presentation.viewmodel.preference.EditListAction

/**
 * @param confirmDeleteChecked asks to confirm the deletion of the checked items, then calls the
 *   given callback.
 */
class NoteListActionHandler(
    private val listManager: ListManager,
    private val confirmDeleteChecked: (onConfirm: () -> Unit) -> Unit,
) {

    fun handleAction(action: EditListAction) {
        when (action) {
            EditListAction.DELETE_CHECKED -> {
                confirmDeleteChecked { listManager.deleteCheckedItems() }
            }
            EditListAction.CHECK_ALL -> {
                listManager.changeCheckedForAll(true)
            }
            EditListAction.UNCHECK_ALL -> {
                listManager.changeCheckedForAll(false)
            }
        }
    }
}

package com.klaver.notes.presentation.view.note.action

import com.klaver.notes.presentation.viewmodel.ExportMimeType
import com.klaver.notes.presentation.viewmodel.preference.EditAction

/** The formats the note of the editor is exported to. */
class ExportBottomSheet : EditorActionBottomSheet() {

    override fun actions() =
        createActions(ExportMimeType.entries) { editor.actionHandler.export(it) }

    override fun color() = noteColor

    companion object {
        const val TAG = "ExportBottomSheet"

        private fun createActions(
            formats: List<ExportMimeType>,
            callback: (ExportMimeType) -> Unit,
        ): List<Action> {
            return formats.map { mimeType ->
                Action(labelResId = EditAction.EXPORT.textResId, label = mimeType.name) { _ ->
                    callback.invoke(mimeType)
                    true
                }
            }
        }
    }
}

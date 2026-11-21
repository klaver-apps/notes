package com.klaver.notes.presentation.view.note.action

import androidx.annotation.ColorInt
import com.klaver.notes.presentation.viewmodel.ExportMimeType
import com.klaver.notes.presentation.viewmodel.preference.EditAction

/** The formats a note is exported to, [formats] in their order ([ExportMimeType.offeredFor]). */
class ExportBottomSheet(
    @ColorInt color: Int?,
    formats: List<ExportMimeType>,
    callback: (ExportMimeType) -> Unit,
) : ActionBottomSheet(createActions(formats, callback), color) {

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

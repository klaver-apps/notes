package com.klaver.notes.presentation.view.note.action

import com.klaver.notes.R
import com.klaver.notes.presentation.activity.note.NoteActionHandler

/** BottomSheet inside text note for adding files, recording audio. */
class AddNoteBottomSheet : EditorActionBottomSheet() {

    override fun actions() = createActions(editor.actionHandler)

    override fun color() = noteColor

    companion object {
        const val TAG = "AddNoteBottomSheet"

        fun createActions(actionHandler: NoteActionHandler) =
            AddBottomSheet.createActions(actionHandler) +
                listOf(
                    Action(R.string.link_note, R.drawable.notebook) { _ ->
                        actionHandler.addNoteLink()
                        true
                    }
                )
    }
}

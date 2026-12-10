package com.klaver.notes.presentation.view.note.action

import com.klaver.commons.R as CommonsR
import com.klaver.notes.R
import com.klaver.notes.presentation.activity.note.NoteActionHandler

/** BottomSheet inside note for adding files, recording audio. */
class AddBottomSheet : EditorActionBottomSheet() {

    override fun actions() = createActions(editor.actionHandler)

    override fun color() = noteColor

    companion object {
        const val TAG = "AddBottomSheet"

        fun createActions(actionHandler: NoteActionHandler) =
            listOf(
                Action(R.string.add_images, R.drawable.add_images) { _ ->
                    actionHandler.addImages()
                    true
                },
                Action(R.string.attach_file, R.drawable.text_file) { _ ->
                    actionHandler.attachFiles()
                    true
                },
            ) +
                listOf(
                    Action(CommonsR.string.record_audio, R.drawable.record_audio) { _ ->
                        actionHandler.recordAudio()
                        true
                    }
                )
    }
}

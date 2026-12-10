package com.klaver.notes.presentation.view.note.action

import android.os.Bundle
import com.klaver.notes.presentation.activity.note.EditActivity
import com.klaver.notes.presentation.extractColor

/**
 * Sheet of an editor ([EditActivity]), without constructor arguments: its rows are read from the
 * editor when its view is created. Left open while the system recreates the editor (rotation,
 * theme, size of the window), it is recreated with the new editor and acts on it. After the death
 * of the app, the editor reads its note again: the sheet, which would show a note not read yet, is
 * closed.
 */
abstract class EditorActionBottomSheet : ActionBottomSheet() {

    protected val editor: EditActivity
        get() = requireActivity() as EditActivity

    /** Color of the note, the one of its editor. */
    protected val noteColor: Int
        get() = editor.extractColor(editor.noteModel.color)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // The ViewModel of the editor is kept through a change of configuration, not through the
        // death of the app
        if (editor.noteModel.originalNote == null) dismiss()
    }
}

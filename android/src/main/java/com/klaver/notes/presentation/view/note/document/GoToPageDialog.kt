package com.klaver.notes.presentation.view.note.document

import android.app.Activity
import android.text.InputFilter
import android.text.InputType
import android.view.View
import android.view.inputmethod.EditorInfo
import androidx.appcompat.app.AlertDialog
import androidx.core.widget.doAfterTextChanged
import com.klaver.notes.R
import com.klaver.notes.databinding.DialogTextInputBinding
import com.klaver.notes.presentation.alertDialogBuilder
import com.klaver.notes.presentation.setCancelButton
import com.klaver.notes.presentation.showAndFocus

/**
 * "Go to page" (A27 of 21b of `archive/document-scanning`, asked by the user: "enter the number of
 * a page to go there, as the basic PDF viewers"): the page [shown] now ("Page 3 of 12"), its number
 * in the field, selected; "Go" with a number from 1 to [count] gives it to [onGo] and closes, any
 * other number is refused under the field ("Enter a number from 1 to 12") and the dialog stays. The
 * key "Go" of the keyboard does as the button.
 */
fun Activity.showGoToPageDialog(shown: Int, count: Int, onGo: (Int) -> Unit): AlertDialog {
    val layout = DialogTextInputBinding.inflate(layoutInflater, null, false)
    layout.Message.apply {
        text = getString(R.string.page_of, shown, count)
        visibility = View.VISIBLE
    }
    layout.InputText.apply {
        inputType = InputType.TYPE_CLASS_NUMBER
        imeOptions = EditorInfo.IME_ACTION_GO
        filters = arrayOf(InputFilter.LengthFilter(count.toString().length))
        contentDescription = getString(R.string.go_to_page)
        setText(shown.toString())
        doAfterTextChanged { layout.InputTextLayout.error = null }
    }
    lateinit var dialog: AlertDialog
    fun go() {
        val number = layout.InputText.text.toString().toIntOrNull()
        if (number == null || number !in 1..count) {
            layout.InputTextLayout.error = getString(R.string.page_number_range, count)
            return
        }
        dialog.dismiss()
        onGo(number)
    }
    layout.InputText.setOnEditorActionListener { _, action, _ ->
        if (action == EditorInfo.IME_ACTION_GO) {
            go()
            true
        } else false
    }
    dialog =
        alertDialogBuilder()
            .setTitle(R.string.go_to_page)
            .setView(layout.root)
            // Its click is set once shown: a number refused keeps the dialog open
            .setPositiveButton(R.string.go_to_page_confirm, null)
            .setCancelButton()
            .showAndFocus(layout.InputText, selectAll = true) { button ->
                button.setOnClickListener { go() }
            }
    return dialog
}

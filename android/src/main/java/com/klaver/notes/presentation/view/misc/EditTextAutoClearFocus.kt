package com.klaver.notes.presentation.view.misc

import android.content.Context
import android.util.AttributeSet
import android.view.KeyEvent
import android.view.View
import com.klaver.notes.presentation.view.misc.highlightableview.HighlightableEditText

/** The text field of an item of a list. */
class EditTextAutoClearFocus(context: Context, attributeSet: AttributeSet) :
    HighlightableEditText(context, attributeSet) {

    /**
     * Not filled by an autofill service (a password manager): nothing to fill in an item of a list.
     * Each layout of the list detaches and attaches its rows again, and the list creates rows as it
     * scrolls: with a service enabled, the system then told it about each of their fields (a second
     * or more per action on a long list, when the list laid out all its items). Without a type, it
     * is never asked.
     */
    override fun getAutofillType(): Int = View.AUTOFILL_TYPE_NONE

    override fun onKeyPreIme(keyCode: Int, event: KeyEvent): Boolean {
        if (keyCode == KeyEvent.KEYCODE_BACK && event.action == KeyEvent.ACTION_UP) {
            this.clearFocus()
        }
        return super.onKeyPreIme(keyCode, event)
    }
}

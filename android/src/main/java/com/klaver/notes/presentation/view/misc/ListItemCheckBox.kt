package com.klaver.notes.presentation.view.misc

import android.content.Context
import android.util.AttributeSet
import android.view.View
import com.google.android.material.checkbox.MaterialCheckBox

/**
 * The check box of an item of a list, not filled by an autofill service (a password manager), as
 * its text field ([EditTextAutoClearFocus]): the list lays out all its items, and each layout
 * detaches and attaches them again; with a service enabled, the system then asked it about every
 * box, at each action on a long list.
 */
class ListItemCheckBox @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) :
    MaterialCheckBox(context, attrs) {

    override fun getAutofillType(): Int = View.AUTOFILL_TYPE_NONE
}

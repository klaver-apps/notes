package com.klaver.notes.presentation.activity.note

import android.content.ContextWrapper
import android.graphics.Typeface
import android.text.style.StrikethroughSpan
import android.text.style.StyleSpan
import android.text.style.TypefaceSpan
import android.util.Log
import android.view.ActionMode
import android.view.Menu
import android.view.MenuItem
import com.klaver.notes.R
import com.klaver.notes.presentation.add
import com.klaver.notes.presentation.createBoldSpan
import com.klaver.notes.presentation.showToast
import com.klaver.notes.presentation.view.misc.StylableEditTextWithHistory
import com.klaver.notes.utils.log

/**
 * Text action menu of the note body: formatting items, and "Scan" ([ScanTextMenuItem]) in the bar.
 * [hasSelection]: callback of the menu shown with a selection (`customSelectionActionModeCallback`)
 * or with the cursor only (`customInsertionActionModeCallback`).
 */
class FormattingActionModeCallback(
    private val context: ContextWrapper,
    private val editTextView: StylableEditTextWithHistory,
    private val hasSelection: Boolean,
) : ActionMode.Callback {
    /** Called by the system after it added its items, the text processing apps included. */
    override fun onPrepareActionMode(mode: ActionMode?, menu: Menu?): Boolean {
        if (menu == null) return false
        val hidden = ScanTextMenuItem.hideDuplicates(menu)
        Log.d(
            ScanTextMenuItem.TAG,
            "Menu (${if (hasSelection) "selection" else "cursor"}): " +
                "${ScanTextMenuItem.describe(menu)}; overflow duplicates hidden: $hidden",
        )
        return hidden > 0
    }

    override fun onActionItemClicked(mode: ActionMode?, item: MenuItem?) = false

    override fun onCreateActionMode(mode: ActionMode?, menu: Menu?): Boolean {
        editTextView.isActionModeOn = true
        // Try block is there because this will crash on MiUI as Xiaomi has a broken
        // ActionMode implementation
        try {
            menu?.apply {
                ScanTextMenuItem.addTo(this, context, hasSelection)
                add(R.string.link, 0, showAsAction = MenuItem.SHOW_AS_ACTION_NEVER) {
                    editTextView.showAddLinkDialog(context, mode = mode)
                }
                add(R.string.bold, 0, showAsAction = MenuItem.SHOW_AS_ACTION_NEVER) {
                    editTextView.applySpan(createBoldSpan())
                    mode?.finish()
                }
                add(R.string.italic, 0, showAsAction = MenuItem.SHOW_AS_ACTION_NEVER) {
                    editTextView.applySpan(StyleSpan(Typeface.ITALIC))
                    mode?.finish()
                }
                add(R.string.monospace, 0, showAsAction = MenuItem.SHOW_AS_ACTION_NEVER) {
                    editTextView.applySpan(TypefaceSpan("monospace"))
                    mode?.finish()
                }
                add(R.string.strikethrough, 0, showAsAction = MenuItem.SHOW_AS_ACTION_NEVER) {
                    editTextView.applySpan(StrikethroughSpan())
                    mode?.finish()
                }
                add(R.string.clear_formatting, 0, showAsAction = MenuItem.SHOW_AS_ACTION_NEVER) {
                    editTextView.clearFormatting()
                    mode?.finish()
                }
            }
        } catch (exception: Exception) {
            context.log(TAG, msg = "Initialization failed", throwable = exception)
            context.showToast(
                exception.message ?: "Initialization of FormattingActionModeCallback failed"
            )
            return false
        }
        return true
    }

    override fun onDestroyActionMode(mode: ActionMode?) {
        editTextView.isActionModeOn = false
    }

    companion object {
        private const val TAG = "FormattingActionModeCallback"
    }
}

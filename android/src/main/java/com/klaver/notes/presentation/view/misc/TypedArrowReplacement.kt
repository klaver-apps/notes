package com.klaver.notes.presentation.view.misc

import android.text.Editable
import android.text.Selection
import android.text.style.TypefaceSpan
import android.view.inputmethod.BaseInputConnection
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import androidx.core.content.ContextCompat
import com.klaver.notes.shared.text.TypedArrows

/**
 * Replaces in [text], the text of this field just changed, the alias of an arrow that the character
 * just typed completes by its arrow (`->` gives `→`, the rules are [TypedArrows] of `:shared`). The
 * caller pushes this second change to its history: "Undo" gives back the alias typed.
 *
 * Nothing for a text received (a paste, a drop, the text of another app:
 * [EditTextWithWatcher.receivingContent]) nor for an alias in monospace text; the other spans
 * (bold, link…) stay around the arrow, the cursor right after it. When the alias is in the word the
 * keyboard is composing (its composing region), the composition is finished and the keyboard told
 * to start again from the text as it is: still composing, its next letter would put back the word
 * as it has it, alias included.
 *
 * @param before the text before the change, read only when an alias ends at the cursor
 * @param selectionStartBefore the selection before the change (the cursor when both are equal)
 * @return whether it replaced an alias
 */
internal fun EditText.replaceTypedArrow(
    before: () -> CharSequence,
    selectionStartBefore: Int,
    selectionEndBefore: Int,
    text: Editable,
): Boolean {
    if ((this as? EditTextWithWatcher)?.receivingContent == true) return false
    val cursor = Selection.getSelectionStart(text)
    if (cursor != Selection.getSelectionEnd(text)) return false
    val (start, end, arrow) =
        TypedArrows.typedAt(before, selectionStartBefore, selectionEndBefore, text, cursor)
            ?: return false
    if (text.getSpans(start, end, TypefaceSpan::class.java).any { it.family == "monospace" }) {
        return false
    }
    val composingStart = BaseInputConnection.getComposingSpanStart(text)
    val composingEnd = BaseInputConnection.getComposingSpanEnd(text)
    val composing = composingStart >= 0 && composingStart <= end && composingEnd >= start
    if (composing) BaseInputConnection.removeComposingSpans(text)
    text.replace(start, end, arrow)
    Selection.setSelection(text, start + arrow.length)
    if (composing) {
        // Once the change of the keyboard that typed the character is over
        post {
            ContextCompat.getSystemService(context, InputMethodManager::class.java)
                ?.restartInput(this)
        }
    }
    return true
}

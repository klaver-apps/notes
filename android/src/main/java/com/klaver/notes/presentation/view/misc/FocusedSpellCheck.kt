package com.klaver.notes.presentation.view.misc

import android.text.Editable
import android.text.NoCopySpan
import android.text.SpanWatcher
import android.text.Spannable
import android.text.Spanned
import android.text.TextWatcher
import android.text.style.SuggestionSpan
import android.view.View
import android.widget.EditText

/**
 * The marks of the spell checker in this field (the red underline of a misspelled word or of a
 * grammar error) show only while it has the focus: the title of the editors. See
 * [FocusedSpellCheck].
 */
fun EditText.showSpellCheckOnlyWithFocus() {
    if (onFocusChangeListener !is FocusedSpellCheck) FocusedSpellCheck(this)
}

/**
 * Keeps the marks of the spell checker in [field] only while it has the focus: a [SuggestionSpan]
 * with [SuggestionSpan.FLAG_MISSPELLED] or [SuggestionSpan.FLAG_GRAMMAR_ERROR], set by the spell
 * checker of the framework (`android.widget.SpellChecker`).
 *
 * The framework checks the whole text of a field when it is attached to the window, then what
 * changes, unless the keyboard bound at that moment checks the text itself (it declares
 * `suppressesSpellChecker`); its results come late, and a field keeps its marks when it loses the
 * focus (`Editor.downgradeEasyCorrectionSpans` leaves them). The title could so keep red words
 * while the cursor was elsewhere. Here, without the focus, the marks are removed: those of the
 * field when it loses the focus, and those that come while it doesn't have it (a late result, the
 * check on the attach, a text set by the app or by the synchronisation, `setText` giving the field
 * a new [Editable], followed in its turn). Back in the field, the marks of the spell checker stay
 * again: those of what it checks from then on (what is typed). The other suggestions (of the
 * keyboard: `Editable.hasNotChanged` relies on them) stay.
 *
 * Only spans are removed, which is no change of the text for the [TextWatcher]s: nothing goes to
 * the history nor to the note, the cursor and the composition of the keyboard stay as they are.
 *
 * Holds the focus listener of [field]: the one it had before is told first.
 */
class FocusedSpellCheck internal constructor(private val field: EditText) :
    View.OnFocusChangeListener, TextWatcher, SpanWatcher, NoCopySpan {

    private val previousFocusListener = field.onFocusChangeListener

    /** The [Editable] of [field] followed, where this is the [SpanWatcher]. */
    private var followed: Spannable? = null

    init {
        field.onFocusChangeListener = this
        field.addTextChangedListener(this)
        field.text?.let(::follow)
    }

    override fun onFocusChange(view: View, hasFocus: Boolean) {
        previousFocusListener?.onFocusChange(view, hasFocus)
        if (!hasFocus) field.text?.let(::removeMarks)
    }

    override fun beforeTextChanged(text: CharSequence?, start: Int, count: Int, after: Int) {}

    override fun onTextChanged(text: CharSequence?, start: Int, before: Int, count: Int) {}

    override fun afterTextChanged(text: Editable) {
        if (text !== followed) {
            follow(text)
        } else if (!field.hasFocus()) {
            // Marks copied with a text inserted: removed here, before the span watchers are told
            // of them (removing a span while the Editable tells them of those it added would skip
            // the next one)
            removeMarks(text)
        }
    }

    private fun follow(text: Spannable) {
        followed?.removeSpan(this)
        followed = text
        text.setSpan(this, 0, text.length, Spanned.SPAN_INCLUSIVE_INCLUSIVE)
        if (!field.hasFocus()) removeMarks(text)
    }

    override fun onSpanAdded(text: Spannable, what: Any, start: Int, end: Int) {
        // A result of the spell checker (`SpellChecker` sets each mark on its own)
        if (what is SuggestionSpan && what.isSpellCheckMark() && !field.hasFocus()) {
            text.removeSpan(what)
        }
    }

    override fun onSpanRemoved(text: Spannable, what: Any, start: Int, end: Int) {}

    override fun onSpanChanged(
        text: Spannable,
        what: Any,
        oldStart: Int,
        oldEnd: Int,
        newStart: Int,
        newEnd: Int,
    ) {}

    private fun removeMarks(text: Spannable) {
        text
            .getSpans(0, text.length, SuggestionSpan::class.java)
            .filter { it.isSpellCheckMark() }
            .forEach(text::removeSpan)
    }

    private fun SuggestionSpan.isSpellCheckMark() =
        flags and (SuggestionSpan.FLAG_MISSPELLED or SuggestionSpan.FLAG_GRAMMAR_ERROR) != 0
}

package com.klaver.notes.presentation.activity.note

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.text.style.URLSpan
import android.view.View
import androidx.activity.OnBackPressedCallback
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.core.view.marginBottom
import androidx.core.view.updateLayoutParams
import androidx.lifecycle.lifecycleScope
import androidx.transition.Fade
import androidx.transition.TransitionManager
import com.klaver.commons.R as CommonsR
import com.klaver.notes.R
import com.klaver.notes.data.NotesDatabase
import com.klaver.notes.data.model.BaseNote
import com.klaver.notes.data.model.Type
import com.klaver.notes.data.model.getNoteIdFromUrlOrNull
import com.klaver.notes.data.model.getNoteLinkTarget
import com.klaver.notes.data.model.getNoteTypeFromUrl
import com.klaver.notes.data.model.isNoteUrl
import com.klaver.notes.presentation.addIconButton
import com.klaver.notes.presentation.alertDialogBuilder
import com.klaver.notes.presentation.doOnWindowFocus
import com.klaver.notes.presentation.replaceDifference
import com.klaver.notes.presentation.replaceFormatting
import com.klaver.notes.presentation.setOnNextAction
import com.klaver.notes.presentation.showKeyboard
import com.klaver.notes.presentation.showToast
import com.klaver.notes.presentation.view.note.TextFormattingPanel
import com.klaver.notes.presentation.view.note.action.AddNoteBottomSheet
import com.klaver.notes.utils.LinkMovementMethod
import com.klaver.notes.utils.copyToClipBoard
import com.klaver.notes.utils.findAllOccurrences
import com.klaver.notes.utils.openNote
import com.klaver.notes.utils.wrapWithChooser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The editor of a note: its title and its text, formatted. Open for the editor of a document
 * ([EditDocumentActivity]), the same text with its pages.
 */
open class EditNoteActivity(type: Type) : EditActivity(type) {

    constructor() : this(Type.NOTE)

    private lateinit var textFormatMenu: View

    private var searchResultIndices: List<Pair<Int, Int>>? = null

    override fun configureUI() {
        binding.EnterTitle.setOnNextAction { binding.EnterBody.requestFocus() }

        // Existing notes open without the keyboard, new ones are ready to be written
        if (noteModel.isNewNote) {
            binding.EnterBody.requestFocus()
            binding.EnterBody.doOnWindowFocus { showKeyboard(binding.EnterBody) }
        }
    }

    override fun initEditor() {
        super.initEditor()
        onBackPressedDispatcher.addCallback(this, textFormattingBackCallback)
        binding.EnterBody.setCanEdit(true)
        setupEditor()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.apply {
            putInt(EXTRA_SELECTION_START, binding.EnterBody.selectionStart)
            putInt(EXTRA_SELECTION_END, binding.EnterBody.selectionEnd)
        }
    }

    override suspend fun highlightSearchResults(search: String): Int {
        binding.EnterBody.clearHighlights()
        if (search.isEmpty()) {
            return 0
        }
        val text = noteModel.body.toString()
        val occurrences = withContext(Dispatchers.Default) { text.findAllOccurrences(search) }
        binding.EnterBody.highlight(occurrences, -1)
        searchResultIndices = occurrences
        return searchResultIndices!!.size
    }

    override fun selectSearchResult(resultPos: Int) {
        if (resultPos < 0) {
            binding.EnterBody.unselectHighlight()
            return
        }
        searchResultIndices?.get(resultPos)?.let { (startIdx, endIdx) ->
            val selectedLineTop = binding.EnterBody.select(startIdx, endIdx)
            selectedLineTop?.let { binding.ScrollView.scrollTo(0, it) }
        }
    }

    override fun setupListeners() {
        super.setupListeners()
        binding.EnterBody.initHistory(changeHistory) { text ->
            val textChanged = !noteModel.body.toString().contentEquals(text)
            noteModel.body = text
            if (textChanged) {
                updateSearchResults(search.query)
                updateJumpButtonsVisibility()
            }
        }
    }

    override fun setStateFromModel(savedInstanceState: Bundle?) {
        super.setStateFromModel(savedInstanceState)
        updateEditText()
        savedInstanceState?.let {
            val selectionStart = it.getInt(EXTRA_SELECTION_START, -1)
            val selectionEnd = it.getInt(EXTRA_SELECTION_END, -1)
            if (selectionStart > -1) {
                binding.EnterBody.postOnAnimation {
                    binding.EnterBody.focusAndSelect(selectionStart, selectionEnd)
                }
            }
        }
    }

    private fun updateEditText() {
        binding.EnterBody.text = noteModel.body
    }

    /** The text of a version received from another device, merged: see [showStoredChange]. */
    override fun showMerged(shown: BaseNote, merged: BaseNote) {
        super.showMerged(shown, merged)
        if (merged.body == shown.body && merged.spans == shown.spans) return
        val field = binding.EnterBody
        val before = field.getTextClone().toString()
        field.keepingCursorBefore {
            var at = 0
            field.changeText { text ->
                at = text.replaceDifference(before, merged.body)
                text.replaceFormatting(merged.body, merged.spans)
            }
            at
        }
        noteModel.body = field.getTextClone()
        if (merged.body != shown.body) {
            if (field.hasFocus()) inputMethodManager?.restartInput(field)
            updateJumpButtonsVisibility()
        }
    }

    private fun setupEditor() {
        setupMovementMethod()
        binding.EnterBody.customSelectionActionModeCallback =
            FormattingActionModeCallback(this, binding.EnterBody, hasSelection = true)
        binding.EnterBody.customInsertionActionModeCallback =
            FormattingActionModeCallback(this, binding.EnterBody, hasSelection = false)
        // The "Aa" panel follows the selection while it is open
        binding.EnterBody.setOnSelectionChange { _, _ -> textFormattingPanel.update() }
        binding.ContentLayout.setOnClickListener {
            binding.EnterBody.apply {
                requestFocus()
                setSelection(length())
                showKeyboard(this)
            }
        }
    }

    private val textFormattingPanel by lazy {
        TextFormattingPanel(binding.TextFormattingPanel, binding.EnterBody, ::selectWordAtCursor)
            .also { panel ->
                // The content ends above the panel, so that the selected text is not hidden
                binding.TextFormattingPanel.root.addOnLayoutChangeListener {
                    view,
                    _,
                    _,
                    _,
                    _,
                    _,
                    _,
                    _,
                    _ ->
                    if (panel.isShown) contentOverlayHeight = view.height + view.marginBottom
                }
            }
    }

    /** With the keyboard open the "Aa" panel is a single row, see [TextFormattingPanel.compact]. */
    override fun onImeVisibilityChanged(visible: Boolean) {
        textFormattingPanel.compact = visible
    }

    private val textFormattingBackCallback =
        object : OnBackPressedCallback(false) {
            override fun handleOnBackPressed() {
                setTextFormattingPanelShown(false)
            }
        }

    /** The color row and the "Aa" panel take the same place: only one at a time. */
    override fun onColorPaletteShown() {
        setTextFormattingPanelShown(false)
    }

    /** "Aa" is always available: it opens the formatting panel above the bottom bar. */
    private fun setTextFormattingPanelShown(shown: Boolean) {
        if (shown == textFormattingPanel.isShown) return
        TransitionManager.beginDelayedTransition(
            binding.root,
            Fade().setDuration(150).addTarget(binding.TextFormattingPanel.root),
        )
        if (shown) {
            textFormattingPanel.compact = isImeVisible
            textFormattingPanel.show()
        } else {
            textFormattingPanel.hide()
            contentOverlayHeight = 0
        }
        textFormatMenu.isSelected = shown
        textFormattingBackCallback.isEnabled = shown
    }

    /** Selects the word at (or just before) the cursor, or the last word without focus. */
    private fun selectWordAtCursor() {
        val body = binding.EnterBody
        val text = body.text ?: return
        val cursor =
            if (body.hasFocus()) body.selectionStart.coerceIn(0, text.length) else text.length
        var end = cursor
        while (end < text.length && text[end].isLetterOrDigit()) end++
        if (end == cursor) {
            while (end > 0 && !text[end - 1].isLetterOrDigit()) end--
        }
        var start = minOf(cursor, end)
        while (start > 0 && text[start - 1].isLetterOrDigit()) start--
        if (start >= end) return
        body.requestFocus()
        body.setSelection(start, end)
        showKeyboard(body)
    }

    override fun initBottomMenu() {
        super.initBottomMenu()
        binding.BottomAppBarLeft.apply {
            updateLayoutParams<ConstraintLayout.LayoutParams> { endToStart = -1 }
            // Formatting ("Aa") between "attach" and "color"
            textFormatMenu =
                addIconButton(R.string.text_formatting, R.drawable.text_format, colorInt) {
                    setTextFormattingPanelShown(!textFormattingPanel.isShown)
                }
            removeView(textFormatMenu)
            addView(textFormatMenu, 1)
        }
        setBottomAppBarColor(barColor)
    }

    override fun openAddBottomSheet() {
        AddNoteBottomSheet(actionHandler, colorInt)
            .show(supportFragmentManager, AddNoteBottomSheet.TAG)
    }

    private fun setupMovementMethod() {
        val movementMethod = LinkMovementMethod { span ->
            val items =
                if (span.url.isNoteUrl()) {
                    arrayOf(
                        getString(R.string.open_note),
                        getString(R.string.remove_link),
                        getString(R.string.change_note),
                        getString(CommonsR.string.edit),
                    )
                } else {
                    arrayOf(
                        getString(R.string.open_link),
                        getString(CommonsR.string.copy),
                        getString(R.string.remove_link),
                        getString(CommonsR.string.edit),
                    )
                }
            this.alertDialogBuilder()
                .setTitle(
                    if (span.url.isNoteUrl())
                        "${getString(R.string.note)}: ${
                            binding.EnterBody.getSpanText(span)
                        }"
                    else span.url
                )
                .setItems(items) { _, which ->
                    when (which) {
                        0 -> openLink(span)
                        1 ->
                            if (span.url.isNoteUrl()) {
                                removeLink(span)
                            } else copyLink(span)
                        2 ->
                            if (span.url.isNoteUrl()) {
                                actionHandler.updateNoteLink(span)
                            } else removeLink(span)
                        3 -> editLink(span)
                    }
                }
                .show()
        }
        binding.EnterBody.movementMethod = movementMethod
    }

    private fun openLink(span: URLSpan) {
        span.url?.let {
            if (it.isNoteUrl()) {
                span.navigateToNote()
            } else {
                openLink(span.url)
            }
        }
    }

    private fun editLink(span: URLSpan) {
        binding.EnterBody.showEditDialog(span)
    }

    private fun copyLink(span: URLSpan) {
        copyToClipBoard(span.url)
        showToast(R.string.copied_link)
    }

    private fun removeLink(span: URLSpan) {
        binding.EnterBody.removeSpanWithHistory(
            span,
            span.url.isNoteUrl() || span.url == binding.EnterBody.getSpanText(span),
        )
    }

    private fun openLink(url: String) {
        val uri = Uri.parse(url)
        val intent = Intent(Intent.ACTION_VIEW, uri).wrapWithChooser(this)
        try {
            startActivity(intent)
        } catch (exception: Exception) {
            showToast(R.string.cant_open_link)
        }
    }

    private fun URLSpan.navigateToNote() {
        val type =
            try {
                url.getNoteTypeFromUrl()
            } catch (_: IllegalArgumentException) {
                showToast(R.string.cant_open_link)
                return
            }
        val localId = url.getNoteIdFromUrlOrNull()
        if (localId != null) {
            openNote(localId, type)
            return
        }
        // The link came with a note of another device: it names its note by its identity on
        // every device, the note has another id on this one
        val identity = url.getNoteLinkTarget()
        lifecycleScope.launch {
            val noteId =
                withContext(Dispatchers.IO) {
                    NotesDatabase.getDatabase(application)
                        .value
                        ?.getSyncDao()
                        ?.getNoteSyncBySyncId(identity)
                        ?.noteId
                }
            if (noteId != null) openNote(noteId, type) else showToast(R.string.cant_find_note)
        }
    }

    companion object {
        private const val EXTRA_SELECTION_START = "notallyx.intent.extra.EXTRA_SELECTION_START"
        private const val EXTRA_SELECTION_END = "notallyx.intent.extra.EXTRA_SELECTION_END"
    }
}

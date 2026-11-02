package com.philkes.notallyx.presentation.view.note

import android.graphics.Typeface
import android.text.style.CharacterStyle
import android.text.style.StrikethroughSpan
import android.text.style.StyleSpan
import android.text.style.TypefaceSpan
import android.text.style.URLSpan
import android.view.View
import androidx.core.view.isVisible
import com.google.android.material.button.MaterialButton
import com.philkes.notallyx.databinding.TextFormattingPanelBinding
import com.philkes.notallyx.presentation.createBoldSpan
import com.philkes.notallyx.presentation.view.misc.StylableEditTextWithHistory
import com.philkes.notallyx.presentation.view.misc.StylableEditTextWithHistory.TextStyleType

/**
 * "Aa" panel of the note editor: it can always be opened. With selected text, it toggles the styles
 * of the selection; without, its actions are dimmed and it offers to select the word at the cursor.
 */
class TextFormattingPanel(
    private val binding: TextFormattingPanelBinding,
    private val editText: StylableEditTextWithHistory,
    private val onSelectWord: () -> Unit,
) {
    private data class Style(
        val button: MaterialButton,
        val type: TextStyleType,
        val createSpan: () -> CharacterStyle,
        val matches: (CharacterStyle) -> Boolean,
    )

    private val styles =
        listOf(
            Style(binding.FormatBold, TextStyleType.BOLD, { createBoldSpan() }) {
                it is StyleSpan && it.style == Typeface.BOLD
            },
            Style(binding.FormatItalic, TextStyleType.ITALIC, { StyleSpan(Typeface.ITALIC) }) {
                it is StyleSpan && it.style == Typeface.ITALIC
            },
            Style(
                binding.FormatStrikethrough,
                TextStyleType.STRIKETHROUGH,
                { StrikethroughSpan() },
            ) {
                it is StrikethroughSpan
            },
            Style(binding.FormatMonospace, TextStyleType.MONOSPACE, { TypefaceSpan("monospace") }) {
                it is TypefaceSpan && it.family == "monospace"
            },
        )

    val isShown: Boolean
        get() = binding.root.isVisible

    init {
        styles.forEach { style ->
            style.button.setOnClickListener {
                if (hasSelection()) {
                    if (isApplied(style)) {
                        editText.clearFormatting(type = style.type)
                    } else {
                        editText.applySpan(style.createSpan())
                    }
                }
                update()
            }
        }
        binding.FormatSelectWord.setOnClickListener {
            onSelectWord()
            update()
        }
        binding.FormatLink.setOnClickListener {
            if (!hasSelection()) return@setOnClickListener
            val link = editText.getSpans(type = TextStyleType.LINK).firstOrNull() as? URLSpan
            if (link != null) {
                editText.showEditDialog(link) { update() }
            } else {
                editText.showAddLinkDialog(context = editText.context, onClose = { update() })
            }
        }
        binding.FormatClear.setOnClickListener {
            if (hasSelection()) editText.clearFormatting()
            update()
        }
    }

    fun show() {
        binding.root.isVisible = true
        update()
    }

    fun hide() {
        binding.root.isVisible = false
    }

    /** Refreshes the enabled and checked states from the current selection. */
    fun update() {
        if (!isShown) return
        val enabled = hasSelection()
        binding.FormatHint.isVisible = !enabled
        binding.FormatSelectWord.isVisible = !editText.text.isNullOrBlank()
        styles.forEach { style ->
            style.button.isEnabled = enabled
            style.button.isChecked = enabled && isApplied(style)
        }
        listOf<View>(binding.FormatLink, binding.FormatClear).forEach { action ->
            action.isEnabled = enabled
            action.alpha = if (enabled) 1f else DISABLED_ALPHA
        }
    }

    private fun hasSelection() =
        editText.hasFocus() && editText.selectionEnd - editText.selectionStart > 0

    private fun isApplied(style: Style) =
        editText.getSpans(editText.selectionStart, editText.selectionEnd).any(style.matches)

    companion object {
        private const val DISABLED_ALPHA = 0.38f
    }
}

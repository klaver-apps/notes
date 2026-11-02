package com.philkes.notallyx.presentation.view.note

import android.graphics.Typeface
import android.text.style.CharacterStyle
import android.text.style.StrikethroughSpan
import android.text.style.StyleSpan
import android.text.style.TypefaceSpan
import android.text.style.URLSpan
import android.view.View
import androidx.appcompat.widget.TooltipCompat
import androidx.core.view.isVisible
import androidx.core.view.setPadding
import com.google.android.material.button.MaterialButton
import com.philkes.notallyx.databinding.TextFormattingPanelBinding
import com.philkes.notallyx.presentation.createBoldSpan
import com.philkes.notallyx.presentation.dp
import com.philkes.notallyx.presentation.view.misc.StylableEditTextWithHistory
import com.philkes.notallyx.presentation.view.misc.StylableEditTextWithHistory.TextStyleType

/**
 * "Aa" panel of the note editor: it can always be opened. With selected text, it toggles the styles
 * of the selection; without, its actions are dimmed and it offers to select the word at the cursor.
 *
 * While the keyboard is open it is [compact]: a single row of icon buttons, so that it hides as
 * little of the text as possible.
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

    /** Single row of icon buttons, without the explanation and the labelled actions. */
    var compact: Boolean = false
        set(value) {
            if (field == value) return
            field = value
            binding.FormatExpanded.isVisible = !value
            binding.FormatLinkIcon.isVisible = value
            binding.FormatClearIcon.isVisible = value
            binding.FormatContent.setPadding(if (value) COMPACT_PADDING.dp else FULL_PADDING.dp)
            update()
        }

    init {
        listOf(binding.FormatLinkIcon, binding.FormatClearIcon).forEach {
            TooltipCompat.setTooltipText(it, it.contentDescription)
        }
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
        listOf(binding.FormatLink, binding.FormatLinkIcon).forEach { action ->
            action.setOnClickListener {
                if (!hasSelection()) return@setOnClickListener
                val link = editText.getSpans(type = TextStyleType.LINK).firstOrNull() as? URLSpan
                if (link != null) {
                    editText.showEditDialog(link) { update() }
                } else {
                    editText.showAddLinkDialog(context = editText.context, onClose = { update() })
                }
            }
        }
        listOf(binding.FormatClear, binding.FormatClearIcon).forEach { action ->
            action.setOnClickListener {
                if (hasSelection()) editText.clearFormatting()
                update()
            }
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
        // Their icon is dimmed by its color when disabled
        binding.FormatLinkIcon.isEnabled = enabled
        binding.FormatClearIcon.isEnabled = enabled
    }

    private fun hasSelection() =
        editText.hasFocus() && editText.selectionEnd - editText.selectionStart > 0

    private fun isApplied(style: Style) =
        editText.getSpans(editText.selectionStart, editText.selectionEnd).any(style.matches)

    companion object {
        private const val DISABLED_ALPHA = 0.38f
        private const val FULL_PADDING = 10
        private const val COMPACT_PADDING = 4
    }
}

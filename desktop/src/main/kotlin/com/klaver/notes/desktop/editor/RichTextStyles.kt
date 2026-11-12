package com.klaver.notes.desktop.editor

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDecoration

/** How the occurrences of a search in the note are shown. */
@Immutable
data class SearchHighlights(
    val ranges: List<IntRange>,
    val current: Int,
    val background: Color,
    val currentBackground: Color,
    val currentInk: Color,
)

/**
 * [text] with the styles of [runs] (bold, italic, monospace, strikethrough, links in [linkColor],
 * underlined) and the occurrences of a search, as the text of a note is shown in the editor and in
 * the cards. Where styles overlap, the characters have all of them (a link struck through is both
 * underlined and struck through).
 */
fun richText(
    text: String,
    runs: List<StyleRun>,
    linkColor: Color,
    highlights: SearchHighlights? = null,
): AnnotatedString = buildAnnotatedString {
    append(text)
    if (runs.isNotEmpty()) {
        // The styles of each part of the text between two ends of runs
        val bounds =
            runs
                .flatMap { listOf(it.start, it.end) }
                .map { it.coerceIn(0, text.length) }
                .distinct()
                .sorted()
        val starting = runs.groupBy { it.start.coerceIn(0, text.length) }
        val ending = runs.groupBy { it.end.coerceIn(0, text.length) }
        val active = HashMap<TextFormat, Int>()
        for ((index, position) in bounds.withIndex()) {
            ending[position]?.forEach { active[it.format] = (active[it.format] ?: 1) - 1 }
            starting[position]?.forEach { active[it.format] = (active[it.format] ?: 0) + 1 }
            val next = bounds.getOrNull(index + 1) ?: break
            if (next <= position) continue
            fun on(format: TextFormat) = (active[format] ?: 0) > 0
            if (TextFormat.entries.none(::on)) continue
            val decorations =
                listOfNotNull(
                    TextDecoration.LineThrough.takeIf { on(TextFormat.STRIKETHROUGH) },
                    TextDecoration.Underline.takeIf { on(TextFormat.LINK) },
                )
            addStyle(
                SpanStyle(
                    fontWeight = if (on(TextFormat.BOLD)) FontWeight.Bold else null,
                    fontStyle = if (on(TextFormat.ITALIC)) FontStyle.Italic else null,
                    fontFamily = if (on(TextFormat.MONOSPACE)) FontFamily.Monospace else null,
                    textDecoration =
                        if (decorations.isEmpty()) null else TextDecoration.combine(decorations),
                    color = if (on(TextFormat.LINK)) linkColor else Color.Unspecified,
                ),
                position,
                next,
            )
        }
    }
    highlights?.ranges?.forEachIndexed { index, range ->
        val start = range.first.coerceIn(0, text.length)
        val end = (range.last + 1).coerceIn(start, text.length)
        if (end > start) {
            addStyle(
                if (index == highlights.current) {
                    SpanStyle(
                        background = highlights.currentBackground,
                        color = highlights.currentInk,
                    )
                } else SpanStyle(background = highlights.background),
                start,
                end,
            )
        }
    }
}

/**
 * Shows the text of the text field with its formatting ([richText]): the field holds the plain
 * text, the formatting is kept apart by the editor ([NoteEditorState.runs]).
 */
@Immutable
data class RichTextTransformation(
    val runs: List<StyleRun>,
    val linkColor: Color,
    val highlights: SearchHighlights? = null,
) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText =
        TransformedText(richText(text.text, runs, linkColor, highlights), OffsetMapping.Identity)
}

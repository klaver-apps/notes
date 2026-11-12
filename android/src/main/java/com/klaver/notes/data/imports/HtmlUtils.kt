package com.klaver.notes.data.imports

import androidx.core.util.PatternsCompat
import com.klaver.notes.data.model.SpanRepresentation
import com.klaver.notes.data.sync.toSpanRepresentation
import com.klaver.notes.shared.text.parseBodyAndSpansFromHtml as parseHtml

/**
 * Tries to parse the plain body text from the text as well as parse all text formatting into
 * [SpanRepresentation]s:
 * - `<b>` or `font-weight`>`400` -> [SpanRepresentation.bold]
 * - `<i>` or `font-style:italic` -> [SpanRepresentation.italic]
 * - `<s>` -> [SpanRepresentation.strikethrough]
 * - `<a>` or text starting with `http` -> [SpanRepresentation.link]
 * - `<span>` with `font-family` includes `monospace` or `Source Code Pro` ->
 *   [SpanRepresentation.monospace]
 *
 * The reading itself is shared with the Linux app (module `:shared`,
 * `com.klaver.notes.shared.text`); a web address is what Android calls one
 * ([PatternsCompat.WEB_URL]).
 */
fun parseBodyAndSpansFromHtml(
    html: String,
    rootTag: String = "body",
    useInnermostRootTag: Boolean = false,
    brTagsAsNewLine: Boolean = true,
    paragraphsAsNewLine: Boolean = false,
): Pair<String, MutableList<SpanRepresentation>> {
    val (body, spans) =
        parseHtml(
            html,
            rootTag,
            useInnermostRootTag,
            brTagsAsNewLine,
            paragraphsAsNewLine,
            PatternsCompat.WEB_URL,
        )
    return Pair(body, spans.mapTo(mutableListOf()) { it.toSpanRepresentation() })
}

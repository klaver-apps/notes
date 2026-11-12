package com.klaver.notes.data.imports.markdown

import com.klaver.notes.data.model.SpanRepresentation
import com.klaver.notes.data.sync.toNoteSpan
import com.klaver.notes.data.sync.toSpanRepresentation
import com.klaver.notes.shared.text.createMarkdownFromBodyAndSpans as createMarkdown
import com.klaver.notes.shared.text.parseBodyAndSpansFromMarkdown as parseMarkdown

/**
 * Parses a Markdown string into a plain text body and a list of SpanRepresentation Only supported
 * spans are mapped: bold, italic, monospace (code), strikethrough, and link. Any other formatting
 * is ignored and raw text is preserved.
 *
 * The blocks (paragraphs, headings, lists...) are separated as in the file, empty lines included:
 * two paragraphs keep the empty line between them, nothing of the content imported is lost.
 *
 * The reading and the writing of Markdown are shared with the Linux app (module `:shared`,
 * `com.klaver.notes.shared.text`): a change of the behaviour is made there, for both apps.
 */
fun parseBodyAndSpansFromMarkdown(input: String): Pair<String, List<SpanRepresentation>> {
    val (body, spans) = parseMarkdown(input)
    return Pair(body, spans.map { it.toSpanRepresentation() })
}

/**
 * Build a Markdown string from a plain text body and span representations. Only supported inline
 * styles are emitted: bold, italic, code, strikethrough and links. The Markdown is read back with
 * the same text and styles ([parseBodyAndSpansFromMarkdown]).
 */
fun createMarkdownFromBodyAndSpans(body: String, spans: List<SpanRepresentation>): String =
    createMarkdown(body, spans.map { it.toNoteSpan() })

package com.klaver.notes.data.imports.markdown

import com.klaver.notes.data.model.SpanRepresentation
import org.commonmark.Extension
import org.commonmark.ext.gfm.strikethrough.Strikethrough
import org.commonmark.ext.gfm.strikethrough.StrikethroughExtension
import org.commonmark.node.*
import org.commonmark.parser.IncludeSourceSpans
import org.commonmark.parser.Parser
import org.commonmark.renderer.markdown.MarkdownRenderer

/**
 * Parses a Markdown string into a plain text body and a list of SpanRepresentation Only supported
 * spans are mapped: bold, italic, monospace (code), strikethrough, and link. Any other formatting
 * is ignored and raw text is preserved.
 *
 * The blocks (paragraphs, headings, lists...) are separated as in the file, empty lines included:
 * two paragraphs keep the empty line between them, nothing of the content imported is lost.
 */
fun parseBodyAndSpansFromMarkdown(input: String): Pair<String, List<SpanRepresentation>> {
    val extensions: List<Extension> = listOf(StrikethroughExtension.create())
    // Prepare renderer with GFM strikethrough
    val renderer = MarkdownRenderer.builder().extensions(extensions).build()
    // The lines of each block: the line breaks between two blocks are those of the file
    val parser: Parser =
        Parser.builder()
            .extensions(extensions)
            .includeSourceSpans(IncludeSourceSpans.BLOCKS)
            .build()
    val document: Node = parser.parse(input)
    // Split as the parser does: "\n", "\r\n" or "\r"
    val lines = input.lines()

    val sb = StringBuilder()
    val spans = mutableListOf<SpanRepresentation>()

    // Visitor of the inline content of a paragraph, that builds text and collects spans based on
    // the node ranges in the built text
    val inlineVisitor =
        object : AbstractVisitor() {
            override fun visit(text: Text) {
                sb.append(text.literal)
            }

            override fun visit(softLineBreak: SoftLineBreak) {
                sb.append('\n')
            }

            override fun visit(hardLineBreak: HardLineBreak) {
                sb.append('\n')
            }

            override fun visit(code: Code) {
                val start = sb.length
                sb.append(code.literal)
                val end = sb.length
                spans.add(SpanRepresentation(start, end, monospace = true))
            }

            override fun visit(emphasis: Emphasis) {
                val start = sb.length
                visitChildren(emphasis)
                val end = sb.length
                if (start != end) spans.add(SpanRepresentation(start, end, italic = true))
            }

            override fun visit(strongEmphasis: StrongEmphasis) {
                val start = sb.length
                visitChildren(strongEmphasis)
                val end = sb.length
                if (start != end) spans.add(SpanRepresentation(start, end, bold = true))
            }

            override fun visit(customNode: CustomNode) {
                if (customNode is Strikethrough) {
                    val start = sb.length
                    visitChildren(customNode)
                    val end = sb.length
                    if (start != end)
                        spans.add(SpanRepresentation(start, end, strikethrough = true))
                } else {
                    sb.append(renderer.render(customNode))
                    if (sb.isNotEmpty() && sb.last() != '\n') sb.append('\n')
                }
            }

            override fun visit(link: Link) {
                val start = sb.length
                visitChildren(link)
                val end = sb.length
                if (start != end)
                    spans.add(
                        SpanRepresentation(start, end, link = true, linkData = link.destination)
                    )
            }

            override fun visit(image: Image) {
                sb.append(renderer.render(image))
                if (sb.isNotEmpty() && sb.last() != '\n') sb.append('\n')
            }

            // HTML in a paragraph ("<br>", "<kbd>", a comment, or text that looks like a tag:
            // "List<String>"), as written, as a block of HTML is (BUG-7-05). The export writes
            // "<" escaped: a note exported then read back is unchanged
            override fun visit(htmlInline: HtmlInline) {
                sb.append(htmlInline.literal)
            }
        }

    var previousLastLine: Int? = null
    var block = document.firstChild
    while (block != null) {
        val blockLines = block.sourceSpans.map { it.lineIndex }
        val firstLine = blockLines.minOrNull()
        val lastLine = blockLines.maxOrNull()
        if (sb.isNotEmpty()) {
            // As many line breaks as in the file: one, and one more per empty line between them
            val breaks =
                if (firstLine != null && previousLastLine != null) firstLine - previousLastLine
                else 2
            // Those already there (after an image that ends the block) included
            val already = sb.length - sb.trimEnd('\n').length
            repeat((breaks.coerceAtLeast(1) - already).coerceAtLeast(0)) { sb.append('\n') }
        }
        if (block is Paragraph) {
            block.accept(inlineVisitor)
        } else if (firstLine != null && lastLine != null && lastLine < lines.size) {
            // Other blocks (headings, lists, quotes, code...): their Markdown, as in the file
            sb.append(lines.subList(firstLine, lastLine + 1).joinToString("\n"))
        } else {
            sb.append(renderer.render(block).trimEnd('\n'))
        }
        previousLastLine = lastLine ?: previousLastLine
        block = block.next
    }

    // A line break added after an image is not part of the text
    val body = sb.trimEnd('\n').toString()
    return Pair(body, spans)
}

/**
 * Build a Markdown string from a plain text body and span representations using CommonMark AST and
 * MarkdownRenderer. Only supported inline styles are emitted: bold, italic, code, strikethrough and
 * links.
 *
 * The Markdown is read back with the same text and styles ([parseBodyAndSpansFromMarkdown]):
 * - styles that overlap are nested, a style kept from one run of text to the next is not closed and
 *   opened again (no "****" left in the text);
 * - a marker of bold, italic or strikethrough is only read next to some characters (the "flanking"
 *   rules of CommonMark: "** a**" is not bold). Where the character next to a marker would make it
 *   unread (a space, an end of word), that character is written as a character reference ("&#32;"),
 *   read as the character itself.
 */
fun createMarkdownFromBodyAndSpans(body: String, spans: List<SpanRepresentation>): String {
    // Prepare renderer with GFM strikethrough
    val extensions: List<Extension> = listOf(StrikethroughExtension.create())
    val renderer = MarkdownRenderer.builder().extensions(extensions).build()
    val document = Document()
    // One paragraph: a SoftLineBreak for every '\n', two of them make the empty line between two
    // paragraphs
    val paragraph = Paragraph()
    document.appendChild(paragraph)
    MarkdownInlineWriter(body, spans).writeTo(paragraph)
    return renderer.render(document).trimEnd('\n')
}

/** The inline styles of [MarkdownInlineWriter], from the outermost to the innermost. */
private enum class InlineStyle {
    LINK,
    BOLD,
    ITALIC,
    STRIKETHROUGH,
    CODE,
}

/**
 * Writes [body] and its [spans] as the inline nodes of a paragraph: one style per node, nested,
 * each node as long as its style goes on (see [createMarkdownFromBodyAndSpans]).
 */
private class MarkdownInlineWriter(
    private val body: String,
    spans: List<SpanRepresentation>,
) {
    private val length = body.length
    private val styles = Array(InlineStyle.entries.size) { BooleanArray(length) }
    private val links = arrayOfNulls<String>(length)

    /** Characters written as a character reference ("&#32;"), by their index. */
    private val references = HashSet<Int>()

    init {
        for (span in spans) {
            val start = span.start.coerceIn(0, length)
            val end = span.end.coerceIn(0, length)
            for (index in start until end) {
                if (span.bold) styles[InlineStyle.BOLD.ordinal][index] = true
                if (span.italic) styles[InlineStyle.ITALIC.ordinal][index] = true
                if (span.strikethrough) styles[InlineStyle.STRIKETHROUGH.ordinal][index] = true
                if (span.monospace) styles[InlineStyle.CODE.ordinal][index] = true
                if (span.link && !span.linkData.isNullOrEmpty()) {
                    styles[InlineStyle.LINK.ordinal][index] = true
                    links[index] = span.linkData
                }
            }
        }
        // A line break keeps its style only between two characters in it, and never in code: a
        // style does not start or end at it. The empty line between two paragraphs has no style
        // (Markdown styles stop at the end of a paragraph)
        for (index in 0 until length) {
            if (body[index] != '\n') continue
            val single =
                index > 0 &&
                    body[index - 1] != '\n' &&
                    index + 1 < length &&
                    body[index + 1] != '\n'
            for (style in InlineStyle.entries) {
                styles[style.ordinal][index] =
                    single &&
                        style != InlineStyle.CODE &&
                        styles[style.ordinal][index] &&
                        styles[style.ordinal][index - 1] &&
                        styles[style.ordinal][index + 1] &&
                        (style != InlineStyle.LINK ||
                            (links[index - 1] == links[index] && links[index] == links[index + 1]))
            }
            links[index] = if (styles[InlineStyle.LINK.ordinal][index]) links[index - 1] else null
        }
        // Spaces and tabs at the start or the end of a line are not read by Markdown (taken off
        // the line, or read as an indented code block): the first and the last ones are written as
        // references, the line then starts and ends with what it has. Not in code, written as it is
        for (index in 0 until length) {
            val char = body[index]
            if ((char == ' ' || char == '\t') && !has(InlineStyle.CODE, index)) {
                val lineStart = index == 0 || body[index - 1] == '\n'
                val lineEnd = index == length - 1 || body[index + 1] == '\n'
                if (lineStart || lineEnd) references.add(index)
            }
        }
        // A "+" that starts a line, followed by a space, a tab or the end of the line, starts a
        // list: the renderer escapes "-", "*", "#"... there, but not it, and a list is read back
        // as it is written (its escapes and markers left in the text, BUG-7-06). Written escaped,
        // "\+", read back as "+"
        for (index in 0 until length) {
            if (body[index] != '+' || has(InlineStyle.CODE, index)) continue
            val lineStart = index == 0 || body[index - 1] == '\n'
            val next = body.getOrNull(index + 1)
            if (lineStart && (next == null || next == ' ' || next == '\t' || next == '\n')) {
                references.add(index)
            }
        }
    }

    private fun has(style: InlineStyle, index: Int) = styles[style.ordinal][index]

    /**
     * A node of one style over [start] until [end], or text without a style when [style] is null.
     */
    private class Piece(
        val style: InlineStyle?,
        val start: Int,
        val end: Int,
        val url: String? = null,
        val children: MutableList<Piece> = mutableListOf(),
    ) {
        /** The marker of italic: "*", or "_" next to a marker of bold. */
        var delimiter = "*"
    }

    /** What is written, in order: the markers of the nodes and the characters. */
    private sealed class Token {
        class Open(val piece: Piece) : Token()

        class Close(val piece: Piece) : Token()

        class Char(val index: Int) : Token()
    }

    fun writeTo(paragraph: Paragraph) {
        val root = Piece(null, 0, length)
        build(root, 0, length, emptySet())
        val tokens = mutableListOf<Token>()
        flatten(root, tokens, isRoot = true)
        val closings = closings(tokens)
        chooseItalicDelimiters(tokens, closings)
        makeMarkersRead(tokens, closings)
        root.children.forEach { appendNode(paragraph, it) }
    }

    /** The nodes of [parent] over [from] until [to], inside the styles [open]. */
    private fun build(parent: Piece, from: Int, to: Int, open: Set<InlineStyle>) {
        var position = from
        while (position < to) {
            val active = InlineStyle.entries.filter { it !in open && has(it, position) }
            // Code has no node inside it: only once no other style starts
            val candidates = active.filter { it != InlineStyle.CODE }.ifEmpty { active }
            if (candidates.isEmpty()) {
                val end = nextStyleStart(position, to, open)
                parent.children += Piece(null, position, end)
                position = end
                continue
            }
            // The style that goes on the longest, the outermost of them first
            val (style, end) =
                candidates
                    .map { it to runEnd(it, position, to, open) }
                    .maxWith(
                        compareBy<Pair<InlineStyle, Int>> { it.second }
                            .thenByDescending { it.first.ordinal }
                    )
            val piece =
                Piece(
                    style,
                    position,
                    end,
                    if (style == InlineStyle.LINK) links[position] else null,
                )
            parent.children += piece
            if (style != InlineStyle.CODE) build(piece, position, end, open + style)
            position = end
        }
    }

    /** Where text without a new style ends: where a style not in [open] starts, or [to]. */
    private fun nextStyleStart(from: Int, to: Int, open: Set<InlineStyle>): Int {
        var index = from
        while (index < to && InlineStyle.entries.none { it !in open && has(it, index) }) index++
        return index
    }

    /** Where the run of [style] from [from] ends, at most at [to]. */
    private fun runEnd(style: InlineStyle, from: Int, to: Int, open: Set<InlineStyle>): Int {
        var index = from
        while (index < to && has(style, index)) {
            if (style == InlineStyle.LINK && links[index] != links[from]) break
            // Code only holds text: it ends where another style starts
            if (
                style == InlineStyle.CODE &&
                    InlineStyle.entries.any { it != style && it !in open && has(it, index) }
            )
                break
            index++
        }
        return index
    }

    private fun flatten(piece: Piece, tokens: MutableList<Token>, isRoot: Boolean = false) {
        if (piece.style == null && !isRoot) {
            var index = piece.start
            while (index < piece.end) {
                tokens += Token.Char(index)
                index += Character.charCount(body.codePointAt(index))
            }
            return
        }
        if (!isRoot) tokens += Token.Open(piece)
        if (piece.style == InlineStyle.CODE) {
            // Written by the renderer as it is: its characters are never next to a marker
        } else piece.children.forEach { flatten(it, tokens) }
        if (!isRoot) tokens += Token.Close(piece)
    }

    private enum class Flank {
        SPACE,
        PUNCTUATION,
        OTHER,
    }

    /** The kind of what is written at [index] of [tokens], for the flanking rules. */
    private fun flankAt(tokens: List<Token>, index: Int): Flank {
        val token = tokens.getOrNull(index) ?: return Flank.SPACE // Start or end of the line
        return when (token) {
            is Token.Open,
            is Token.Close -> Flank.PUNCTUATION
            is Token.Char ->
                if (token.index in references) Flank.PUNCTUATION
                else flankOf(body.codePointAt(token.index))
        }
    }

    private fun flankOf(codePoint: Int): Flank =
        when {
            codePoint == ' '.code ||
                codePoint == '\t'.code ||
                codePoint == '\n'.code ||
                codePoint == '\r'.code ||
                codePoint == '\u000C'.code ||
                Character.getType(codePoint) == Character.SPACE_SEPARATOR.toInt() -> Flank.SPACE
            codePoint in 0x21..0x7E && !Character.isLetterOrDigit(codePoint) -> Flank.PUNCTUATION
            Character.getType(codePoint) in PUNCTUATION_TYPES -> Flank.PUNCTUATION
            else -> Flank.OTHER
        }

    private fun Piece.hasMarker() =
        style == InlineStyle.BOLD ||
            style == InlineStyle.ITALIC ||
            style == InlineStyle.STRIKETHROUGH

    /** Whether a marker of "*" is next to [index] (merged with it, "**" and "*" make "***"). */
    private fun isStarMarker(tokens: List<Token>, index: Int): Boolean {
        val piece =
            when (val token = tokens.getOrNull(index)) {
                is Token.Open -> token.piece
                is Token.Close -> token.piece
                else -> return false
            }
        return piece.style == InlineStyle.BOLD ||
            (piece.style == InlineStyle.ITALIC && piece.delimiter == "*")
    }

    /** The index in [tokens] of the closing of each node, by the index of its opening. */
    private fun closings(tokens: List<Token>): Map<Int, Int> {
        val opened = java.util.IdentityHashMap<Piece, Int>()
        val closings = HashMap<Int, Int>()
        tokens.forEachIndexed { index, token ->
            when (token) {
                is Token.Open -> opened[token.piece] = index
                is Token.Close -> closings[opened.getValue(token.piece)] = index
                is Token.Char -> {}
            }
        }
        return closings
    }

    /**
     * Italic is written "*" (read inside a word too), or "_" next to a marker of bold: "**" and "*"
     * side by side would make one marker "***".
     */
    private fun chooseItalicDelimiters(tokens: List<Token>, closings: Map<Int, Int>) {
        for ((openIndex, closeIndex) in closings) {
            val piece = (tokens[openIndex] as Token.Open).piece
            if (piece.style != InlineStyle.ITALIC) continue
            val nextToStar =
                listOf(openIndex - 1, openIndex + 1, closeIndex - 1, closeIndex + 1).any {
                    isStarMarker(tokens, it)
                }
            piece.delimiter = if (nextToStar) "_" else "*"
        }
    }

    private fun leftFlanking(before: Flank, after: Flank) =
        after != Flank.SPACE &&
            (after != Flank.PUNCTUATION || before == Flank.SPACE || before == Flank.PUNCTUATION)

    private fun rightFlanking(before: Flank, after: Flank) =
        before != Flank.SPACE &&
            (before != Flank.PUNCTUATION || after == Flank.SPACE || after == Flank.PUNCTUATION)

    /** Whether the marker at [index] of [tokens] is read as an opening ("_" if [underscore]). */
    private fun opens(tokens: List<Token>, index: Int, underscore: Boolean): Boolean {
        val before = flankAt(tokens, index - 1)
        val after = flankAt(tokens, index + 1)
        return leftFlanking(before, after) &&
            (!underscore || !rightFlanking(before, after) || before == Flank.PUNCTUATION)
    }

    /** Whether the marker at [index] of [tokens] is read as a closing ("_" if [underscore]). */
    private fun closes(tokens: List<Token>, index: Int, underscore: Boolean): Boolean {
        val before = flankAt(tokens, index - 1)
        val after = flankAt(tokens, index + 1)
        return rightFlanking(before, after) &&
            (!underscore || !leftFlanking(before, after) || after == Flank.PUNCTUATION)
    }

    /**
     * Writes as a character reference the characters next to a marker that would not be read
     * otherwise, until every marker is read: a reference ("&#32;") starts and ends with
     * punctuation, next to which a marker is read. For an opening, the space after it first, then
     * the end of word before it, and the other way round for a closing.
     */
    private fun makeMarkersRead(tokens: List<Token>, closings: Map<Int, Int>) {
        val markers = closings.filter { (openIndex, _) ->
            (tokens[openIndex] as Token.Open).piece.hasMarker()
        }
        fun reference(index: Int): Boolean {
            val token = tokens.getOrNull(index) as? Token.Char ?: return false
            return references.add(token.index)
        }
        var changed = true
        while (changed) {
            changed = false
            for ((openIndex, closeIndex) in markers) {
                val piece = (tokens[openIndex] as Token.Open).piece
                val underscore = piece.style == InlineStyle.ITALIC && piece.delimiter == "_"
                if (!opens(tokens, openIndex, underscore)) {
                    if (flankAt(tokens, openIndex + 1) == Flank.SPACE) {
                        changed = reference(openIndex + 1) || changed
                    }
                    if (!opens(tokens, openIndex, underscore)) {
                        changed = reference(openIndex - 1) || changed
                    }
                    if (!opens(tokens, openIndex, underscore)) {
                        changed = reference(openIndex + 1) || changed
                    }
                }
                if (!closes(tokens, closeIndex, underscore)) {
                    if (flankAt(tokens, closeIndex - 1) == Flank.SPACE) {
                        changed = reference(closeIndex - 1) || changed
                    }
                    if (!closes(tokens, closeIndex, underscore)) {
                        changed = reference(closeIndex + 1) || changed
                    }
                    if (!closes(tokens, closeIndex, underscore)) {
                        changed = reference(closeIndex - 1) || changed
                    }
                }
            }
        }
    }

    private fun appendNode(parent: Node, piece: Piece) {
        when (piece.style) {
            null -> appendText(parent, piece.start, piece.end)
            InlineStyle.CODE -> parent.appendChild(Code(body.substring(piece.start, piece.end)))
            else -> {
                val node =
                    when (piece.style) {
                        InlineStyle.LINK -> Link(piece.url, null)
                        InlineStyle.BOLD -> StrongEmphasis("**")
                        InlineStyle.ITALIC -> Emphasis(piece.delimiter)
                        else -> Strikethrough("~~")
                    }
                parent.appendChild(node)
                piece.children.forEach { appendNode(node, it) }
            }
        }
    }

    /** The text, a SoftLineBreak for each '\n', and the characters written as references. */
    private fun appendText(parent: Node, start: Int, end: Int) {
        val text = StringBuilder()
        fun flush() {
            if (text.isNotEmpty()) {
                parent.appendChild(Text(text.toString()))
                text.clear()
            }
        }
        var index = start
        while (index < end) {
            val codePoint = body.codePointAt(index)
            when {
                index in references ->
                    flush().also {
                        parent.appendChild(HtmlInline().apply { literal = reference(codePoint) })
                    }
                codePoint == '\n'.code -> flush().also { parent.appendChild(SoftLineBreak()) }
                else -> text.appendCodePoint(codePoint)
            }
            index += Character.charCount(codePoint)
        }
        flush()
    }

    /**
     * A character written so that Markdown reads it as itself, never as a marker: "\+" for a "+" (a
     * backslash escape, as the renderer writes "\-"), a character reference ("&#32;") for the
     * others. Both start and end with punctuation, for the flanking rules.
     */
    private fun reference(codePoint: Int) = if (codePoint == '+'.code) "\\+" else "&#$codePoint;"

    companion object {
        /** Unicode punctuation and symbols, punctuation for the flanking rules of CommonMark. */
        private val PUNCTUATION_TYPES =
            setOf(
                    Character.CONNECTOR_PUNCTUATION,
                    Character.DASH_PUNCTUATION,
                    Character.START_PUNCTUATION,
                    Character.END_PUNCTUATION,
                    Character.INITIAL_QUOTE_PUNCTUATION,
                    Character.FINAL_QUOTE_PUNCTUATION,
                    Character.OTHER_PUNCTUATION,
                    Character.MATH_SYMBOL,
                    Character.CURRENCY_SYMBOL,
                    Character.MODIFIER_SYMBOL,
                    Character.OTHER_SYMBOL,
                )
                .map { it.toInt() }
                .toSet()
    }
}

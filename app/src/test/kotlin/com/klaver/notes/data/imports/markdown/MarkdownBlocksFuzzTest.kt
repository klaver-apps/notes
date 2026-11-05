package com.klaver.notes.data.imports.markdown

import com.klaver.notes.data.model.SpanRepresentation
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Fuzzing of the Markdown of iteration 6 (BUG-6-07, BUG-6-08):
 * - a Markdown file read ([parseBodyAndSpansFromMarkdown]) keeps its empty lines, its blocks of
 *   code and its HTML, as written;
 * - a note exported ([createMarkdownFromBodyAndSpans]) with lines that look like Markdown blocks
 *   (titles, lists, quotes, code, rules, HTML, definitions of links), links to any address, is read
 *   back as it was;
 * - Markdown → text → Markdown is stable: a Markdown file read, exported, read again gives the same
 *   text and styles, and the same Markdown.
 */
class MarkdownBlocksFuzzTest {

    private fun styled(body: String, spans: List<SpanRepresentation>): List<String> =
        body.indices.map { index ->
            val on = spans.filter { index >= it.start && index < it.end }
            buildString {
                append(body[index])
                if (on.any { it.bold }) append("B")
                if (on.any { it.italic }) append("I")
                if (on.any { it.strikethrough }) append("S")
                if (on.any { it.monospace }) append("M")
                on.filter { it.link }
                    .mapNotNull { it.linkData }
                    .distinct()
                    .sorted()
                    .forEach { append("L:$it") }
            }
        }

    private fun List<String>.withoutLineBreakStyles() = map {
        if (it.startsWith("\n")) "\n" else it
    }

    private fun String.escape() =
        "\"" + replace("\n", "\\n").replace("\t", "\\t").replace("\u00A0", "\\u00A0") + "\""

    /** null when [body] with [spans], exported then read back, is the same. */
    private fun roundTrip(body: String, spans: List<SpanRepresentation>): String? {
        val markdown = createMarkdownFromBodyAndSpans(body, spans)
        val (back, backSpans) = parseBodyAndSpansFromMarkdown(markdown)
        return if (
            back == body &&
                styled(back, backSpans).withoutLineBreakStyles() ==
                    styled(body, spans).withoutLineBreakStyles()
        )
            null
        else
            "markdown ${markdown.escape()}\n  read     ${back.escape()} " +
                styled(back, backSpans).filter { it.length > 1 } +
                "\n  expected ${body.escape()} " +
                styled(body, spans).filter { it.length > 1 }
    }

    private val plainWords = listOf("chat", "Pain", "lait", "é", "😀", "中文", "x", "deux mots")

    private fun Random.paragraph() =
        (0 until nextInt(1, 4)).joinToString("\n") {
            (0 until nextInt(1, 5)).joinToString(" ") { plainWords.random(this) }
        }

    /** A block of Markdown, written as it is read back as text (no inline Markdown in it). */
    private fun Random.block(): String =
        when (nextInt(10)) {
            0 -> "#".repeat(nextInt(1, 7)) + " " + plainWords.random(this)
            1 -> (0 until nextInt(1, 4)).joinToString("\n") { "- " + plainWords.random(this) }
            2 -> (1..nextInt(1, 4)).joinToString("\n") { "$it. " + plainWords.random(this) }
            3 -> "> " + plainWords.random(this)
            4 -> "```kotlin\nval x = 1\n" + "\n".repeat(nextInt(3)) + "val y = \"*a*\"\n```"
            5 -> "    indenté *pas* lu\n    deuxième ligne"
            6 -> "<div>\n<b>gras</b> *pas lu*\n</div>"
            7 -> "---"
            8 -> "~~~\n<b>\n\n**x**\n~~~"
            else -> paragraph()
        }

    /**
     * A Markdown file of random blocks separated by one to three empty lines (LF or CRLF): read
     * back, the text is the file, every block and every empty line kept.
     */
    @Test
    fun `a Markdown file is read with its blocks and empty lines as written`() {
        val failures = mutableListOf<String>()
        for (seed in 0 until 1_500) {
            val random = Random(seed)
            val blocks = List(random.nextInt(1, 7)) { random.block() }
            // A paragraph right after a list or a quote would continue it: always a paragraph
            // first, blocks after an empty line
            val text = buildString {
                blocks.forEachIndexed { index, block ->
                    if (index > 0) append("\n".repeat(random.nextInt(2, 5)))
                    append(block)
                }
            }
            val file = if (random.nextBoolean()) text.replace("\n", "\r\n") else text
            val read = parseBodyAndSpansFromMarkdown(file).first
            if (read != text)
                failures += "seed $seed\n  file ${text.escape()}\n  read ${read.escape()}"
        }
        assertEquals(
            "${failures.size} failures:\n" + failures.take(5).joinToString("\n"),
            0,
            failures.size,
        )
    }

    private val lineStarts =
        listOf(
            "# ",
            "## ",
            "- ",
            "* ",
            "+ ",
            "1. ",
            "1) ",
            "> ",
            "    ",
            "\t",
            "```",
            "~~~",
            "---",
            "***",
            "___",
            "===",
            "<div>",
            "<!-- ",
            "[a]: https://b.fr",
            "| a | b |",
            "<https://a.fr>",
            "&amp;",
            "\\",
            "",
            "",
            "",
        )

    private val inlinePieces =
        listOf(
            "chat",
            "Bonjour",
            "x",
            "é",
            "😀",
            " ",
            "*",
            "_",
            "`",
            "<b>",
            "</b>",
            "[",
            "]",
            "(",
            ")",
            "!",
            "&",
            "#",
        )

    /**
     * A note whose lines start like Markdown blocks (title, list, quote, code, rule, setext
     * underline, HTML, definition of a link), with styles at random: exported then read back as it
     * was.
     */
    @Test
    fun `lines that look like Markdown blocks are exported and read back as they were`() {
        val failures = mutableListOf<String>()
        for (seed in 0 until 2_000) {
            val random = Random(seed)
            val body =
                (0 until random.nextInt(1, 6))
                    .joinToString("\n") {
                        lineStarts.random(random) +
                            (0 until random.nextInt(0, 4)).joinToString("") {
                                inlinePieces.random(random)
                            }
                    }
                    .trim('\n')
                    .ifBlank { "chat" }
            val boundaries =
                (0..body.length).filter {
                    it == 0 || it == body.length || !body[it].isLowSurrogate()
                }
            val linked = BooleanArray(body.length)
            val spans =
                (0 until random.nextInt(0, 4)).mapNotNull {
                    val a = boundaries.random(random)
                    val b = boundaries.random(random)
                    if (a == b) return@mapNotNull null
                    val (start, end) = minOf(a, b) to maxOf(a, b)
                    when (random.nextInt(5)) {
                        0 -> SpanRepresentation(start, end, monospace = true)
                        1 ->
                            if ((start until end).any { index -> linked[index] }) null
                            else {
                                (start until end).forEach { index -> linked[index] = true }
                                SpanRepresentation(
                                    start,
                                    end,
                                    link = true,
                                    linkData = "https://a.fr/$it",
                                )
                            }
                        2 -> SpanRepresentation(start, end, strikethrough = true)
                        3 -> SpanRepresentation(start, end, italic = true)
                        else -> SpanRepresentation(start, end, bold = true)
                    }
                }
            val failure = roundTrip(body, spans) ?: continue
            failures += "seed $seed $spans\n  $failure"
        }
        assertEquals(
            "${failures.size} failures:\n" + failures.take(5).joinToString("\n"),
            0,
            failures.size,
        )
    }

    private val addressPieces =
        listOf(
            "https://a.fr/",
            "a",
            " ",
            "(",
            ")",
            "<",
            ">",
            "\"",
            "'",
            "\\",
            "é",
            "😀",
            "?q=1&r=2",
            "#x",
            "%20",
            "[",
            "]",
            "*",
            "_",
        )

    /** Links to any address (spaces, parentheses, quotes, brackets, Unicode): read back. */
    @Test
    fun `links to any address are exported and read back as they were`() {
        val failures = mutableListOf<String>()
        for (seed in 0 until 1_500) {
            val random = Random(seed)
            val address =
                "https://" +
                    (0 until random.nextInt(1, 8)).joinToString("") { addressPieces.random(random) }
            val body = "Voir le site ici."
            val spans = listOf(SpanRepresentation(5, 12, link = true, linkData = address))
            roundTrip(body, spans)?.let { failures += "seed $seed ${address.escape()}\n  $it" }
        }
        assertEquals(
            "${failures.size} failures:\n" + failures.take(5).joinToString("\n"),
            0,
            failures.size,
        )
    }

    private val markdownPieces =
        listOf(
            "chat",
            "le",
            "😀",
            " ",
            " ",
            "\n",
            "\n\n",
            "**",
            "*",
            "_",
            "__",
            "~~",
            "`",
            "[a](https://b.fr)",
            "[",
            "](x)",
            "\\*",
            "&#32;",
            "&amp;",
            "<",
            "# ",
            "- ",
        )

    /**
     * Markdown → text → Markdown: any Markdown read, exported, read again gives the same text with
     * the same styles, and exported again the same Markdown.
     */
    @Test
    fun `Markdown read then exported is stable`() {
        val failures = mutableListOf<String>()
        for (seed in 0 until 3_000) {
            val random = Random(seed)
            val markdown = buildString {
                repeat(random.nextInt(1, 16)) { append(markdownPieces.random(random)) }
            }
            val (text1, spans1) = parseBodyAndSpansFromMarkdown(markdown)
            val markdown1 = createMarkdownFromBodyAndSpans(text1, spans1)
            val (text2, spans2) = parseBodyAndSpansFromMarkdown(markdown1)
            val markdown2 = createMarkdownFromBodyAndSpans(text2, spans2)
            if (
                text1 != text2 ||
                    styled(text1, spans1).withoutLineBreakStyles() !=
                        styled(text2, spans2).withoutLineBreakStyles() ||
                    markdown1 != markdown2
            ) {
                failures +=
                    "seed $seed ${markdown.escape()}\n  text1 ${text1.escape()} " +
                        styled(text1, spans1).filter { it.length > 1 } +
                        "\n  md1 ${markdown1.escape()}\n  text2 ${text2.escape()} " +
                        styled(text2, spans2).filter { it.length > 1 } +
                        "\n  md2 ${markdown2.escape()}"
            }
        }
        assertEquals(
            "${failures.size} failures:\n" + failures.take(5).joinToString("\n"),
            0,
            failures.size,
        )
    }

    /**
     * The same with inline HTML (BUG-7-05: read as written) and lists of "+" (BUG-7-06: escaped
     * when exported). A text that starts or ends with a line break is left aside: Markdown can't
     * write it (known limit, BUG-6-08).
     */
    @Test
    fun `Markdown with inline HTML and lists of plus read then exported is stable`() {
        val pieces =
            listOf(
                "chat",
                "le",
                " ",
                "\n",
                "\n\n",
                "**",
                "*",
                "`",
                "[a](https://b.fr)",
                "&amp;",
                "<",
                "\\+",
                "+ ",
                "+",
                "<b>",
                "</b>",
                "<br>",
                "<!-- x -->",
                "List<String>",
                "<kbd>Ctrl</kbd>",
            )
        val failures = mutableListOf<String>()
        var checked = 0
        for (seed in 0 until 3_000) {
            val random = Random(seed)
            val markdown = buildString {
                repeat(random.nextInt(1, 16)) { append(pieces.random(random)) }
            }
            val (text1, spans1) = parseBodyAndSpansFromMarkdown(markdown)
            if (text1.startsWith("\n") || text1.endsWith("\n")) continue
            checked++
            val markdown1 = createMarkdownFromBodyAndSpans(text1, spans1)
            val (text2, spans2) = parseBodyAndSpansFromMarkdown(markdown1)
            val markdown2 = createMarkdownFromBodyAndSpans(text2, spans2)
            if (
                text1 != text2 ||
                    styled(text1, spans1).withoutLineBreakStyles() !=
                        styled(text2, spans2).withoutLineBreakStyles() ||
                    markdown1 != markdown2
            ) {
                failures +=
                    "seed $seed ${markdown.escape()}\n  text1 ${text1.escape()} " +
                        styled(text1, spans1).filter { it.length > 1 } +
                        "\n  md1 ${markdown1.escape()}\n  text2 ${text2.escape()} " +
                        styled(text2, spans2).filter { it.length > 1 } +
                        "\n  md2 ${markdown2.escape()}"
            }
        }
        assertEquals(true, checked > 2_000)
        assertEquals(
            "${failures.size} failures:\n" + failures.take(5).joinToString("\n"),
            0,
            failures.size,
        )
    }

    /**
     * BUG-7-05: in a paragraph of a Markdown file (import of a .md file, of a Quillpad note), the
     * inline HTML ("<br>", "<kbd>", or text that looks like a tag: "List<String>") is dropped.
     */
    @Test
    fun `text that looks like inline HTML is kept when read`() {
        assertEquals(
            "Utiliser List<String> en Kotlin",
            parseBodyAndSpansFromMarkdown("Utiliser List<String> en Kotlin").first,
        )
        assertEquals(
            "Appuyer sur <kbd>Ctrl</kbd><br>puis",
            parseBodyAndSpansFromMarkdown("Appuyer sur <kbd>Ctrl</kbd><br>puis").first,
        )
    }

    /** Witness of BUG-7-05: HTML as a block is kept (BUG-6-07). */
    @Test
    fun `a block of HTML is kept when read`() {
        assertEquals(
            "<div>\n<b>x</b>\n</div>",
            parseBodyAndSpansFromMarkdown("<div>\n<b>x</b>\n</div>").first,
        )
    }

    /**
     * BUG-7-06: a line of a note starting with "+ " is written to Markdown as it is (the renderer
     * escapes "- ", "* ", "1. ", "# ", "> " but not "+ "). Read back, it is a list, whose Markdown
     * is kept as written: the escapes stay in the text ("\&", "\*"), the styles of the line are
     * lost and their markers stay in the text.
     */
    @Test
    fun `a line starting with a plus is exported and read back as it was`() {
        assertEquals(null, roundTrip("Courses\n+ Pain & beurre", listOf()))
        assertEquals(
            null,
            roundTrip("+ Pain frais", listOf(SpanRepresentation(2, 6, bold = true))),
        )
        // Followed by a tab or by nothing, in bold, after an empty line: always read back
        assertEquals(null, roundTrip("a\n\n+\tb *c*\n+\n+", listOf()))
        assertEquals(
            null,
            roundTrip("+ Pain\n+ Lait", listOf(SpanRepresentation(0, 6, bold = true))),
        )
        // Written escaped, as "- " is
        assertEquals(
            "Courses\n\\+ Pain \\& beurre",
            createMarkdownFromBodyAndSpans("Courses\n+ Pain & beurre", listOf()),
        )
        // Not at the start of a line, or not followed by a space: as it is
        assertEquals("a + b\n+33 6", createMarkdownFromBodyAndSpans("a + b\n+33 6", listOf()))
    }

    /** Witness of BUG-7-06: the same with "- ", escaped. */
    @Test
    fun `a line starting with a dash is exported and read back as it was`() {
        assertEquals(null, roundTrip("Courses\n- Pain & beurre", listOf()))
        assertEquals(
            null,
            roundTrip("- Pain frais", listOf(SpanRepresentation(2, 6, bold = true))),
        )
    }
}

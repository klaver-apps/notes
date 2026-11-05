package com.klaver.notes.data.imports.markdown

import com.klaver.notes.data.model.SpanRepresentation
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * A text note exported as Markdown ([createMarkdownFromBodyAndSpans], "Export" › Markdown), then
 * read back as a Markdown file is ([parseBodyAndSpansFromMarkdown]: import of a .md file, of a
 * Quillpad note). The text comes back the same, each character with its styles (bold, italic,
 * strikethrough, monospace, link and its address), Markdown characters of the text included.
 */
class MarkdownRoundTripFuzzTest {

    /** Each character of [body] with its styles. */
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

    private fun roundTrip(
        body: String,
        spans: List<SpanRepresentation>,
        ignoreLineBreakStyles: Boolean = false,
    ): String? {
        val markdown = createMarkdownFromBodyAndSpans(body, spans)
        val (back, backSpans) = parseBodyAndSpansFromMarkdown(markdown)
        fun List<String>.compared() =
            if (ignoreLineBreakStyles) map { if (it.startsWith("\n")) "\n" else it } else this
        return if (
            back == body && styled(back, backSpans).compared() == styled(body, spans).compared()
        )
            null
        else
            "markdown ${markdown.escape()}\n  read     ${back.escape()} " +
                styled(back, backSpans).filter { it.length > 1 } +
                "\n  expected ${body.escape()} " +
                styled(body, spans).filter { it.length > 1 }
    }

    private val words =
        listOf(
            "chat",
            "é",
            "😀",
            "a*b",
            "x_y",
            "1.",
            "#tag",
            "-",
            "[a]",
            "(b)",
            "~~",
            "`c`",
            "<d>",
            "&amp;",
            "\\",
            "!",
            "中文",
        )

    /**
     * Fuzz: lines of words, styles on whole words, apart from each other (several styles on the
     * same words, a link with styles in it, monospace alone). Read back as written.
     */
    @Test
    fun `random styled texts exported to Markdown are read back as they were`() {
        val failures = mutableListOf<String>()
        for (seed in 0 until 1_500) {
            val random = Random(seed)
            val lines =
                (0 until random.nextInt(1, 4)).map {
                    (0 until random.nextInt(1, 7)).map { words.random(random) }
                }
            val body = lines.joinToString("\n") { it.joinToString(" ") }
            // Word ranges, in order: a style on words i..j, the next one after a word left unstyled
            val ranges = mutableListOf<Pair<Int, Int>>()
            var offset = 0
            lines.forEachIndexed { lineIndex, line ->
                var index = 0
                while (index < line.size) {
                    val start = offset + line.take(index).sumOf { it.length + 1 }
                    if (random.nextInt(3) == 0) {
                        val last = random.nextInt(index, minOf(line.size, index + 3))
                        val end = offset + line.take(last + 1).sumOf { it.length + 1 } - 1
                        ranges += start to end
                        index = last + 2
                    } else index++
                }
                offset += line.sumOf { it.length + 1 }
            }
            val spans = ranges.flatMap { (start, end) ->
                if (random.nextInt(5) == 0) listOf(SpanRepresentation(start, end, monospace = true))
                else {
                    val span =
                        SpanRepresentation(
                            start,
                            end,
                            bold = random.nextBoolean(),
                            italic = random.nextBoolean(),
                            strikethrough = random.nextInt(3) == 0,
                        )
                    val link =
                        if (random.nextInt(4) == 0)
                            SpanRepresentation(
                                start,
                                end,
                                link = true,
                                linkData = "https://a.fr/$seed",
                            )
                        else null
                    listOfNotNull(span.takeIf { it.isNotUseless() }, link)
                }
            }
            roundTrip(body, spans)?.let { failures += "seed $seed\n  $it" }
        }
        assertEquals(
            "${failures.size} failures:\n" + failures.take(5).joinToString("\n"),
            0,
            failures.size,
        )
    }

    // BUG-6-07

    @Test
    fun `paragraphs read from Markdown keep the empty line between them`() {
        assertEquals("Un\n\nDeux", parseBodyAndSpansFromMarkdown("Un\n\nDeux").first)
        // A note with paragraphs, exported then read back
        assertEquals(null, roundTrip("Courses\n\nPain\nLait", listOf()))
    }

    /**
     * The blocks of a Markdown file are separated as in the file: the empty lines between them,
     * however many, a title, a list or a block of code (lost before) kept as they are written.
     */
    @Test
    fun `blocks read from Markdown are separated as in the file`() {
        assertEquals("Un\n\n\nDeux", parseBodyAndSpansFromMarkdown("Un\n\n\nDeux").first)
        assertEquals("Un\n\nDeux", parseBodyAndSpansFromMarkdown("Un\r\n\r\nDeux").first)
        val list = "# Courses\n- Pain\n* Lait\n\nÀ midi"
        assertEquals(list, parseBodyAndSpansFromMarkdown(list).first)
        val code = "Code :\n\n```\nval x = 1\n\nval y = 2\n```\n\n    indenté\n\n<div>a</div>"
        assertEquals(code, parseBodyAndSpansFromMarkdown(code).first)
    }

    // BUG-6-08

    /**
     * "Bonjour le" in bold and "le monde" in italic: three runs, "Bonjour " bold, "le" bold italic
     * and " monde" italic. A run that starts or ends with a space is not read by Markdown ("_
     * monde_"): its markers are left in the text, and the style is lost.
     */
    @Test
    fun `overlapping styles are exported to Markdown as they are shown`() {
        val spans =
            listOf(
                SpanRepresentation(0, 10, bold = true),
                SpanRepresentation(8, 16, italic = true),
            )

        assertEquals(null, roundTrip("Bonjour le monde", spans))
    }

    /** Control: a word in italic in a bold sentence (runs nested, not overlapping). */
    @Test
    fun `a word in italic in a bold sentence is exported to Markdown as it is shown`() {
        val spans =
            listOf(
                SpanRepresentation(0, 16, bold = true),
                SpanRepresentation(8, 10, italic = true),
            )

        assertEquals(null, roundTrip("Bonjour le monde", spans))
    }

    @Test
    fun `a bold text ending with a space is exported to Markdown as it is shown`() {
        val markdown =
            createMarkdownFromBodyAndSpans(
                "Bonjour le monde",
                listOf(SpanRepresentation(0, 8, bold = true)),
            )

        assertEquals("Bonjour le monde", parseBodyAndSpansFromMarkdown(markdown).first)
    }

    /**
     * Fuzz: styles from and to any character (inside words, on spaces, punctuation, emoji), that
     * overlap, nest or follow each other, over lines and paragraphs, lines that start or end with
     * spaces. Read back as written, each character with its styles; a line break has no style of
     * its own (Markdown has none for it, nor for a style that starts or ends at it).
     */
    @Test
    fun `random styles from and to any character are read back as they were`() {
        val failures = mutableListOf<String>()
        val pieces =
            listOf(
                "chat",
                "Bonjour",
                "x",
                "é",
                "😀",
                "中文",
                " ",
                " ",
                "  ",
                "\u00A0",
                "\t",
                "*",
                "_",
                "~",
                "`",
                "[",
                "]",
                "(",
                ")",
                "<",
                ">",
                "&",
                "!",
                "#",
                "\\",
                "-",
                ".",
                "1",
                "\n",
                "\n",
                "\n\n",
            )
        for (seed in 0 until 2_000) {
            val random = Random(seed)
            // Empty lines at the start or at the end of a Markdown file are not part of it
            val body = buildString {
                repeat(random.nextInt(1, 14)) { append(pieces.random(random)) }
            }
                .trim('\n')
                .ifEmpty { "chat" }
            // Boundaries of code points only
            val boundaries =
                (0..body.length).filter {
                    it == 0 || it == body.length || !body[it].isLowSurrogate()
                }
            // One link at most on a character, as in the editor
            val linked = BooleanArray(body.length)
            val spans =
                (0 until random.nextInt(1, 5)).mapNotNull {
                    val a = boundaries.random(random)
                    val b = boundaries.random(random)
                    if (a == b) return@mapNotNull null
                    val (start, end) = minOf(a, b) to maxOf(a, b)
                    when (random.nextInt(6)) {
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
            roundTrip(body, spans, ignoreLineBreakStyles = true)?.let {
                failures += "seed $seed $spans\n  $it"
            }
        }
        assertEquals(
            "${failures.size} failures:\n" + failures.take(5).joinToString("\n"),
            0,
            failures.size,
        )
    }

    private fun String.escape() =
        "\"" + replace("\n", "\\n").replace("\t", "\\t").replace("\u00A0", "\\u00A0") + "\""
}

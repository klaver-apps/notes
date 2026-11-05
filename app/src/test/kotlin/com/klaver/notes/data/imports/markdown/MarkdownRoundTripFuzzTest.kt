package com.klaver.notes.data.imports.markdown

import com.klaver.notes.data.model.SpanRepresentation
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Ignore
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

    private fun roundTrip(body: String, spans: List<SpanRepresentation>): String? {
        val markdown = createMarkdownFromBodyAndSpans(body, spans)
        val (back, backSpans) = parseBodyAndSpansFromMarkdown(markdown)
        return if (back == body && styled(back, backSpans) == styled(body, spans)) null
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
    @Ignore(
        "BUG-6-08: l'export Markdown de deux styles qui se chevauchent laisse des marqueurs dans le texte"
    )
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

    @Ignore(
        "BUG-6-08: l'export Markdown d'un passage gras fini par une espace laisse des ** dans le texte"
    )
    @Test
    fun `a bold text ending with a space is exported to Markdown as it is shown`() {
        val markdown =
            createMarkdownFromBodyAndSpans(
                "Bonjour le monde",
                listOf(SpanRepresentation(0, 8, bold = true)),
            )

        assertEquals("Bonjour le monde", parseBodyAndSpansFromMarkdown(markdown).first)
    }

    private fun String.escape() = "\"" + replace("\n", "\\n") + "\""
}

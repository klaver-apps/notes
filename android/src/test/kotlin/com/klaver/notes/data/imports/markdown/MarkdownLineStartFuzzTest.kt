package com.klaver.notes.data.imports.markdown

import com.klaver.notes.data.model.SpanRepresentation
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Fuzzing of the Markdown of iteration 7 (BUG-7-05: HTML in a paragraph kept when read; BUG-7-06:
 * "\+" written for a "+" that starts a line): notes whose lines start with random sequences of the
 * characters that open a block of Markdown (`+`, `-`, `*`, `#`, `>`, `1.`, `1)`, `` ` ``, `~`, `|`,
 * `\`, `=`, `_`, `<`, `!`, `[`, spaces, tabs), nested ("> + ", "- + ", "1. > "), with or without
 * styles, exported ([createMarkdownFromBodyAndSpans]) then read back
 * ([parseBodyAndSpansFromMarkdown]): the same text with the same styles. Read back then exported
 * again, the Markdown is the same.
 */
class MarkdownLineStartFuzzTest {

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

    /** The styles of the line breaks are not kept by Markdown (nothing to see there). */
    private fun List<String>.withoutLineBreakStyles() = map {
        if (it.startsWith("\n")) "\n" else it
    }

    private fun String.escape() =
        "\"" + replace("\n", "\\n").replace("\t", "\\t").replace("\u00A0", "\\u00A0") + "\""

    private fun roundTrip(body: String, spans: List<SpanRepresentation>): String? {
        val markdown = createMarkdownFromBodyAndSpans(body, spans)
        val (back, backSpans) = parseBodyAndSpansFromMarkdown(markdown)
        val again = createMarkdownFromBodyAndSpans(back, backSpans)
        return if (
            back == body &&
                styled(back, backSpans).withoutLineBreakStyles() ==
                    styled(body, spans).withoutLineBreakStyles() &&
                again == markdown
        )
            null
        else
            "markdown ${markdown.escape()}\n  read     ${back.escape()} " +
                styled(back, backSpans).filter { it.length > 1 } +
                "\n  expected ${body.escape()} " +
                styled(body, spans).filter { it.length > 1 } +
                (if (again != markdown) "\n  again    ${again.escape()}" else "")
    }

    private val markers =
        listOf(
            "+",
            "-",
            "*",
            "#",
            ">",
            "1.",
            "1)",
            "12.",
            "`",
            "```",
            "~",
            "~~~",
            "|",
            "\\",
            "=",
            "_",
            "<",
            "!",
            "[",
            "]",
            ":",
            "&",
        )

    private val gaps = listOf(" ", " ", " ", "\t", "", "  ", "   ", "    ")

    private val words =
        listOf("chat", "Pain", "x", "é", "😀", "a + b", "<b>", "&amp;", "*a*", "`c`", "")

    private fun Random.lineStart(): String = buildString {
        // Up to three spaces before (still a block), sometimes
        if (nextInt(5) == 0) append(" ".repeat(nextInt(1, 4)))
        repeat(nextInt(1, 4)) {
            append(markers.random(this@lineStart))
            append(gaps.random(this@lineStart))
        }
    }

    private fun Random.note(): String =
        (0 until nextInt(1, 6))
            .joinToString("\n") {
                when (nextInt(6)) {
                    0 -> ""
                    1 -> words.random(this)
                    else ->
                        lineStart() +
                            (0 until nextInt(0, 3)).joinToString(" ") { words.random(this) }
                }
            }
            // Empty lines at the start and at the end are not kept by Markdown (known)
            .trim('\n')
            .ifBlank { "chat" }

    private fun Random.spans(body: String): List<SpanRepresentation> {
        val boundaries =
            (0..body.length).filter { it == 0 || it == body.length || !body[it].isLowSurrogate() }
        val linked = BooleanArray(body.length)
        return (0 until nextInt(0, 4)).mapNotNull {
            val a = boundaries.random(this)
            val b = boundaries.random(this)
            if (a == b) return@mapNotNull null
            val (start, end) = minOf(a, b) to maxOf(a, b)
            when (nextInt(5)) {
                0 -> SpanRepresentation(start, end, monospace = true)
                1 ->
                    if ((start until end).any { index -> linked[index] }) null
                    else {
                        (start until end).forEach { index -> linked[index] = true }
                        SpanRepresentation(start, end, link = true, linkData = "https://a.fr/$it")
                    }
                2 -> SpanRepresentation(start, end, strikethrough = true)
                3 -> SpanRepresentation(start, end, italic = true)
                else -> SpanRepresentation(start, end, bold = true)
            }
        }
    }

    @Test
    fun `lines starting with block markers are exported and read back as they were`() {
        val failures = mutableListOf<String>()
        for (seed in 0 until 4_000) {
            val random = Random(seed)
            val body = random.note()
            val spans = if (seed % 2 == 0) listOf() else random.spans(body)
            val failure = roundTrip(body, spans) ?: continue
            failures += "seed $seed ${body.escape()} $spans\n  $failure"
        }
        assertEquals(
            "${failures.size} failures:\n" + failures.take(6).joinToString("\n"),
            0,
            failures.size,
        )
    }
}

package com.klaver.notes.desktop.editor

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextDecoration
import com.klaver.notes.shared.model.NoteSpan
import com.klaver.notes.shared.model.NoteType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The formatting of the text of the editor: each kind of `SpanRepresentation` of Android, how it
 * follows the text typed, pasted and deleted (as the spans `SPAN_EXCLUSIVE_EXCLUSIVE` of Android),
 * and what changed in a field.
 */
class RichTextTest {
    private val text = "Hello world"
    private val bold = StyleRun(6, 11, TextFormat.BOLD)

    @Test
    fun everyKindOfSpanBecomesRunsAndComesBack() {
        val spans =
            listOf(
                NoteSpan(0, 5, bold = true),
                NoteSpan(0, 5, italic = true, monospace = true),
                NoteSpan(6, 11, link = true, linkData = "https://example.org"),
                NoteSpan(6, 11, strikethrough = true),
                NoteSpan(2, 8, monospace = true),
            )
        val runs = spans.toStyleRuns()
        assertEquals(
            listOf(
                StyleRun(0, 5, TextFormat.BOLD),
                StyleRun(0, 5, TextFormat.ITALIC),
                StyleRun(0, 5, TextFormat.MONOSPACE),
                StyleRun(6, 11, TextFormat.LINK, "https://example.org"),
                StyleRun(6, 11, TextFormat.STRIKETHROUGH),
                StyleRun(2, 8, TextFormat.MONOSPACE),
            ),
            runs,
        )
        // The runs of a same range are one span, as Android saves them
        assertEquals(
            listOf(
                NoteSpan(0, 5, bold = true, italic = true, monospace = true),
                NoteSpan(
                    6,
                    11,
                    link = true,
                    linkData = "https://example.org",
                    strikethrough = true,
                ),
                NoteSpan(2, 8, monospace = true),
            ),
            runs.toNoteSpans(),
        )
        // Saved again, the same spans
        assertEquals(runs.toNoteSpans(), runs.toNoteSpans().toStyleRuns().toNoteSpans())
        // A span without style and an empty run are not kept
        assertEquals(emptyList<Any>(), listOf(NoteSpan(0, 3)).toStyleRuns())
        assertEquals(emptyList<Any>(), listOf(StyleRun(3, 3, TextFormat.BOLD)).toNoteSpans())
    }

    @Test
    fun typedTextIsInsideARunOnlyInsideIt() {
        val runs = listOf(bold)
        // Before the run: moved
        assertEquals(listOf(StyleRun(8, 13, TextFormat.BOLD)), runs.afterEdit(TextEdit(0, 0, "A ")))
        // At its start or at its end: not in it
        assertEquals(listOf(StyleRun(7, 12, TextFormat.BOLD)), runs.afterEdit(TextEdit(6, 6, "x")))
        assertEquals(runs, runs.afterEdit(TextEdit(11, 11, " !")))
        // Inside: in it
        assertEquals(listOf(StyleRun(6, 13, TextFormat.BOLD)), runs.afterEdit(TextEdit(8, 8, "--")))
    }

    @Test
    fun deletedTextLeavesTheRuns() {
        val runs = listOf(bold)
        assertEquals(emptyList<Any>(), runs.afterEdit(TextEdit(5, 11, "")))
        assertEquals(listOf(StyleRun(6, 8, TextFormat.BOLD)), runs.afterEdit(TextEdit(8, 11, "")))
        assertEquals(listOf(StyleRun(3, 8, TextFormat.BOLD)), runs.afterEdit(TextEdit(3, 6, "")))
        assertEquals(listOf(StyleRun(6, 9, TextFormat.BOLD)), runs.afterEdit(TextEdit(7, 9, "")))
    }

    @Test
    fun textTypedOverASelectionIsInTheRunItReplacesTheEdgeOf() {
        val runs = listOf(bold)
        // The whole run typed over: the new text keeps the style (as Android)
        assertEquals(listOf(StyleRun(6, 7, TextFormat.BOLD)), runs.afterEdit(TextEdit(6, 11, "X")))
        // Its end: the new text too
        assertEquals(
            listOf(StyleRun(6, 10, TextFormat.BOLD)),
            runs.afterEdit(TextEdit(8, 11, "XY")),
        )
        // Its start: the new text too
        assertEquals(listOf(StyleRun(6, 10, TextFormat.BOLD)), runs.afterEdit(TextEdit(6, 8, "X")))
        // From before it to inside: the new text is not in it
        assertEquals(listOf(StyleRun(6, 9, TextFormat.BOLD)), runs.afterEdit(TextEdit(4, 8, "XY")))
        // From inside to after: the run ends before the new text
        assertEquals(listOf(StyleRun(6, 8, TextFormat.BOLD)), runs.afterEdit(TextEdit(8, 11, "")))
        // From inside to beyond its end: the run ends before the new text
        assertEquals(listOf(StyleRun(6, 8, TextFormat.BOLD)), runs.afterEdit(TextEdit(8, 14, "Z")))
    }

    @Test
    fun eachStyleIsSwitchedOnAndOff() {
        TOGGLED_FORMATS.forEach { format ->
            val on = emptyList<StyleRun>().withFormat(0, 5, format)
            assertEquals(listOf(StyleRun(0, 5, format)), on)
            assertTrue(on.hasFormat(2, 3, format))
            assertFalse(on.hasFormat(5, 8, format))
            assertEquals(emptyList<Any>(), on.withoutFormat(0, 5, format))
            // Another style stays
            val other = TOGGLED_FORMATS.first { it != format }
            assertEquals(on, on.withoutFormat(0, 5, other))
        }
        // A link has its address
        val link = emptyList<StyleRun>().withFormat(6, 11, TextFormat.LINK, "https://example.org")
        assertEquals(listOf(StyleRun(6, 11, TextFormat.LINK, "https://example.org")), link)
        assertEquals(link.single(), link.linkAt(8))
        assertEquals(link.single(), link.linkAt(11))
        assertNull(link.linkAt(3))
        assertEquals(link.single(), link.linkAt(2, 7))
    }

    @Test
    fun runsOfTheSameStyleArePutTogether() {
        val runs = listOf(StyleRun(0, 3, TextFormat.BOLD), StyleRun(6, 9, TextFormat.BOLD))
        assertEquals(
            listOf(StyleRun(0, 9, TextFormat.BOLD)),
            runs.withFormat(3, 6, TextFormat.BOLD),
        )
        // Two links to different addresses stay apart
        val links = listOf(StyleRun(0, 3, TextFormat.LINK, "a"))
        assertEquals(2, links.withFormat(3, 6, TextFormat.LINK, "b").size)
    }

    @Test
    fun clearingTheMiddleOfARunCutsIt() {
        val runs = listOf(StyleRun(0, 11, TextFormat.BOLD), StyleRun(0, 11, TextFormat.ITALIC))
        assertEquals(
            listOf(
                StyleRun(0, 3, TextFormat.BOLD),
                StyleRun(6, 11, TextFormat.BOLD),
                StyleRun(0, 3, TextFormat.ITALIC),
                StyleRun(6, 11, TextFormat.ITALIC),
            ),
            runs.withoutFormat(3, 6),
        )
        assertEquals(
            listOf(StyleRun(0, 3, TextFormat.BOLD), StyleRun(6, 11, TextFormat.BOLD), runs[1]),
            runs.withoutFormat(3, 6, TextFormat.BOLD),
        )
    }

    @Test
    fun theChangeOfAFieldIsFound() {
        // Typed at the cursor, even where the text repeats ("aa" → "aaa" at 1)
        assertEquals(TextEdit(1, 1, "a"), detectEdit("aa", 1, 1, "aaa", 2))
        // Pasted over a selection
        assertEquals(TextEdit(6, 11, "there"), detectEdit(text, 6, 11, "Hello there", 11))
        // Cut
        assertEquals(TextEdit(5, 11, ""), detectEdit(text, 5, 11, "Hello", 5))
        // Backspace and delete, placed at the cursor
        assertEquals(TextEdit(1, 2, ""), detectEdit("aaa", 2, 2, "aa", 1))
        assertEquals(TextEdit(1, 2, ""), detectEdit("aaa", 1, 1, "aa", 1))
        // A word deleted (Ctrl+Backspace)
        assertEquals(TextEdit(6, 11, ""), detectEdit(text, 11, 11, "Hello ", 6))
        // A character composed (dead key): the composing text replaced
        assertEquals(TextEdit(5, 6, "é"), detectEdit("Hello´", 6, 6, "Helloé", 6))
        assertNull(detectEdit(text, 0, 0, text, 3))
    }

    @Test
    fun webAddressesOfAPastedTextAreFound() {
        val pasted = "Voir https://example.org/budget, puis www.exemple.fr (et mailto:a@b.fr)."
        assertEquals(
            listOf("https://example.org/budget", "www.exemple.fr", "mailto:a@b.fr"),
            pasted.findWebUrls().map { pasted.substring(it) },
        )
        assertEquals(
            listOf("https://fr.wikipedia.org/wiki/Paris_(France)"),
            "(https://fr.wikipedia.org/wiki/Paris_(France))"
                .let { s -> s.findWebUrls().map { s.substring(it) } },
        )
        assertTrue("https://example.org".isWebAddress())
        assertFalse("voir https://example.org".isWebAddress())
        assertEquals("https://www.exemple.fr", browsableUrl("www.exemple.fr"))
    }

    @Test
    fun linksToANoteNameItsIdentity() {
        val id = "5a3b1e00000000000000000000000001"
        val url = noteUrl(id, NoteType.LIST)
        assertEquals("note://$id/LIST", url)
        assertTrue(url.isNoteUrl())
        assertEquals(id, url.noteLinkTarget())
        assertFalse("https://example.org".isNoteUrl())
    }

    @Test
    fun theWordAtTheCursor() {
        assertEquals(6 until 11, text.wordAt(8))
        assertEquals(6 until 11, text.wordAt(11))
        assertEquals(0 until 5, text.wordAt(5))
        assertNull("  ".wordAt(1))
    }

    @Test
    fun occurrencesOfASearchWithoutRegardToCase() {
        assertEquals(listOf(0 until 2, 7 until 9), "Le lac le".occurrencesOf("le"))
        assertEquals(listOf(0 until 2, 7 until 9), "Le lac le".occurrencesOf("LE"))
        assertEquals(emptyList<Any>(), text.occurrencesOf(""))
    }

    @Test
    fun theTextShowsEveryStyleOfItsRuns() {
        val runs =
            listOf(
                StyleRun(0, 5, TextFormat.BOLD),
                StyleRun(3, 8, TextFormat.STRIKETHROUGH),
                StyleRun(6, 11, TextFormat.LINK, "https://example.org"),
            )
        val shown = richText(text, runs, Color.Blue)
        // Struck through and underlined where the link and the strikethrough overlap
        val decorations =
            shown.spanStyles
                .filter { it.start <= 6 && it.end >= 7 }
                .mapNotNull { it.item.textDecoration }
        assertTrue(
            decorations.any {
                it.contains(TextDecoration.LineThrough) && it.contains(TextDecoration.Underline)
            }
        )
        assertEquals(text, shown.text)
    }
}

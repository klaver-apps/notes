package com.klaver.notes.shared.merge

import com.klaver.notes.shared.model.NoteSpan
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SpanMergeTest {

    private fun merge(
        base: String,
        baseSpans: List<NoteSpan>,
        first: String,
        firstSpans: List<NoteSpan>,
        second: String,
        secondSpans: List<NoteSpan>,
    ): Pair<String, List<NoteSpan>> {
        val text = mergeText(base, first, second, OnConflict.KEEP_BOTH)
        val spans =
            mergeSpans(
                text,
                baseSpans,
                base.length,
                firstSpans,
                first.length,
                secondSpans,
                second.length,
            )
        return text.text to spans
    }

    @Test
    fun stylesAddedOnEachSide() {
        val text = "one two three"
        val (_, spans) =
            merge(
                text,
                emptyList(),
                text,
                listOf(NoteSpan(0, 3, bold = true)),
                text,
                listOf(NoteSpan(4, 7, italic = true)),
            )
        assertEquals(listOf(NoteSpan(0, 3, bold = true), NoteSpan(4, 7, italic = true)), spans)
    }

    @Test
    fun stylesOfTheSameRangeAreOneSpan() {
        val text = "one two three"
        val (_, spans) =
            merge(
                text,
                emptyList(),
                text,
                listOf(NoteSpan(4, 7, bold = true)),
                text,
                listOf(NoteSpan(4, 7, strikethrough = true)),
            )
        assertEquals(listOf(NoteSpan(4, 7, bold = true, strikethrough = true)), spans)
    }

    @Test
    fun styleRemovedOnOneSideExtendedOnTheOther() {
        val text = "one two three"
        val bold = listOf(NoteSpan(0, 3, bold = true), NoteSpan(8, 13, monospace = true))
        val (_, spans) =
            merge(
                text,
                bold,
                text,
                listOf(NoteSpan(8, 13, monospace = true)),
                text,
                listOf(NoteSpan(0, 3, bold = true), NoteSpan(4, 13, monospace = true)),
            )
        assertEquals(listOf(NoteSpan(4, 13, monospace = true)), spans)
    }

    @Test
    fun spanGrowsWithTheWordsTypedInIt() {
        val (text, spans) =
            merge(
                "a bold word here",
                listOf(NoteSpan(2, 11, bold = true)),
                "a bold new word here",
                listOf(NoteSpan(2, 15, bold = true)),
                "so, a bold word here",
                listOf(NoteSpan(6, 15, bold = true)),
            )
        assertEquals("so, a bold new word here", text)
        assertEquals(listOf(NoteSpan(6, 19, bold = true)), spans)
    }

    @Test
    fun spanOfRemovedTextIsGone() {
        val (text, spans) =
            merge(
                "keep\nremove this\nkeep too",
                listOf(NoteSpan(5, 16, italic = true)),
                "keep\nkeep too",
                emptyList(),
                "keep\nremove this\nkeep too!",
                listOf(NoteSpan(5, 16, italic = true), NoteSpan(17, 21, bold = true)),
            )
        assertEquals("keep\nkeep too!", text)
        assertEquals(listOf(NoteSpan(5, 9, bold = true)), spans)
    }

    @Test
    fun linksChangedOnBothSidesTheFirstWins() {
        val text = "see the site"
        val link = listOf(NoteSpan(8, 12, link = true, linkData = "https://old.example"))
        val (_, spans) =
            merge(
                text,
                link,
                text,
                listOf(NoteSpan(8, 12, link = true, linkData = "https://first.example")),
                text,
                listOf(NoteSpan(8, 12, link = true, linkData = "https://second.example")),
            )
        assertEquals(
            listOf(NoteSpan(8, 12, link = true, linkData = "https://first.example")),
            spans,
        )
    }

    @Test
    fun spansOfBothVersionsOfAConflictStayOnTheirLines() {
        val (text, spans) =
            merge(
                "buy milk",
                emptyList(),
                "buy cream",
                listOf(NoteSpan(4, 9, bold = true)),
                "buy butter",
                listOf(NoteSpan(0, 3, italic = true)),
            )
        assertEquals("buy cream\nbuy butter", text)
        assertEquals(listOf(NoteSpan(4, 9, bold = true), NoteSpan(10, 13, italic = true)), spans)
    }

    @Test
    fun spansStayInTheTextWhateverTheChanges() {
        val random = Random(9)
        val words = listOf("alpha", "beta", "gamma", "delta", "epsilon")
        repeat(300) {
            val base =
                List(random.nextInt(1, 6)) { words.random(random) + " " + words.random(random) }
            fun edited(): String =
                base
                    .toMutableList()
                    .also { lines ->
                        repeat(random.nextInt(0, 3)) {
                            when (random.nextInt(3)) {
                                0 -> lines.add(random.nextInt(lines.size + 1), words.random(random))
                                1 -> if (lines.size > 1) lines.removeAt(random.nextInt(lines.size))
                                else -> {
                                    val index = random.nextInt(lines.size)
                                    lines[index] = words.random(random) + " " + lines[index]
                                }
                            }
                        }
                    }
                    .joinToString("\n")
            fun spans(text: String): List<NoteSpan> =
                List(random.nextInt(0, 3)) {
                    val start = random.nextInt(0, text.length)
                    NoteSpan(
                        start,
                        random.nextInt(start, text.length + 1),
                        bold = random.nextBoolean(),
                        italic = true,
                    )
                }
            val text = base.joinToString("\n")
            val first = edited()
            val second = edited()
            val baseSpans = spans(text)
            val (merged, mergedSpans) =
                merge(text, baseSpans, first, spans(first), second, spans(second))
            for (span in mergedSpans) {
                assertTrue(
                    span.start in 0 until span.end && span.end <= merged.length,
                    "$span in ${merged.length}",
                )
            }
            // Unchanged on both sides: the spans of the base, as one span per run of a style
            val (_, same) = merge(text, baseSpans, text, baseSpans, text, baseSpans)
            fun bold(spans: List<NoteSpan>) =
                BooleanArray(text.length) { index ->
                        spans.any { it.bold && index in it.start until it.end }
                    }
                    .toList()
            assertEquals(bold(baseSpans), bold(same))
        }
    }
}

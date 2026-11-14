package com.klaver.notes.shared.merge

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TextMergeTest {

    private fun merge(base: String?, first: String, second: String) =
        mergeText(base, first, second, OnConflict.KEEP_BOTH)

    /** Each run tells where characters of a version are in the result: they are the same. */
    private fun assertRuns(merge: TextMerge, base: String?, first: String, second: String) {
        fun check(runs: List<TextRun>, source: String) {
            for (run in runs) {
                val end = minOf(run.source + run.length, source.length)
                if (end <= run.source) continue
                assertEquals(
                    source.substring(run.source, end),
                    merge.text.substring(run.target, run.target + end - run.source),
                )
            }
        }
        if (base != null) check(merge.fromBase, base)
        check(merge.fromFirst, first)
        check(merge.fromSecond, second)
    }

    private fun assertMerge(
        expected: String,
        base: String?,
        first: String,
        second: String,
        conflicts: Int = 0,
    ) {
        val merged = merge(base, first, second)
        assertEquals(expected, merged.text)
        assertEquals(conflicts, merged.conflicts)
        assertRuns(merged, base, first, second)
    }

    @Test
    fun oneVersionChanged() {
        assertMerge("a\nB\nc", "a\nb\nc", "a\nB\nc", "a\nb\nc")
        assertMerge("a\nB\nc", "a\nb\nc", "a\nb\nc", "a\nB\nc")
        assertMerge("", "a", "", "a")
        assertMerge("a", "", "", "a")
    }

    @Test
    fun bothMadeTheSameChange() {
        assertMerge("a\nX\nc", "a\nb\nc", "a\nX\nc", "a\nX\nc")
    }

    @Test
    fun changesInDifferentLines() {
        assertMerge(
            "milk and eggs\nbread\nbutter (salted)\njam",
            "milk\nbread\nbutter",
            "milk and eggs\nbread\nbutter",
            "milk\nbread\nbutter (salted)\njam",
        )
    }

    @Test
    fun lineRemovedByOneAndLineAddedByTheOther() {
        assertMerge("a\nc\nd", "a\nb\nc", "a\nc", "a\nb\nc\nd")
    }

    @Test
    fun changesInTheSameLineOnDifferentWords() {
        assertMerge(
            "Buy oat milk and eggs",
            "Buy milk",
            "Buy milk and eggs",
            "Buy oat milk",
        )
        assertMerge(
            "Call Anna on Monday at noon",
            "Call Anne on Monday",
            "Call Anna on Monday",
            "Call Anne on Monday at noon",
        )
    }

    @Test
    fun bothRewroteTheSameWordsKeepsBothLines() {
        assertMerge(
            "intro\nBuy cream\nBuy butter\nend",
            "intro\nBuy milk\nend",
            "intro\nBuy cream\nend",
            "intro\nBuy butter\nend",
            conflicts = 1,
        )
    }

    @Test
    fun bothAddedLinesAtTheSamePlaceKeepsBoth() {
        assertMerge("a\nb\nc", "a", "a\nb", "a\nc", conflicts = 1)
        assertMerge("b\nc", "", "b", "c", conflicts = 1)
    }

    /**
     * Sous-étape 28: both versions hold lines that their base doesn't have (a version merged with
     * the other one on the other device, then merged here against an older base: versions that
     * cross on the channel), each with lines of its own around them. Put one after the other, the
     * lines they have in common were there twice.
     */
    @Test
    fun linesBothAddedAtTheSamePlaceWithOthersAroundThemAreThereOnce() {
        assertMerge(
            "t7\nt8\nt4\nt5\nt1\nc6\nc0\nd",
            "c0\nd",
            "t7\nt8\nt4\nt5\nt1\nc0\nd",
            "t4\nt5\nt1\nc6\nc0\nd",
            conflicts = 1,
        )
        // An empty line is not a line both have: the two paragraphs are not mixed
        assertMerge(
            "A\n\nB\nC\n\nD\nz",
            "z",
            "A\n\nB\nz",
            "C\n\nD\nz",
            conflicts = 1,
        )
    }

    /**
     * Sous-étape 28: a new line started on one device (still empty) where the other one added a
     * line. The empty line is not an erasure of anything: both are kept, and what is typed next on
     * it is not put at the end of the line of the other device.
     */
    @Test
    fun aLineBreakAddedWhereTheOtherVersionAddedALineKeepsBoth() {
        assertMerge("a\n\nb", "a", "a\n", "a\nb")
        assertMerge("a\n\nb", "a", "a\nb", "a\n")
    }

    @Test
    fun removedByOneAndRewrittenByTheOtherKeepsTheRewrittenLine() {
        assertMerge("a\nb changed\nc", "a\nb\nc", "a\nc", "a\nb changed\nc")
        assertMerge("a\nb changed\nc", "a\nb\nc", "a\nb changed\nc", "a\nc")
        // The whole text erased on one side
        assertMerge("new text", "old text", "", "new text")
        // Erased on one side but for a blank line
        assertMerge("new text", "old\ntext", "\n", "new text")
        assertEquals(
            "new text",
            mergeText("old\ntext", "new text", "\n", OnConflict.TAKE_FIRST).text,
        )
        assertEquals(
            "new text",
            mergeText("old\ntext", "\n", "new text", OnConflict.TAKE_FIRST).text,
        )
    }

    @Test
    fun resultOfAnEarlierMergeHoldsTheVersionItWasMergedFrom() {
        val merged = merge("Buy milk", "Buy cream", "Buy butter").text
        assertEquals("Buy cream\nBuy butter", merged)
        assertMerge(merged, "Buy milk", "Buy cream", merged)
        assertMerge(merged, "Buy milk", merged, "Buy butter")
        assertMerge(merged + "\nand jam", "Buy milk", "Buy butter", merged + "\nand jam")
    }

    @Test
    fun takeFirstKeepsTheFirstVersionOfAConflict() {
        val merged = mergeText("a\nb\nc", "a\nX\nc", "a\nY\nc\nd", OnConflict.TAKE_FIRST)
        assertEquals("a\nX\nc\nd", merged.text)
        assertEquals(1, merged.conflicts)
    }

    @Test
    fun withoutBaseTheLinesOfBothAreKept() {
        assertMerge("a\nb\nc\nd", null, "a\nb\nd", "a\nc\nd", conflicts = 1)
        assertMerge("a\nb", null, "a\nb", "a\nb")
        assertMerge("a\nb\nc", null, "a\nb", "a\nb\nc")
    }

    @Test
    fun blankLinesAndTrailingLineBreaks() {
        assertMerge("a\n\nb\n", "a\nb", "a\n\nb", "a\nb\n")
        assertMerge("a\n", "a", "a\n", "a")
        assertMerge("\n\na", "\na", "\n\na", "\na")
    }

    @Test
    fun charactersOutsideTheBasicPlaneStayWhole() {
        assertMerge("I 😀 tea a lot", "I 😁 tea", "I 😀 tea", "I 😁 tea a lot")
    }

    @Test
    fun resultIsTheSameInBothOrdersWithoutConflict() {
        val random = Random(1)
        val words = listOf("milk", "bread", "eggs", "jam", "tea", "rice")
        repeat(400) {
            val base =
                List(random.nextInt(1, 8)) { words.random(random) + " " + words.random(random) }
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
                                    lines[index] = lines[index] + " " + words.random(random)
                                }
                            }
                        }
                    }
                    .joinToString("\n")
            val text = base.joinToString("\n")
            val first = edited()
            val second = edited()
            val merged = merge(text, first, second)
            assertRuns(merged, text, first, second)
            val swapped = merge(text, second, first)
            if (merged.conflicts == 0) assertEquals(merged.text, swapped.text)
            assertEquals(merged.conflicts, swapped.conflicts)
            // A version alone against the base is taken as it is
            assertEquals(first, merge(text, first, text).text)
            assertEquals(first, merge(text, text, first).text)
            assertEquals(first, merge(text, first, first).text)
        }
    }

    @Test
    fun nothingTypedIsLost() {
        // Each version adds its own words: all of them are in the result
        val random = Random(3)
        repeat(300) { round ->
            val base = List(random.nextInt(0, 6)) { "line$it common" }
            fun edited(tag: String): Pair<String, List<String>> {
                val lines = base.toMutableList()
                val added = ArrayList<String>()
                repeat(random.nextInt(1, 4)) { index ->
                    val word = "$tag${round}x$index"
                    added.add(word)
                    when {
                        lines.isEmpty() || random.nextInt(3) == 0 ->
                            lines.add(random.nextInt(lines.size + 1), word)
                        random.nextBoolean() -> {
                            val at = random.nextInt(lines.size)
                            lines[at] = lines[at] + " " + word
                        }
                        else -> {
                            val at = random.nextInt(lines.size)
                            lines[at] = word + " " + lines[at].substringAfter(' ', "")
                        }
                    }
                }
                if (lines.size > 1 && random.nextInt(4) == 0)
                    lines.removeAt(random.nextInt(lines.size))
                return lines.joinToString("\n") to added
            }
            val (first, addedByFirst) = edited("a")
            val (second, addedBySecond) = edited("b")
            val merged = merge(base.joinToString("\n"), first, second).text
            for (word in
                addedByFirst.filter { it in first } + addedBySecond.filter { it in second }) {
                assertTrue(word in merged, "'$word' lost:\n$first\n--\n$second\n--\n$merged")
            }
        }
    }

    @Test
    fun longTextsAreMergedQuickly() {
        val base = (0 until 20000).joinToString("\n") { "line $it of the note" }
        val first = base.replace("line 100 of", "line 100 changed of") + "\nlast line of the first"
        val second =
            "first line of the second\n" + base.replace("line 15000 of", "line 15000 edited of")
        val merged = merge(base, first, second)
        assertEquals(0, merged.conflicts)
        assertTrue(merged.text.startsWith("first line of the second\nline 0 of"))
        assertTrue("line 100 changed of" in merged.text && "line 15000 edited of" in merged.text)
        assertTrue(merged.text.endsWith("\nlast line of the first"))
    }

    @Test
    fun longTextsRewrittenOnBothSidesAreMergedQuickly() {
        val base = (0 until 6000).joinToString("\n") { "line $it of the note" }
        val first = (0 until 6000).joinToString("\n") { "first $it rewrote this" }
        val second = (0 until 6000).joinToString("\n") { "second $it wrote that" }
        val merged = merge(base, first, second)
        assertEquals(first + "\n" + second, merged.text)
        // And one long line
        val words = (0 until 40000).joinToString(" ") { "word$it" }
        val one =
            merge(words, words.replace("word5 ", "five "), words.replace("word39000 ", "many "))
        assertEquals(0, one.conflicts)
        assertTrue("five word6" in one.text && "many word39001" in one.text)
    }
}

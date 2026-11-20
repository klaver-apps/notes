package com.klaver.notes.data.imports.txt

import com.klaver.notes.data.model.ListItem
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Fuzzing of the list syntax of a text ([findListSyntaxRegex], [extractListItems]): the conversion
 * of a text note into a list, the paste of several lines into an item of a list, the import of a
 * text file. Random texts, with and without markers, compared line by line with what the syntax
 * says: each line with text is one item, its marker ("- [ ]", "- [x]", "* [X]", "[ ]", "[✓]", "- ",
 * "* "), whole or not at all, is the only thing taken off it, only spaces and tabs make a subtask,
 * only a box marked x, X or ✓ is checked, and a box marked / or ~ is in progress. Unicode, CRLF, CR
 * alone and mixed tabs included.
 */
class ListMarkersFuzzTest {

    /** What a line is, by the syntax, without the regex: `null` for a line without text. */
    private fun expectedItem(line: String): Triple<String, Char, Boolean>? {
        val indent = line.takeWhile { it == ' ' || it == '\t' }
        val rest = line.drop(indent.length)
        fun endsMarker(index: Int) =
            index >= rest.length || rest[index] == ' ' || rest[index] == '\t'
        // 'x' checked, '/' in progress, ' ' neither
        var state = ' '
        var text = rest
        // A bullet before a box: "- [x] text", "*\t[ ] text"
        var boxStart = 0
        if (rest.isNotEmpty() && rest[0] in "-*") {
            var index = 1
            while (index < rest.length && (rest[index] == ' ' || rest[index] == '\t')) index++
            if (index > 1) boxStart = index
        }
        val box =
            listOf(boxStart, 0).distinct().firstOrNull { start ->
                rest.length >= start + 3 &&
                    rest[start] == '[' &&
                    rest[start + 1] in " xX✓/~" &&
                    rest[start + 2] == ']' &&
                    endsMarker(start + 3)
            }
        if (box != null) {
            state =
                when (rest[box + 1]) {
                    in "xX✓" -> 'x'
                    in "/~" -> '/'
                    else -> ' '
                }
            text = rest.drop(box + 3)
        } else if (rest.isNotEmpty() && rest[0] in "-*" && endsMarker(1)) {
            text = rest.drop(1)
        }
        if (text.isBlank()) return null
        return Triple(text.trimStart(), state, indent.isNotEmpty())
    }

    private val pieces =
        listOf(
            "- [ ] ",
            "- [x] ",
            "- [X] ",
            "* [x] ",
            "[ ] ",
            "[✓] ",
            "[/] ",
            "- [~] ",
            "/",
            "~",
            "[x]",
            "[x]y",
            "- ",
            "* ",
            "-",
            "*",
            "-\t",
            "[",
            "]",
            "x",
            "X",
            "✓",
            " ",
            "\t",
            "  ",
            " ",
            " ",
            "\u0085",
            "😀",
            "é",
            "שלום",
            "﻿",
            "Pain",
            "Xavier",
            "x2",
            "-5",
            "**",
            "[note]",
            "1.",
        )

    private fun randomLine(random: Random) = buildString {
        repeat(random.nextInt(0, 6)) { append(pieces.random(random)) }
    }

    private val newLines = listOf("\n", "\r\n", "\r")

    private fun randomText(random: Random) = buildString {
        val lines = random.nextInt(1, 9)
        repeat(lines) { index ->
            append(randomLine(random))
            if (index < lines - 1)
                append(newLines[random.nextInt(if (random.nextBoolean()) 1 else 3)])
        }
    }

    private fun ListItem.describe() =
        (if (isChild) "> " else "") +
            (if (checked) "[x] " else if (inProgress) "[/] " else "[ ] ") +
            body

    @Test
    fun `random texts give one item per line with text, only its marker taken off`() {
        val failures = mutableListOf<String>()
        var cases = 0
        for (seed in 0 until 3_000) {
            val random = Random(seed)
            val text = randomText(random)
            // As the conversion of a note and the paste into an item find it
            val regex = text.findListSyntaxRegex(checkContains = true, plainNewLineAllowed = true)
            if (regex == null) continue
            cases++
            val expected =
                text
                    .split("\r\n", "\n", "\r")
                    .mapNotNull { expectedItem(it) }
                    .map { (body, state, child) -> (if (child) "> " else "") + "[$state] " + body }
            val items = text.extractListItems(regex)
            val actual = items.map { it.describe() }
            if (actual != expected || items.map { it.order } != items.indices.toList()) {
                failures +=
                    "seed $seed ${text.escape()}\n  expected $expected\n  actual   $actual " +
                        "orders ${items.map { it.order }}"
            }
        }
        assertEquals(
            "$cases texts, ${failures.size} failures:\n" + failures.take(5).joinToString("\n"),
            0,
            failures.size,
        )
    }

    // BUG-6-04

    @Test
    fun `a marker before a line separator ending the line is part of the text`() {
        val text = "Pain\n*\u2028\n[x]\u0085"
        val regex = text.findListSyntaxRegex(checkContains = true, plainNewLineAllowed = true)!!

        assertEquals(
            listOf("[ ] Pain", "[ ] *\u2028", "[ ] [x]\u0085"),
            text.extractListItems(regex).map { it.describe() },
        )
    }

    /**
     * A list written with its syntax (Markdown or Notes), read back: the same items, checked and
     * subtasks included, whatever the indentation (spaces, tabs, mixed) and the line ends.
     */
    @Test
    fun `a list written with its syntax is read back as it was`() {
        val failures = mutableListOf<String>()
        val bodyPieces = pieces.filter { it.isNotBlank() && it != "\u0085" } + "a b"
        for (seed in 0 until 1_500) {
            val random = Random(seed)
            val items =
                (0 until random.nextInt(1, 8)).map { index ->
                    val body = buildString {
                        repeat(random.nextInt(1, 4)) { append(bodyPieces.random(random)) }
                    }
                        .trimStart()
                        .ifBlank { "Pain" }
                    Triple(body, random.nextBoolean(), index > 0 && random.nextInt(3) == 0)
                }
            val markdown = random.nextBoolean()
            val newLine = newLines[random.nextInt(3)]
            val text =
                items.joinToString(newLine) { (body, checked, child) ->
                    val indent = if (child) listOf("  ", "\t", " \t", "    ").random(random) else ""
                    val box =
                        if (markdown)
                            (if (checked) listOf("- [x]", "- [X]").random(random) else "- [ ]")
                        else (if (checked) "[✓]" else "[ ]")
                    "$indent$box $body"
                }
            val regex = text.findListSyntaxRegex()
            val read = regex?.let { text.extractListItems(it) }?.map { it.describe() }
            val expected = items.map { (body, checked, child) ->
                (if (child) "> " else "") + (if (checked) "[x] " else "[ ] ") + body
            }
            if (read != expected) {
                failures += "seed $seed ${text.escape()}\n  expected $expected\n  read     $read"
            }
        }
        assertEquals(
            "${failures.size} failures:\n" + failures.take(5).joinToString("\n"),
            0,
            failures.size,
        )
    }

    /**
     * A list converted into a text note (one line per item, see NoteModel.convertTo) and back: the
     * same texts, for items whose text does not start with a marker or a space (which the text then
     * has, and which the syntax reads).
     */
    @Test
    fun `items converted into a text and back keep their texts`() {
        val failures = mutableListOf<String>()
        for (seed in 0 until 1_500) {
            val random = Random(seed)
            val bodies =
                (0 until random.nextInt(2, 8)).map {
                    buildString { repeat(random.nextInt(1, 4)) { append(pieces.random(random)) } }
                        .let { body -> if (expectedItem(body)?.first == body) body else "Pain" }
                }
            val text = bodies.joinToString("\n")
            val regex = text.findListSyntaxRegex(checkContains = true, plainNewLineAllowed = true)
            val back = regex?.let { text.extractListItems(it) }?.map { it.body }
            if (back != bodies || text.extractListItems(regex!!).any { it.checked || it.isChild }) {
                failures += "seed $seed ${text.escape()}\n  back $back"
            }
        }
        assertEquals(
            "${failures.size} failures:\n" + failures.take(5).joinToString("\n"),
            0,
            failures.size,
        )
    }

    private fun String.escape() =
        "\"" +
            map {
                    when {
                        it == '\n' -> "\\n"
                        it == '\r' -> "\\r"
                        it == '\t' -> "\\t"
                        it.code < 0x20 || it.code in 0x7F..0xA0 || it.code in 0x2028..0x2029 ->
                            "\\u%04X".format(it.code)
                        else -> it.toString()
                    }
                }
                .joinToString("") +
            "\""
}

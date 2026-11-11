package com.klaver.notes.data.imports.txt

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Consistency of the detection of a list (BUG-6-09) between its three uses: the import of a file (a
 * list only when every line with text has a marker), the conversion of a text note and the paste of
 * several lines in an item (a list as soon as one line has a marker, or the text has several
 * lines). Random texts of lines with and without markers, indented or not, empty lines, CRLF, CR
 * alone, Unicode separators.
 */
class ListDetectionConsistencyFuzzTest {

    private val markers =
        listOf(
            "- ",
            "* ",
            "-\t",
            "[ ] ",
            "[x] ",
            "[X] ",
            "[✓] ",
            "- [ ] ",
            "- [x] ",
            "* [ ] ",
            "-",
            "*",
            "[ ]",
        )
    private val words =
        listOf(
            "Pain",
            "lait",
            "x",
            "X-Men",
            "[note]",
            "-5 °C",
            "**gras**",
            "---",
            "😀",
            "é",
            "a\u2028b",
            "\u00A0nbsp",
            "",
        )
    private val indents = listOf("", "", "", " ", "  ", "\t", " \t")
    private val breaks = listOf("\n", "\n", "\r\n", "\r", "\n\n")

    private fun Random.text(listLike: Boolean): String = buildString {
        repeat(nextInt(1, 7)) { index ->
            if (index > 0) append(breaks.random(this@text))
            append(indents.random(this@text))
            if (listLike || nextInt(3) == 0) append(markers.random(this@text))
            append(words.random(this@text))
        }
    }

    @Test
    fun `the import, the conversion and the paste read a list the same way`() {
        val failures = mutableListOf<String>()
        var lists = 0
        for (seed in 0 until 5_000) {
            val random = Random(seed)
            val text = random.text(listLike = random.nextBoolean())
            val forImport = text.findListSyntaxRegex()
            val forConversion =
                text.findListSyntaxRegex(checkContains = true, plainNewLineAllowed = true)
            if (forImport != null) {
                lists++
                // A file read as a list is a list for the conversion and the paste too, with the
                // same items
                if (forConversion == null) {
                    failures += "seed $seed: a list for the import only: ${text.visible()}"
                } else if (
                    text.extractListItems(forImport) != text.extractListItems(forConversion)
                ) {
                    failures += "seed $seed: items differ: ${text.visible()}"
                }
            }
            // Whatever the path, a line with text is an item, its text kept but for its marker
            val regex = forConversion ?: continue
            val items = text.extractListItems(regex)
            val lines =
                text.lines().filter { line ->
                    val body = regex.matchEntire(line)!!.groupValues[3]
                    body.isNotBlank()
                }
            if (items.size != lines.size) {
                failures +=
                    "seed $seed: ${lines.size} lines with text, ${items.size} items: ${text.visible()}"
            } else {
                items.zip(lines).forEach { (item, line) ->
                    if (!line.trimEnd().endsWith(item.body.trimEnd())) {
                        failures += "seed $seed: item ${item.body.visible()} of ${line.visible()}"
                    }
                }
            }
            if (failures.size > 5) break
        }
        assertEquals(failures.joinToString("\n"), 0, failures.size)
        assertEquals(true, lists > 1_000)
    }

    private fun String.visible() =
        "\"" + replace("\n", "\\n").replace("\r", "\\r").replace("\t", "\\t") + "\""
}

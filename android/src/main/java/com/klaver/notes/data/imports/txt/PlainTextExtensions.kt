package com.klaver.notes.data.imports.txt

import com.klaver.notes.data.model.ListItem

/**
 * The items of a text, one per line with text, the list syntax of each line taken off it (see
 * [LIST_LINE]). A line that does not start with a list marker is kept whole: a word starting with
 * an x, a "[" or a "-" is part of the text. Only spaces and tabs are an indentation (a subtask): an
 * empty line is not.
 */
fun CharSequence.extractListItems(regex: Regex): List<ListItem> {
    return lines()
        .mapNotNull { line -> regex.matchEntire(line) }
        .filter { matchResult -> matchResult.groupValues[3].isNotBlank() }
        .mapIndexed { idx, matchResult ->
            val isChild = matchResult.groupValues[1] != ""
            val isChecked = matchResult.groupValues[2] in CHECKED_MARKS
            val itemText = matchResult.groupValues[3]
            ListItem(itemText.trimStart(), isChecked, isChild, idx, mutableListOf()).apply {
                // In progress since an unknown time
                if (matchResult.groupValues[2] in IN_PROGRESS_MARKS) startedTimestamp = 0
            }
        }
}

/**
 * The regex to take the items of this text with [extractListItems], or `null` if the text is not a
 * list. Only a whole list marker (see [LIST_LINE]) makes a line a line of a list: a text that
 * starts with "-5 °C", "**bold**" or "---" is not a list.
 *
 * @param checkContains whether one line with a list marker anywhere in the text makes it a list,
 *   instead of every line with text (a file imported)
 * @param plainNewLineAllowed whether a text of several lines without list syntax is a list too (one
 *   item per line)
 */
fun CharSequence.findListSyntaxRegex(
    checkContains: Boolean = false,
    plainNewLineAllowed: Boolean = false,
): Regex? {
    val lines = lines()
    val isList =
        if (checkContains) {
            lines.any { it.startsWithListMarker() }
        } else {
            val linesWithText = lines.filter { it.isNotBlank() }
            linesWithText.isNotEmpty() && linesWithText.all { it.startsWithListMarker() }
        } || (plainNewLineAllowed && lines.size > 1)
    return if (isList) LIST_LINE else null
}

/** Whether this line starts with a whole list marker, after its indentation (see [LIST_LINE]). */
private fun String.startsWithListMarker() = LIST_MARKER.matchesAt(this, 0)

private val CHECKED_MARKS = setOf("x", "X", "✓")

/** "[/]" (as Obsidian writes an item in progress) and "[~]". */
private val IN_PROGRESS_MARKS = setOf("/", "~")

/**
 * A whole marker of a list: a box ("[ ]", "[x]", "[X]", "[✓]", "[/]", "[~]", alone or after "- " or
 * "* ") followed by a space or the end of the line, or a bullet ("- ", "* "). The end of the line
 * is the end of the text of the line (`\z`): `$` would also match before a line separator other
 * than a new line (U+2028, U+0085…) ending it, which is part of the text of the item.
 */
private const val MARKER = """(?:[-*][ \t]+)?\[([ xX✓/~])](?=[ \t]|\z)|[-*](?=[ \t]|\z)"""

/** The indentation (spaces and tabs only) of a line, then a whole marker (see [MARKER]). */
private val LIST_MARKER = Regex("""[ \t]*(?:$MARKER)""")

/**
 * One line of a list: its indentation (spaces and tabs only), then an optional marker, whole or not
 * at all (see [MARKER]). The group 2 is the mark of the box, the group 3 the text of the item.
 */
private val LIST_LINE =
    Regex(
        """([ \t]*)(?:$MARKER)?(.*)""",
        // A line separator other than a new line (U+2028…) is part of the text of the line
        RegexOption.DOT_MATCHES_ALL,
    )

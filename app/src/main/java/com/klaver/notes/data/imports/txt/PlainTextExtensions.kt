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
            ListItem(itemText.trimStart(), isChecked, isChild, idx, mutableListOf())
        }
}

/**
 * The regex to take the items of this text with [extractListItems], or `null` if the text is not a
 * list.
 *
 * @param checkContains whether a list syntax anywhere in the text makes it a list, instead of only
 *   at its start
 * @param plainNewLineAllowed whether a text of several lines without list syntax is a list too (one
 *   item per line)
 */
fun CharSequence.findListSyntaxRegex(
    checkContains: Boolean = false,
    plainNewLineAllowed: Boolean = false,
): Regex? {
    val checkCallback: (String) -> Boolean =
        if (checkContains) {
            { string -> startsWith(string) || contains(string, ignoreCase = true) }
        } else {
            { string -> startsWith(string) }
        }
    val isList =
        checkCallback("- [ ]") ||
            checkCallback("- [x]") ||
            checkCallback("[ ]") ||
            checkCallback("[✓]") ||
            checkCallback("-") ||
            checkCallback("*") ||
            (plainNewLineAllowed && contains("\n"))
    return if (isList) LIST_LINE else null
}

private val CHECKED_MARKS = setOf("x", "X", "✓")

/**
 * One line of a list: its indentation (spaces and tabs only), then an optional marker, whole or not
 * at all: a box ("[ ]", "[x]", "[X]", "[✓]", alone or after "- " or "* ") followed by a space or
 * the end of the line, or a bullet ("- ", "* "). The group 2 is the mark of the box, the group 3
 * the text of the item.
 */
private val LIST_LINE =
    Regex(
        """([ \t]*)(?:(?:[-*][ \t]+)?\[([ xX✓])](?=[ \t]|$)|[-*](?=[ \t]|$))?(.*)""",
        // A line separator other than a new line (U+2028…) is part of the text of the line
        RegexOption.DOT_MATCHES_ALL,
    )

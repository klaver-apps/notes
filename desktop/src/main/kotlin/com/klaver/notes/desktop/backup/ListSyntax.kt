package com.klaver.notes.desktop.backup

import com.klaver.notes.shared.model.NoteItem

/*
 * The syntax of a list in a text file, as the import of Notes Android reads it
 * (`PlainTextExtensions.kt`): same rules, same regular expressions.
 */

/**
 * The items of a text, one per line with text, the list syntax of each line taken off it (see
 * [LIST_LINE]). A line that does not start with a list marker is kept whole: a word starting with
 * an x, a "[" or a "-" is part of the text. Only spaces and tabs are an indentation (a subtask): an
 * empty line is not.
 */
internal fun CharSequence.extractListItems(regex: Regex): List<NoteItem> =
    lines()
        .mapNotNull { line -> regex.matchEntire(line) }
        .filter { match -> match.groupValues[3].isNotBlank() }
        .map { match ->
            NoteItem(
                body = match.groupValues[3].trimStart(),
                checked = match.groupValues[2] in CHECKED_MARKS,
                isChild = match.groupValues[1] != "",
                // In progress since an unknown time
                startedTimestamp = if (match.groupValues[2] in IN_PROGRESS_MARKS) 0 else null,
            )
        }

/**
 * The regex to take the items of this text with [extractListItems], or `null` if the text is not a
 * list: every line with text starts with a whole list marker (see [LIST_LINE]). A text that starts
 * with "-5 °C", "**bold**" or "---" is not a list.
 */
internal fun CharSequence.findListSyntaxRegex(): Regex? {
    val linesWithText = lines().filter { it.isNotBlank() }
    val isList = linesWithText.isNotEmpty() && linesWithText.all { LIST_MARKER.matchesAt(it, 0) }
    return if (isList) LIST_LINE else null
}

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

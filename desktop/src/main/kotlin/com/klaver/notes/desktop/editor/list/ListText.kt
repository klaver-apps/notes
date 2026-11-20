package com.klaver.notes.desktop.editor.list

import com.klaver.notes.shared.model.NoteItem
import com.klaver.notes.shared.model.storedLayout

/**
 * The items of a text, one per line with text, the list syntax of each line taken off it (see
 * [LIST_LINE]), as `extractListItems` of Notes Android. A line that does not start with a list
 * marker is kept whole; only spaces and tabs are an indentation (a subtask).
 */
fun CharSequence.extractListItems(regex: Regex): List<ListItem> =
    lines()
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

/**
 * The regex to take the items of this text with [extractListItems], or `null` if the text is not a
 * list (`findListSyntaxRegex` of Notes Android).
 *
 * @param checkContains whether one line with a list marker anywhere in the text makes it a list,
 *   instead of every line with text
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

private fun String.startsWithListMarker() = LIST_MARKER.matchesAt(this, 0)

private val CHECKED_MARKS = setOf("x", "X", "✓")

/** "[/]" (as Obsidian writes an item in progress) and "[~]". */
private val IN_PROGRESS_MARKS = setOf("/", "~")

/**
 * A whole marker of a list: a box ("[ ]", "[x]", "[X]", "[✓]", "[/]", "[~]", alone or after "- " or
 * "* ") followed by a space or the end of the line, or a bullet ("- ", "* ").
 */
private const val MARKER = """(?:[-*][ \t]+)?\[([ xX✓/~])](?=[ \t]|\z)|[-*](?=[ \t]|\z)"""

private val LIST_MARKER = Regex("""[ \t]*(?:$MARKER)""")

/**
 * One line of a list: its indentation (spaces and tabs only), then an optional marker, whole or not
 * at all. The group 2 is the mark of the box, the group 3 the text of the item.
 */
private val LIST_LINE = Regex("""([ \t]*)(?:$MARKER)?(.*)""", RegexOption.DOT_MATCHES_ALL)

/**
 * The items of a list made of [text] ("Convert to list" of a note, `NoteModel.convertTo` of
 * Android): its lines with a list syntax taken off them, or every line as it is.
 */
fun listItemsOfText(text: String): List<NoteItem> {
    val regex = text.findListSyntaxRegex(checkContains = true, plainNewLineAllowed = true)
    val items =
        if (regex != null) text.extractListItems(regex)
        else
            text.lines().mapIndexed { idx, line ->
                ListItem(line, false, false, idx, mutableListOf())
            }
    return items.init().toNoteItems()
}

/**
 * The lists of an editor opening a list of [noteItems], as Android opens a note received from
 * another device (`toBaseNote(sorting)`, then `init` and `splitByChecked` of the editor): the
 * unchecked items, and the checked section with auto-sort.
 */
fun openList(
    noteItems: List<NoteItem>,
    sorting: ListItemSort,
): Pair<MutableList<ListItem>, SortedItems?> {
    val stored =
        noteItems
            .storedLayout(
                checkedLast = sorting.isAutoSortChecked,
                byCheckedTime = sorting == ListItemSort.AUTO_SORT_BY_CHECKED_TIMESTAMP,
            )
            .map { (order, item) ->
                ListItem(
                    body = item.body,
                    checked = item.checked,
                    isChild = item.isChild,
                    order = order,
                    children = mutableListOf(),
                    checkedTimestamp = item.checkedTimestamp,
                    collapsed = item.collapsed,
                    startedTimestamp = item.startedTimestamp,
                )
            }
    val initialized = stored.init(true)
    if (!sorting.isAutoSortChecked) return Pair(initialized.toMutableList(), null)
    val (checked, unchecked) = initialized.splitByChecked()
    val section =
        SortedItems(byCheckedTime = sorting == ListItemSort.AUTO_SORT_BY_CHECKED_TIMESTAMP)
    section.setItems(checked)
    return Pair(unchecked.toMutableList(), section)
}

/**
 * These items (the unchecked ones then the checked section, as the editor of Android saves them) in
 * the order of the list ([com.klaver.notes.shared.model.Note.items]), as `toNote()` of Android: the
 * tasks by their order, each followed by its subtasks. Orders missing or shared by several items
 * are not used: the order is then the one given.
 */
fun List<ListItem>.toNoteItems(): List<NoteItem> {
    val groups = ArrayList<MutableList<ListItem>>()
    for (item in this) {
        if (item.isChild && groups.isNotEmpty()) groups.last().add(item)
        else groups.add(arrayListOf(item))
    }
    val orders = map { it.order }
    val ordered =
        if (orders.any { it == null } || orders.toSet().size != size) groups
        else groups.sortedBy { it.first().order }
    val flat =
        ordered.flatten().map {
            NoteItem(
                it.body,
                it.checked,
                it.isChild,
                it.checkedTimestamp,
                it.collapsed,
                it.startedTimestamp,
            )
        }
    val first = flat.firstOrNull() ?: return flat
    return if (first.isChild) listOf(first.copy(isChild = false)) + flat.drop(1) else flat
}

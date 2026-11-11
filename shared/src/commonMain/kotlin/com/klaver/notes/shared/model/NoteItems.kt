package com.klaver.notes.shared.model

/** A task of a list with its subtasks. */
data class NoteItemGroup(val parent: NoteItem, val children: List<NoteItem>) {
    val items: List<NoteItem>
        get() = listOf(parent) + children
}

/**
 * These items as a valid list: a subtask that no task precedes (the first item) becomes a task, as
 * the editors do when they open a list.
 */
fun List<NoteItem>.normalized(): List<NoteItem> {
    val first = firstOrNull() ?: return this
    return if (first.isChild) listOf(first.copy(isChild = false)) + drop(1) else this
}

/** The tasks of this list, each with its subtasks, in order. */
fun List<NoteItem>.groups(): List<NoteItemGroup> {
    val groups = mutableListOf<NoteItemGroup>()
    var parent: NoteItem? = null
    var children = mutableListOf<NoteItem>()
    for (item in normalized()) {
        if (item.isChild) {
            children.add(item)
        } else {
            parent?.let { groups.add(NoteItemGroup(it, children)) }
            parent = item
            children = mutableListOf()
        }
    }
    parent?.let { groups.add(NoteItemGroup(it, children)) }
    return groups
}

/** An item with its place in [Note.items] (the `order` of an item of the Android app). */
data class PlacedNoteItem(val order: Int, val item: NoteItem)

/**
 * The items in the order the Android app keeps them in its database, each with its place in the
 * list (its `order` there).
 *
 * @param checkedLast the setting "checked items at the bottom": the checked tasks, with their
 *   subtasks, come after all the others (a checked subtask stays in its task). Without it, the
 *   order is the one of the list.
 * @param byCheckedTime with [checkedLast], the checked tasks are sorted by the time they were
 *   checked, the last checked first, instead of by their place in the list
 */
fun List<NoteItem>.storedLayout(
    checkedLast: Boolean,
    byCheckedTime: Boolean = false,
): List<PlacedNoteItem> {
    var order = 0
    val groups = groups().map { group -> group.items.map { PlacedNoteItem(order++, it) } }
    if (!checkedLast) return groups.flatten()
    val (checked, unchecked) = groups.partition { it.first().item.checked }
    val sortedChecked =
        if (byCheckedTime) {
            checked.sortedWith(
                compareByDescending<List<PlacedNoteItem>> { it.first().item.checkedTimestamp ?: 0L }
                    .thenBy { it.first().order }
            )
        } else {
            checked
        }
    return (unchecked + sortedChecked).flatten()
}

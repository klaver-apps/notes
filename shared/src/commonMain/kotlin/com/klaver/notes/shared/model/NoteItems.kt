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

/**
 * Since when an item is shown in progress, `null` if it is not shown so. A checked item is not;
 * otherwise an item is in progress if it is started ([started], its own
 * [NoteItem.startedTimestamp]), and a task also while one of its subtasks is ([startedSubtasks],
 * the times of its subtasks in progress; nothing is saved on the task for them). The time is the
 * earliest known one, `0` if none is known (imported text).
 */
fun shownInProgressSince(checked: Boolean, started: Long?, startedSubtasks: List<Long>): Long? {
    if (checked) return null
    val starts = listOfNotNull(started) + startedSubtasks
    if (starts.isEmpty()) return null
    return starts.filter { it > 0 }.minOrNull() ?: 0
}

/**
 * For each item of this list, since when it is shown in progress, `null` if it is not: see
 * [shownInProgressSince]. A task is shown in progress while one of its subtasks is.
 */
fun List<NoteItem>.shownInProgressSince(): List<Long?> {
    val items = normalized()
    return items.mapIndexed { index, item ->
        val subtasks = ArrayList<Long>()
        if (!item.isChild) {
            var next = index + 1
            while (next < items.size && items[next].isChild) {
                val subtask = items[next++]
                if (subtask.inProgress) subtasks.add(subtask.startedTimestamp!!)
            }
        }
        shownInProgressSince(item.checked, item.startedTimestamp, subtasks)
    }
}

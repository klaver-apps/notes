package com.klaver.notes.desktop.editor.list

import com.klaver.notes.shared.model.shownInProgressSince as shownSince
import java.util.Collections
import java.util.IdentityHashMap

/**
 * Where the checked items of a list are shown, the setting "Auto-sort checked items" of Notes
 * Android (`ListItemSort`): in place, or the checked tasks in their own section at the bottom, in
 * the order of the list or the last checked first.
 */
enum class ListItemSort {
    NO_AUTO_SORT,
    AUTO_SORT_BY_CHECKED,
    AUTO_SORT_BY_CHECKED_TIMESTAMP;

    /** Whether the checked tasks have their own section (and checked subtasks go last). */
    val isAutoSortChecked: Boolean
        get() = this != NO_AUTO_SORT

    companion object {
        /** The default of Android (`NotesPreferences.listItemSorting`), until the settings (14). */
        val DEFAULT = AUTO_SORT_BY_CHECKED
    }
}

/**
 * An item of the list being edited, as `ListItem` of Notes Android: the editor of the lists of the
 * PC is a port of the one of Android (`ListManager`), which works on these mutable items. [order]
 * is the place of the item in the list (shared by the unchecked items and the checked section),
 * [children] the subtasks of a task (the same instances as in the lists), [id] its identity while
 * the editor is open (the items of a note have none).
 */
class ListItem(
    var body: String,
    var checked: Boolean,
    var isChild: Boolean,
    var order: Int?,
    var children: MutableList<ListItem>,
    var id: Int = -1,
    var checkedTimestamp: Long? = null,
    /** Whether the subtasks of this task are folded under it, kept with the note. */
    var collapsed: Boolean = false,
    /**
     * When it was started (milliseconds), `null` if it was not, `0` at an unknown time: see
     * [com.klaver.notes.shared.model.NoteItem.startedTimestamp]. Kept once checked.
     */
    var startedTimestamp: Long? = null,
) {
    /** Started and not checked. */
    val inProgress: Boolean
        get() = startedTimestamp != null && !checked

    /**
     * Since when it is shown in progress, `null` if it is not: a task not checked also while one of
     * its subtasks is in progress, see [com.klaver.notes.shared.model.shownInProgressSince].
     */
    val shownInProgressSince: Long?
        get() =
            shownSince(
                checked,
                startedTimestamp,
                if (isChild) emptyList()
                else children.filter { it.inProgress }.map { it.startedTimestamp!! },
            )

    /** A deep copy: its children copied too (see [cloneList] to keep them shared). */
    fun clone(): ListItem =
        ListItem(
            body,
            checked,
            isChild,
            order,
            children.map { it.clone() }.toMutableList(),
            id,
            checkedTimestamp,
            collapsed,
            startedTimestamp,
        )

    /** As Android: the same content, whatever the identity and the children. */
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is ListItem) return false
        return body == other.body &&
            order == other.order &&
            checked == other.checked &&
            isChild == other.isChild &&
            checkedTimestamp == other.checkedTimestamp &&
            collapsed == other.collapsed &&
            startedTimestamp == other.startedTimestamp
    }

    override fun hashCode(): Int = body.hashCode() * 31 + (order ?: 0)

    val itemCount: Int
        get() = children.size + 1

    fun isChildOf(other: ListItem): Boolean = !other.isChild && other.children.any { it.id == id }

    override fun toString(): String =
        "${if (isChild) " >" else ""}${if (checked) "x" else if (inProgress) "~" else ""} $body" +
            if (children.isNotEmpty()) "(${children.joinToString(",") { it.body }})" else ""
}

operator fun ListItem.plus(list: List<ListItem>): List<ListItem> = listOf(this) + list

fun ListItem.findChild(childId: Int): ListItem? = children.find { it.id == childId }

/**
 * Checks or unchecks this item, and its subtasks with [checkChildren], at [time] (as `check` of
 * Android).
 *
 * Checking keeps when the item was started ([ListItem.startedTimestamp]). Unchecked with its box
 * ([inProgress]), the item is in progress again, since then, or since [time] if it was not started.
 * Unchecked otherwise ("Uncheck all", a task unchecked because of one of its subtasks), it is not
 * started; the subtasks unchecked with it never are.
 */
fun ListItem.check(
    checked: Boolean,
    time: Long?,
    checkChildren: Boolean = true,
    inProgress: Boolean = false,
) {
    if (checked) {
        this.checked = true
        checkedTimestamp = time
    } else {
        uncheck(inProgress, time)
    }
    if (checkChildren) {
        children.forEach { child ->
            if (checked) {
                child.checked = true
                child.checkedTimestamp = checkedTimestamp
            } else {
                child.uncheck(inProgress = false, time)
            }
        }
    }
}

/**
 * Unchecks this item alone: in progress with [inProgress] (unchecked with its box, since when it
 * was started or else since [time]), else not started.
 */
fun ListItem.uncheck(inProgress: Boolean, time: Long?) {
    checked = false
    checkedTimestamp = null
    startedTimestamp = if (inProgress) startedTimestamp ?: time ?: 0L else null
}

/**
 * The gesture "in progress" (right click on the box): not started → in progress since [time], in
 * progress → not started, checked → not started (unchecked, its subtasks too, see [check]).
 */
fun ListItem.cycleInProgress(time: Long) {
    when {
        checked -> check(false, time, checkChildren = true, inProgress = false)
        startedTimestamp == null -> startedTimestamp = time
        else -> startedTimestamp = null
    }
}

/** A checked task with an unchecked subtask: it is not done. */
fun ListItem.shouldParentBeUnchecked(): Boolean =
    children.isNotEmpty() && !children.areAllChecked() && checked

fun List<ListItem>.areAllChecked(except: ListItem? = null): Boolean = none {
    !it.checked && (except == null || it.id != except.id)
}

/**
 * The checked tasks of a list with their subtasks, kept sorted as the `SortedList` of the checked
 * section of Android (`ListItemParentSortCallback`, `ListItemCheckedTimestampSortCallback`): the
 * tasks by their place in the list, or the last checked first ([byCheckedTime]), each followed by
 * its subtasks.
 */
class SortedItems(private val byCheckedTime: Boolean) {
    private val list = ArrayList<ListItem>()

    fun size(): Int = list.size

    operator fun get(index: Int): ListItem = list[index]

    val indices: IntRange
        get() = list.indices

    val lastIndex: Int
        get() = list.lastIndex

    fun toMutableList(): MutableList<ListItem> = list.toMutableList()

    fun add(item: ListItem) {
        list.add(item)
        sort()
    }

    fun addAll(items: Collection<ListItem>) {
        list.addAll(items)
        sort()
    }

    /** Removes [item] (this very item). */
    fun remove(item: ListItem): Boolean = list.removeAll { it === item }

    fun clear() = list.clear()

    /** Replaces the items by [items]. */
    fun setItems(items: List<ListItem>) {
        list.clear()
        list.addAll(items)
        sort()
    }

    fun findParent(childItem: ListItem): Pair<Int, ListItem>? {
        list.indices.forEach { index ->
            if (list[index].findChild(childItem.id) != null) return Pair(index, list[index])
        }
        return null
    }

    fun addWithChildren(item: ListItem) {
        item.sortGroupOrders()
        addAll(item + item.children)
    }

    fun removeWithChildren(item: ListItem) {
        (item.children + item).forEach { remove(it) }
    }

    fun removeFromParent(child: ListItem): ListItem? {
        if (!child.isChild) return null
        return findParent(child)?.second?.also { parent ->
            parent.children.removeAll { it.id == child.id }
        }
    }

    fun shiftItemOrdersHigher(threshold: Int, valueToAdd: Int) =
        list.shiftItemOrdersHigher(threshold, valueToAdd)

    fun findParentsByChecked(checked: Boolean): List<ListItem> =
        list.filter { !it.isChild && it.checked == checked }.distinct()

    fun deleteCheckedItems() {
        list
            .filter { it.checked }
            .sortedBy { !it.isChild }
            .forEach { item -> list.removeAll { it === item } }
    }

    fun any(predicate: (ListItem) -> Boolean): Boolean = list.any(predicate)

    fun find(predicate: (ListItem) -> Boolean): ListItem? = list.find(predicate)

    /**
     * Sorts the items as the sorted list of Android keeps them: each task (by [compareTasks])
     * followed by its subtasks among the items (by [compareItems]); a subtask whose task is not
     * there is placed as a task.
     */
    private fun sort() {
        // By instance: ListItem.equals compares the content
        val present = Collections.newSetFromMap(IdentityHashMap<ListItem, Boolean>())
        present.addAll(list)
        val parentOf = IdentityHashMap<ListItem, ListItem>()
        list.forEach { item ->
            if (!item.isChild) {
                item.children.forEach { child -> if (child in present) parentOf[child] = item }
            }
        }
        val heads = list.filter { !it.isChild || it !in parentOf }.sortedWith(::compareItems)
        val sorted = ArrayList<ListItem>(list.size)
        for (head in heads) {
            sorted.add(head)
            if (!head.isChild) {
                sorted.addAll(list.filter { parentOf[it] === head }.sortedWith(::compareItems))
            }
        }
        list.clear()
        list.addAll(sorted)
    }

    /** By place in the list; with [byCheckedTime], the last checked first, then by place. */
    private fun compareItems(item1: ListItem, item2: ListItem): Int {
        if (byCheckedTime) {
            val byTimestamp = (item2.checkedTimestamp ?: 0L).compareTo(item1.checkedTimestamp ?: 0L)
            if (byTimestamp != 0) return byTimestamp
        }
        return (item1.order ?: 0).compareTo(item2.order ?: 0)
    }
}

// --- The helpers of the lists of items (ListItemCollectionExtensions of Android) ---

fun List<ListItem>.shiftItemOrdersHigher(threshold: Int, valueToAdd: Int) {
    forEach { if (it.order!! > threshold) it.order = it.order!! + valueToAdd }
}

/** Copies of these items, the children of each copy being the copies of its children. */
fun List<ListItem>.cloneList(): MutableList<ListItem> {
    val clone = map { it.clone() }.toMutableList()
    clone.forEach { itemClone ->
        itemClone.children =
            itemClone.children.map { child -> clone.first { it.id == child.id } }.toMutableList()
    }
    return clone
}

fun List<ListItem>.findParent(childItem: ListItem): Pair<Int, ListItem>? {
    indices.forEach { index ->
        if (this[index].findChild(childItem.id) != null) return Pair(index, this[index])
    }
    return null
}

fun List<ListItem>.findInsertIdx(item: ListItem): Int {
    val index = indexOfFirst { it.order!! > item.order!! }
    return if (index < 0) size else index
}

fun MutableList<ListItem>.removeWithChildren(item: ListItem): Pair<Int, Int> {
    val index = indexOfFirst { it === item }
    // By instance: ListItem.equals ignores the id, two empty items with the same order are equal
    val group = item.children + item
    removeAll { removed -> group.any { it === removed } }
    return Pair(index, item.children.size + 1)
}

fun MutableList<ListItem>.addWithChildren(item: ListItem): Pair<Int, Int> {
    item.sortGroupOrders()
    val insertIdx = findInsertIdx(item)
    addAll(insertIdx, item + item.children)
    return Pair(insertIdx, item.children.size + 1)
}

/** The checked tasks with their subtasks, and the others (a subtask stays with its task). */
fun List<ListItem>.splitByChecked(): Pair<List<ListItem>, List<ListItem>> = partition {
    if (it.isChild) findParent(it)?.second?.checked == true else it.checked
}

/**
 * These items as an editor opens them (`init` of Android): copies with new ids (their place), valid
 * orders, each task given its subtasks (the items after it), a checked task with an unchecked
 * subtask unchecked.
 */
fun Collection<ListItem>.init(resetIds: Boolean = true): List<ListItem> {
    val list = map { it.clone().also { copy -> copy.children = mutableListOf() } }
    if (resetIds) list.forEachIndexed { index, item -> item.id = index }
    initOrders(list)
    if (list.map { it.order }.toSet().size != list.size) {
        // Orders shared by several items, as an older version could leave them: in list order
        list.forEachIndexed { index, item -> item.order = index }
    }
    initChildren(list)
    list.filter { it.children.isNotEmpty() }.forEach { it.sortGroupOrders() }
    list.forEach {
        if (it.shouldParentBeUnchecked()) {
            it.checked = false
            it.startedTimestamp = null
        }
    }
    return list
}

/**
 * Gives this parent and its children their own orders in ascending order: the parent the lowest,
 * then its children in the order of [ListItem.children].
 */
fun ListItem.sortGroupOrders() {
    if (children.isEmpty()) return
    val group = this + children
    if (group.zipWithNext().all { (a, b) -> a.order!! < b.order!! }) return
    val orders = group.map { it.order!! }.sorted()
    group.forEachIndexed { index, item -> item.order = orders[index] }
}

/** Whether every item is there once and every task is directly followed by its subtasks. */
fun List<ListItem>.isValidStructure(): Boolean {
    if (map { it.id }.toSet().size != size) return false
    var index = 0
    while (index < size) {
        val parent = this[index]
        if (parent.isChild) return false
        parent.children.forEachIndexed { childIndex, child ->
            val item = getOrNull(index + 1 + childIndex) ?: return false
            if (item.id != child.id || !item.isChild) return false
        }
        index += 1 + parent.children.size
    }
    return true
}

private fun initChildren(list: List<ListItem>) {
    list.forEach { it.children.clear() }
    var parent: ListItem? = null
    list.forEach { item ->
        if (item.isChild && parent != null) {
            parent!!.children.add(item)
        } else {
            item.isChild = false
            parent = item
        }
    }
}

private fun initOrders(list: List<ListItem>) {
    var orders = list.map { it.order }
    list.forEachIndexed { idx, item ->
        if (item.order == null || orders.count { it == idx } > 1) {
            if (orders.contains(idx)) {
                val sortedByOrders = list.sortedBy { it.order }
                val position = sortedByOrders.indexOfFirst { it.id == item.id }
                for (i in position + 1..sortedByOrders.lastIndex) {
                    sortedByOrders[i].order = sortedByOrders[i].order!! + 1
                }
            }
            item.order = idx
            orders = list.map { it.order }
        }
    }
}

fun List<ListItem>.findParentPosition(childPosition: Int): Int? {
    for (position in childPosition - 1 downTo 0) {
        if (!this[position].isChild) return position
    }
    return null
}

fun Collection<ListItem>.findParentsByChecked(checked: Boolean): List<ListItem> {
    val parents = filter { !it.isChild && it.checked == checked }
    return parents.distinct()
}

fun MutableList<ListItem>.deleteCheckedItems() {
    filter { it.checked }
        .sortedBy { it.isChild }
        .forEach { item ->
            removeFromParent(item)
            removeAll { it === item }
        }
}

/** Finds the task of the subtask at [childPosition] and puts it among its subtasks. */
fun List<ListItem>.refreshParent(childPosition: Int): ListItem? {
    val item = this[childPosition]
    findParent(item)?.let { (_, parent) -> parent.children.removeWithChildren(item) }
    return findParentPosition(childPosition)?.let { parentPos ->
        val parent = this[parentPos]
        val children = parent.children
        val childIndex = children.findInsertIdx(item)
        children.addAll(childIndex, item + item.children)
        item.children.clear()
        parent
    }
}

fun List<ListItem>.removeFromParent(child: ListItem): ListItem? {
    if (!child.isChild) return null
    return findParent(child)?.second?.also { parent ->
        parent.children.removeAll { it.id == child.id }
    }
}

fun MutableList<ListItem>.addToParent(childPosition: Int) {
    findParentPosition(childPosition)?.let { parentPos ->
        this[parentPos].children.add(childPosition - parentPos - 1, this[childPosition])
    }
}

fun MutableList<ListItem>.removeChildrenBelowPositionFromParent(
    parentPosition: Int,
    thresholdPosition: Int,
): List<ListItem> {
    val children = this[parentPosition].children
    val childrenBelow = children.filterIndexed { idx, _ ->
        parentPosition + idx + 1 > thresholdPosition - 1
    }
    children.removeAll { child -> childrenBelow.any { it === child } }
    return childrenBelow
}

/**
 * Sorts the children of this parent by their state (`sortChildrenByState` of Android): those in
 * progress first (in their order), then the others not checked, then the checked ones from the most
 * recently checked to the oldest: the last one checked comes right after the unchecked ones.
 *
 * @return true if the order of the children changed
 */
fun ListItem.sortChildrenByState(): Boolean {
    val sorted =
        children.filter { it.inProgress } +
            children.filter { !it.checked && !it.inProgress } +
            children.filter { it.checked }.sortedByDescending { it.checkedTimestamp ?: 0L }
    if (sorted.indices.all { sorted[it] === children[it] }) return false
    val orders = children.map { it.order!! }.sorted()
    sorted.forEachIndexed { index, child -> child.order = orders[index] }
    children.clear()
    children.addAll(sorted)
    return true
}

/**
 * Positions of the checked subtasks closing a task, after its last unchecked subtask, when the item
 * at [position] is one of them: they are folded under a toggle.
 */
fun List<ListItem>.closingCheckedSubtasks(position: Int): IntRange? {
    if (position !in indices) return null
    val item = this[position]
    if (!item.isChild || !item.checked) return null
    var first = position
    while (first > 0 && this[first - 1].isChild && this[first - 1].checked) first--
    // A subtask without a task above it
    if (first == 0) return null
    var last = position
    while (last + 1 < size && this[last + 1].isChild) {
        if (!this[last + 1].checked) return null
        last++
    }
    return first..last
}

package com.klaver.notes.presentation.view.note.listitem

import androidx.recyclerview.widget.SortedList
import com.klaver.notes.data.model.ListItem
import com.klaver.notes.data.model.deepCopy
import com.klaver.notes.data.model.findChild
import com.klaver.notes.data.model.plus
import com.klaver.notes.data.model.shouldParentBeUnchecked
import com.klaver.notes.shared.model.NoteItem
import com.klaver.notes.shared.model.shownInProgressSince as sharedShownInProgressSince
import com.klaver.notes.utils.filter
import com.klaver.notes.utils.forEach
import com.klaver.notes.utils.indices
import com.klaver.notes.utils.map
import com.klaver.notes.utils.mapIndexed

fun List<ListItem>.shiftItemOrders(orderRange: IntRange, valueToAdd: Int) {
    this.forEach { it.shiftOrder(orderRange, valueToAdd) }
}

fun SortedList<ListItem>.shiftItemOrders(orderRange: IntRange, valueToAdd: Int) {
    forEach { it.shiftOrder(orderRange, valueToAdd) }
}

private fun ListItem.shiftOrder(orderRange: IntRange, valueToAdd: Int) {
    if (order!! in orderRange) {
        order = order!! + valueToAdd
    }
}

fun List<ListItem>.shiftItemOrdersHigher(threshold: Int, valueToAdd: Int) {
    this.forEach { it.shiftOrderHigher(threshold, valueToAdd) }
}

fun SortedList<ListItem>.shiftItemOrdersHigher(threshold: Int, valueToAdd: Int) {
    this.forEach { it.shiftOrderHigher(threshold, valueToAdd) }
}

private fun ListItem.shiftOrderHigher(threshold: Int, valueToAdd: Int) {
    if (order!! > threshold) {
        order = order!! + valueToAdd
    }
}

fun List<ListItem>.shiftItemOrdersBetween(
    thresholdMin: Int,
    thresholdMax: Int,
    valueToAdd: Int,
    excludeParent: ListItem? = null,
) {
    this.forEach {
        if (
            it.order!! in (thresholdMin + 1 until thresholdMax) &&
                excludeParent?.let(it::isChildOf) != true
        ) {
            it.order = it.order!! + valueToAdd
        }
    }
}

fun SortedList<ListItem>.shiftItemOrdersBetween(
    thresholdMin: Int,
    thresholdMax: Int,
    valueToAdd: Int,
    excludeParent: ListItem? = null,
) {
    this.forEach {
        if (
            it.order!! in (thresholdMin + 1 until thresholdMax) &&
                excludeParent?.let(it::isChildOf) != true
        ) {
            it.order = it.order!! + valueToAdd
        }
    }
}

fun SortedList<ListItem>.toMutableList(): MutableList<ListItem> {
    return indices.map { this[it] }.toMutableList()
}

fun List<ListItem>.cloneList(): MutableList<ListItem> {
    val clone = this.indices.map { this[it].clone() as ListItem }.toMutableList()
    clone.forEach { itemClone ->
        itemClone.children =
            itemClone.children.map { child -> clone.first { it.id == child.id } }.toMutableList()
    }
    return clone
}

fun SortedList<ListItem>.toReadableString(): String {
    return map { "$it order: ${it.order} id: ${it.id}" }.joinToString("\n")
}

fun SortedList<ListItem>.findParent(childItem: ListItem): Pair<Int, ListItem>? {
    this.indices.forEach {
        if (this[it].findChild(childItem.id) != null) {
            return Pair(it, this[it])
        }
    }
    return null
}

fun List<ListItem>.findParent(childItem: ListItem): Pair<Int, ListItem>? {
    this.indices.forEach {
        if (this[it].findChild(childItem.id) != null) {
            return Pair(it, this[it])
        }
    }
    return null
}

fun List<ListItem>.findInsertIdx(item: ListItem): Int {
    return indexOfFirst { it.order!! > item.order!! }.let { if (it < 0) size else it }
}

fun List<ListItem>.firstBodyOrEmptyString() = firstOrNull()?.body ?: ""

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

fun SortedList<ListItem>.addWithChildren(item: ListItem) {
    item.sortGroupOrders()
    addAll(item + item.children)
}

fun SortedList<ListItem>.removeWithChildren(item: ListItem) {
    (item.children + item).forEach { remove(it) }
}

fun SortedList<ListItem>.setItems(list: MutableList<ListItem>) {
    clear()
    val (children, parents) = list.partition { it.isChild }
    //  Need to use replaceAll for auto-sorting checked items
    replaceAll(parents.toTypedArray(), false)
    addAll(children.toTypedArray(), false)
}

fun List<ListItem>.splitByChecked(): Pair<List<ListItem>, List<ListItem>> = partition {
    // Subtasks stay with their task, checked or not
    if (it.isChild) findParent(it)?.second?.checked == true else it.checked
}

fun <R> List<R>.getOrNull(index: Int) = if (lastIndex >= index) this[index] else null

fun Collection<ListItem>.init(resetIds: Boolean = true): List<ListItem> {
    val initializedItems = deepCopy()
    initList(initializedItems, resetIds)
    checkBrokenList(initializedItems)
    return initializedItems
}

private fun checkBrokenList(list: List<ListItem>) {
    list.forEach { listItem ->
        if (listItem.shouldParentBeUnchecked()) {
            listItem.checked = false
            listItem.startedTimestamp = null
        }
    }
}

private fun initList(list: List<ListItem>, resetIds: Boolean) {
    if (resetIds) {
        list.forEachIndexed { index, item -> item.id = index }
    }
    initOrders(list)
    if (list.map { it.order }.toSet().size != list.size) {
        // Orders shared by several items, as an older version could leave them: in list order
        list.forEachIndexed { index, item -> item.order = index }
    }
    initChildren(list)
    list.filter { it.children.isNotEmpty() }.forEach { it.sortGroupOrders() }
}

/**
 * Gives this parent and its children their own orders in ascending order: the parent the lowest,
 * then its children in the order of [ListItem.children]. A child ordered before its parent would be
 * sorted above it, out of reach of its parent.
 */
fun ListItem.sortGroupOrders() {
    if (children.isEmpty()) return
    val group = this + children
    if (group.zipWithNext().all { (a, b) -> a.order!! < b.order!! }) return
    val orders = group.map { it.order!! }.sorted()
    group.forEachIndexed { index, item -> item.order = orders[index] }
}

/**
 * Whether every item is there once and every parent is directly followed by its children, the
 * structure of a list as it is saved.
 */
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

/** Makes sure every [ListItem.order] is valid and correct */
private fun initOrders(list: List<ListItem>): Boolean {
    var orders = list.map { it.order }.toMutableList()
    var invalidOrderFound = false
    list.forEachIndexed { idx, item ->
        if (item.order == null || orders.count { it == idx } > 1) {
            invalidOrderFound = true
            if (orders.contains(idx)) {
                shiftAllOrdersAfterItem(list, item)
            }
            item.order = idx
            orders = list.map { it.order }.toMutableList()
        }
    }
    return invalidOrderFound
}

private fun shiftAllOrdersAfterItem(list: List<ListItem>, item: ListItem) {
    // Move all orders after the item to ensure no duplicate orders
    val sortedByOrders = list.sortedBy { it.order }
    val position = sortedByOrders.indexOfFirst { it.id == item.id }
    for (i in position + 1..sortedByOrders.lastIndex) {
        sortedByOrders[i].order = sortedByOrders[i].order!! + 1
    }
}

fun List<ListItem>.areAllChecked(except: ListItem? = null): Boolean {
    return this.none { !it.checked && (except == null || it.id != except.id) }
}

fun MutableList<ListItem>.containsId(id: Int): Boolean {
    return this.any { it.id == id }
}

fun Collection<ListItem>.toReadableString(): String {
    return map { "$it order: ${it.order} id: ${it.id}" }.joinToString("\n")
}

fun List<ListItem>.findChildrenPositions(parentPosition: Int): List<Int> {
    val childrenPositions = mutableListOf<Int>()
    for (position in parentPosition + 1 until this.size) {
        if (this[position].isChild) {
            childrenPositions.add(position)
        } else {
            break
        }
    }
    return childrenPositions
}

fun List<ListItem>.findParentPosition(childPosition: Int): Int? {
    for (position in childPosition - 1 downTo 0) {
        if (!this[position].isChild) {
            return position
        }
    }
    return null
}

fun Collection<ListItem>.printList(text: String? = null) {
    text?.let { print("--------------\n$it\n") }
    println("--------------")
    println(toReadableString())
    println("--------------")
}

fun Collection<ListItem>.findParentsByChecked(checked: Boolean): List<ListItem> {
    return filter { !it.isChild && it.checked == checked }.distinct()
}

fun SortedList<ListItem>.findParentsByChecked(checked: Boolean): List<ListItem> {
    return filter { !it.isChild && it.checked == checked }.distinct()
}

fun SortedList<ListItem>.deleteCheckedItems() {
    mapIndexed { index, listItem -> Pair(index, listItem) }
        .filter { it.second.checked }
        .sortedBy { !it.second.isChild }
        .forEach { remove(it.second) }
}

fun MutableList<ListItem>.deleteCheckedItems(): Set<Int> {
    return mapIndexed { index, listItem -> Pair(index, listItem) }
        .filter { (_, item) -> item.checked }
        .sortedBy { (_, item) -> item.isChild }
        .onEach { (_, item) ->
            removeFromParent(item)
            remove(item)
        }
        .map { (index, _) -> index }
        .toSet()
}

/**
 * Find correct parent for `childPosition` and update it's `children`.
 *
 * @return Correct parent
 */
fun List<ListItem>.refreshParent(childPosition: Int): ListItem? {
    val item = this[childPosition]
    findParent(item)?.let { (pos, parent) -> parent.children.removeWithChildren(item) }
    return findParentPosition(childPosition)?.let { parentPos ->
        val parent = this[parentPos]
        val children = parent.children
        val childIndex = children.findInsertIdx(item)
        children.addAll(childIndex, item + item.children)
        item.children.clear()
        parent
    }
}

fun SortedList<ListItem>.removeFromParent(child: ListItem): ListItem? {
    if (!child.isChild) {
        return null
    }
    return findParent(child)?.second?.also { parent ->
        parent.children.removeAll { it.id == child.id }
    }
}

fun List<ListItem>.removeFromParent(child: ListItem): ListItem? {
    if (!child.isChild) {
        return null
    }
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
 * Sorts the children of this parent by their state: those in progress first (in their order), then
 * the others not checked, then the checked ones from the most recently checked to the oldest
 * ([ListItem.checkedTimestamp]): the last one checked comes right after the unchecked ones.
 *
 * @return true if the order of the children changed
 */
fun ListItem.sortChildrenByState(): Boolean {
    val sorted =
        children.filter { it.inProgress } +
            children.filter { !it.checked && !it.inProgress } +
            children.filter { it.checked }.sortedByDescending { it.checkedTimestamp ?: 0L }
    if (sorted.indices.all { sorted[it] === children[it] }) {
        return false
    }
    val orders = children.map { it.order!! }.sorted()
    sorted.forEachIndexed { index, child -> child.order = orders[index] }
    children.clear()
    children.addAll(sorted)
    return true
}

/**
 * Positions of the checked subtasks closing a task, after its last unchecked subtask (with
 * auto-sort, all its checked subtasks), when the item at [position] is one of them. They are folded
 * under a toggle, see
 * [com.klaver.notes.presentation.view.note.listitem.adapter.ListItemAdapterBase].
 */
fun List<ListItem>.closingCheckedSubtasks(position: Int): IntRange? {
    if (position !in indices) {
        return null
    }
    val item = this[position]
    if (!item.isChild || !item.checked) {
        return null
    }
    var first = position
    while (first > 0 && this[first - 1].isChild && this[first - 1].checked) {
        first--
    }
    if (first == 0) {
        // A subtask without a task above it
        return null
    }
    var last = position
    while (last + 1 < size && this[last + 1].isChild) {
        if (!this[last + 1].checked) {
            return null
        }
        last++
    }
    return first..last
}

/**
 * For each item of this list as it is saved (flat, a task followed by its subtasks), since when it
 * is shown in progress, `null` if it is not: a task also while one of its subtasks is, see
 * [com.klaver.notes.shared.model.shownInProgressSince].
 */
fun List<ListItem>.shownInProgressSince(): List<Long?> = map {
    NoteItem(it.body, it.checked, it.isChild, startedTimestamp = it.startedTimestamp)
}
    .sharedShownInProgressSince()

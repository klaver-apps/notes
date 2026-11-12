package com.klaver.notes.desktop.editor.list

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue

/**
 * The base of the tests of [ListManager], ported from the tests of the `ListManager` of Notes
 * Android (`ListManagerTestBase` and its subclasses): the same scenarios, on the list "A" to "F".
 */
open class ListManagerTestBase {
    lateinit var listManager: ListManager
    protected lateinit var changeHistory: TestHistory
    protected lateinit var listItemDragCallback: DragSimulator
    protected val focus = TestFocus()
    private var time = 1_000L

    protected fun setSorting(sorting: ListItemSort) {
        changeHistory = TestHistory()
        listManager =
            ListManager(
                sorting = { sorting },
                focus = focus,
                clock = { ++time },
                onChange = { kind, before, after -> changeHistory.push(kind, before, after) },
            )
        changeHistory.listManager = listManager
        val initial =
            listOf(
                    createListItem("A", id = 0, order = 0),
                    createListItem("B", id = 1, order = 1),
                    createListItem("C", id = 2, order = 2),
                    createListItem("D", id = 3, order = 3),
                    createListItem("E", id = 4, order = 4),
                    createListItem("F", id = 5, order = 5),
                )
                .init()
        val checked =
            if (sorting.isAutoSortChecked) {
                SortedItems(sorting == ListItemSort.AUTO_SORT_BY_CHECKED_TIMESTAMP)
            } else null
        listManager.init(initial.toMutableList(), checked)
        listItemDragCallback = DragSimulator(listManager)
    }

    protected val items: MutableList<ListItem>
        get() = listManager.items

    protected val itemsChecked: SortedItems?
        get() = listManager.itemsChecked

    protected operator fun List<ListItem>.get(body: String): ListItem = find { it.body == body }!!

    protected fun findItem(function: (item: ListItem) -> Boolean): ListItem? =
        items.find(function) ?: itemsChecked?.find(function)

    protected fun String.assertChildren(vararg childrenBodies: String) {
        assertIsParent()
        findItem { it.body == this }!!.assertChildren(*childrenBodies)
    }

    protected fun String.assertIsChecked() {
        assertTrue("checked", findItem { it.body == this }!!.checked)
    }

    protected fun String.assertIsNotChecked() {
        assertFalse("checked", findItem { it.body == this }!!.checked)
    }

    protected fun String.assertOrder(expected: Int) {
        assertEquals("order", expected, findItem { it.body == this }!!.order)
    }

    protected fun String.assertPosition(expected: Int) {
        assertEquals("position in items", expected, items.indexOfFirst { it.body == this })
    }

    protected fun String.assertIsParent() {
        assertFalse(findItem { it.body == this }!!.isChild)
    }

    protected fun String.assertIsChild() {
        assertTrue(findItem { it.body == this }!!.isChild)
    }

    protected val String.itemCount: Int
        get() = findItem { it.body == this }!!.itemCount

    protected fun ListManager.addWithChildren(
        position: Int = items.size,
        parentBody: String,
        vararg childrenBodies: String,
    ) {
        val children =
            childrenBodies.map { createListItem(body = it, isChild = true) }.toMutableList()
        add(position, createListItem(body = parentBody, children = children))
    }
}

/** The focus of the list in the tests: the item focused last. */
class TestFocus : ListFocus {
    var position: Int? = null
    var cursor: Int? = null

    override fun focused(): Pair<Int?, Int?> = Pair(position, cursor)

    override fun focus(position: Int, cursor: Int?) {
        this.position = position
        this.cursor = cursor
    }
}

/** The history of the tests, as `ChangeHistory` of Android: undone, the lists before come back. */
class TestHistory {
    lateinit var listManager: ListManager
    private val changes = mutableListOf<Triple<ListChangeKind, ListState, ListState>>()
    private var pointer = -1

    fun push(kind: ListChangeKind, before: ListState, after: ListState) {
        while (changes.size > pointer + 1) changes.removeAt(changes.lastIndex)
        changes.add(Triple(kind, before, after))
        pointer = changes.lastIndex
    }

    val canUndo: Boolean
        get() = pointer >= 0

    val canRedo: Boolean
        get() = pointer < changes.lastIndex

    fun undo() {
        check(canUndo) { "There is no Change to undo!" }
        listManager.setState(changes[pointer].second)
        pointer--
    }

    fun redo() {
        check(canRedo) { "There is no Change to redo!" }
        pointer++
        listManager.setState(changes[pointer].third)
    }

    fun reset() {
        changes.clear()
        pointer = -1
    }

    /** The kind of the last change. */
    fun lookUp(): ListChangeKind = changes[pointer].first

    /** The lists before the last change, which is a change of [kind]. */
    fun lastBefore(kind: ListChangeKind): ListState {
        assertEquals(kind, changes[pointer].first)
        return changes[pointer].second
    }
}

/** What the drag of an item does to the list (`ListItemDragCallback.move` and `onDragEnd`). */
class DragSimulator(private val listManager: ListManager) {
    private var positionFrom: Int? = null
    private var stateBefore: ListState? = null
    private var parentBefore: ListItem? = null
    private var itemCount: Int? = null
    private var positionTo: Int? = null

    fun reset() {
        positionFrom = null
        positionTo = null
        stateBefore = null
    }

    fun move(from: Int, to: Int): Boolean {
        if (positionFrom == null) {
            positionFrom = from
            stateBefore = listManager.getState(selectedPos = from)
            val item = listManager.getItem(from)
            parentBefore = if (item.isChild) listManager.findParent(item)?.second else null
        }
        val (positionTo, itemCount) = listManager.move(from, to)
        if (positionTo != -1) {
            this.itemCount = itemCount
            this.positionTo = positionTo
        }
        return positionTo != -1
    }

    fun onDragEnd() {
        val positionTo = positionTo
        if (positionTo != null && positionTo != -1 && stateBefore != null) {
            listManager.finishMove(positionTo, itemCount!!, parentBefore, stateBefore!!, true)
        }
    }

    /** Drags the item at [positionFrom] to [positionTo] step by step, as the tests of Android. */
    fun simulateDrag(positionFrom: Int, positionTo: Int, itemCount: Int) {
        reset()
        var from = positionFrom
        if (positionFrom < positionTo) {
            for (i in positionFrom until positionTo) {
                val to = i + 1 + itemCount - 1
                if (move(from, to)) from = i + 1
            }
        } else {
            for (i in positionFrom downTo positionTo + 1) {
                if (move(from, i - 1)) from = i - 1
            }
        }
        onDragEnd()
    }
}

fun createListItem(
    body: String,
    checked: Boolean = false,
    isChild: Boolean = false,
    order: Int? = null,
    children: MutableList<ListItem> = mutableListOf(),
    id: Int = -1,
): ListItem = ListItem(body, checked, isChild, order, children, id)

fun List<ListItem>.assertOrder(vararg itemBodies: String) {
    itemBodies.forEachIndexed { position, s ->
        assertEquals("$this\nAt position: $position", s, this[position].body)
    }
}

fun SortedItems.assertOrder(vararg itemBodies: String) = toMutableList().assertOrder(*itemBodies)

fun List<ListItem>.assertOrderValues(vararg orders: Int) {
    orders.forEachIndexed { position, s ->
        assertEquals("$this\nAt position: $position", s, this[position].order)
    }
}

fun List<*>.assertSize(expected: Int) = assertEquals("size", expected, size)

fun SortedItems.assertSize(expected: Int) = assertEquals("size", expected, size())

fun List<ListItem>.assertIds(vararg itemIds: Int) = itemIds.forEachIndexed { position, s ->
    assertEquals("id", s, get(position).id)
}

fun List<ListItem>.assertChecked(vararg checked: Boolean) =
    checked.forEachIndexed { index, expected ->
        assertEquals("checked at position: $index", expected, get(index).checked)
    }

fun SortedItems.assertChecked(vararg checked: Boolean) = toMutableList().assertChecked(*checked)

fun ListItem.assertChildren(vararg childrenBodies: String) {
    assertFalse("isChild", isChild)
    if (childrenBodies.isNotEmpty()) {
        childrenBodies.forEachIndexed { index, s ->
            assertEquals("Child at position $index", s, children[index].body)
            assertTrue(children[index].isChild)
            assertTrue(children[index].children.isEmpty())
        }
    } else {
        assertTrue("'$body' expected empty children", children.isEmpty())
    }
}

/** Nothing: the tests of Android print the lists. */
@Suppress("UNUSED_PARAMETER") fun List<ListItem>.printList(text: String? = null) = Unit

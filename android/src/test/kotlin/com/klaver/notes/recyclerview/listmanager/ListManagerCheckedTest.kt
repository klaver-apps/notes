package com.klaver.notes.recyclerview.listmanager

import com.klaver.notes.presentation.view.note.listitem.ListState
import com.klaver.notes.presentation.view.note.listitem.cloneList
import com.klaver.notes.presentation.view.note.listitem.printList
import com.klaver.notes.presentation.view.note.listitem.toMutableList
import com.klaver.notes.presentation.viewmodel.preference.ListItemSort
import com.klaver.notes.test.assertChecked
import com.klaver.notes.test.assertOrder
import com.klaver.notes.test.assertOrderValues
import com.klaver.notes.test.assertSize
import com.klaver.notes.test.simulateDrag
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ListManagerCheckedTest : ListManagerTestBase() {

    // region changeChecked

    @Test
    fun `changeChecked checks item`() {
        setSorting(ListItemSort.NO_AUTO_SORT)
        listManager.changeChecked(0, checked = true, pushChange = true)

        "A".assertIsChecked()
        "A".assertOrder(0)
    }

    @Test
    fun `changeChecked unchecks item and updates order`() {
        setSorting(ListItemSort.NO_AUTO_SORT)
        listManager.changeChecked(0, true)
        listManager.changeChecked(0, checked = false, pushChange = true)

        "A".assertIsNotChecked()
        "A".assertOrder(0)
    }

    @Test
    fun `changeChecked does nothing when state is unchanged`() {
        setSorting(ListItemSort.NO_AUTO_SORT)
        listManager.changeChecked(0, true)

        listManager.changeChecked(0, checked = true, pushChange = true)

        "A".assertIsChecked()
        "A".assertOrder(0)
    }

    @Test
    fun `changeChecked on child item`() {
        setSorting(ListItemSort.NO_AUTO_SORT)
        listManager.changeIsChild(1, true)

        listManager.changeChecked(1, checked = true, pushChange = true)

        "A".assertIsNotChecked()
        "A".assertChildren("B")
        "B".assertIsChecked()
        "A".assertOrder(0)
        "B".assertOrder(1)
    }

    @Test
    fun `changeChecked on parent item checks all children`() {
        setSorting(ListItemSort.NO_AUTO_SORT)
        listManager.changeIsChild(1, true)
        listManager.changeIsChild(2, true)

        listManager.changeChecked(0, checked = true, pushChange = true)

        "A".assertIsChecked()
        "B".assertIsChecked()
        "C".assertIsChecked()
        "A".assertChildren("B", "C")
        "A".assertOrder(0)
        "B".assertOrder(1)
        "C".assertOrder(2)
    }

    @Test
    fun `changeChecked on child item and does not move when auto-sort is enabled`() {
        setSorting(ListItemSort.AUTO_SORT_BY_CHECKED)
        listManager.changeIsChild(1, true)

        listManager.changeChecked(1, checked = true, pushChange = true)

        "A".assertIsNotChecked()
        "A".assertChildren("B")
        "B".assertIsChecked()
        "A".assertOrder(0)
        "B".assertOrder(1)
    }

    @Test
    fun `changeChecked on child item and does not move when auto-sort timestamp is enabled`() {
        setSorting(ListItemSort.AUTO_SORT_BY_CHECKED_TIMESTAMP)
        listManager.changeIsChild(1, true)

        listManager.changeChecked(1, checked = true, pushChange = true)

        "A".assertIsNotChecked()
        "A".assertChildren("B")
        "B".assertIsChecked()
        "A".assertOrder(0)
        "B".assertOrder(1)
    }

    @Test
    fun `changeChecked true on parent item checks all children and moves when auto-sort is enabled`() {
        setSorting(ListItemSort.AUTO_SORT_BY_CHECKED)
        listManager.changeIsChild(1, true)
        listManager.changeIsChild(2, true)

        listManager.changeChecked(0, checked = true, pushChange = true)

        items.assertSize(3)
        itemsChecked!!.assertSize(3)
        itemsChecked!!.assertOrder("A", "B", "C")
        itemsChecked!!.assertChecked(true, true, true)
        "A".assertChildren("B", "C")
        items.assertOrder("D", "E", "F")
        items.assertChecked(false, false, false)
    }

    @Test
    fun `changeChecked true on parent item checks all children and moves when auto-sort timestamp is enabled`() {
        setSorting(ListItemSort.AUTO_SORT_BY_CHECKED_TIMESTAMP)
        listManager.changeIsChild(1, true)
        listManager.changeIsChild(2, true)

        listManager.changeChecked(0, checked = true, pushChange = true)

        items.assertSize(3)
        itemsChecked!!.assertSize(3)
        itemsChecked!!.assertOrder(
            "A",
            "B",
            "C",
        ) // Since all get the same timestamp, they fall back to original order or just stay as they
        // were
        itemsChecked!!.assertChecked(true, true, true)
        "A".assertChildren("B", "C")
        items.assertOrder("D", "E", "F")
        items.assertChecked(false, false, false)
    }

    @Test
    fun `changeChecked false on parent item unchecks all children and moves when auto-sort is enabled`() {
        setSorting(ListItemSort.AUTO_SORT_BY_CHECKED)
        listManager.changeIsChild(1, true)
        listManager.changeIsChild(2, true)
        listManager.changeChecked(0, checked = true, pushChange = true)

        listManager.changeChecked(0, checked = false, inCheckedList = true, pushChange = true)

        items.assertSize(6)
        itemsChecked!!.assertSize(0)
        items.assertOrder("A", "B", "C", "D", "E", "F")
        items.assertChecked(false, false, false, false, false, false)
    }

    @Test
    fun `changeChecked false on parent item unchecks all children and moves when auto-sort timestamp is enabled`() {
        setSorting(ListItemSort.AUTO_SORT_BY_CHECKED_TIMESTAMP)
        listManager.changeIsChild(1, true)
        listManager.changeIsChild(2, true)
        listManager.changeChecked(0, checked = true, pushChange = true)

        listManager.changeChecked(0, checked = false, inCheckedList = true, pushChange = true)

        items.assertSize(6)
        itemsChecked!!.assertSize(0)
        items.assertOrder("A", "B", "C", "D", "E", "F")
        items.assertChecked(false, false, false, false, false, false)
    }

    @Test
    fun `changeChecked false on parent item after add another item when auto-sort is enabled`() {
        setSorting(ListItemSort.AUTO_SORT_BY_CHECKED)
        listManager.changeIsChild(1, true)
        listManager.changeIsChild(2, true)
        listManager.changeChecked(0, checked = true, pushChange = true)
        listManager.addWithChildren(0, "Parent1", "Child1", "Child2")

        listManager.changeChecked(0, checked = false, inCheckedList = true, pushChange = true)

        itemsChecked!!.assertSize(0)
        "A".assertIsNotChecked()
        "B".assertIsNotChecked()
        "C".assertIsNotChecked()
        "A".assertChildren("B", "C")
        items.assertOrder("Parent1", "Child1", "Child2", "A", "B", "C")
    }

    @Test
    fun `changeChecked false on parent item after add another item when auto-sort timestamp is enabled`() {
        setSorting(ListItemSort.AUTO_SORT_BY_CHECKED_TIMESTAMP)
        listManager.changeIsChild(1, true)
        listManager.changeIsChild(2, true)
        listManager.changeChecked(0, checked = true, pushChange = true)
        listManager.addWithChildren(0, "Parent1", "Child1", "Child2")

        listManager.changeChecked(0, checked = false, inCheckedList = true, pushChange = true)

        itemsChecked!!.assertSize(0)
        "A".assertIsNotChecked()
        "B".assertIsNotChecked()
        "C".assertIsNotChecked()
        "A".assertChildren("B", "C")
        items.assertOrder("Parent1", "Child1", "Child2", "A", "B", "C")
    }

    @Test
    fun `changeChecked false on child item also unchecks parent`() {
        setSorting(ListItemSort.AUTO_SORT_BY_CHECKED)
        listManager.changeIsChild(2, true)
        listManager.changeIsChild(3, true)
        listManager.changeChecked(1, checked = true, pushChange = true)

        listManager.changeChecked(1, checked = false, inCheckedList = true, pushChange = true)

        itemsChecked!!.assertSize(0)
        items.assertOrder("A", "B", "C", "D", "E", "F")
        "B".assertIsNotChecked()
        "C".assertIsNotChecked()
        "D".assertIsChecked()
        "B".assertChildren("C", "D")
    }

    @Test
    fun `changeChecked after parent with child moved`() {
        setSorting(ListItemSort.AUTO_SORT_BY_CHECKED)
        listManager.changeIsChild(4, true)
        listManager.changeChecked(3, checked = true, pushChange = true)
        listManager.changeChecked(1, checked = false, inCheckedList = true, pushChange = true)
        listItemDragCallback.simulateDrag(3, 1, 2)
        items.printList("Before")
        listManager.changeChecked(1, checked = true, pushChange = true)
        items.printList("After")

        items.assertOrder("A", "B", "C", "F")
        itemsChecked!!.assertOrder("D", "E")
        "D".assertChildren("E")
        "D".assertIsChecked()
        "E".assertIsChecked()
    }

    @Test
    fun `changeChecked after parent with child moved when auto-sort timestamp is enabled`() {
        setSorting(ListItemSort.AUTO_SORT_BY_CHECKED_TIMESTAMP)
        listManager.changeIsChild(4, true)
        listManager.changeChecked(3, checked = true, pushChange = true)
        listManager.changeChecked(1, checked = false, inCheckedList = true, pushChange = true)
        listItemDragCallback.simulateDrag(3, 1, 2)
        items.printList("Before")
        listManager.changeChecked(1, checked = true, pushChange = true)
        items.printList("After")

        items.assertOrder("A", "B", "C", "F")
        itemsChecked!!.assertOrder("D", "E")
        "D".assertChildren("E")
        "D".assertIsChecked()
        "E".assertIsChecked()
    }

    @Test
    fun `changeChecked false with auto-sort correct orders`() {
        setSorting(ListItemSort.AUTO_SORT_BY_CHECKED)
        listManager.changeIsChild(3, true)
        listManager.changeChecked(2, checked = true)
        listItemDragCallback.simulateDrag(1, 2, 1)
        items.printList("Before")
        listManager.changeChecked(0, checked = false, inCheckedList = true)
        items.printList("After")

        items.assertOrder("A", "C", "D", "E", "B", "F")
        items.assertOrderValues(0, 1, 2, 3, 4)
    }

    @Test
    fun `changeChecked false with auto-sort timestamp correct orders`() {
        setSorting(ListItemSort.AUTO_SORT_BY_CHECKED_TIMESTAMP)
        listManager.changeIsChild(3, true)
        listManager.changeChecked(2, checked = true)
        listItemDragCallback.simulateDrag(1, 2, 1)
        items.printList("Before")
        listManager.changeChecked(0, checked = false, inCheckedList = true)
        items.printList("After")

        items.assertOrder("A", "C", "D", "E", "B", "F")
        items.assertOrderValues(0, 1, 2, 3, 4)
    }

    @Test
    fun `changeChecked true with auto-sort with other item having same body`() {
        setSorting(ListItemSort.AUTO_SORT_BY_CHECKED)
        val items = this.items.cloneList()
        items[1].body = "A"
        listManager.setState(ListState(items, itemsChecked!!.toMutableList().cloneList()))

        listManager.changeChecked(1, checked = true)

        this.items.assertSize(5)
        this.items.assertOrder("A", "C", "D", "E", "F")
        itemsChecked!!.assertSize(1)
        itemsChecked!!.assertOrder("A")
    }

    @Test
    fun `changeChecked true with auto-sort timestamp with other item having same body`() {
        setSorting(ListItemSort.AUTO_SORT_BY_CHECKED_TIMESTAMP)
        val items = this.items.cloneList()
        items[1].body = "A"
        listManager.setState(ListState(items, itemsChecked!!.toMutableList().cloneList()))

        listManager.changeChecked(1, checked = true)

        this.items.assertSize(5)
        this.items.assertOrder("A", "C", "D", "E", "F")
        itemsChecked!!.assertSize(1)
        itemsChecked!!.assertOrder("A")
    }

    @Test
    fun `changeChecked true with auto-sort parent with child with checked item in between`() {
        setSorting(ListItemSort.AUTO_SORT_BY_CHECKED)
        listManager.changeChecked(2, true)
        listManager.changeIsChild(2, true)

        listManager.changeChecked(1, true)

        items.assertOrder("A", "E", "F")
        itemsChecked!!.assertOrder("B", "D", "C")
        "B".assertChildren("D")
    }

    @Test
    fun `changeChecked true with auto-sort timestamp parent with child with checked item in between`() {
        setSorting(ListItemSort.AUTO_SORT_BY_CHECKED_TIMESTAMP)
        listManager.changeChecked(2, true)
        listManager.changeIsChild(2, true)

        listManager.changeChecked(1, true)

        items.assertOrder("A", "E", "F")
        // B was checked after C (C was checked in first line), so B should be after C
        itemsChecked!!.assertOrder("B", "D", "C")
        "B".assertChildren("D")
    }

    @Test
    fun `changeChecked true with auto-sort parent with children with checked item in between`() {
        setSorting(ListItemSort.AUTO_SORT_BY_CHECKED)
        listManager.changeChecked(2, true)
        listManager.changeIsChild(3, true)
        listManager.changeIsChild(4, true)
        listManager.changeIsChild(2, true)

        listManager.changeChecked(1, true)

        items.assertOrder("A")
        itemsChecked!!.assertOrder("B", "D", "E", "F", "C")
        "B".assertChildren("D", "E", "F")
        "D".assertOrder(3)
        "E".assertOrder(4)
        "F".assertOrder(5)
        "C".assertOrder(2)
    }

    @Test
    fun `changeChecked true with auto-sort timestamp parent with children with checked item in between`() {
        setSorting(ListItemSort.AUTO_SORT_BY_CHECKED_TIMESTAMP)
        listManager.changeChecked(2, true)
        listManager.changeIsChild(3, true)
        listManager.changeIsChild(4, true)
        listManager.changeIsChild(2, true)

        listManager.changeChecked(1, true)

        items.assertOrder("A")
        // B was checked after C
        itemsChecked!!.assertOrder("B", "D", "E", "F", "C")
        "B".assertChildren("D", "E", "F")
    }

    @Test
    fun `changeChecked true with auto-sort timestamp`() {
        setSorting(ListItemSort.AUTO_SORT_BY_CHECKED_TIMESTAMP)

        listManager.changeChecked(1, true)
        listManager.changeChecked(0, true)
        listManager.changeChecked(2, true)

        items.assertOrder("C", "D", "F")
        itemsChecked!!.assertOrder("E", "A", "B")
    }

    @Test
    fun `changeChecked true with auto-sort timestamp uncheck order`() {
        setSorting(ListItemSort.AUTO_SORT_BY_CHECKED_TIMESTAMP)
        listManager.changeChecked(1, true)
        listManager.changeChecked(0, true)
        listManager.changeChecked(2, true)

        listManager.changeChecked(2, false, inCheckedList = true)
        listManager.changeChecked(1, false, inCheckedList = true)
        listManager.changeChecked(0, false, inCheckedList = true)

        items.assertSize(6)
        items.assertOrder("A", "B", "C", "D", "E", "F")
        itemsChecked!!.assertSize(0)
    }

    // endregion

    // region changeCheckedForAll

    @Test
    fun `changeCheckedForAll true checks all unchecked items`() {
        setSorting(ListItemSort.NO_AUTO_SORT)
        listManager.changeChecked(1, true)
        listManager.changeChecked(3, true)

        listManager.changeCheckedForAll(true)

        items.assertOrder("A", "B", "C", "D", "E", "F")
        items.assertChecked(true, true, true, true, true, true)
    }

    @Test
    fun `changeCheckedForAll false unchecks all unchecked items`() {
        setSorting(ListItemSort.NO_AUTO_SORT)
        listManager.changeIsChild(2, true)
        listManager.changeChecked(1, true)
        listManager.changeChecked(3, true)

        listManager.changeCheckedForAll(false)

        items.assertOrder("A", "B", "C", "D", "E", "F")
        items.assertChecked(false, false, false, false, false, false)
    }

    @Test
    fun `changeCheckedForAll true correct order with auto-sort enabled`() {
        setSorting(ListItemSort.AUTO_SORT_BY_CHECKED)
        listManager.changeIsChild(3, true)
        listManager.changeChecked(2, true)
        listManager.changeChecked(0, true)

        listManager.changeCheckedForAll(true)

        items.assertSize(0)
        itemsChecked!!.assertOrder("A", "B", "C", "D", "E", "F")
        itemsChecked!!.assertChecked(true, true, true, true, true, true)
    }

    @Test
    fun `changeCheckedForAll true correct order with auto-sort timestamp enabled`() {
        setSorting(ListItemSort.AUTO_SORT_BY_CHECKED_TIMESTAMP)
        listManager.changeIsChild(3, true)
        listManager.changeChecked(2, true)
        listManager.changeChecked(0, true)

        listManager.changeCheckedForAll(true)

        items.assertSize(0)
        // C was checked before A (C was at index 2, A at 0).
        // C and D have same timestamp, so D follows C.
        // A has a later timestamp (checked after C).
        // B, E, F have even later timestamp (checked via changeCheckedForAll).
        itemsChecked!!.assertOrder("F", "E", "B", "A", "C", "D")
        itemsChecked!!.assertChecked(true, true, true, true, true, true)
    }

    @Test
    fun `changeCheckedForAll false correct order with auto-sort enabled`() {
        setSorting(ListItemSort.AUTO_SORT_BY_CHECKED)
        listManager.changeIsChild(3, true)
        listManager.changeChecked(2, true)
        listManager.changeChecked(0, true)

        listManager.changeCheckedForAll(false)

        itemsChecked!!.assertSize(0)
        items.assertOrder("A", "B", "C", "D", "E", "F")
        items.assertChecked(false, false, false, false, false, false)
    }

    @Test
    fun `changeCheckedForAll false correct order with auto-sort timestamp enabled`() {
        setSorting(ListItemSort.AUTO_SORT_BY_CHECKED_TIMESTAMP)
        listManager.changeIsChild(3, true)
        listManager.changeChecked(2, true)
        listManager.changeChecked(0, true)

        listManager.changeCheckedForAll(false)

        itemsChecked!!.assertSize(0)
        items.assertOrder("A", "B", "C", "D", "E", "F")
        items.assertChecked(false, false, false, false, false, false)
    }

    // endregion

    // region checked children sorting

    @Test
    fun `checked child moves after the unchecked children when auto-sort is enabled`() {
        setSorting(ListItemSort.AUTO_SORT_BY_CHECKED)
        listManager.changeIsChild(1, true)
        listManager.changeIsChild(2, true)
        listManager.changeIsChild(3, true)

        listManager.changeChecked(1, checked = true)

        items.assertOrder("A", "C", "D", "B", "E", "F")
        items.assertOrderValues(0, 1, 2, 3, 4, 5)
        "A".assertChildren("C", "D", "B")
        "B".assertIsChecked()
        "A".assertIsNotChecked()
    }

    @Test
    fun `checked children are sorted from the most recently checked to the oldest`() {
        setSorting(ListItemSort.AUTO_SORT_BY_CHECKED_TIMESTAMP)
        listManager.changeIsChild(1, true)
        listManager.changeIsChild(2, true)
        listManager.changeIsChild(3, true)

        listManager.changeChecked(2, checked = true) // C
        listManager.changeChecked(1, checked = true) // B

        items.assertOrder("A", "D", "B", "C", "E", "F")
        items.assertOrderValues(0, 1, 2, 3, 4, 5)
        "A".assertChildren("D", "B", "C")
    }

    @Test
    fun `unchecked child is to do, after the other unchecked children`() {
        setSorting(ListItemSort.AUTO_SORT_BY_CHECKED)
        listManager.changeIsChild(1, true)
        listManager.changeIsChild(2, true)
        listManager.changeIsChild(3, true)
        listManager.changeChecked(1, checked = true) // B
        listManager.changeChecked(1, checked = true) // C, before B

        listManager.changeChecked(3, checked = false) // B

        items.assertOrder("A", "D", "B", "C", "E", "F")
        items.assertOrderValues(0, 1, 2, 3, 4, 5)
        "A".assertChildren("D", "B", "C")
        "B".assertIsNotChecked()
        assertNull(findItem { it.body == "B" }!!.startedTimestamp)
    }

    @Test
    fun `parent with all children checked stays unchecked, the last checked first`() {
        setSorting(ListItemSort.AUTO_SORT_BY_CHECKED)
        listManager.changeIsChild(1, true)
        listManager.changeIsChild(2, true)
        listManager.changeIsChild(3, true)
        listManager.changeChecked(2, checked = true) // C
        listManager.changeChecked(2, checked = true) // D
        listManager.changeChecked(1, checked = true) // B

        items.assertOrder("A", "B", "D", "C", "E", "F")
        itemsChecked!!.assertSize(0)
        "A".assertChildren("B", "D", "C")
        "A".assertIsNotChecked()
    }

    @Test
    fun `unchecking a child in the checked section keeps the checked children last`() {
        setSorting(ListItemSort.AUTO_SORT_BY_CHECKED)
        listManager.changeIsChild(1, true)
        listManager.changeIsChild(2, true)
        listManager.changeIsChild(3, true)
        listManager.changeChecked(0, checked = true)

        listManager.changeChecked(2, checked = false, inCheckedList = true) // C

        itemsChecked!!.assertSize(0)
        items.assertOrder("A", "C", "B", "D", "E", "F")
        items.assertOrderValues(0, 1, 2, 3, 4, 5)
        "A".assertChildren("C", "B", "D")
        "C".assertIsNotChecked()
    }

    @Test
    fun `subtask added after the checked subtasks goes before them`() {
        setSorting(ListItemSort.AUTO_SORT_BY_CHECKED)
        listManager.changeIsChild(1, true)
        listManager.changeIsChild(2, true)
        listManager.changeIsChild(3, true)
        listManager.changeChecked(1, checked = true) // B, moves after D

        listManager.add(4) // After B, the last subtask

        items.assertOrder("A", "C", "D", "", "B", "E", "F")
        "A".assertChildren("C", "D", "", "B")
    }

    @Test
    fun `unchecked subtask dragged among the checked ones goes back before them`() {
        setSorting(ListItemSort.AUTO_SORT_BY_CHECKED)
        listManager.changeIsChild(1, true)
        listManager.changeIsChild(2, true)
        listManager.changeIsChild(3, true)
        listManager.changeChecked(2, checked = true) // C, moves after D
        listManager.changeChecked(2, checked = true) // D, the most recent, before C

        listItemDragCallback.simulateDrag(1, 3, 1) // B after D, among the checked ones

        items.assertOrder("A", "B", "D", "C", "E", "F")
        "A".assertChildren("B", "D", "C")
    }

    @Test
    fun `checked subtask dragged among the unchecked ones goes back after them`() {
        setSorting(ListItemSort.AUTO_SORT_BY_CHECKED)
        listManager.changeIsChild(1, true)
        listManager.changeIsChild(2, true)
        listManager.changeIsChild(3, true)
        listManager.changeChecked(1, checked = true) // B, moves after D

        listItemDragCallback.simulateDrag(3, 1, 1) // B back on top

        items.assertOrder("A", "C", "D", "B", "E", "F")
        "A".assertChildren("C", "D", "B")
    }

    @Test
    fun `drop sorted back before the checked subtasks is still told when the list shows it`() {
        setSorting(ListItemSort.AUTO_SORT_BY_CHECKED)
        listManager.changeIsChild(1, true)
        listManager.changeIsChild(2, true)
        listManager.changeIsChild(3, true)
        listManager.changeChecked(2, checked = true) // C, moves after D
        var committed = false
        listItemDragCallback.reset()
        commitCallbacks.clear()

        listItemDragCallback.move(1, 3) { committed = true } // B among the checked ones
        listItemDragCallback.onDragEnd() // B sorted back: a second list is submitted

        // The adapter only calls the callback of the last list submitted
        assertEquals(2, commitCallbacks.size)
        commitCallbacks.last()!!.run()
        assertTrue(committed)
        items.assertOrder("A", "D", "B", "C", "E", "F")
    }

    @Test
    fun `checked child does not move without auto-sort`() {
        setSorting(ListItemSort.NO_AUTO_SORT)
        listManager.changeIsChild(1, true)
        listManager.changeIsChild(2, true)

        listManager.changeChecked(1, checked = true)

        items.assertOrder("A", "B", "C", "D", "E", "F")
        "A".assertChildren("B", "C")
    }

    // endregion
}

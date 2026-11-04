package com.klaver.notes.recyclerview.listmanager

import com.klaver.notes.presentation.view.note.listitem.printList
import com.klaver.notes.presentation.viewmodel.preference.ListItemSort
import com.klaver.notes.test.assertOrder
import com.klaver.notes.test.assertSize
import com.klaver.notes.test.createListItem
import com.klaver.notes.test.simulateDrag
import com.klaver.notes.utils.changehistory.ListMoveChange
import org.junit.Test

class ListManagerMoveTest : ListManagerTestBase() {

    // region move

    // A drop moves the item once, over several items: no step-by-step swaps while dragging

    @Test
    fun `drop parent with children down past a parent and its subtasks`() {
        setSorting(ListItemSort.NO_AUTO_SORT)
        listManager.changeIsChild(1, true, false)
        listManager.changeIsChild(3, true, false)
        listManager.changeIsChild(4, true, false)
        items.printList("Before")

        // A (B) dropped after C (D, E): to the last subtask of C
        listItemDragCallback.reset()
        listItemDragCallback.move(0, 4)
        listItemDragCallback.onDragEnd()

        items.assertOrder("C", "D", "E", "A", "B", "F")
        "C".assertChildren("D", "E")
        "A".assertChildren("B")
    }

    @Test
    fun `drop parent with children up past several parents`() {
        setSorting(ListItemSort.NO_AUTO_SORT)
        listManager.changeIsChild(5, true, false)
        items.printList("Before")

        // E (F) dropped before B
        listItemDragCallback.reset()
        listItemDragCallback.move(4, 1)
        listItemDragCallback.onDragEnd()

        items.assertOrder("A", "E", "F", "B", "C", "D")
        "E".assertChildren("F")
        "A".assertIsParent()
        "B".assertIsParent()
    }

    @Test
    fun `drop parent without children at the bottom`() {
        setSorting(ListItemSort.NO_AUTO_SORT)

        listItemDragCallback.reset()
        listItemDragCallback.move(0, 5)
        listItemDragCallback.onDragEnd()

        items.assertOrder("B", "C", "D", "E", "F", "A")
    }

    @Test
    fun `move parent without children`() {
        setSorting(ListItemSort.NO_AUTO_SORT)
        listItemDragCallback.simulateDrag(3, 1, 1)

        items.assertOrder("A", "D", "B")
    }

    @Test
    fun `move parent with children into other parent above`() {
        setSorting(ListItemSort.NO_AUTO_SORT)
        listManager.changeIsChild(1, true, false)
        listManager.changeIsChild(2, true, false)
        listManager.changeIsChild(4, true, false)
        items.printList("Before")

        listItemDragCallback.simulateDrag(3, 2, "D".itemCount)
        items.printList("After move 3 to 2")

        items.assertOrder("A", "B", "D", "E", "C", "F")
        "A".assertChildren("B", "D", "E", "C")
        "D".assertIsChild()
    }

    @Test
    fun `move parent with children into other parent below`() {
        setSorting(ListItemSort.NO_AUTO_SORT)
        listManager.changeIsChild(1, true, false)
        listManager.changeIsChild(2, true, false)
        listManager.changeIsChild(4, true, false)
        items.printList("Before")

        listItemDragCallback.simulateDrag(0, 1, "A".itemCount)
        items.printList("After move 3 to 2")

        items.assertOrder("D", "A", "B", "C", "E", "F")
        "A".assertIsChild()
        "D".assertChildren("A", "B", "C", "E")
    }

    @Test
    fun `move parent below child of other parent`() {
        setSorting(ListItemSort.NO_AUTO_SORT)
        listManager.changeIsChild(3, true, false)
        listManager.changeIsChild(4, true, false)
        items.printList("Before")

        listItemDragCallback.simulateDrag(0, 4, 1)

        items.assertOrder("B", "C", "D", "E", "A", "F")
        "A".assertIsParent()
        "C".assertChildren("D", "E")
    }

    @Test
    fun `move parent with children to bottom`() {
        setSorting(ListItemSort.NO_AUTO_SORT)
        listManager.changeIsChild(1, true, false)
        listManager.changeIsChild(2, true, false)
        items.printList("Before")

        val itemCount = "A".itemCount
        val positionTo = items.lastIndex - itemCount + 1
        listItemDragCallback.simulateDrag(0, positionTo, itemCount)
        items.printList("After move 0 to ${items.lastIndex}")

        items.assertOrder("D", "E", "F", "A", "B", "C")
        "A".assertChildren("B", "C")
        "D".assertChildren()
    }

    @Test
    fun `move parent with children to top`() {
        setSorting(ListItemSort.NO_AUTO_SORT)
        listManager.changeIsChild(1, true, false)
        listManager.changeIsChild(4, true, false)
        listManager.add(0, createListItem("G"))
        items.printList("Before")

        listItemDragCallback.simulateDrag(4, 0, "D".itemCount)
        items.printList("After move 4 to 0")

        items.assertOrder("D", "E", "G", "A", "B", "C", "F")
        "D".assertChildren("E")
        "A".assertChildren("B")
    }

    @Test
    fun `move child to other parent`() {
        setSorting(ListItemSort.NO_AUTO_SORT)
        listManager.changeIsChild(3, true, false)

        listItemDragCallback.simulateDrag(3, 1, 1)

        items.assertOrder("A", "D", "B", "C", "E", "F")
        "A".assertChildren("D")
    }

    @Test
    fun `move child above other child`() {
        setSorting(ListItemSort.NO_AUTO_SORT)
        listManager.changeIsChild(3, true, false)
        listManager.changeIsChild(4, true, false)
        listManager.changeIsChild(5, true, false)

        listItemDragCallback.simulateDrag(5, 3, 1)

        items.assertOrder("A", "B", "C", "F", "D", "E")
        "C".assertChildren("F", "D", "E")
    }

    @Test
    fun `move child to top`() {
        setSorting(ListItemSort.NO_AUTO_SORT)
        listManager.changeIsChild(3, true, false)

        listItemDragCallback.simulateDrag(3, 0, 1)

        items.assertOrder("D", "A", "B", "C", "E", "F")
        "D".assertIsParent()
        "C".assertChildren()
    }

    @Test
    fun `dont move parent into own children`() {
        setSorting(ListItemSort.NO_AUTO_SORT)
        listManager.changeIsChild(3, true)
        listManager.changeIsChild(4, true)

        listItemDragCallback.simulateDrag(2, 3, 1)

        "C".assertChildren("D", "E")
        items.assertOrder("A", "B", "C", "D", "E", "F")
    }

    // endregion

    // region undoMove

    @Test
    fun `setState parent without children`() {
        setSorting(ListItemSort.NO_AUTO_SORT)
        listItemDragCallback.simulateDrag(1, 4, "B".itemCount)
        val itemsBeforeMove = (changeHistory.lookUp() as ListMoveChange).oldValue

        listManager.setState(itemsBeforeMove)

        items.assertOrder("A", "B", "C", "D", "E", "F")
    }

    @Test
    fun `setState parent with children into other parent`() {
        setSorting(ListItemSort.NO_AUTO_SORT)
        listManager.changeIsChild(2, true, false)
        listItemDragCallback.simulateDrag(1, 3, "B".itemCount)
        val itemsBeforeMove = (changeHistory.lookUp() as ListMoveChange).oldValue

        listManager.setState(itemsBeforeMove)

        items.assertOrder("A", "B", "C", "D", "E", "F")
        "B".assertChildren("C")
        "D".assertChildren()
    }

    @Test
    fun `setState move parent with children to bottom`() {
        setSorting(ListItemSort.NO_AUTO_SORT)
        listManager.changeIsChild(1, true, false)
        listManager.changeIsChild(2, true, false)
        val itemCount = "A".itemCount
        listItemDragCallback.simulateDrag(0, items.lastIndex - itemCount, itemCount)
        items.printList("After move 0 to ${items.lastIndex}")
        val itemsBeforeMove = (changeHistory.lookUp() as ListMoveChange).oldValue

        listManager.setState(itemsBeforeMove)

        items.assertOrder("A", "B", "C", "D", "E", "F")
        "A".assertChildren("B", "C")
        "F".assertChildren()
    }

    @Test
    fun `setState parent with children to top`() {
        setSorting(ListItemSort.NO_AUTO_SORT)
        listManager.changeIsChild(1, true, false)
        listManager.changeIsChild(4, true, false)
        items.printList("Before")
        listItemDragCallback.simulateDrag(3, 0, "D".itemCount)
        items.printList("After move 3 to 0")
        val itemsBeforeMove = (changeHistory.lookUp() as ListMoveChange).oldValue

        listManager.setState(itemsBeforeMove)

        items.assertOrder("A", "B", "C", "D", "E", "F")
        "A".assertChildren("B")
        "D".assertChildren("E")
    }

    @Test
    fun `setState child to other parent`() {
        setSorting(ListItemSort.NO_AUTO_SORT)
        listManager.changeIsChild(3, true, false)
        listItemDragCallback.simulateDrag(3, 1, 1)
        val itemsBeforeMove = (changeHistory.lookUp() as ListMoveChange).oldValue

        listManager.setState(itemsBeforeMove)

        items.assertOrder("A", "B", "C", "D", "E", "F")
        "C".assertChildren("D")
        "A".assertChildren()
    }

    @Test
    fun `setState child above other child`() {
        setSorting(ListItemSort.NO_AUTO_SORT)
        listManager.changeIsChild(3, true, false)
        listManager.changeIsChild(4, true, false)
        listManager.changeIsChild(5, true, false)
        items.printList("Before")
        listItemDragCallback.simulateDrag(5, 3, 1)
        items.printList("After move 5 to 3")
        val itemsBeforeMove = (changeHistory.lookUp() as ListMoveChange).oldValue

        listManager.setState(itemsBeforeMove)

        items.assertOrder("A", "B", "C", "D", "E", "F")
        "C".assertChildren("D", "E", "F")
    }

    @Test
    fun `setState child to top`() {
        setSorting(ListItemSort.NO_AUTO_SORT)
        listManager.changeIsChild(3, true, false)
        listItemDragCallback.simulateDrag(3, 0, 1)
        val itemsBeforeMove = (changeHistory.lookUp() as ListMoveChange).oldValue

        listManager.setState(itemsBeforeMove)

        items.assertOrder("A", "B", "C", "D", "E", "F")
        "C".assertChildren("D")
    }

    // endregion

    // region finishMove

    @Test
    fun `finishMove parent without children`() {
        setSorting(ListItemSort.NO_AUTO_SORT)
        listItemDragCallback.simulateDrag(3, 1, "D".itemCount)

        items.assertOrder("A", "D", "B")
    }

    @Test
    fun `finishMove parent with children into other parent`() {
        setSorting(ListItemSort.NO_AUTO_SORT)
        listManager.changeIsChild(1, true, false)
        listManager.changeIsChild(2, true, false)
        listManager.changeIsChild(5, true, false)
        items.printList("Before")

        listItemDragCallback.simulateDrag(4, 2, "E".itemCount)
        items.printList("After move 4 to 2")

        items.assertOrder("A", "B", "E", "F", "C", "D")
        "A".assertChildren("B", "E", "F", "C")
        "D".assertChildren()
    }

    @Test
    fun `finishMove parent with children into other parent with auto-sort enabled`() {
        setSorting(ListItemSort.AUTO_SORT_BY_CHECKED)
        listManager.changeIsChild(1, true, false)
        listManager.changeIsChild(2, true, false)
        listManager.changeIsChild(5, true, false)
        items.printList("Before")

        // TODO: parents cant be moved into other parents' children yet
        listItemDragCallback.simulateDrag(4, 2, "E".itemCount)
        items.printList("After move 4 to 2")

        items.assertOrder("A", "B", "E", "F", "C", "D")
        "A".assertChildren("B", "E", "F", "C")
        "D".assertChildren()
    }

    @Test
    fun `finishMove parent with children to bottom`() {
        setSorting(ListItemSort.NO_AUTO_SORT)
        listManager.changeIsChild(1, true, false)
        listManager.changeIsChild(2, true, false)
        items.printList("Before")

        val itemCount = "A".itemCount
        listItemDragCallback.simulateDrag(0, items.lastIndex - itemCount + 1, itemCount)
        items.printList("After move 0 to ${items.lastIndex}")
        items.assertOrder("D", "E", "F", "A", "B", "C")
        "A".assertChildren("B", "C")
        "D".assertChildren()
    }

    @Test
    fun `finishMove parent with children to top`() {
        setSorting(ListItemSort.NO_AUTO_SORT)
        listManager.changeIsChild(1, true, false)
        listManager.changeIsChild(4, true, false)
        listManager.changeIsChild(5, true, false)
        items.printList("Before")

        listItemDragCallback.simulateDrag(3, 0, "D".itemCount)
        items.printList("After move 3 to 0")

        items.assertOrder("D", "E", "F", "A", "B", "C")
        "D".assertChildren("E", "F")
        "A".assertChildren("B")
    }

    @Test
    fun `finishMove child to other parent`() {
        setSorting(ListItemSort.NO_AUTO_SORT)
        listManager.changeIsChild(3, true, false)

        listItemDragCallback.simulateDrag(3, 1, "D".itemCount)

        items.assertOrder("A", "D", "B", "C", "E", "F")
        "A".assertChildren("D")
    }

    @Test
    fun `finishMove child above other child`() {
        setSorting(ListItemSort.NO_AUTO_SORT)
        listManager.changeIsChild(3, true, false)
        listManager.changeIsChild(4, true, false)
        listManager.changeIsChild(5, true, false)

        listItemDragCallback.simulateDrag(5, 3, "F".itemCount)

        items.assertOrder("A", "B", "C", "F", "D", "E")
        "C".assertChildren("F", "D", "E")
    }

    @Test
    fun `finishMove child to top`() {
        setSorting(ListItemSort.NO_AUTO_SORT)
        listManager.changeIsChild(3, true, false)

        listItemDragCallback.simulateDrag(3, 0, "D".itemCount)

        items.assertOrder("D", "A", "B", "C", "E", "F")
        "D".assertIsParent()
        "C".assertChildren()
    }

    @Test
    fun `finishMove drag child to end of list`() {
        setSorting(ListItemSort.AUTO_SORT_BY_CHECKED)
        listManager.changeIsChild(3, true)
        listItemDragCallback.simulateDrag(3, items.lastIndex, 1)
        items.assertOrder("A", "B", "C", "E", "F", "D")
    }

    @Test
    fun `finishMove drag child one below`() {
        setSorting(ListItemSort.AUTO_SORT_BY_CHECKED)
        listManager.changeIsChild(3, true)
        listItemDragCallback.simulateDrag(3, 4, 1)
        items.assertOrder("A", "B", "C", "E", "D", "F")
        "E".assertChildren("D")
    }

    @Test
    fun `finishMove last unchecked child from otherwise checked parent`() {
        setSorting(ListItemSort.NO_AUTO_SORT)
        listManager.changeIsChild(3, true, false)
        listManager.changeIsChild(4, true, false)
        listManager.changeChecked(3, true)

        listItemDragCallback.simulateDrag(4, 1, 1)

        items.assertOrder("A", "E", "B", "C", "D", "F")
        "A".assertChildren("E")
        "E".assertIsNotChecked()
        "C".assertChildren("D")
        "C".assertIsNotChecked()
        "D".assertIsChecked()
    }

    @Test
    fun `finishMove first unchecked child from otherwise checked parent`() {
        setSorting(ListItemSort.NO_AUTO_SORT)
        listManager.changeIsChild(3, true, false)
        listManager.changeIsChild(4, true, false)
        listManager.changeChecked(4, true)

        listItemDragCallback.simulateDrag(3, 1, 1)

        items.assertOrder("A", "D", "B", "C", "E", "F")
        "A".assertChildren("D")
        "D".assertIsNotChecked()
        "C".assertChildren("E")
        "C".assertIsNotChecked()
        "E".assertIsChecked()
    }

    @Test
    fun `finishMove unchecked child from otherwise checked parent with auto-sort`() {
        setSorting(ListItemSort.AUTO_SORT_BY_CHECKED)
        listManager.changeIsChild(3, true, false)
        listManager.changeIsChild(4, true, false)
        listManager.changeIsChild(5, true, false)
        listManager.changeChecked(3, true) // D, moves after F
        listManager.changeChecked(4, true) // F, the most recent, before D

        listItemDragCallback.simulateDrag(3, 0, 1) // E

        items.assertOrder("E", "A", "B", "C", "F", "D")
        itemsChecked!!.assertSize(0)
        "C".assertChildren("F", "D")
        "C".assertIsNotChecked()
        "E".assertIsNotChecked()
    }

    @Test
    fun `finishMove unchecked child into checked parent`() {
        setSorting(ListItemSort.NO_AUTO_SORT)
        listManager.changeIsChild(1, true, false)
        listManager.changeIsChild(4, true, false)
        listManager.changeChecked(4, true)

        listItemDragCallback.simulateDrag(1, 4, 1)

        items.assertOrder("A", "C", "D", "E", "B")
        "D".assertChildren("E", "B")
        "D".assertIsNotChecked()
        "E".assertIsChecked()
        "B".assertIsNotChecked()
    }

    @Test
    fun `finishMove parent with child below other parent keeps it parent`() {
        setSorting(ListItemSort.NO_AUTO_SORT)
        listManager.changeIsChild(1, true, false)

        listItemDragCallback.simulateDrag(0, 2, "A".itemCount)

        items.assertOrder("C", "D", "A", "B", "E")
        "D".assertChildren()
        "A".assertIsParent()
        "A".assertChildren("B")
    }

    @Test
    fun `finishMove child to same position as before`() {
        setSorting(ListItemSort.NO_AUTO_SORT)
        listManager.changeIsChild(1, true, false)

        listItemDragCallback.reset()
        listItemDragCallback.move(1, 2)
        listItemDragCallback.move(2, 1)
        listItemDragCallback.onDragEnd()

        items.assertOrder("A", "B", "C", "D", "E", "F")
        "A".assertChildren("B")
    }

    @Test
    fun `finishMove unchecked child moved below checked child goes back above it with auto-sort`() {
        setSorting(ListItemSort.AUTO_SORT_BY_CHECKED)
        listManager.changeIsChild(1, true, false)
        listManager.changeIsChild(2, true, false)
        listManager.changeChecked(2, true)

        listItemDragCallback.simulateDrag(1, 2, 1)

        items.assertOrder("A", "B", "C", "D")
        itemsChecked!!.assertSize(0)
        "A".assertChildren("B", "C")
        "A".assertIsNotChecked()
        "C".assertIsChecked()
        "B".assertIsNotChecked()
    }

    // endregion

    // region indent while dragging

    private fun dragIndented(from: Int, to: Int, indented: Boolean) {
        val stateBefore = listManager.getState(selectedPos = from)
        val item = listManager.getItem(from)
        val parentBefore = if (item.isChild) listManager.findParent(item)?.second else null
        val (position, count) = listManager.move(from, to)
        listManager.finishMove(position, count, parentBefore, stateBefore, true, indented)
    }

    @Test
    fun `subtask dropped unindented after its task's last subtask becomes a task`() {
        setSorting(ListItemSort.AUTO_SORT_BY_CHECKED)
        listManager.changeIsChild(1, true)
        listManager.changeIsChild(2, true) // A > B, C

        dragIndented(1, 2, indented = false) // B after C

        items.assertOrder("A", "C", "B", "D", "E", "F")
        "A".assertChildren("C")
        "B".assertIsParent()
    }

    @Test
    fun `task dropped indented after a task becomes its subtask`() {
        setSorting(ListItemSort.AUTO_SORT_BY_CHECKED)

        dragIndented(5, 3, indented = true) // F after C

        items.assertOrder("A", "B", "C", "F", "D", "E")
        "C".assertChildren("F")
    }

    @Test
    fun `task with subtasks dropped indented stays a task`() {
        setSorting(ListItemSort.AUTO_SORT_BY_CHECKED)
        listManager.changeIsChild(1, true) // A > B

        dragIndented(0, 3, indented = true) // A, B after D

        items.assertOrder("C", "D", "A", "B", "E", "F")
        "A".assertChildren("B")
        "D".assertIsParent()
    }

    @Test
    fun `item dropped unindented among subtasks still becomes a subtask`() {
        setSorting(ListItemSort.AUTO_SORT_BY_CHECKED)
        listManager.changeIsChild(1, true)
        listManager.changeIsChild(2, true) // A > B, C

        dragIndented(3, 2, indented = false) // D between B and C

        items.assertOrder("A", "B", "D", "C", "E", "F")
        "A".assertChildren("B", "D", "C")
    }

    // endregion
}

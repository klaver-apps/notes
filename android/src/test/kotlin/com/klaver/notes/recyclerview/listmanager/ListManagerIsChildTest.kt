package com.klaver.notes.recyclerview.listmanager

import com.klaver.notes.presentation.view.note.listitem.isValidStructure
import com.klaver.notes.presentation.viewmodel.preference.ListItemSort
import com.klaver.notes.test.assert
import com.klaver.notes.test.assertOrder
import com.klaver.notes.test.assertSize
import com.klaver.notes.utils.changehistory.ListIsChildChange
import org.junit.Assert.assertTrue
import org.junit.Test

class ListManagerIsChildTest : ListManagerTestBase() {

    // region changeIsChild

    @Test
    fun `changeIsChild changes parent to child and pushes change`() {
        setSorting(ListItemSort.NO_AUTO_SORT)
        listManager.changeIsChild(1, isChild = true)

        items.assertOrder("A", "B")
        "A".assertChildren("B")
        (changeHistory.lookUp() as ListIsChildChange).assert(true, 1)
    }

    @Test
    fun `changeIsChild changes child to parent`() {
        setSorting(ListItemSort.NO_AUTO_SORT)
        listManager.changeIsChild(1, isChild = true)

        listManager.changeIsChild(1, isChild = false)

        "A".assertIsParent()
        "B".assertIsParent()
        (changeHistory.lookUp() as ListIsChildChange).assert(false, 1)
    }

    @Test
    fun `changeIsChild takes a subtask out of its task after the task and its subtasks`() {
        setSorting(ListItemSort.NO_AUTO_SORT)
        listManager.changeIsChild(1, true)
        listManager.changeIsChild(2, true)

        listManager.changeIsChild(1, isChild = false)

        items.assertOrder("A", "C", "B", "D", "E", "F")
        "A".assertChildren("C")
        "B".assertChildren()
        listOf("A", "C", "B", "D", "E", "F").forEachIndexed { order, body ->
            body.assertOrder(order)
        }
        (changeHistory.lookUp() as ListIsChildChange).assert(false, 1)
    }

    @Test
    fun `changeIsChild takes a subtask out of the middle of its task without the subtasks below it`() {
        setSorting(ListItemSort.NO_AUTO_SORT)
        listManager.changeIsChild(1, true)
        listManager.changeIsChild(2, true)
        listManager.changeIsChild(3, true)
        listManager.changeIsChild(4, true)

        listManager.changeIsChild(2, isChild = false)

        items.assertOrder("A", "B", "D", "E", "C", "F")
        "A".assertChildren("B", "D", "E")
        "C".assertChildren()
        assertTrue(items.isValidStructure())
    }

    @Test
    fun `changeIsChild leaves the checked subtasks to their task with auto-sort`() {
        setSorting(ListItemSort.AUTO_SORT_BY_CHECKED)
        listManager.changeIsChild(1, true)
        listManager.changeIsChild(2, true)
        listManager.changeIsChild(3, true)
        listManager.changeChecked(3, true)

        listManager.changeIsChild(1, isChild = false)

        // After the task and its checked subtasks, kept at its bottom
        items.assertOrder("A", "C", "D", "B", "E", "F")
        "A".assertChildren("C", "D")
        "B".assertChildren()
        "B".assertIsParent()
    }

    @Test
    fun `changeIsChild of the last subtask leaves it where it is, a task`() {
        setSorting(ListItemSort.NO_AUTO_SORT)
        listManager.changeIsChild(1, true)
        listManager.changeIsChild(2, true)

        listManager.changeIsChild(2, isChild = false)

        items.assertOrder("A", "B", "C", "D", "E", "F")
        "A".assertChildren("B")
        "C".assertChildren()
    }

    @Test
    fun `a subtask taken out of its task is undone and redone`() {
        setSorting(ListItemSort.NO_AUTO_SORT)
        listManager.changeIsChild(1, true)
        listManager.changeIsChild(2, true)
        listManager.changeIsChild(3, true)

        listManager.changeIsChild(1, isChild = false)
        changeHistory.undo()

        items.assertOrder("A", "B", "C", "D", "E", "F")
        "A".assertChildren("B", "C", "D")
        changeHistory.redo()
        items.assertOrder("A", "C", "D", "B", "E", "F")
        "A".assertChildren("C", "D")
        "B".assertChildren()
    }

    @Test
    fun `changeIsChild unchecks checked parent`() {
        setSorting(ListItemSort.NO_AUTO_SORT)
        listManager.changeIsChild(1, true)
        listManager.changeIsChild(2, true)
        listManager.changeChecked(1, true)
        listManager.changeChecked(2, true)

        listManager.changeIsChild(3, isChild = true)

        "A".assertChildren("B", "C", "D")
        "A".assertIsNotChecked()
        "D".assertIsNotChecked()
    }

    @Test
    fun `changeIsChild make unchecked parent child in otherwise checked parent with auto-sort`() {
        setSorting(ListItemSort.AUTO_SORT_BY_CHECKED)
        listManager.changeIsChild(1, true)
        listManager.changeIsChild(2, true)
        listManager.changeIsChild(3, true)
        listManager.changeChecked(1, true) // B, moves after D
        listManager.changeChecked(1, true) // C, the most recent, before B

        // D is now the first subtask: out of its task, it leaves the checked C and B to A, after
        // them
        listManager.changeIsChild(1, isChild = false)

        items.assertOrder("A", "C", "B", "D", "E", "F")
        itemsChecked!!.assertSize(0)
        "A".assertChildren("C", "B")
        "D".assertChildren()
        "D".assertIsNotChecked()
    }

    // endregion

}

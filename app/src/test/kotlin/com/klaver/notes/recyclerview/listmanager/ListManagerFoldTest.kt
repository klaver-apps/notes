package com.klaver.notes.recyclerview.listmanager

import com.klaver.notes.presentation.viewmodel.preference.ListItemSort
import com.klaver.notes.test.assertOrder
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** A task folded over its subtasks ([com.klaver.notes.data.model.ListItem.collapsed]). */
class ListManagerFoldTest : ListManagerTestBase() {

    /** "A" with the subtasks "B" and "C", folded. */
    private fun foldedTask() {
        setSorting(ListItemSort.AUTO_SORT_BY_CHECKED)
        listManager.changeIsChild(1, isChild = true)
        listManager.changeIsChild(2, isChild = true)
        items["A"].collapsed = true
    }

    @Test
    fun `a subtask added to a folded task unfolds it`() {
        foldedTask()

        listManager.add(2)

        "A".assertChildren("B", "", "C")
        assertFalse(items["A"].collapsed)
    }

    @Test
    fun `an item indented under a folded task unfolds it`() {
        foldedTask()

        listManager.changeIsChild(3, isChild = true)

        "A".assertChildren("B", "C", "D")
        assertFalse(items["A"].collapsed)
    }

    @Test
    fun `a task added after a folded task goes after its subtasks and keeps it folded`() {
        foldedTask()

        listManager.addAfterSubtasks(0)

        items.assertOrder("A", "B", "C", "", "D", "E", "F")
        "A".assertChildren("B", "C")
        "".assertIsParent()
        assertTrue(items["A"].collapsed)
    }

    @Test
    fun `undo and redo keep the tasks folded as they are`() {
        setSorting(ListItemSort.AUTO_SORT_BY_CHECKED)
        listManager.changeIsChild(1, isChild = true)
        items["A"].collapsed = true

        changeHistory.undo()
        assertTrue(items["A"].collapsed)
        items["A"].collapsed = false
        changeHistory.redo()

        "A".assertChildren("B")
        assertFalse(items["A"].collapsed)
    }
}

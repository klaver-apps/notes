package com.klaver.notes.recyclerview.listmanager

import com.klaver.notes.presentation.viewmodel.preference.ListItemSort
import com.klaver.notes.test.assert
import com.klaver.notes.test.assertOrder
import com.klaver.notes.test.assertSize
import com.klaver.notes.utils.changehistory.ListIsChildChange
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
    fun `changeIsChild adds all child items when item becomes a parent`() {
        setSorting(ListItemSort.NO_AUTO_SORT)
        listManager.changeIsChild(1, true)
        listManager.changeIsChild(2, true)

        listManager.changeIsChild(1, isChild = false)

        "A".assertChildren()
        "B".assertChildren("C")
        (changeHistory.lookUp() as ListIsChildChange).assert(false, 1)
    }

    @Test
    fun `changeIsChild leaves the checked subtasks to their task with auto-sort`() {
        setSorting(ListItemSort.AUTO_SORT_BY_CHECKED)
        listManager.changeIsChild(1, true)
        listManager.changeIsChild(2, true)
        listManager.changeIsChild(3, true)
        listManager.changeChecked(3, true)

        listManager.changeIsChild(1, isChild = false)

        items.assertOrder("A", "D", "B", "C", "E", "F")
        "A".assertChildren("D")
        "B".assertChildren("C")
        "B".assertIsParent()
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

        // D is now the first child: as a parent it leaves the checked B and C to A, after them
        listManager.changeIsChild(1, isChild = false)

        items.assertOrder("A", "C", "B", "D", "E", "F")
        itemsChecked!!.assertSize(0)
        "A".assertChildren("C", "B")
        "D".assertChildren()
        "D".assertIsNotChecked()
    }

    // endregion

}

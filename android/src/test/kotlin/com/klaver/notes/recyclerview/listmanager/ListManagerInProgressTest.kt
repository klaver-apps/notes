package com.klaver.notes.recyclerview.listmanager

import com.klaver.notes.data.model.ListItem
import com.klaver.notes.presentation.view.note.listitem.toMutableList
import com.klaver.notes.presentation.viewmodel.preference.ListItemSort
import com.klaver.notes.test.assertOrder
import com.klaver.notes.test.assertOrderValues
import com.klaver.notes.utils.changehistory.ListInProgressChange
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The state "in progress" of an item (`design/listes-en-cours-plan.md`): the long press on the box
 * ([com.klaver.notes.presentation.view.note.listitem.ListManager.cycleInProgress]) and what
 * unchecking does to it. Ported to the computer (`desktop/.../editor/list/`).
 */
class ListManagerInProgressTest : ListManagerTestBase() {

    private val String.item: ListItem
        get() = findItem { it.body == this }!!

    private fun String.assertNotStarted() {
        assertFalse("$this checked", item.checked)
        assertNull("$this started", item.startedTimestamp)
        assertNull("$this checked at", item.checkedTimestamp)
    }

    private fun String.assertInProgress() {
        assertTrue("$this in progress", item.inProgress)
        assertNull("$this checked at", item.checkedTimestamp)
    }

    private fun String.startedAt(time: Long) {
        item.startedTimestamp = time
    }

    private fun positionOf(body: String) = items.indexOfFirst { it.body == body }

    private fun checkedPositionOf(body: String) =
        itemsChecked!!.toMutableList().indexOfFirst { it.body == body }

    private fun withSubtasks() {
        listManager.changeIsChild(1, true)
        listManager.changeIsChild(2, true)
    }

    // region Long press

    @Test
    fun `long press on a task not started puts it in progress`() {
        for (sorting in ListItemSort.entries) {
            setSorting(sorting)
            val before = System.currentTimeMillis()

            listManager.cycleInProgress(0)

            "A".assertInProgress()
            assertTrue("A".item.startedTimestamp!! >= before)
            "A".assertIsNotChecked()
            items.assertOrder("A", "B", "C", "D", "E", "F")
        }
    }

    @Test
    fun `long press on an item in progress sets it back to not started`() {
        setSorting(ListItemSort.NO_AUTO_SORT)
        listManager.cycleInProgress(0)

        listManager.cycleInProgress(0)

        "A".assertNotStarted()
    }

    @Test
    fun `long press on a checked item sets it back to not started`() {
        setSorting(ListItemSort.NO_AUTO_SORT)
        "A".startedAt(500)
        listManager.changeChecked(0, true)

        listManager.cycleInProgress(0)

        "A".assertNotStarted()
    }

    @Test
    fun `long press on a checked task in the checked section sets it and its subtasks back`() {
        setSorting(ListItemSort.AUTO_SORT_BY_CHECKED)
        withSubtasks()
        "A".startedAt(500)
        "B".startedAt(600)
        listManager.changeChecked(0, true)
        assertEquals(0, checkedPositionOf("A"))

        listManager.cycleInProgress(0, inCheckedList = true)

        "A".assertNotStarted()
        "B".assertNotStarted()
        "C".assertNotStarted()
        assertEquals(0, itemsChecked!!.size())
        "A".assertChildren("B", "C")
        items.assertOrder("A", "B", "C", "D", "E", "F")
    }

    @Test
    fun `long press on a task touches only the task`() {
        setSorting(ListItemSort.NO_AUTO_SORT)
        withSubtasks()

        listManager.cycleInProgress(0)

        "A".assertInProgress()
        "B".assertNotStarted()
        "C".assertNotStarted()
    }

    @Test
    fun `long press on a subtask touches only the subtask`() {
        setSorting(ListItemSort.AUTO_SORT_BY_CHECKED)
        withSubtasks()

        listManager.cycleInProgress(positionOf("B"))

        "B".assertInProgress()
        "A".assertNotStarted()
        "C".assertNotStarted()
    }

    @Test
    fun `long press on a checked subtask sets it back and unchecks its checked task`() {
        setSorting(ListItemSort.AUTO_SORT_BY_CHECKED)
        withSubtasks()
        "A".startedAt(500)
        listManager.changeChecked(0, true)

        listManager.cycleInProgress(checkedPositionOf("B"), inCheckedList = true)

        "B".assertNotStarted()
        // Unchecked because of its subtask, not with its box: not started
        "A".assertIsNotChecked()
        assertNull("A".item.startedTimestamp)
        assertNull("A".item.shownInProgressSince)
        "C".assertIsChecked()
        "A".assertChildren("B", "C")
    }

    @Test
    fun `several items in progress at once`() {
        setSorting(ListItemSort.NO_AUTO_SORT)
        listManager.cycleInProgress(0)
        listManager.cycleInProgress(2)
        listManager.cycleInProgress(5)

        assertEquals(listOf("A", "C", "F"), items.filter { it.inProgress }.map { it.body })
    }

    // endregion

    // region The box

    @Test
    fun `checking an item in progress keeps when it was started`() {
        setSorting(ListItemSort.NO_AUTO_SORT)
        "A".startedAt(500)

        listManager.changeChecked(0, true)

        "A".assertIsChecked()
        assertEquals(500L, "A".item.startedTimestamp)
        assertFalse("A".item.inProgress)
    }

    @Test
    fun `unchecking an item with its box sets it back to to do`() {
        for (sorting in ListItemSort.entries) {
            setSorting(sorting)
            "A".startedAt(500)
            listManager.changeChecked(0, true)

            val inCheckedList = itemsChecked != null
            val position = if (inCheckedList) checkedPositionOf("A") else 0
            listManager.changeChecked(position, false, inCheckedList = inCheckedList)

            "A".assertNotStarted()
            items.assertOrder("A", "B", "C", "D", "E", "F")
        }
    }

    @Test
    fun `unchecking an item never started leaves it to do`() {
        setSorting(ListItemSort.NO_AUTO_SORT)
        listManager.changeChecked(0, true)

        listManager.changeChecked(0, false)

        "A".assertNotStarted()
    }

    @Test
    fun `touching an item in progress checks it`() {
        setSorting(ListItemSort.AUTO_SORT_BY_CHECKED_TIMESTAMP)
        listManager.cycleInProgress(1)

        listManager.changeChecked(1, true)

        "B".assertIsChecked()
        assertFalse("B".item.inProgress)
        assertNotNull("B".item.startedTimestamp)
    }

    @Test
    fun `unchecking a task sets it and its subtasks back to to do`() {
        for (sorting in ListItemSort.entries) {
            setSorting(sorting)
            withSubtasks()
            "A".startedAt(500)
            "B".startedAt(600)
            listManager.changeChecked(0, true)

            val inCheckedList = itemsChecked != null
            listManager.changeChecked(0, false, inCheckedList = inCheckedList)

            "A".assertNotStarted()
            "B".assertNotStarted()
            "C".assertNotStarted()
        }
    }

    @Test
    fun `unchecking a subtask of a checked task sets it and its task back to to do`() {
        for (sorting in ListItemSort.entries) {
            for (taskStarted in listOf(500L, null)) {
                setSorting(sorting)
                withSubtasks()
                "A".item.startedTimestamp = taskStarted
                "B".startedAt(600)
                listManager.changeChecked(0, true)

                val inCheckedList = itemsChecked != null
                val position = if (inCheckedList) checkedPositionOf("B") else positionOf("B")
                listManager.changeChecked(position, false, inCheckedList = inCheckedList)

                "B".assertNotStarted()
                "A".assertIsNotChecked()
                assertNull("A".item.startedTimestamp)
                assertNull("A".item.shownInProgressSince)
                "C".assertIsChecked()
            }
        }
    }

    @Test
    fun `unchecking a subtask leaves its task shown in progress by another subtask in progress`() {
        for (sorting in ListItemSort.entries) {
            setSorting(sorting)
            withSubtasks()
            listManager.changeChecked(positionOf("B"), true)
            listManager.cycleInProgress(positionOf("C"))
            val cStarted = "C".item.startedTimestamp!!

            listManager.changeChecked(positionOf("B"), false)

            "B".assertNotStarted()
            "C".assertInProgress()
            // Nothing saved on the task: shown in progress by C only
            assertNull("A".item.startedTimestamp)
            assertEquals(cStarted, "A".item.shownInProgressSince)
        }
    }

    @Test
    fun `uncheck all sets the items back to not started`() {
        for (sorting in ListItemSort.entries) {
            setSorting(sorting)
            withSubtasks()
            "A".startedAt(500)
            "D".startedAt(600)
            listManager.changeChecked(positionOf("D"), true)
            listManager.changeChecked(0, true)
            "E".startedAt(700)

            listManager.changeCheckedForAll(false)

            "A".assertNotStarted()
            "B".assertNotStarted()
            "D".assertNotStarted()
            // Not checked: stays in progress
            "E".assertInProgress()
        }
    }

    // endregion

    // region A task shown in progress by its subtasks

    @Test
    fun `a task is shown in progress while one of its subtasks is`() {
        setSorting(ListItemSort.NO_AUTO_SORT)
        withSubtasks()
        assertNull("A".item.shownInProgressSince)

        listManager.cycleInProgress(positionOf("B"))
        val bStarted = "B".item.startedTimestamp!!

        // Nothing saved on the task
        assertNull("A".item.startedTimestamp)
        assertFalse("A".item.inProgress)
        assertEquals(bStarted, "A".item.shownInProgressSince)
        // Since the earliest one
        "C".startedAt(600)
        assertEquals(600L, "A".item.shownInProgressSince)

        listManager.cycleInProgress(positionOf("C"))
        assertEquals(bStarted, "A".item.shownInProgressSince)
        listManager.changeChecked(positionOf("B"), true)
        // No subtask in progress any more
        assertNull("A".item.shownInProgressSince)
    }

    @Test
    fun `a task in progress is shown since the earliest of its time and its subtasks'`() {
        setSorting(ListItemSort.NO_AUTO_SORT)
        withSubtasks()
        "A".startedAt(700)
        "B".startedAt(600)
        assertEquals(600L, "A".item.shownInProgressSince)
        "B".startedAt(900)
        assertEquals(700L, "A".item.shownInProgressSince)
        // Its own gesture: back to not started, still shown in progress by B
        listManager.cycleInProgress(0)
        assertNull("A".item.startedTimestamp)
        assertEquals(900L, "A".item.shownInProgressSince)
    }

    @Test
    fun `a checked task is not shown in progress`() {
        setSorting(ListItemSort.NO_AUTO_SORT)
        withSubtasks()
        "A".startedAt(700)
        listManager.changeChecked(0, true)
        // Its subtasks are checked with it, their start kept
        assertNull("A".item.shownInProgressSince)
    }

    // endregion

    // region A subtask in progress goes up to the top of its task (with auto-sort)

    /** A > B, C, D, E: four subtasks. */
    private fun fourSubtasks() {
        (1..4).forEach { listManager.changeIsChild(it, true) }
    }

    private fun children() = "A".item.children.map { it.body }

    @Test
    fun `a subtask put in progress goes up to the top of its task`() {
        for (sorting in
            listOf(
                ListItemSort.AUTO_SORT_BY_CHECKED,
                ListItemSort.AUTO_SORT_BY_CHECKED_TIMESTAMP,
            )) {
            setSorting(sorting)
            fourSubtasks()

            listManager.cycleInProgress(positionOf("D"))

            assertEquals(listOf("D", "B", "C", "E"), children())
            items.assertOrder("A", "D", "B", "C", "E", "F")
            items.assertOrderValues(0, 1, 2, 3, 4, 5)
            // Another one: after it, the subtasks in progress keep their order
            listManager.cycleInProgress(positionOf("E"))
            assertEquals(listOf("D", "E", "B", "C"), children())
            // Set back to to do: below those still in progress
            listManager.cycleInProgress(positionOf("D"))
            assertEquals(listOf("E", "D", "B", "C"), children())
            // Checked: at the bottom
            listManager.changeChecked(positionOf("E"), true)
            assertEquals(listOf("D", "B", "C", "E"), children())
        }
    }

    @Test
    fun `without auto-sort a subtask in progress stays where it is`() {
        setSorting(ListItemSort.NO_AUTO_SORT)
        fourSubtasks()

        listManager.cycleInProgress(positionOf("D"))

        assertEquals(listOf("B", "C", "D", "E"), children())
    }

    @Test
    fun `undo the long press puts the subtask back in its place`() {
        setSorting(ListItemSort.AUTO_SORT_BY_CHECKED)
        fourSubtasks()
        listManager.cycleInProgress(positionOf("D"))

        changeHistory.undo()

        assertEquals(listOf("B", "C", "D", "E"), children())
        items.assertOrder("A", "B", "C", "D", "E", "F")
    }

    // endregion

    // region A task whose last subtask in progress stops being so goes back to to do

    @Test
    fun `a task goes back to to do when its last subtask in progress is set back`() {
        for (sorting in ListItemSort.entries) {
            setSorting(sorting)
            withSubtasks()
            "A".startedAt(500)
            "B".startedAt(600)
            "C".startedAt(700)

            listManager.cycleInProgress(positionOf("B"))
            // C still in progress: the task too
            assertEquals(500L, "A".item.startedTimestamp)
            listManager.cycleInProgress(positionOf("C"))

            "A".assertNotStarted()
            assertNull("A".item.shownInProgressSince)
        }
    }

    @Test
    fun `a task goes back to to do when its last subtask in progress is checked`() {
        for (sorting in ListItemSort.entries) {
            setSorting(sorting)
            withSubtasks()
            "A".startedAt(500)
            "B".startedAt(600)

            listManager.changeChecked(positionOf("B"), true)

            "A".assertNotStarted()
        }
    }

    @Test
    fun `a task in progress without subtasks in progress before stays in progress`() {
        setSorting(ListItemSort.AUTO_SORT_BY_CHECKED)
        withSubtasks()
        "A".startedAt(500)

        // B was not in progress: nothing changes for the task
        listManager.changeChecked(positionOf("B"), true)

        assertEquals(500L, "A".item.startedTimestamp)
    }

    // endregion

    // region History

    @Test
    fun `undo and redo the long press`() {
        setSorting(ListItemSort.AUTO_SORT_BY_CHECKED)
        listManager.cycleInProgress(0)
        val started = "A".item.startedTimestamp
        listManager.changeChecked(0, true)
        listManager.cycleInProgress(0, inCheckedList = true)
        "A".assertNotStarted()

        changeHistory.undo()
        "A".assertIsChecked()
        assertEquals(started, "A".item.startedTimestamp)
        changeHistory.undo()
        "A".assertInProgress()
        changeHistory.undo()
        "A".assertNotStarted()

        changeHistory.redo()
        assertEquals(started, "A".item.startedTimestamp)
        "A".assertInProgress()
        changeHistory.redo()
        changeHistory.redo()
        "A".assertNotStarted()
    }

    @Test
    fun `the long press is a change of the history`() {
        setSorting(ListItemSort.NO_AUTO_SORT)
        assertFalse(changeHistory.canUndo.value)

        listManager.cycleInProgress(0)

        assertTrue(changeHistory.canUndo.value)
        assertTrue(changeHistory.lookUp() is ListInProgressChange)
    }

    // endregion
}

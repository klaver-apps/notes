package com.klaver.notes.recyclerview.listmanager

import com.klaver.notes.data.model.ListItem
import com.klaver.notes.presentation.view.note.listitem.closingCheckedSubtasks
import com.klaver.notes.test.createListItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The checked subtasks closing a task, folded under a toggle in the list. */
class ClosingCheckedSubtasksTest {

    /** Items from "[x]>body": checked when "x", a subtask when ">". */
    private fun list(vararg items: String): List<ListItem> = items.mapIndexed { index, spec ->
        createListItem(
            spec.removePrefix("x").removePrefix(">"),
            checked = spec.startsWith("x"),
            isChild = spec.removePrefix("x").startsWith(">"),
            order = index,
            id = index,
        )
    }

    @Test
    fun `checked subtasks after the unchecked ones close the task`() {
        val items = list("A", ">a1", "x>a2", "x>a3", "B")

        assertNull(items.closingCheckedSubtasks(0))
        assertNull(items.closingCheckedSubtasks(1))
        assertEquals(2..3, items.closingCheckedSubtasks(2))
        assertEquals(2..3, items.closingCheckedSubtasks(3))
        assertNull(items.closingCheckedSubtasks(4))
    }

    @Test
    fun `all subtasks checked close the task right after it`() {
        val items = list("A", "x>a1", "x>a2")

        assertEquals(1..2, items.closingCheckedSubtasks(1))
        assertEquals(1..2, items.closingCheckedSubtasks(2))
    }

    @Test
    fun `a checked subtask followed by an unchecked one does not close the task`() {
        val items = list("A", "x>a1", ">a2", "x>a3")

        assertNull(items.closingCheckedSubtasks(1))
        assertEquals(3..3, items.closingCheckedSubtasks(3))
    }

    @Test
    fun `checked subtasks of different tasks are apart`() {
        val items = list("A", "x>a1", "B", ">b1", "x>b2")

        assertEquals(1..1, items.closingCheckedSubtasks(1))
        assertEquals(4..4, items.closingCheckedSubtasks(4))
    }

    @Test
    fun `checked tasks and positions out of the list are not checked subtasks`() {
        val items = list("xA", "x>a1", "B")

        assertNull(items.closingCheckedSubtasks(0))
        assertEquals(1..1, items.closingCheckedSubtasks(1))
        assertNull(items.closingCheckedSubtasks(-1))
        assertNull(items.closingCheckedSubtasks(3))
    }

    @Test
    fun `a checked subtask without a task above it is not folded`() {
        val items = list("x>a1", "B")

        assertNull(items.closingCheckedSubtasks(0))
    }
}

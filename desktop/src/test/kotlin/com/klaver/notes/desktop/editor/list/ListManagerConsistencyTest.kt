package com.klaver.notes.desktop.editor.list

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Ported from the test of the same name of Notes Android, with, after each random step, the list
 * saved and opened again (the note of the PC) and the step undone and redone.
 */
class ListManagerConsistencyTest : ListManagerTestBase() {

    private val allItems: List<ListItem>
        get() = items + (itemsChecked?.toMutableList() ?: listOf())

    private fun drag(from: Int, to: Int) {
        listItemDragCallback.reset()
        listItemDragCallback.move(from, to)
        listItemDragCallback.onDragEnd()
    }

    @Test
    fun `dragging an empty item next to another empty item keeps both`() {
        setSorting(ListItemSort.AUTO_SORT_BY_CHECKED)
        listManager.add() // X, empty
        listManager.add() // Y, empty
        listManager.changeIsChild(7, true) // X > Y
        listManager.add(6) // Z, empty, before X

        drag(6, 7) // Z onto X: for a moment Z and X have the same order

        assertEquals(9, allItems.size)
        assertTrue(allItems.isValidStructure())
    }

    @Test
    fun `unchecking a checked item dragged out of its task does not duplicate it`() {
        setSorting(ListItemSort.AUTO_SORT_BY_CHECKED)
        listManager.changeIsChild(2, true)
        listManager.changeIsChild(3, true) // B > C, D
        listManager.changeChecked(2, true) // C, moved after D
        drag(3, 0) // C, checked, out of its task: a checked task, in the checked section
        assertTrue(items.none { it.body == "C" })

        val position = itemsChecked!!.toMutableList().indexOfFirst { it.body == "C" }
        listManager.changeChecked(position, false, inCheckedList = true)

        assertEquals(6, allItems.size)
        assertTrue(allItems.isValidStructure())
        assertFalse(items.first { it.body == "C" }.checked)
    }

    @Test
    fun `a subtask added after the last subtask stays in its task`() {
        setSorting(ListItemSort.AUTO_SORT_BY_CHECKED)
        listManager.changeIsChild(1, true) // A > B
        listManager.changeIsChild(3, true)
        listManager.changeIsChild(4, true) // C > D, E
        items["C"].order = items["B"].order // Duplicate order, as left by an older version

        listManager.add(2) // Enter on B

        assertEquals(listOf("A", "B", "", "C", "D", "E", "F"), items.map { it.body })
        assertEquals(listOf("B", ""), items["A"].children.map { it.body })
        assertEquals(listOf("D", "E"), items["C"].children.map { it.body })
    }

    @Test
    fun `random edits and drags keep every item in a valid structure`() {
        for (sorting in ListItemSort.entries) {
            for (seed in 0 until 100) {
                setSorting(sorting)
                val random = Random(seed)
                repeat(30) { step ->
                    val before = allItems.toNoteItems()
                    val description = randomStep(random)
                    val message = "$sorting seed $seed step $step: $description"
                    assertTrue(message, allItems.isValidStructure())
                    // Saved and opened again: the same list (PC: what the note keeps)
                    val saved = allItems.toNoteItems()
                    val (unchecked, checked) = openList(saved, sorting)
                    assertEquals(
                        message,
                        saved,
                        (unchecked + (checked?.toMutableList() ?: listOf())).toNoteItems(),
                    )
                    // Undone: the list before
                    if (description != "none" && changeHistory.canUndo) {
                        val after = allItems.toNoteItems()
                        changeHistory.undo()
                        if (after != before) assertEquals(message, before, allItems.toNoteItems())
                        changeHistory.redo()
                        assertEquals(message, after, allItems.toNoteItems())
                    }
                }
            }
        }
    }

    private fun randomStep(random: Random): String {
        val size = items.size
        when (random.nextInt(6)) {
            0 ->
                random
                    .nextInt(size + 1)
                    .let { listManager.add(it) }
                    .also {
                        return "add"
                    }
            1 ->
                if (size > 1) {
                    val position = 1 + random.nextInt(size - 1)
                    val item = items[position]
                    if (!item.isChild) listManager.changeIsChild(position, true)
                    else if (!item.checked) listManager.changeIsChild(position, false)
                    return "isChild($position)"
                }
            2 ->
                if (size > 0) {
                    val position = random.nextInt(size)
                    listManager.changeChecked(position, !items[position].checked)
                    return "check($position)"
                }
            3 ->
                if (size > 1) {
                    val from = random.nextInt(size)
                    val to = random.nextInt(size)
                    drag(from, to)
                    return "drag($from, $to)"
                }
            4 ->
                if (size > 1) {
                    val position = random.nextInt(size)
                    listManager.delete(position)
                    return "delete($position)"
                }
            else ->
                if (size > 0) {
                    val position = random.nextInt(size)
                    listManager.cycleInProgress(position)
                    return "inProgress($position)"
                }
        }
        return "none"
    }
}

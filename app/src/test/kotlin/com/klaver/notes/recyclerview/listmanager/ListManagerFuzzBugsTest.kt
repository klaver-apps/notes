package com.klaver.notes.recyclerview.listmanager

import com.klaver.notes.data.model.ListItem
import com.klaver.notes.presentation.view.note.listitem.isValidStructure
import com.klaver.notes.presentation.view.note.listitem.toMutableList
import com.klaver.notes.presentation.viewmodel.preference.ListItemSort
import com.klaver.notes.test.createListItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Ignore
import org.junit.Test
import org.mockito.Mockito.anyInt
import org.mockito.Mockito.doThrow

/** Minimal reproductions of the bugs found by [ListManagerFuzzTest]. */
class ListManagerFuzzBugsTest : ListManagerTestBase() {

    private val allItems: List<ListItem>
        get() = items + (itemsChecked?.toMutableList() ?: listOf())

    private fun describe() =
        items.joinToString(" ") { "${it.body}${if (it.isChild) ">" else ""}" } +
            " | " +
            (itemsChecked?.toMutableList()?.joinToString(" ") {
                "${it.body}${if (it.isChild) ">" else ""}"
            } ?: "")

    @Ignore("BUG-1-01: une sous-tâche ajoutée sous une tâche cochée la laisse cochée")
    @Test
    fun `adding a subtask to a checked task unchecks the task`() {
        setSorting(ListItemSort.NO_AUTO_SORT)
        listManager.changeIsChild(1, true) // A > B
        listManager.changeChecked(0, true) // A and B checked

        listManager.add(2) // Enter on B: a new subtask of A, unchecked

        assertTrue(items[2].isChild)
        assertFalse(items[2].checked)
        assertFalse("A stays checked with an unchecked subtask", items[0].checked)
    }

    @Ignore("BUG-1-02: décocher une tâche la remet au milieu des sous-tâches d'une autre")
    @Test
    fun `unchecking a task does not put it among the subtasks of another one`() {
        setSorting(ListItemSort.AUTO_SORT_BY_CHECKED)
        listManager.changeChecked(3, true) // D checked: A B C E F | D
        listManager.changeIsChild(3, true) // C > E, E was below D

        listManager.changeChecked(0, false, inCheckedList = true) // D unchecked

        assertEquals(6, allItems.size)
        assertTrue(describe(), allItems.isValidStructure())
        // Once saved and reopened, E would be a subtask of D
        assertEquals(listOf("E"), items.first { it.body == "C" }.children.map { it.body })
    }

    @Ignore("BUG-1-03: sous-tâches cochées mal triées, « supprimer les cochés » en oublie une")
    @Test
    fun `deleting the checked items deletes the subtasks of every checked task`() {
        setSorting(ListItemSort.AUTO_SORT_BY_CHECKED)
        listManager.addWithChildren(2, "G", "H", "I") // A B G[H I] C D E F
        listManager.add(2, createListItem("J")) // A B J G[H I] C ...
        listManager.changeIsChild(2, true) // B > J
        listManager.add(2, createListItem("K", isChild = true)) // B > K J
        listManager.changeChecked(4, true) // G H I checked
        listManager.changeIsChild(4, true) // B > K J C, C ordered after G H I
        listManager.changeCheckedForAll(true)

        listManager.deleteCheckedItems()

        assertEquals(describe(), 0, allItems.size)
    }

    @Ignore(
        "BUG-1-10: désindenter une tâche déjà au premier niveau lui fait perdre ses sous-tâches"
    )
    @Test
    fun `unindenting a task keeps its subtasks`() {
        setSorting(ListItemSort.NO_AUTO_SORT)
        listManager.changeIsChild(5, true) // E > F

        listManager.changeIsChild(4, false) // E is a task already

        assertEquals(listOf("F"), items[4].children.map { it.body })
        assertTrue(describe(), allItems.isValidStructure())
    }

    @Ignore(
        "BUG-1-03: sous-tâches cochées mal triées, la suppression d'une sous-tâche cochée échoue"
    )
    @Test
    fun `deleting a checked subtask removes it from the checked section`() {
        setSorting(ListItemSort.AUTO_SORT_BY_CHECKED)
        listManager.addWithChildren(1, "G", "H", "I") // A G[H I] B C D E F
        listManager.add(0, createListItem("J")) // J A G[H I] B ...
        listManager.changeChecked(2, true) // G H I checked
        listManager.changeIsChild(2, true) // A > B, B ordered after G H I
        listManager.changeCheckedForAll(true)
        val position = itemsChecked!!.toMutableList().indexOfFirst { it.body == "H" }

        listManager.delete(position, inCheckedList = true)

        assertEquals(describe(), 9, allItems.size)
        assertTrue(describe(), allItems.isValidStructure())
    }

    @Ignore("BUG-1-11: une sous-tâche cochée sortie de sa tâche reste cochée parmi les non cochées")
    @Test
    fun `a checked subtask dragged out of its task goes to the checked section`() {
        setSorting(ListItemSort.AUTO_SORT_BY_CHECKED)
        listManager.changeIsChild(1, true) // A > B
        listManager.changeChecked(1, true) // B checked, stays under A
        listItemDragCallback.reset()
        listItemDragCallback.move(1, 0) // B dragged to the top: a task
        listItemDragCallback.onDragEnd()

        // Once the note is reopened, B is in the checked section: it should be there already
        assertTrue(describe(), items.none { !it.isChild && it.checked })
    }

    @Ignore(
        "BUG-1-12: un crash pendant une annulation sauve un état antérieur à l'annulation précédente"
    )
    @Test
    fun `a crash while undoing keeps the items the previous undo restored`() {
        setSorting(ListItemSort.AUTO_SORT_BY_CHECKED)
        listManager.changeChecked(0, true) // A checked
        listManager.changeChecked(0, true) // B checked
        listManager.deleteCheckedItems() // A and B deleted
        changeHistory.undo() // A and B back
        // The next undo crashes once the checked section is emptied, before A is put back
        doThrow(RuntimeException("crash"))
            .`when`(adapterChecked)
            .notifyItemRangeRemoved(anyInt(), anyInt())

        try {
            changeHistory.undo()
        } catch (e: RuntimeException) {}

        val saved = listManager.itemsToSaveOnCrash()!!.map { it.body }
        assertTrue("saved: $saved", saved.containsAll(listOf("A", "B", "C", "D", "E", "F")))
    }
}

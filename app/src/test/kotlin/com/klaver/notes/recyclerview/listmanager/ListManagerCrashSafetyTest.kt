package com.klaver.notes.recyclerview.listmanager

import com.klaver.notes.presentation.view.note.listitem.init
import com.klaver.notes.presentation.view.note.listitem.toMutableList
import com.klaver.notes.presentation.viewmodel.preference.ListItemSort
import com.klaver.notes.test.assertOrder
import com.klaver.notes.test.createListItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class ListManagerCrashSafetyTest : ListManagerTestBase() {

    @Test
    fun `checking a parent whose child is ordered before it moves both to the checked section`() {
        setSorting(ListItemSort.AUTO_SORT_BY_CHECKED)
        listManager.changeIsChild(1, true)
        listManager.changeIsChild(2, true)
        listManager.changeChecked(0, checked = true) // A > B, C
        listManager.changeIsChild(1, true) // D > E
        // E ordered before its parent D, as an older version could save it
        items["D"].order = 4
        items["E"].order = 3

        listManager.changeChecked(0, checked = true) // D

        items.assertOrder("F")
        itemsChecked!!.assertOrder("A", "B", "C", "D", "E")
        "D".assertChildren("E")
        "D".assertIsChecked()
    }

    @Test
    fun `init orders children after their parent`() {
        val items =
            listOf(
                    createListItem("A", order = 0),
                    createListItem("B", order = 3),
                    createListItem("C", isChild = true, order = 1),
                    createListItem("D", isChild = true, order = 2),
                )
                .init()

        assertEquals(listOf(0, 1, 2, 3), items.map { it.order })
        assertEquals(listOf("C", "D"), items[1].children.map { it.body })
    }

    @Test
    fun `init gives items sharing an order their position`() {
        val items =
            listOf(
                    createListItem("A", order = 0),
                    createListItem("B", isChild = true, order = 1),
                    createListItem("C", order = 1),
                    createListItem("D", order = 2),
                )
                .init()

        assertEquals(listOf(0, 1, 2, 3), items.map { it.order })
    }

    @Test
    fun `items to save on crash are the current ones when nothing is missing`() {
        setSorting(ListItemSort.AUTO_SORT_BY_CHECKED)
        listManager.changeIsChild(1, true)
        listManager.changeChecked(0, checked = true)
        listManager.add(pushChange = false)

        val saved = listManager.itemsToSaveOnCrash()!!

        assertEquals(
            (items + itemsChecked!!.toMutableList()).map { it.id },
            saved.map { it.id },
        )
    }

    @Test
    fun `items to save on crash keep the items a crashed change left out`() {
        setSorting(ListItemSort.AUTO_SORT_BY_CHECKED)
        listManager.changeIsChild(4, true) // D > E
        listManager.changeChecked(0, checked = true) // last consistent state
        // A change crashes after removing D and E from the list, A's text was edited meanwhile
        items.removeAll { it.body == "D" || it.body == "E" }
        items["B"].body = "B edited"

        val saved = listManager.itemsToSaveOnCrash()!!

        assertEquals(listOf("B edited", "C", "D", "E", "F", "A"), saved.map { it.body })
        assertEquals(listOf("E"), saved.first { it.body == "D" }.children.map { it.body })
    }

    @Test
    fun `nothing to save on crash before the first change`() {
        val listManager =
            com.klaver.notes.presentation.view.note.listitem.ListManager(
                recyclerView,
                changeHistory,
                preferences,
                inputMethodManager,
                {},
                {},
                null,
            )

        assertNull(listManager.itemsToSaveOnCrash())
    }

    @Test
    fun `structure description holds no text`() {
        setSorting(ListItemSort.AUTO_SORT_BY_CHECKED)
        listManager.changeIsChild(1, true)
        listManager.changeChecked(0, checked = true)

        val description = listManager.describeStructure()

        listOf("A", "B", "C", "D", "E", "F").forEach { body ->
            assertFalse(description, Regex("\\b$body\\b").containsMatchIn(description))
        }
    }
}

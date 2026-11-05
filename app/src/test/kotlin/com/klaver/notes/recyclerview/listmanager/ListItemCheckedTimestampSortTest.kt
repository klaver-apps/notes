package com.klaver.notes.recyclerview.listmanager

import androidx.recyclerview.widget.RecyclerView
import com.klaver.notes.data.model.ListItem
import com.klaver.notes.presentation.view.note.listitem.sorting.ListItemCheckedTimestampSortCallback
import com.klaver.notes.presentation.view.note.listitem.sorting.SortedItemsList
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.withSettings

/**
 * The checked section sorted by date of checking (BUG-4-09): items checked at the same time are in
 * the order of the list, and a task is always right above its subtasks, whatever the order in which
 * the items are added (an undone deletion adds the item back among the others). A task is always
 * added before its subtasks, as the list does it (setItems, addWithChildren).
 */
class ListItemCheckedTimestampSortTest {

    private fun checked(id: Int, order: Int, timestamp: Long, isChild: Boolean = false) =
        ListItem("$id", true, isChild, order, mutableListOf(), id, timestamp)

    private fun sorted(items: List<ListItem>): List<Int> {
        val adapter = mock(RecyclerView.Adapter::class.java, withSettings().stubOnly())
        val list = SortedItemsList(ListItemCheckedTimestampSortCallback(adapter))
        items.forEach { list.add(it) }
        return (0 until list.size()).map { list[it].id }
    }

    /** The orders of addition of [items] where each task comes before its subtasks. */
    private fun additions(items: List<ListItem>) =
        items.permutations().filter { order ->
            order.all { item ->
                item.children.all { child -> order.indexOf(child) > order.indexOf(item) }
            }
        }

    @Test
    fun `a task checked at the same time as another one is never put between it and its subtask`() {
        // N2 and its subtask B, then N1: all checked at once, N1 dragged to the top (order 0)
        val subtask = checked(1, 10, 100, isChild = true)
        val task = checked(8, 9, 100).apply { children = mutableListOf(subtask) }
        val other = checked(7, 0, 100)
        val expected = listOf(7, 8, 1)
        for (insertion in additions(listOf(task, subtask, other))) {
            assertEquals("added as ${insertion.map { it.id }}", expected, sorted(insertion))
        }
    }

    @Test
    fun `a task is above its subtask checked after it`() {
        // A subtask checked on its own after its task (moved under it once checked)
        val subtask = checked(2, 1, 300, isChild = true)
        val task = checked(1, 0, 200).apply { children = mutableListOf(subtask) }
        val newer = checked(3, 2, 250)
        val expected = listOf(3, 1, 2)
        for (insertion in additions(listOf(task, subtask, newer))) {
            assertEquals("added as ${insertion.map { it.id }}", expected, sorted(insertion))
        }
    }

    @Test
    fun `random checked sections give the same list whatever the order of addition`() {
        for (seed in 0 until 200) {
            val random = Random(seed)
            var nextId = 0
            var order = 0
            val items = buildList {
                repeat(random.nextInt(1, 8)) {
                    val timestamp = 100L + random.nextInt(3)
                    val task = checked(nextId++, order++, timestamp)
                    val subtasks =
                        List(random.nextInt(3)) {
                            checked(nextId++, order++, timestamp + random.nextInt(-1, 2), true)
                        }
                    task.children = subtasks.toMutableList()
                    add(task)
                    addAll(subtasks)
                }
            }
            val reference = sorted(items)
            repeat(5) {
                // As setItems: the tasks, then the subtasks, each in any order
                val (subtasks, tasks) = items.partition { it.isChild }
                val shuffled = tasks.shuffled(random) + subtasks.shuffled(random)
                assertEquals("seed $seed", reference, sorted(shuffled))
            }
            // Every subtask right after its task or a sibling
            reference.forEachIndexed { index, id ->
                val item = items.first { it.id == id }
                if (item.isChild) {
                    val above = items.first { it.id == reference[index - 1] }
                    val task = items.first { it.children.any { child -> child.id == id } }
                    assertEquals(
                        "seed $seed: $reference",
                        true,
                        above.id == task.id || task.children.any { it.id == above.id },
                    )
                }
            }
        }
    }

    private fun <T> List<T>.permutations(): List<List<T>> =
        if (size <= 1) listOf(this)
        else flatMap { first -> (this - first).permutations().map { listOf(first) + it } }
}

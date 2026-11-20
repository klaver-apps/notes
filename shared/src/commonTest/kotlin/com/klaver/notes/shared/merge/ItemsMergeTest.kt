package com.klaver.notes.shared.merge

import com.klaver.notes.shared.model.NoteItem
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ItemsMergeTest {

    /** "x Milk" a checked task, "- Milk" a subtask, "-x Milk" a checked subtask, "Milk" a task. */
    private fun items(vararg lines: String): List<NoteItem> = lines.map { line ->
        val (flags, body) =
            if (line.startsWith("-x ") || line.startsWith("x ") || line.startsWith("- ")) {
                line.substringBefore(' ') to line.substringAfter(' ')
            } else {
                "" to line
            }
        val checked = 'x' in flags
        NoteItem(body, checked, '-' in flags, if (checked) 1000L else null)
    }

    private fun List<NoteItem>.show(): List<String> = map {
        (if (it.isChild) "-" else "") +
            (if (it.checked) "x" else "") +
            (if (it.isChild || it.checked) " " else "") +
            it.body
    }

    private fun merge(
        base: List<NoteItem>?,
        first: List<NoteItem>,
        second: List<NoteItem>,
        onConflict: OnConflict = OnConflict.KEEP_BOTH,
    ) = mergeItems(base, first, second, onConflict)

    private fun assertMerge(
        expected: List<NoteItem>,
        base: List<NoteItem>?,
        first: List<NoteItem>,
        second: List<NoteItem>,
        conflicts: Int = 0,
    ) {
        val merged = merge(base, first, second)
        assertEquals(expected.show(), merged.items.show())
        assertEquals(conflicts, merged.conflicts)
    }

    private val base = items("Milk", "Bread", "Eggs")

    @Test
    fun oneVersionChanged() {
        val changed = items("x Milk", "Bread and butter", "Jam")
        assertMerge(changed, base, changed, base)
        assertMerge(changed, base, base, changed)
    }

    @Test
    fun checkedOnOneSideAddedOnTheOther() {
        assertMerge(
            items("x Milk", "Bread", "Eggs", "Jam"),
            base,
            items("x Milk", "Bread", "Eggs"),
            items("Milk", "Bread", "Eggs", "Jam"),
        )
    }

    @Test
    fun checkedOnBothSidesKeepsTheLastTime() {
        val first =
            base.toMutableList().also { it[0] = it[0].copy(checked = true, checkedTimestamp = 5) }
        val second =
            base.toMutableList().also { it[0] = it[0].copy(checked = true, checkedTimestamp = 9) }
        val merged = merge(base, first, second).items
        assertEquals(NoteItem("Milk", checked = true, checkedTimestamp = 9), merged[0])
    }

    @Test
    fun uncheckedOnOneSideStaysUnchecked() {
        val checked = items("x Milk", "Bread")
        val merged = merge(checked, items("Milk", "Bread"), items("x Milk", "Bread", "Jam")).items
        assertEquals(items("Milk", "Bread", "Jam"), merged)
    }

    @Test
    fun rewrittenOnOneSideCheckedOnTheOther() {
        assertMerge(
            items("x Oat milk", "Bread", "Eggs"),
            base,
            items("Oat milk", "Bread", "Eggs"),
            items("x Milk", "Bread", "Eggs"),
        )
    }

    @Test
    fun sameItemRewrittenOnBothSidesOnDifferentWords() {
        assertMerge(
            items("Milk", "Two brown breads", "Eggs"),
            items("Milk", "Two breads", "Eggs"),
            items("Milk", "Two brown breads", "Eggs"),
            items("Milk", "Two breads", "Eggs"),
        )
        assertMerge(
            items("Milk", "Three brown breads", "Eggs"),
            items("Milk", "Two white breads", "Eggs"),
            items("Milk", "Two brown breads", "Eggs"),
            items("Milk", "Three white breads", "Eggs"),
        )
    }

    @Test
    fun sameItemRewrittenOnBothSidesKeepsBoth() {
        assertMerge(
            items("Milk", "Baguette", "Brioche", "Eggs"),
            base,
            items("Milk", "Baguette", "Eggs"),
            items("Milk", "Brioche", "Eggs"),
        )
        // "Bread" replaced by something else on each side: two new items
        assertMerge(
            items("Milk", "Bread rolls", "x Bread sticks", "Eggs"),
            base,
            items("Milk", "Bread rolls", "Eggs"),
            items("Milk", "x Bread sticks", "Eggs"),
            conflicts = 1,
        )
        val taken =
            merge(
                base,
                items("Milk", "Bread rolls", "Eggs"),
                items("Milk", "Bread sticks", "Eggs"),
                OnConflict.TAKE_FIRST,
            )
        assertEquals(items("Milk", "Bread rolls", "Eggs"), taken.items)
        assertEquals(1, taken.conflicts)
    }

    @Test
    fun removedOnOneSide() {
        assertMerge(
            items("Milk", "Eggs", "Jam"),
            base,
            items("Milk", "Eggs"),
            items("Milk", "Bread", "Eggs", "Jam"),
        )
        // Removed on one side, checked on the other: removed
        assertMerge(
            items("Milk", "Eggs"),
            base,
            items("Milk", "Eggs"),
            items("Milk", "x Bread", "Eggs"),
        )
        // Removed on one side, rewritten on the other: it stays
        assertMerge(
            items("Milk", "Bread, sliced", "Eggs"),
            base,
            items("Milk", "Eggs"),
            items("Milk", "Bread, sliced", "Eggs"),
        )
        // Removed on both
        assertMerge(items("Milk"), base, items("Milk", "Eggs"), items("Milk", "Bread"))
    }

    @Test
    fun sameItemAddedOnBothSidesIsThereOnce() {
        assertMerge(
            items("Milk", "Bread", "Eggs", "Jam", "Tea"),
            base,
            items("Milk", "Bread", "Eggs", "Jam"),
            items("Milk", "Bread", "Eggs", "Jam", "Tea"),
        )
    }

    @Test
    fun reorderedOnOneSideCheckedAndAddedOnTheOther() {
        assertMerge(
            items("Eggs", "x Milk", "Bread", "Jam"),
            base,
            items("Eggs", "Milk", "Bread"),
            items("x Milk", "Bread", "Eggs", "Jam"),
        )
    }

    @Test
    fun reorderedAndCheckedOnBothSides() {
        val list = items("A", "B", "C", "D", "E")
        assertMerge(
            items("E", "x A", "C", "x B", "D"),
            list,
            items("E", "x A", "B", "C", "D"),
            items("A", "C", "x B", "D", "E"),
        )
    }

    @Test
    fun itemsWithTheSameTextAreToldApartByTheirPlace() {
        val list = items("Call", "Call", "Call")
        assertMerge(
            items("Call", "x Call", "Call", "Mail"),
            list,
            items("Call", "x Call", "Call"),
            items("Call", "Call", "Call", "Mail"),
        )
    }

    private val tasks = items("Kitchen", "- Sink", "- Oven", "Garden", "- Lawn", "Garage")

    @Test
    fun subtaskMovedToAnotherTaskOnOneSideRewrittenOnTheOther() {
        assertMerge(
            items("Kitchen", "- Sink", "Garden", "- Lawn", "- Oven and hob", "Garage"),
            tasks,
            items("Kitchen", "- Sink", "Garden", "- Lawn", "- Oven", "Garage"),
            items("Kitchen", "- Sink", "- Oven and hob", "Garden", "- Lawn", "Garage"),
        )
    }

    @Test
    fun subtaskMovedOnOneSideTasksReorderedOnTheOther() {
        assertMerge(
            items("Garden", "- Lawn", "- Oven", "Kitchen", "- Sink", "Garage"),
            tasks,
            items("Kitchen", "- Sink", "Garden", "- Lawn", "- Oven", "Garage"),
            items("Garden", "- Lawn", "Kitchen", "- Sink", "- Oven", "Garage"),
        )
    }

    @Test
    fun subtasksReorderedOnOneSideCheckedOnTheOther() {
        assertMerge(
            items("Kitchen", "- Oven", "-x Sink", "Garden", "- Lawn", "Garage"),
            tasks,
            items("Kitchen", "- Oven", "- Sink", "Garden", "- Lawn", "Garage"),
            items("Kitchen", "-x Sink", "- Oven", "Garden", "- Lawn", "Garage"),
        )
    }

    @Test
    fun subtaskMadeATaskOnOneSideAndSubtaskAddedOnTheOther() {
        assertMerge(
            items("Kitchen", "- Sink", "- Fridge", "Oven", "Garden", "- Lawn", "Garage"),
            tasks,
            items("Kitchen", "- Sink", "Oven", "Garden", "- Lawn", "Garage"),
            items("Kitchen", "- Sink", "- Oven", "- Fridge", "Garden", "- Lawn", "Garage"),
        )
    }

    @Test
    fun taskMadeASubtaskOnOneSideGetsASubtaskOnTheOther() {
        // "Garage" indented under "Garden" on one side, given a subtask on the other: both under
        // "Garden"
        assertMerge(
            items("Kitchen", "- Sink", "- Oven", "Garden", "- Lawn", "- Garage", "- Door"),
            tasks,
            items("Kitchen", "- Sink", "- Oven", "Garden", "- Lawn", "- Garage"),
            items("Kitchen", "- Sink", "- Oven", "Garden", "- Lawn", "Garage", "- Door"),
        )
    }

    @Test
    fun taskRemovedOnOneSideWhileASubtaskIsAddedOnTheOther() {
        assertMerge(
            items("Kitchen", "- Sink", "- Oven", "Garden", "- Hedge", "Garage"),
            tasks,
            items("Kitchen", "- Sink", "- Oven", "Garage"),
            items("Kitchen", "- Sink", "- Oven", "Garden", "- Lawn", "- Hedge", "Garage"),
        )
    }

    @Test
    fun taskCheckedOnOneSideGetsAnUncheckedSubtaskOnTheOther() {
        assertMerge(
            items("Kitchen", "-x Sink", "-x Oven", "- Floor", "Garden", "- Lawn", "Garage"),
            tasks,
            items("x Kitchen", "-x Sink", "-x Oven", "Garden", "- Lawn", "Garage"),
            items("Kitchen", "- Sink", "- Oven", "- Floor", "Garden", "- Lawn", "Garage"),
        )
    }

    @Test
    fun twoTasksMadeEachTheSubtaskOfTheOther() {
        val merged = merge(items("A", "B"), items("A", "- B"), items("B", "- A")).items
        assertEquals(setOf("A", "B"), merged.map { it.body }.toSet())
        assertEquals(2, merged.size)
        assertTrue(!merged[0].isChild)
    }

    @Test
    fun foldedOnOneSide() {
        val folded = tasks.toMutableList().also { it[0] = it[0].copy(collapsed = true) }
        val merged = merge(tasks, folded, tasks + NoteItem("Attic")).items
        assertTrue(merged[0].collapsed)
        assertEquals("Attic", merged.last().body)
    }

    private fun List<NoteItem>.with(index: Int, change: NoteItem.() -> NoteItem) =
        toMutableList().also { it[index] = it[index].change() }

    @Test
    fun startedOnOneSideCheckedOnTheOther() {
        val started = base.with(0) { copy(startedTimestamp = 5) }
        val checked = base.with(0) { copy(checked = true, checkedTimestamp = 7) }
        val expected = NoteItem("Milk", checked = true, checkedTimestamp = 7, startedTimestamp = 5)
        assertEquals(expected, merge(base, started, checked).items[0])
        assertEquals(expected, merge(base, checked, started).items[0])
        assertTrue(!expected.inProgress)
    }

    @Test
    fun startedOnBothSidesKeepsTheEarliestTime() {
        val first = base.with(0) { copy(startedTimestamp = 9) }
        val second = base.with(0) { copy(startedTimestamp = 5) }
        assertEquals(5L, merge(base, first, second).items[0].startedTimestamp)
        assertEquals(5L, merge(base, second, first).items[0].startedTimestamp)
        // Without a base too
        assertEquals(5L, merge(null, first, second).items[0].startedTimestamp)
    }

    @Test
    fun startedAtAnUnknownTimeIsTheEarliest() {
        val first = base.with(0) { copy(startedTimestamp = 0) }
        val second = base.with(0) { copy(startedTimestamp = 5) }
        assertEquals(0L, merge(base, first, second).items[0].startedTimestamp)
    }

    @Test
    fun setBackToNotStartedOnOneSide() {
        val started = base.with(0) { copy(startedTimestamp = 5) }
        val reset = started.with(0) { copy(startedTimestamp = null) }
        val added = started + NoteItem("Jam")
        val merged = merge(started, reset, added).items
        assertEquals(null, merged[0].startedTimestamp)
        assertEquals("Jam", merged.last().body)
        assertEquals(null, merge(started, added, reset).items[0].startedTimestamp)
    }

    @Test
    fun checkedItemSetBackToNotStartedOnOneSideUncheckedWithItsBoxOnTheOther() {
        val checked =
            base.with(0) { copy(checked = true, checkedTimestamp = 7, startedTimestamp = 5) }
        val reset = base
        val inProgress = base.with(0) { copy(startedTimestamp = 5) }
        for ((first, second) in listOf(reset to inProgress, inProgress to reset)) {
            val merged = merge(checked, first, second).items[0]
            assertEquals(NoteItem("Milk"), merged)
        }
    }

    @Test
    fun startedOnOneSideWhileTheOtherSideDoesNotKnowTheField() {
        // An older version writes the item without the field: it is as it was in the base
        val started = base.with(0) { copy(startedTimestamp = 5) }
        assertEquals(5L, merge(base, started, base).items[0].startedTimestamp)
        // It rewrote a note where the item was started: the other side's change wins, the item is
        // no longer started (known limit of older versions)
        val rewritten = started.with(1) { copy(body = "Bread and butter") }
        val olderVersion = rewritten.map { it.copy(startedTimestamp = null) }
        val merged = merge(started, olderVersion, started).items
        assertEquals("Bread and butter", merged[1].body)
        assertEquals(null, merged[0].startedTimestamp)
    }

    @Test
    fun taskUncheckedByTheMergeIsNotStarted() {
        val checked =
            items("Kitchen", "-x Sink", "Garage").with(0) {
                copy(checked = true, checkedTimestamp = 1000, startedTimestamp = 500)
            }
        val withSubtask =
            items("Kitchen", "- Sink", "Garage").with(0) { copy(startedTimestamp = 500) }
        val base = items("Kitchen", "- Sink", "Garage").with(0) { copy(startedTimestamp = 500) }
        val added =
            withSubtask.toMutableList().also { it.add(2, NoteItem("Floor", isChild = true)) }
        val merged = merge(base, checked, added).items
        assertEquals(listOf("Kitchen", "-x Sink", "- Floor", "Garage"), merged.show())
        assertEquals(NoteItem("Kitchen"), merged[0])
    }

    @Test
    fun withoutBaseTheItemsOfBothAreKeptOnce() {
        assertMerge(
            items("Milk", "Jam", "x Bread", "Tea", "Eggs"),
            null,
            items("Milk", "Jam", "x Bread", "Eggs"),
            items("Milk", "Bread", "Tea", "Eggs"),
        )
    }

    @Test
    fun randomChangesLoseNoText() {
        val random = Random(5)
        repeat(400) { round ->
            val list =
                List(random.nextInt(0, 8)) {
                    NoteItem("item $it", isChild = it > 0 && random.nextInt(3) == 0)
                }
            fun edited(tag: String): Pair<List<NoteItem>, List<String>> {
                val items = list.toMutableList()
                val added = ArrayList<String>()
                repeat(random.nextInt(0, 4)) { step ->
                    when (random.nextInt(6)) {
                        0 -> {
                            val body = "$tag$round new $step"
                            added.add(body)
                            items.add(
                                random.nextInt(items.size + 1),
                                NoteItem(body, isChild = random.nextBoolean()),
                            )
                        }
                        1 -> if (items.isNotEmpty()) items.removeAt(random.nextInt(items.size))
                        2 ->
                            if (items.isNotEmpty()) {
                                val at = random.nextInt(items.size)
                                val word = "$tag$round word$step"
                                added.add(word)
                                items[at] = items[at].copy(body = items[at].body + " " + word)
                            }
                        3 ->
                            if (items.isNotEmpty()) {
                                val at = random.nextInt(items.size)
                                items[at] = items[at].copy(checked = !items[at].checked)
                            }
                        4 ->
                            if (items.size > 1) {
                                val moved = items.removeAt(random.nextInt(items.size))
                                items.add(random.nextInt(items.size + 1), moved)
                            }
                        else ->
                            if (items.isNotEmpty()) {
                                val at = random.nextInt(items.size)
                                items[at] = items[at].copy(isChild = !items[at].isChild)
                            }
                    }
                }
                return items to added.filter { text -> items.any { text in it.body } }
            }
            val (first, addedByFirst) = edited("a")
            val (second, addedBySecond) = edited("b")
            val merged = merge(list, first, second).items
            for (text in addedByFirst + addedBySecond) {
                assertTrue(
                    merged.any { text in it.body },
                    "'$text' lost: $first / $second / $merged",
                )
            }
            assertTrue(merged.isEmpty() || !merged[0].isChild)
            // A version alone against the base is taken as it is (as a valid list)
            val alone = merge(list, first, list).items
            assertEquals(first.map { it.body }, alone.map { it.body })
        }
    }
}

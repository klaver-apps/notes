package com.klaver.notes.recyclerview.listmanager

import android.util.Log
import android.view.inputmethod.InputMethodManager
import androidx.recyclerview.widget.RecyclerView
import com.klaver.notes.data.model.Converters
import com.klaver.notes.data.model.ListItem
import com.klaver.notes.data.model.plus
import com.klaver.notes.presentation.view.note.listitem.ListItemDragCallback
import com.klaver.notes.presentation.view.note.listitem.ListManager
import com.klaver.notes.presentation.view.note.listitem.adapter.CheckedListItemAdapter
import com.klaver.notes.presentation.view.note.listitem.adapter.ListItemAdapter
import com.klaver.notes.presentation.view.note.listitem.adapter.ListItemVH
import com.klaver.notes.presentation.view.note.listitem.init
import com.klaver.notes.presentation.view.note.listitem.isValidStructure
import com.klaver.notes.presentation.view.note.listitem.setItems
import com.klaver.notes.presentation.view.note.listitem.splitByChecked
import com.klaver.notes.presentation.view.note.listitem.toMutableList
import com.klaver.notes.presentation.viewmodel.preference.ListItemSort
import com.klaver.notes.presentation.viewmodel.preference.NotesPreferences
import com.klaver.notes.presentation.viewmodel.preference.isAutoSortChecked
import com.klaver.notes.test.mockAndroidLog
import com.klaver.notes.utils.changehistory.ChangeHistory
import io.mockk.clearStaticMockk
import kotlin.random.Random
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.mockito.Answers
import org.mockito.Mockito.anyInt
import org.mockito.Mockito.framework
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
import org.mockito.Mockito.withSettings
import org.mockito.invocation.InvocationOnMock

/**
 * Fuzzing of [com.klaver.notes.presentation.view.note.listitem.ListManager]: long random sequences
 * (fixed seeds) of the operations the UI can make, checked after every step against invariants:
 * valid structure, no item lost or duplicated (by id), undo and redo giving back the states they
 * were made from, a change always undoable, save and reopen keeping the list, and a crash at any
 * point of a change leaving a list to save that holds every item.
 *
 * A failing sequence is replayed and reduced to a minimal one, reported with its sorting. Failures
 * of the bugs already known ([KNOWN_BUGS]) are printed but don't fail the tests: the minimal tests
 * of [ListManagerFuzzBugsTest] reproduce them.
 */
class ListManagerFuzzTest : ListManagerTestBase() {

    /** An operation of the UI, replayable: skipped when it can't be made on the current list. */
    sealed class Op {
        data class Add(val position: Int, val children: Int) : Op()

        data class Delete(val position: Int, val inChecked: Boolean) : Op()

        data class Check(val position: Int, val checked: Boolean, val inChecked: Boolean) : Op()

        data class IsChild(val position: Int, val isChild: Boolean) : Op()

        data class Drag(val from: Int, val to: Int?, val indented: Boolean?) : Op()

        data class CheckAll(val checked: Boolean) : Op()

        /** Long press on the box: in progress, not started ([ListManager.cycleInProgress]). */
        data class InProgress(val position: Int, val inChecked: Boolean) : Op()

        /** Lines pasted in the item at [position]: [count] items added after it, one change. */
        data class Paste(val position: Int, val count: Int, val children: Boolean) : Op()

        data object DeleteChecked : Op()

        data object Undo : Op()

        data object Redo : Op()

        data object Reopen : Op()

        /** The next operation crashes at its [call]-th call to an adapter. */
        data class CrashAt(val call: Int) : Op()
    }

    /** Thrown by the adapters to simulate the app crashing in the middle of a change. */
    class SimulatedCrash : RuntimeException("simulated crash")

    /** Calls to the adapters left before [SimulatedCrash] is thrown, negative: never. */
    private var crashCountdown = -1

    private fun crashingAnswer(invocation: InvocationOnMock): Any? {
        if (invocation.method.name.startsWith("notify") && crashCountdown >= 0) {
            if (crashCountdown == 0) {
                crashCountdown = -1
                throw SimulatedCrash()
            }
            crashCountdown--
        }
        return Answers.RETURNS_DEFAULTS.answer(invocation)
    }

    private lateinit var sorting: ListItemSort
    private var logMocked = false

    private fun start(sorting: ListItemSort, initial: List<ListItem>? = null) {
        this.sorting = sorting
        crashCountdown = -1
        // As setUp, but Log mocked once: mocking it again for every sequence is slow
        if (!logMocked) {
            mockAndroidLog()
            logMocked = true
        }
        // The mocks of the previous sequence: retained by their stubs otherwise (see clearMocks)
        framework().clearInlineMocks()
        // MockK records every call to Log: forgotten, or the memory fills up
        clearStaticMockk(Log::class, answers = false, recordedCalls = true, childMocks = false)
        commitCallbacks.clear()
        recyclerView = mock(RecyclerView::class.java, withSettings().stubOnly())
        inputMethodManager = mock(InputMethodManager::class.java, withSettings().stubOnly())
        changeHistory = ChangeHistory()
        listItemVH = mock(ListItemVH::class.java, withSettings().stubOnly())
        preferences = mock(NotesPreferences::class.java, withSettings().stubOnly())
        listManager =
            ListManager(recyclerView, changeHistory, preferences, inputMethodManager, {}, {}, null)
        `when`(recyclerView.findViewHolderForAdapterPosition(anyInt())).thenReturn(listItemVH)
        // setSorting keeps the checked items of the previous sorting without auto-sort
        itemsChecked = null
        adapter =
            mock(
                ListItemAdapter::class.java,
                withSettings().stubOnly().defaultAnswer { crashingAnswer(it) },
            )
        adapterChecked =
            mock(
                CheckedListItemAdapter::class.java,
                withSettings().stubOnly().defaultAnswer { crashingAnswer(it) },
            )
        setSorting(sorting)
        if (initial != null) {
            // As EditListActivity opens a note
            val loaded = initial.init(true)
            val (checked, unchecked) =
                if (sorting.isAutoSortChecked) loaded.splitByChecked() else Pair(listOf(), loaded)
            adapter.submitList(unchecked.toMutableList())
            itemsChecked?.setItems(checked.toMutableList())
            listManager.init(adapter, itemsChecked, adapterChecked)
            listItemDragCallback = ListItemDragCallback(1.0f, listManager)
        }
    }

    private val allItems: List<ListItem>
        get() = items + (itemsChecked?.toMutableList() ?: listOf())

    private val allIds: Set<Int>
        get() = allItems.map { it.id }.toSet()

    private fun ListItem.describe(withId: Boolean) =
        "${if (withId) "$id:" else ""}$body${if (isChild) ">" else ""}${if (checked) "x" else ""}" +
            (if (startedTimestamp != null) "~$startedTimestamp" else "") +
            if (children.isEmpty()) ""
            else children.joinToString(",", "[", "]") { if (withId) "${it.id}" else it.body }

    private fun describe(list: List<ListItem>, withId: Boolean) =
        list.joinToString(" ") { it.describe(withId) }

    /** What the user sees, without the orders. */
    private fun snapshot(withId: Boolean = true): String =
        describe(items, withId) +
            " | " +
            describe(itemsChecked?.toMutableList() ?: listOf(), withId)

    private var newBody = 0

    private fun newItem(position: Int, children: Int): ListItem {
        val item = listManager.defaultNewItem(position.coerceIn(0, items.size))
        item.body = "N${newBody++}"
        if (children > 0 && !item.isChild) {
            item.children =
                (0 until children)
                    .map { ListItem("N${newBody++}", false, true, null, mutableListOf()) }
                    .toMutableList()
        }
        return item
    }

    private fun setDragField(name: String, value: Any?) {
        ListItemDragCallback::class.java.getDeclaredField(name).apply {
            isAccessible = true
            set(listItemDragCallback, value)
        }
    }

    /**
     * A drag as the UI makes it: picked up at [from], dropped at [to] (null: dropped where it was)
     * with the indent shown while dragged.
     */
    private fun drag(from: Int, to: Int?, indented: Boolean?) {
        listItemDragCallback.reset()
        setDragField("startPosition", from)
        setDragField("startIndented", items[from].isChild)
        if (to != null) listItemDragCallback.move(from, to)
        setDragField("indented", indented)
        listItemDragCallback.onDragEnd()
    }

    /** Whether the fuzzing saves and reopens the note. */
    private var reopening = false

    /** A random operation the UI could make on the current list. */
    private fun randomOp(random: Random): Op {
        val size = items.size
        val checkedSize = itemsChecked?.size() ?: 0
        while (true) {
            when (random.nextInt(16)) {
                0,
                1 -> {
                    val children = if (random.nextInt(5) == 0) 1 + random.nextInt(2) else 0
                    return Op.Add(random.nextInt(size + 1), children)
                }
                2 -> if (size > 0) return Op.Delete(random.nextInt(size), false)
                3 -> if (checkedSize > 0) return Op.Delete(random.nextInt(checkedSize), true)
                4,
                5 ->
                    if (size > 0) {
                        val position = random.nextInt(size)
                        return Op.Check(position, !items[position].checked, false)
                    }
                6 ->
                    if (checkedSize > 0) {
                        val position = random.nextInt(checkedSize)
                        return Op.Check(position, !itemsChecked!![position].checked, true)
                    }
                7 ->
                    if (size > 1) {
                        // Swiped: not the first item, not a checked one
                        val position = 1 + random.nextInt(size - 1)
                        if (!items[position].checked) {
                            return Op.IsChild(position, !items[position].isChild)
                        }
                    }
                8,
                9 ->
                    if (size > 1) {
                        val from = random.nextInt(size)
                        val item = items[from]
                        val hasSubtasks = !item.isChild && item.children.isNotEmpty()
                        // Where it can land, see ListItemDragCallback.onDrop
                        val to =
                            when {
                                random.nextInt(6) == 0 -> null
                                !hasSubtasks -> random.nextInt(size)
                                else -> {
                                    // Its subtasks and the others are folded while dragged
                                    val target =
                                        items.indices.filter { !items[it].isChild }.random(random)
                                    if (target > from) target + items[target].children.size
                                    else target
                                }
                            }
                        val indented =
                            when {
                                random.nextBoolean() -> null
                                hasSubtasks -> false
                                else -> random.nextBoolean()
                            }
                        return Op.Drag(from, to, indented)
                    }
                10 ->
                    if (random.nextBoolean()) return Op.CheckAll(random.nextBoolean())
                    else if (size > 0) {
                        return Op.Paste(
                            random.nextInt(size),
                            1 + random.nextInt(3),
                            random.nextBoolean(),
                        )
                    }
                11 -> return Op.DeleteChecked
                12 -> if (changeHistory.canUndo.value) return Op.Undo
                13 -> if (changeHistory.canRedo.value) return Op.Redo
                14 -> if (reopening) return Op.Reopen
                else ->
                    if (checkedSize > 0 && random.nextInt(3) == 0) {
                        return Op.InProgress(random.nextInt(checkedSize), true)
                    } else if (size > 0) {
                        return Op.InProgress(random.nextInt(size), false)
                    }
            }
        }
    }

    /** States after each change in the history, the current one at [historyPointer]. */
    private val history = mutableListOf<String>()
    private var historyPointer = 0

    class Failure(message: String) : AssertionError(message)

    private fun check(condition: Boolean, message: () -> String) {
        if (!condition) throw Failure(message())
    }

    private fun checkStructure() {
        val all = allItems
        check(all.isValidStructure()) { "invalid structure" }
        itemsChecked?.toMutableList()?.forEach { item ->
            check(item.isChild || item.checked) { "unchecked task in the checked section" }
        }
        if (itemsChecked != null) {
            items.forEach { item ->
                check(item.isChild || !item.checked) { "checked task in the unchecked section" }
            }
        }
        all.forEach { item ->
            check(item.isChild || !item.checked || item.children.all { it.checked }) {
                "checked task with an unchecked subtask"
            }
        }
    }

    /** The ids [op] may remove. */
    private fun removableBy(op: Op): Set<Int> =
        when (op) {
            is Op.Delete -> {
                val list = if (op.inChecked) itemsChecked?.toMutableList() ?: listOf() else items
                list.getOrNull(op.position)?.let { item -> (item + item.children).map { it.id } }
                    ?: listOf()
            }
            Op.DeleteChecked -> allItems.filter { it.checked }.map { it.id }
            else -> listOf()
        }.toSet()

    /**
     * Applies [op] and checks the invariants.
     *
     * @return false if [op] can't be made on the current list.
     */
    private fun apply(op: Op): Boolean {
        val size = items.size
        val checkedSize = itemsChecked?.size() ?: 0
        val idsBefore = allIds
        val pointerBefore = changeHistory.stackPointer.value
        val removable = removableBy(op)
        when (op) {
            is Op.Add -> {
                if (op.position > size) return false
                listManager.add(op.position, newItem(op.position, op.children))
            }
            is Op.Delete -> {
                if (op.position >= (if (op.inChecked) checkedSize else size)) return false
                listManager.delete(op.position, inCheckedList = op.inChecked)
            }
            is Op.Check -> {
                if (op.position >= (if (op.inChecked) checkedSize else size)) return false
                listManager.changeChecked(op.position, op.checked, inCheckedList = op.inChecked)
            }
            is Op.IsChild -> {
                // Swiped: not the first item, not a checked one, indented or unindented
                if (op.position !in 1 until size || items[op.position].checked) return false
                if (items[op.position].isChild == op.isChild) return false
                listManager.changeIsChild(op.position, op.isChild)
            }
            is Op.Drag -> {
                if (op.from >= size || (op.to != null && op.to >= size)) return false
                drag(op.from, op.to, op.indented)
            }
            is Op.CheckAll -> listManager.changeCheckedForAll(op.checked)
            is Op.InProgress -> {
                if (op.position >= (if (op.inChecked) checkedSize else size)) return false
                listManager.cycleInProgress(op.position, inCheckedList = op.inChecked)
            }
            is Op.Paste -> {
                if (op.position >= size) return false
                // As ListItemVH.checkListPasted, the text of the item itself left as it is
                listManager.startBatchChange(0)
                repeat(op.count) { index ->
                    val item =
                        ListItem(
                            "N${newBody++}",
                            false,
                            op.children && index > 0,
                            null,
                            mutableListOf(),
                        )
                    listManager.add(op.position + 1 + index, item, pushChange = false)
                }
                listManager.finishBatchChange(op.position + op.count)
            }
            Op.DeleteChecked -> listManager.deleteCheckedItems()
            Op.Undo -> {
                if (!changeHistory.canUndo.value) return false
                changeHistory.undo()
                historyPointer--
                val expected = history[historyPointer]
                check(expected == snapshot()) {
                    "undo\nexpected: $expected\nactual:   ${snapshot()}"
                }
            }
            Op.Redo -> {
                if (!changeHistory.canRedo.value) return false
                changeHistory.redo()
                historyPointer++
                val expected = history[historyPointer]
                check(expected == snapshot()) {
                    "redo\nexpected: $expected\nactual:   ${snapshot()}"
                }
            }
            Op.Reopen -> {
                checkStructure()
                val before = snapshot(withId = false)
                val saved = items.toMutableList() + (itemsChecked?.toMutableList() ?: listOf())
                start(sorting, Converters.jsonToItems(Converters.itemsToJson(saved)))
                resetHistory()
                val after = snapshot(withId = false)
                check(before == after) { "reopened differently\nbefore: $before\nafter:  $after" }
            }
            is Op.CrashAt -> {
                crashCountdown = op.call
                return true
            }
        }
        if (op !is Op.Undo && op !is Op.Redo && op !is Op.Reopen) {
            if (changeHistory.stackPointer.value != pointerBefore) {
                while (history.size > historyPointer + 1) history.removeAt(history.lastIndex)
                history += snapshot()
                historyPointer++
            } else {
                val expected = history[historyPointer]
                check(expected == snapshot()) {
                    "changed without undo entry\nexpected: $expected\nactual:   ${snapshot()}"
                }
            }
            val lost = idsBefore - allIds - removable
            check(lost.isEmpty()) { "items lost: $lost" }
            if (op is Op.Delete || op is Op.DeleteChecked) {
                val left = removable.intersect(allIds)
                check(left.isEmpty()) { "deleted items left: $left" }
            }
            check(op is Op.Add || op is Op.Paste || (allIds - idsBefore).isEmpty()) {
                "items appeared: ${allIds - idsBefore}"
            }
        }
        checkStructure()
        return true
    }

    private fun resetHistory() {
        history.clear()
        history += snapshot()
        historyPointer = 0
    }

    /**
     * After the crash of an operation: the list saved holds every item there was before it (but
     * those it removes), in a valid structure, also once saved and opened again.
     */
    private fun checkSavedOnCrash(idsBefore: Set<Int>, removable: Set<Int>) {
        val saved = listManager.itemsToSaveOnCrash()
        check(saved != null) { "nothing to save on crash" }
        check(saved!!.isValidStructure()) {
            "invalid list saved on crash: ${describe(saved, true)}"
        }
        val lost = idsBefore - saved.map { it.id }.toSet() - removable
        check(lost.isEmpty()) { "items lost on crash: $lost" }
        val reopened = Converters.jsonToItems(Converters.itemsToJson(saved)).init(true)
        check(reopened.size == saved.size) { "items lost on crash once reopened" }
    }

    private sealed class Step {
        object Applied : Step()

        object Skipped : Step()

        /** Crashed, every item saved: the sequence ends there. */
        object Crashed : Step()

        class Failed(val failure: Failure) : Step()
    }

    private fun step(op: Op): Step {
        val idsBefore = allIds
        val removable = removableBy(op)
        return try {
            val applied = apply(op)
            if (op !is Op.CrashAt) crashCountdown = -1
            if (applied) Step.Applied else Step.Skipped
        } catch (e: SimulatedCrash) {
            try {
                checkSavedOnCrash(idsBefore, removable)
                Step.Crashed
            } catch (failure: Failure) {
                Step.Failed(failure)
            }
        } catch (failure: Failure) {
            Step.Failed(failure)
        } catch (e: Exception) {
            Step.Failed(
                Failure("exception $e\n" + e.stackTrace.take(8).joinToString("\n") { "  at $it" })
            )
        }
    }

    private fun restart(sorting: ListItemSort) {
        start(sorting)
        newBody = 0
        resetHistory()
    }

    /** Replays [ops] from the start: the failure and the operations made up to it, if any. */
    private fun replay(sorting: ListItemSort, ops: List<Op>): Pair<Failure, List<Op>>? {
        restart(sorting)
        val made = mutableListOf<Op>()
        for (op in ops) {
            when (val result = step(op)) {
                Step.Applied -> made += op
                Step.Skipped -> {}
                Step.Crashed -> return null
                is Step.Failed -> return result.failure to made + op
            }
        }
        return null
    }

    private fun kind(failure: Failure) = failure.message!!.lineSequence().first()

    /** Removes operations from [ops] as long as the same kind of failure happens. */
    private fun minimize(sorting: ListItemSort, ops: List<Op>, kind: String): List<Op> {
        var current = ops
        var changed = true
        while (changed) {
            changed = false
            var index = 0
            while (index < current.size) {
                val candidate = current.filterIndexed { i, _ -> i != index }
                val result = replay(sorting, candidate)
                if (result != null && kind(result.first) == kind) {
                    current = result.second
                    changed = true
                } else {
                    index++
                }
            }
        }
        return current
    }

    /** Generates and makes [steps] random operations: those made up to a failure, if any. */
    private fun fuzz(sorting: ListItemSort, seed: Int, steps: Int, crash: Boolean): List<Op>? {
        restart(sorting)
        val random = Random(seed)
        val ops = mutableListOf<Op>()
        val crashStep = if (crash) random.nextInt(steps) else -1
        for (index in 0 until steps) {
            if (index == crashStep) {
                ops += Op.CrashAt(random.nextInt(4))
                step(ops.last())
            }
            ops += randomOp(random)
            when (step(ops.last())) {
                Step.Applied,
                Step.Skipped -> {}
                Step.Crashed -> return null
                is Step.Failed -> return ops
            }
        }
        return null
    }

    /**
     * Fuzzes every sorting with [seeds] seeds, reduces each kind of failure to its shortest
     * sequence, and fails on those that aren't [KNOWN_BUGS].
     */
    private fun fuzzAll(
        seeds: Int,
        steps: Int,
        crash: Boolean = false,
        reopen: Boolean = false,
        firstSeed: Int = 0,
    ) {
        reopening = reopen
        val failures = mutableMapOf<String, Pair<ListItemSort, List<Op>>>()
        val counts = mutableMapOf<String, Int>()
        for (sorting in ListItemSort.entries) {
            for (seed in firstSeed until firstSeed + seeds) {
                val ops = fuzz(sorting, seed, steps, crash) ?: continue
                val result = replay(sorting, ops) ?: error("not reproduced: $sorting seed $seed")
                val last = result.second.last().javaClass.simpleName
                val kind = "${kind(result.first)} ($sorting, after $last)"
                counts[kind] = (counts[kind] ?: 0) + 1
                val known = failures[kind]
                if (known == null || ops.size < known.second.size) {
                    failures[kind] = sorting to ops
                }
            }
        }
        val report = failures.map { (kind, failure) ->
            val (sorting, ops) = failure
            val minimal = minimize(sorting, ops, kind(replay(sorting, ops)!!.first))
            val result = replay(sorting, minimal)!!
            Triple(
                kind,
                minimal,
                "[${counts[kind]}x] $kind\n$minimal\n${result.first.message}",
            )
        }
        reopening = false
        report.forEach { (kind, ops, text) ->
            val bug = KNOWN_BUGS.firstOrNull { it.matches(kind, ops) }
            println((bug?.let { "known ${it.id}: " } ?: "") + text + "\n")
        }
        val unknown = report.filter { (kind, ops, _) -> KNOWN_BUGS.none { it.matches(kind, ops) } }
        if (unknown.isNotEmpty()) {
            fail(unknown.joinToString("\n\n========\n") { it.third })
        }
    }

    /** A bug already known, recognized by its kind of failure and its minimal sequence. */
    class KnownBug(val id: String, private val matcher: (String, List<Op>) -> Boolean) {
        fun matches(kind: String, ops: List<Op>) = matcher(kind, ops)
    }

    @Test
    fun `random operations with undo and redo keep a valid list`() {
        fuzzAll(seeds = 80, steps = 60)
    }

    @Test
    fun `saving and reopening a list keeps it as it was`() {
        fuzzAll(seeds = 80, steps = 50, reopen = true)
    }

    @Test
    fun `a crash in the middle of any change leaves every item to save`() {
        fuzzAll(seeds = 150, steps = 30, crash = true)
    }

    // Iteration 2: new seeds, longer sequences

    @Test
    fun `new seeds, long sequences with undo and redo keep a valid list`() {
        fuzzAll(seeds = 120, steps = 120, firstSeed = 100_000)
    }

    @Test
    fun `new seeds, long sequences saved and reopened keep the list`() {
        fuzzAll(seeds = 100, steps = 100, reopen = true, firstSeed = 200_000)
    }

    @Test
    fun `new seeds, a crash in long sequences leaves every item to save`() {
        fuzzAll(seeds = 200, steps = 50, crash = true, firstSeed = 300_000)
    }

    // BUG-2-09

    @Test
    fun `undoing after a drag gives back the checked section in its order`() {
        val ops =
            listOf(
                Op.Paste(position = 0, count = 2, children = true),
                Op.Delete(position = 0, inChecked = false),
                Op.Add(position = 2, children = 0),
                Op.Drag(from = 2, to = 0, indented = false),
                Op.Drag(from = 5, to = 0, indented = null),
                Op.Check(position = 4, checked = true, inChecked = false),
                Op.Check(position = 2, checked = true, inChecked = false),
                Op.Drag(from = 0, to = 3, indented = true),
                Op.IsChild(position = 1, isChild = true),
                Op.Add(position = 2, children = 0),
                Op.Drag(from = 0, to = 4, indented = null),
                Op.Check(position = 5, checked = true, inChecked = false),
                Op.Undo,
            )

        val failure = replay(ListItemSort.AUTO_SORT_BY_CHECKED, ops)

        assertTrue("${failure?.first?.message}", failure == null)
    }

    @Test
    fun `deleting a checked task after a drag deletes it`() {
        val ops =
            listOf(
                Op.Add(position = 6, children = 0),
                Op.Paste(position = 4, count = 2, children = true),
                Op.Drag(from = 4, to = 7, indented = true),
                Op.Drag(from = 6, to = 1, indented = null),
                Op.Add(position = 5, children = 0),
                Op.Add(position = 9, children = 0),
                Op.Delete(position = 0, inChecked = false),
                Op.Drag(from = 5, to = 6, indented = null),
                Op.Delete(position = 3, inChecked = false),
                Op.Drag(from = 8, to = 4, indented = false),
                Op.Drag(from = 1, to = 5, indented = false),
                Op.Add(position = 4, children = 0),
                Op.Add(position = 3, children = 0),
                Op.Add(position = 1, children = 0),
                Op.CheckAll(checked = true),
                Op.Add(position = 0, children = 0),
                Op.Add(position = 0, children = 0),
                Op.Check(position = 8, checked = false, inChecked = true),
                Op.Check(position = 5, checked = false, inChecked = true),
                Op.IsChild(position = 3, isChild = true),
                Op.Paste(position = 2, count = 1, children = true),
                Op.Paste(position = 0, count = 2, children = true),
                // Checked: F N7 B N3 N6 N5, the orders of N3 and N6 shifted past that of N5
                Op.Drag(from = 5, to = 1, indented = false),
                // N5, last of the checked section
                Op.Delete(position = 5, inChecked = true),
            )

        val failure = replay(ListItemSort.AUTO_SORT_BY_CHECKED, ops)

        assertTrue("${failure?.first?.message}", failure == null)
    }

    // BUG-2-12 (found by a longer exploration of the fuzzing)

    @Test
    fun `redoing after an undone indent gives back the state of the redone change`() {
        val ops =
            listOf(
                Op.Add(position = 4, children = 2),
                Op.Undo,
                Op.Redo,
                Op.IsChild(position = 2, isChild = true),
                Op.Undo,
                Op.Undo,
                Op.Redo,
            )

        for (sorting in ListItemSort.entries) {
            val failure = replay(sorting, ops)

            assertTrue("$sorting: ${failure?.first?.message}", failure == null)
        }
    }

    // BUG-4-09 (found by the long run of the iteration 4, seeds 32 000 250 to 32 000 499, crash
    // mode with 200 operations)

    @Test
    fun `undoing the deletion of a checked task gives back the checked section in its order`() {
        val ops =
            listOf(
                Op.IsChild(position = 1, isChild = true),
                Op.Add(position = 0, children = 0),
                Op.Drag(from = 3, to = 2, indented = null),
                Op.Add(position = 3, children = 0),
                Op.Check(position = 0, checked = true, inChecked = false),
                Op.Add(position = 3, children = 0),
                Op.IsChild(position = 6, isChild = true),
                Op.Check(position = 5, checked = true, inChecked = false),
                Op.CheckAll(checked = true),
                Op.Add(position = 0, children = 0),
                Op.Add(position = 0, children = 0),
                Op.DeleteChecked,
                Op.Undo,
                Op.Check(position = 2, checked = false, inChecked = true),
                Op.CheckAll(checked = false),
                Op.Add(position = 2, children = 0),
                Op.Drag(from = 7, to = null, indented = false),
                Op.Add(position = 7, children = 2),
                Op.Add(position = 2, children = 0),
                Op.Drag(from = 8, to = 0, indented = null),
                // Checked: N2 with its child B, then N1
                Op.Delete(position = 2, inChecked = true),
                Op.Undo,
            )

        val failure = replay(ListItemSort.AUTO_SORT_BY_CHECKED_TIMESTAMP, ops)

        assertTrue("${failure?.first?.message}", failure == null)
    }

    @Test
    fun `the simulated crash interrupts changes`() {
        var crashes = 0
        for (seed in 0 until 6) {
            start(ListItemSort.AUTO_SORT_BY_CHECKED)
            crashCountdown = 0
            try {
                listManager.changeChecked(seed, true)
            } catch (e: SimulatedCrash) {
                crashes++
            }
        }
        assertTrue(crashes == 6)
    }

    companion object {
        /** Remove a bug from here once fixed: the fuzzing then fails if it happens again. */
        private val KNOWN_BUGS = listOf<KnownBug>()
    }
}

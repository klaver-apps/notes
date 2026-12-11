package com.klaver.notes.desktop.editor.list

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.klaver.notes.desktop.editor.ListStep
import com.klaver.notes.shared.model.NoteItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * What the screen of a list asks of [ListEditorState]: the rows as Android shows them, the keys of
 * an item (Enter, Backspace, Tab, Alt+↑↓), a paste of lines, a drop, the folds; and the items of
 * the note (in the order of the list) after each of them.
 */
class ListEditorStateTest {
    private val steps = mutableListOf<ListStep>()
    private var foldsSaved = 0
    private var time = 100L

    private fun state(items: List<NoteItem>, sorting: ListItemSort = ListItemSort.DEFAULT) =
        ListEditorState(
            items,
            sorting = sorting,
            clock = { ++time },
            onStep = { steps += it },
            onItemsChanged = { foldsSaved++ },
        )

    private fun ListEditorState.row(body: String): ListRow =
        (rows + checkedRows).first { it.body == body }

    private fun ListEditorState.texts() =
        noteItems().map { (if (it.checked) "x" else "") + (if (it.isChild) ">" else "") + it.body }

    private fun ListEditorState.shown() = rows.map { (if (it.isChild) ">" else "") + it.body }

    /**
     * "Marché" with "Lait", "Pain", then "Œufs" and "Beurre" checked; "Banque"; "Tomates" checked.
     */
    private val groceries =
        listOf(
            NoteItem("Marché"),
            NoteItem("Lait", isChild = true),
            NoteItem("Pain", isChild = true),
            NoteItem("Œufs", checked = true, isChild = true, checkedTimestamp = 20),
            NoteItem("Beurre", checked = true, isChild = true, checkedTimestamp = 10),
            NoteItem("Banque"),
            NoteItem("Tomates", checked = true, checkedTimestamp = 30),
        )

    @Test
    fun theRowsAreThoseOfAndroid() {
        val state = state(groceries)
        assertEquals(
            listOf("Marché", ">Lait", ">Pain", ">Œufs", ">Beurre", "Banque"),
            state.shown(),
        )
        assertEquals(listOf("Tomates"), state.checkedRows.map { it.body })
        val market = state.row("Marché")
        assertEquals(4, market.subtaskCount)
        assertFalse(market.collapsed)
        assertFalse(market.canIndent)
        // "Subtask" above the checked subtasks closing the task, which are folded under a toggle
        assertFalse(state.row("Pain").addSubtaskAfter)
        assertEquals(CheckedSubtasksHeader(2, expanded = false), state.row("Œufs").checkedSubtasks)
        assertFalse(state.row("Œufs").rowShown)
        assertFalse(state.row("Œufs").foldedAway)
        assertTrue(state.row("Beurre").foldedAway)
        assertFalse(state.row("Œufs").draggable)
        assertTrue(state.row("Banque").canIndent)
        state.toggleCheckedSubtasks(state.row("Œufs"))
        assertEquals(CheckedSubtasksHeader(2, expanded = true), state.row("Œufs").checkedSubtasks)
        assertTrue(state.row("Œufs").rowShown)
        assertFalse(state.row("Beurre").foldedAway)
        // Without checked subtasks, "Subtask" under the last subtask
        val simple = state(listOf(NoteItem("A"), NoteItem("B", isChild = true), NoteItem("C")))
        assertTrue(simple.row("B").addSubtaskAfter)
        assertFalse(simple.row("A").addSubtaskAfter)
        assertEquals(Pair(3, 7), state.progress)
    }

    @Test
    fun theItemsOfANoteOpenedAreTheSameOnceSaved() {
        assertEquals(groceries, state(groceries).noteItems())
        assertEquals(groceries, state(groceries, ListItemSort.NO_AUTO_SORT).noteItems())
        assertEquals(
            groceries,
            state(groceries, ListItemSort.AUTO_SORT_BY_CHECKED_TIMESTAMP).noteItems(),
        )
        // The checked tasks, the last checked first
        val byTime =
            state(
                listOf(
                    NoteItem("A", checked = true, checkedTimestamp = 1),
                    NoteItem("B", checked = true, checkedTimestamp = 2),
                ),
                ListItemSort.AUTO_SORT_BY_CHECKED_TIMESTAMP,
            )
        assertEquals(listOf("B", "A"), byTime.checkedRows.map { it.body })
        assertEquals(listOf("xA", "xB"), byTime.texts())
    }

    @Test
    fun enterAddsAnItemAfterAndAfterTheSubtasksOfAFoldedTask() {
        val state = state(groceries)
        state.onEnter(state.row("Lait").id)
        assertEquals(
            listOf("Marché", ">Lait", ">", ">Pain", ">Œufs", ">Beurre", "Banque"),
            state.shown(),
        )
        assertEquals(state.rows[2].id, state.focusRequest?.id)
        assertEquals(ListChangeKind.ADD, steps.last().kind)
        // Folded: a task after its subtasks
        state.toggleFold(state.row("Marché"))
        state.onEnter(state.row("Marché").id)
        assertEquals("", state.rows[6].body)
        assertFalse(state.rows[6].isChild)
        assertEquals("Banque", state.rows[7].body)
        assertTrue(state.row("Marché").collapsed)
    }

    @Test
    fun backspaceInAnEmptyItemDeletesItAndFocusesTheItemAbove() {
        val state = state(listOf(NoteItem("A"), NoteItem(""), NoteItem("C")))
        val empty = state.rows[1].id
        assertTrue(state.onBackspaceInEmpty(empty))
        assertEquals(listOf("A", "C"), state.shown())
        assertEquals(state.row("A").id, state.focusRequest?.id)
        assertEquals(1, state.focusRequest?.cursor)
        // The first item stays
        val first = state(listOf(NoteItem(""), NoteItem("B")))
        assertFalse(first.onBackspaceInEmpty(first.rows[0].id))
        assertEquals(2, first.rows.size)
    }

    @Test
    fun tabIndentsAndShiftTabUnindentsAfterTheTaskAndItsSubtasks() {
        val state = state(listOf(NoteItem("A"), NoteItem("B"), NoteItem("C"), NoteItem("D")))
        assertFalse(state.indent(state.row("A").id, isChild = true))
        assertTrue(state.indent(state.row("B").id, isChild = true))
        assertTrue(state.indent(state.row("C").id, isChild = true))
        assertEquals(listOf("A", ">B", ">C", "D"), state.shown())
        // Out of the middle of the subtasks: after them, which stay with their task
        assertTrue(state.indent(state.row("B").id, isChild = false))
        assertEquals(listOf("A", ">C", "B", "D"), state.shown())
        assertEquals(ListChangeKind.IS_CHILD, steps.last().kind)
        // The focus follows it
        assertEquals(state.row("B").id, state.focusRequest?.id)
    }

    @Test
    fun altArrowsMoveASubtaskInItsTaskAndATaskOverTheTasks() {
        val state =
            state(
                listOf(
                    NoteItem("A"),
                    NoteItem("a1", isChild = true),
                    NoteItem("a2", isChild = true),
                    NoteItem("B"),
                    NoteItem("C"),
                    NoteItem("c1", isChild = true),
                )
            )
        // A subtask among the subtasks of its task, never out of it
        assertTrue(state.moveWithKeyboard(state.row("a1").id, down = true))
        assertEquals(listOf("A", ">a2", ">a1", "B", "C", ">c1"), state.shown())
        assertFalse(state.moveWithKeyboard(state.row("a1").id, down = true))
        assertFalse(state.moveWithKeyboard(state.row("a2").id, down = false))
        // A task with its subtasks, over the next task with its subtasks
        assertTrue(state.moveWithKeyboard(state.row("A").id, down = true))
        assertEquals(listOf("B", "A", ">a2", ">a1", "C", ">c1"), state.shown())
        assertTrue(state.moveWithKeyboard(state.row("A").id, down = true))
        assertEquals(listOf("B", "C", ">c1", "A", ">a2", ">a1"), state.shown())
        assertFalse(state.moveWithKeyboard(state.row("A").id, down = true))
        assertTrue(state.moveWithKeyboard(state.row("A").id, down = false))
        assertEquals(listOf("B", "A", ">a2", ">a1", "C", ">c1"), state.shown())
        assertEquals(ListChangeKind.MOVE, steps.last().kind)
        assertEquals(state.row("A").id, state.focusRequest?.id)
        assertEquals(listOf("B", "A", ">a2", ">a1", "C", ">c1"), state.texts())
    }

    @Test
    fun aDropMovesTheItemAndIndentsItAsTheDragShowsIt() {
        val state = state(listOf(NoteItem("A"), NoteItem("B"), NoteItem("C"), NoteItem("D")))
        // D dropped at the top, even indented: a task
        state.drop(from = 3, to = 0, indented = true)
        assertEquals(listOf("D", "A", "B", "C"), state.shown())
        // Dropped where it was, indented
        state.drop(from = 1, to = 1, indented = true)
        assertEquals(listOf("D", ">A", "B", "C"), state.shown())
        // Dropped where it was, unindented
        state.drop(from = 1, to = null, indented = false)
        assertEquals(listOf("D", "A", "B", "C"), state.shown())
        // C dropped before A (after D), indented: a subtask of D
        state.drop(from = 3, to = 1, indented = true)
        assertEquals(listOf("D", ">C", "A", "B"), state.shown())
    }

    @Test
    fun linesPastedInAnItemBecomeItemsAsOneStep() {
        val state = state(listOf(NoteItem("Liste : ")))
        val id = state.rows[0].id
        state.onFocusChanged(id, true)
        state.onTextChange(id, TextFieldValue("Liste : ", TextRange(8)))
        steps.clear()
        state.onTextChange(id, TextFieldValue("Liste : - pain\n- [x] lait\n  - sel", TextRange(34)))
        // The text before the paste stays with the first line; "lait", given an unchecked
        // subtask, is unchecked (as Android)
        assertEquals(listOf("Liste : pain", "lait", ">sel"), state.texts())
        assertEquals(1, steps.size)
        assertEquals(ListChangeKind.BATCH, steps.single().kind)
        // A paste without lines is a change of the text
        val other = state(listOf(NoteItem("a")))
        val otherId = other.rows[0].id
        other.onTextChange(otherId, TextFieldValue("a bc", TextRange(4)))
        assertEquals(listOf("a bc"), other.texts())
    }

    @Test
    fun ctrlEnterChecksTheFocusedItemAndTheFocusGoesToTheNextOne() {
        val state = state(listOf(NoteItem("A"), NoteItem("B")))
        state.onFocusChanged(state.row("A").id, true)
        state.checkFocused()
        assertEquals(listOf("B"), state.shown())
        assertEquals(listOf("A"), state.checkedRows.map { it.body })
        assertEquals(state.row("B").id, state.focusRequest?.id)
    }

    @Test
    fun theFocusMovesUpAndDownOverTheItemsThatCanBeWritten() {
        val state = state(groceries)
        assertTrue(state.focusNext(state.row("Pain").id, up = false))
        // Over the folded checked subtasks
        assertEquals(state.row("Banque").id, state.focusRequest?.id)
        assertTrue(state.focusNext(state.row("Lait").id, up = true))
        assertEquals(state.row("Marché").id, state.focusRequest?.id)
        assertFalse(state.focusNext(state.row("Marché").id, up = true))
    }

    @Test
    fun aFoldIsKeptWithTheNoteAndNotAStepOfUndo() {
        val state = state(groceries)
        state.toggleFold(state.row("Marché"))
        assertEquals(1, foldsSaved)
        assertTrue(steps.isEmpty())
        assertTrue(state.noteItems().first().collapsed)
        assertTrue(state.row("Lait").foldedAway)
    }

    @Test
    fun theBadgeOfAFoldedTaskCountsItsSubtasksStillToDoOrInProgress() {
        val state = state(groceries)
        state.toggleFold(state.row("Marché"))
        // "Lait" and "Pain"; "Œufs" and "Beurre" are checked
        assertEquals(4, state.row("Marché").subtaskCount)
        assertEquals(2, state.row("Marché").openSubtaskCount)
        state.cycleInProgress(state.row("Lait"))
        assertEquals(2, state.row("Marché").openSubtaskCount)
        // Checked or unchecked while the task is folded
        state.check(state.row("Lait"), true)
        assertEquals(1, state.row("Marché").openSubtaskCount)
        state.check(state.row("Pain"), true)
        assertEquals(0, state.row("Marché").openSubtaskCount)
        assertEquals(4, state.row("Marché").subtaskCount)
        // Another version shown: "Lait", "Pain" and "Œufs" unchecked
        state.load(groceries.map { if (it.body == "Œufs") it.copy(checked = false) else it })
        assertEquals(3, state.row("Marché").openSubtaskCount)
        // Not on a subtask
        assertEquals(0, state.row("Lait").openSubtaskCount)
    }

    @Test
    fun theCheckedSectionAndItsActions() {
        val state = state(groceries)
        assertFalse(state.checkedSectionExpanded)
        state.toggleCheckedSection()
        assertTrue(state.checkedSectionExpanded)
        // "Uncheck all" unchecks the checked tasks; the checked subtasks of a task stay (Android)
        state.checkAll(false)
        assertTrue(state.checkedRows.isEmpty())
        assertEquals(2, state.checkedCount)
        state.checkAll(true)
        assertEquals(7, state.checkedCount)
        assertTrue(state.rows.isEmpty())
        state.deleteChecked()
        assertTrue(state.noteItems().isEmpty())
        assertEquals(ListChangeKind.DELETE_CHECKED, steps.last().kind)
        assertNull(state.focusRequest)
    }

    @Test
    fun rightClickPutsInProgressAndBackAStepOfTheHistory() {
        val state = state(groceries)
        steps.clear()

        state.cycleInProgress(state.row("Lait"))

        val lait = state.noteItems().first { it.body == "Lait" }
        assertTrue(lait.inProgress)
        assertEquals(ListChangeKind.IN_PROGRESS, steps.single().kind)
        // Its task is shown in progress by it, nothing saved on it
        assertEquals(lait.startedTimestamp, state.row("Marché").inProgressSince)
        assertNull(state.noteItems().first { it.body == "Marché" }.startedTimestamp)
        assertFalse(state.row("Marché").started)
        assertTrue(state.row("Lait").started)

        state.cycleInProgress(state.row("Lait"))
        assertNull(state.noteItems().first { it.body == "Lait" }.startedTimestamp)
        assertNull(state.row("Marché").inProgressSince)
    }

    @Test
    fun aCheckedItemUncheckedWithItsBoxIsToDo() {
        val state =
            state(groceries.map { if (it.body == "Tomates") it.copy(startedTimestamp = 7) else it })
        assertNull(state.row("Tomates").inProgressSince)

        state.check(state.row("Tomates"), false)
        assertNull(state.row("Tomates").inProgressSince)
        assertFalse(state.row("Tomates").started)
        assertNull(state.noteItems().first { it.body == "Tomates" }.startedTimestamp)

        state.check(state.row("Tomates"), true)
        state.cycleInProgress(state.row("Tomates"))
        val tomates = state.noteItems().first { it.body == "Tomates" }
        assertFalse(tomates.checked)
        assertNull(tomates.startedTimestamp)
    }

    @Test
    fun inProgressSinceTheTimeTodayYesterdayOrTheDate() {
        val now = java.util.Calendar.getInstance().apply { set(2026, 10, 20, 15, 0) }.timeInMillis
        fun at(daysAgo: Int, hour: Int) =
            java.util.Calendar.getInstance()
                .apply {
                    timeInMillis = now
                    add(java.util.Calendar.DAY_OF_YEAR, -daysAgo)
                    set(java.util.Calendar.HOUR_OF_DAY, hour)
                }
                .timeInMillis
        assertTrue(inProgressSince(at(0, 9), now) is InProgressSince.At)
        assertEquals(InProgressSince.Yesterday, inProgressSince(at(1, 23), now))
        assertEquals(InProgressSince.Yesterday, inProgressSince(at(1, 0), now))
        assertTrue(inProgressSince(at(2, 9), now) is InProgressSince.At)
        assertNull(inProgressSince(0, now))
    }
}

package com.klaver.notes.desktop.editor.list

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.KeyInjectionScope
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.rightClick
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.test.withKeyDown
import com.klaver.notes.desktop.data.NoteQuery
import com.klaver.notes.desktop.editor.EDITOR_BODY_TAG
import com.klaver.notes.desktop.editor.awaitTag
import com.klaver.notes.desktop.editor.closeShownTab
import com.klaver.notes.desktop.editor.showEditorWindow
import com.klaver.notes.desktop.main.MainModel
import com.klaver.notes.desktop.main.MainTestData
import com.klaver.notes.desktop.main.TIMEOUT
import com.klaver.notes.desktop.main.WINDOW_HEIGHT
import com.klaver.notes.desktop.main.WINDOW_WIDTH
import com.klaver.notes.shared.model.Note
import com.klaver.notes.shared.model.NoteItem
import com.klaver.notes.shared.model.NoteType
import java.util.Locale
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * The editor of a list with the mouse and the keyboard, rendered off screen, in French: check,
 * write, Enter, Backspace, Tab, folds, the checked section, drag and drop with the mouse, moves
 * with the keyboard, "Undo", the conversion to a note; what is saved each time.
 */
@OptIn(ExperimentalTestApi::class)
class ListEditorScreenTest {
    private lateinit var defaultLocale: Locale
    private lateinit var data: MainTestData

    @Before
    fun setUp() {
        defaultLocale = Locale.getDefault()
        Locale.setDefault(Locale.FRANCE)
        data = MainTestData(empty = true)
    }

    @After
    fun tearDown() {
        Locale.setDefault(defaultLocale)
        data.close()
    }

    /** Leaves the editor and waits for its last save. */
    private fun ComposeUiTest.leave(model: MainModel) {
        closeShownTab()
        waitForIdle()
        assertTrue(model.writes.awaitAll(TIMEOUT))
    }

    private fun ComposeUiTest.keys(id: Int, block: KeyInjectionScope.() -> Unit) =
        onNodeWithTag(LIST_ITEM_TAG + id).performKeyInput(block)

    /** The list as saved first, in the order of the list. */
    private val saved =
        arrayOf(
            "Marché",
            ">Lait",
            ">Pain",
            "x>Œufs",
            "x>Beurre",
            "xTomates",
            "Appeler la banque",
            "Fromage",
            ">Comté",
            "xCafé",
            "x>Grains",
        )

    /**
     * Sous-étape 27: nothing is drawn in the indent of a subtask, left of its handle (a light line
     * was, which Android doesn't show: `IndentLine` of `recycler_list_item` can't be seen).
     */
    @Test
    fun nothingIsDrawnInTheIndentOfASubtask() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            openList(data)
            val window = onRoot().captureToImage().toPixelMap()
            val indent = (ListDimens.indent.value * density.density).toInt()
            for (row in listOf(ListIds.MILK, ListIds.BREAD, ListIds.COMTE)) {
                // The row of a subtask starts after its indent
                val bounds = onNodeWithTag(LIST_ROW_TAG + row).fetchSemanticsNode().boundsInRoot
                val start = bounds.left.toInt() - indent
                val background = window[start, bounds.top.toInt()]
                for (x in start until bounds.left.toInt()) {
                    for (y in bounds.top.toInt() until bounds.bottom.toInt()) {
                        assertEquals(
                            "pixel ($x, $y) of the indent of the subtask $row",
                            background,
                            window[x, y],
                        )
                    }
                }
            }
        }

    @Test
    fun aTaskCheckedGoesToTheCheckedSectionAndComesBackUnchecked() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val (model, id) = openList(data)
            onNodeWithText("3 éléments cochés").assertExists()
            onNodeWithTag(LIST_CHECKBOX_TAG + ListIds.BANK).performClick()
            waitForIdle()
            assertFalse(isShown(LIST_ROW_TAG + ListIds.BANK))
            onNodeWithText("4 éléments cochés").performScrollTo().performClick()
            assertTrue(isShown(LIST_ROW_TAG + ListIds.BANK))
            onNodeWithText("5 sur 11").assertDoesNotExist()
            onNodeWithText("6 sur 11").assertExists()
            // Unchecked from the checked section: back at its place
            onNodeWithTag(LIST_CHECKBOX_TAG + ListIds.BANK).performScrollTo().performClick()
            waitForIdle()
            onNodeWithText("3 éléments cochés").assertExists()
            onNodeWithTag(LIST_CHECKBOX_TAG + ListIds.COMTE).performScrollTo().performClick()
            leave(model)
            val expected = saved.toMutableList().apply { this[8] = "x>Comté" }
            awaitItems(data, id, *expected.toTypedArray())
        }

    /** The state "in progress" (`design/listes-en-cours-plan.md`): the right click on a box. */
    @Test
    fun aRightClickOnTheBoxPutsInProgressAClickChecksItOrSetsItBackToToDo() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val (model, id) = openList(data)
            fun started(body: String) = data.items(id).first { it.body == body }.startedTimestamp
            fun stateOf(tag: String) =
                onNodeWithTag(tag, useUnmergedTree = true)
                    .fetchSemanticsNode()
                    .config
                    .getOrNull(SemanticsProperties.StateDescription)

            // Right click: in progress, its box the half box
            onNodeWithTag(LIST_BOX_TAG + ListIds.BANK).performMouseInput { rightClick() }
            waitForIdle()
            assertEquals("En cours", stateOf(LIST_CHECKBOX_TAG + ListIds.BANK))
            assertTrue(isShown(LIST_IN_PROGRESS_SINCE_TAG + ListIds.BANK))
            waitUntil(timeoutMillis = TIMEOUT) { started("Appeler la banque") != null }
            // Again: not started
            onNodeWithTag(LIST_BOX_TAG + ListIds.BANK).performMouseInput { rightClick() }
            waitForIdle()
            assertFalse(isShown(LIST_IN_PROGRESS_SINCE_TAG + ListIds.BANK))
            waitUntil(timeoutMillis = TIMEOUT) { started("Appeler la banque") == null }

            // A subtask in progress: its task shown in progress, nothing saved on it
            onNodeWithTag(LIST_BOX_TAG + ListIds.MILK).performMouseInput { rightClick() }
            waitForIdle()
            assertEquals("En cours", stateOf(LIST_CHECKBOX_TAG + ListIds.MARKET))
            // A click on an item in progress checks it
            onNodeWithTag(LIST_CHECKBOX_TAG + ListIds.MILK).performClick()
            waitForIdle()
            waitUntil(timeoutMillis = TIMEOUT) {
                data.items(id).first { it.body == "Lait" }.checked
            }
            assertEquals(null, stateOf(LIST_CHECKBOX_TAG + ListIds.MARKET))

            // A click on a checked item: to do (decision of 2026-12-11); a right click on a checked
            // item: to do
            onNodeWithText("3 éléments cochés").performScrollTo().performClick()
            onNodeWithTag(LIST_CHECKBOX_TAG + ListIds.TOMATOES).performScrollTo().performClick()
            waitForIdle()
            assertEquals(null, stateOf(LIST_CHECKBOX_TAG + ListIds.TOMATOES))
            assertFalse(isShown(LIST_IN_PROGRESS_SINCE_TAG + ListIds.TOMATOES))
            onNodeWithTag(LIST_CHECKBOX_TAG + ListIds.COFFEE).performScrollTo()
            onNodeWithTag(LIST_BOX_TAG + ListIds.COFFEE).performMouseInput { rightClick() }
            waitForIdle()
            leave(model)
            val items = data.items(id)
            val tomatoes = items.first { it.body == "Tomates" }
            assertFalse(tomatoes.checked)
            assertNull(tomatoes.startedTimestamp)
            assertTrue(items.first { it.body == "Lait" }.checked)
            assertNull(items.first { it.body == "Marché" }.startedTimestamp)
            val coffee = items.first { it.body == "Café" }
            assertFalse(coffee.checked)
            assertNull(coffee.startedTimestamp)
            assertFalse(items.first { it.body == "Grains" }.checked)
        }

    /**
     * "In progress since" of a subtask only while the pointer is over it or it is written (decision
     * of 2026-12-11); a task always shows it. The box says "En cours" all the same.
     */
    @Test
    fun theLineInProgressSinceOfASubtaskOnlyWhenHoveredOrWritten() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val (model, _) = openList(data)
            fun stateOf(tag: String) =
                onNodeWithTag(tag, useUnmergedTree = true)
                    .fetchSemanticsNode()
                    .config
                    .getOrNull(SemanticsProperties.StateDescription)
            fun height(id: Int) = onNodeWithTag(LIST_ROW_TAG + id).fetchSemanticsNode().size.height
            fun pointerOn(id: Int) {
                onNodeWithTag(LIST_ROW_TAG + id).performMouseInput { moveTo(center) }
                waitForIdle()
            }
            val since = LIST_IN_PROGRESS_SINCE_TAG + ListIds.MILK

            onNodeWithTag(LIST_BOX_TAG + ListIds.MILK).performMouseInput { rightClick() }
            pointerOn(ListIds.BANK)
            assertFalse(isShown(since))
            assertEquals("En cours", stateOf(LIST_CHECKBOX_TAG + ListIds.MILK))
            // Its task, shown in progress by it, always shows the line
            assertTrue(isShown(LIST_IN_PROGRESS_SINCE_TAG + ListIds.MARKET))
            val height = height(ListIds.MILK)

            // The pointer over it: the line, the row taller; away: as before
            pointerOn(ListIds.MILK)
            assertTrue(isShown(since))
            assertTrue(height(ListIds.MILK) > height)
            pointerOn(ListIds.BANK)
            assertFalse(isShown(since))
            assertEquals(height, height(ListIds.MILK))

            // Written: the line without the pointer, until another item is written
            onNodeWithTag(LIST_ITEM_TAG + ListIds.MILK).performClick()
            pointerOn(ListIds.BANK)
            assertTrue(isShown(since))
            onNodeWithTag(LIST_ITEM_TAG + ListIds.BREAD).performClick()
            pointerOn(ListIds.BANK)
            assertFalse(isShown(since))
            assertEquals(height, height(ListIds.MILK))
            leave(model)
        }

    @Test
    fun enterAddsAnItemTabIndentsItBackspaceDeletesIt() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val (model, id) = openList(data)
            val bank = onNodeWithTag(LIST_ITEM_TAG + ListIds.BANK)
            bank.performClick()
            bank.performKeyInput { pressKey(Key.MoveEnd) }
            bank.performTextInput(" demain")
            keys(ListIds.BANK) { pressKey(Key.Enter) }
            waitForIdle()
            // The new item has the focus
            val added = ListIds.GRAINS + 1
            onNodeWithTag(LIST_ITEM_TAG + added).assertIsFocused()
            onNodeWithTag(LIST_ITEM_TAG + added).performTextInput("Poste")
            keys(added) { pressKey(Key.Tab) }
            waitForIdle()
            // Enter on a subtask: a subtask; Backspace in it, empty: deleted, the focus above
            keys(added) { pressKey(Key.Enter) }
            waitForIdle()
            val empty = added + 1
            onNodeWithTag(LIST_ITEM_TAG + empty).assertIsFocused()
            keys(empty) { pressKey(Key.Backspace) }
            waitForIdle()
            assertFalse(isShown(LIST_ITEM_TAG + empty))
            onNodeWithTag(LIST_ITEM_TAG + added).assertIsFocused()
            leave(model)
            val expected = saved.toMutableList()
            expected[6] = "Appeler la banque demain"
            expected.add(7, ">Poste")
            awaitItems(data, id, *expected.toTypedArray())
        }

    @Test
    fun aTaskDraggedWithTheMouseMovesWithItsSubtasks() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val (model, id) = openList(data)
            // Market (its subtasks folded while dragged) dropped after "Fromage" and "Comté"
            onNodeWithTag(LIST_HANDLE_TAG + ListIds.MARKET).performMouseInput {
                moveTo(center)
                press()
                repeat(6) { moveBy(Offset(0f, 20f)) }
            }
            waitForIdle()
            assertFalse(isShown(LIST_ROW_TAG + ListIds.MILK))
            assertTrue(isShown(LIST_BADGE_TAG + ListIds.MARKET))
            onNodeWithTag(LIST_HANDLE_TAG + ListIds.MARKET).performMouseInput { release() }
            waitForIdle()
            assertTrue(isShown(LIST_ROW_TAG + ListIds.MILK))
            leave(model)
            awaitItems(
                data,
                id,
                "xTomates",
                "Appeler la banque",
                "Fromage",
                ">Comté",
                "Marché",
                ">Lait",
                ">Pain",
                "x>Œufs",
                "x>Beurre",
                "xCafé",
                "x>Grains",
            )
        }

    @Test
    fun aTaskDraggedRightBecomesASubtaskOfTheTaskAbove() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val (model, id) = openList(data)
            onNodeWithTag(LIST_HANDLE_TAG + ListIds.BANK).performMouseInput {
                moveTo(center)
                press()
                moveBy(Offset(0f, 12f))
                moveBy(Offset(30f, -8f))
                release()
            }
            waitForIdle()
            leave(model)
            // A subtask of "Marché", above its checked subtasks (auto-sort)
            awaitItems(
                data,
                id,
                "Marché",
                ">Lait",
                ">Pain",
                ">Appeler la banque",
                "x>Œufs",
                "x>Beurre",
                "xTomates",
                "Fromage",
                ">Comté",
                "xCafé",
                "x>Grains",
            )
        }

    @Test
    fun aSubtaskDraggedLeftLeavesItsTask() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val (model, id) = openList(data)
            // Left first: out of its task, a task
            onNodeWithTag(LIST_HANDLE_TAG + ListIds.COMTE).performMouseInput {
                moveTo(center)
                press()
                moveBy(Offset(0f, 12f))
                moveBy(Offset(-30f, 0f))
                release()
            }
            waitForIdle()
            leave(model)
            val expected = saved.toMutableList().apply { this[8] = "Comté" }
            awaitItems(data, id, *expected.toTypedArray())
        }

    @Test
    fun aSubtaskDraggedLeftOutOfTheMiddleOfItsTaskGoesAfterItWithoutSubtasks() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val (model, id) = openList(data)
            // "Lait", above "Pain" and the checked subtasks, dragged left and dropped in place
            onNodeWithTag(LIST_HANDLE_TAG + ListIds.MILK).performMouseInput {
                moveTo(center)
                press()
                moveBy(Offset(0f, 12f))
                moveBy(Offset(-30f, -12f))
                release()
            }
            waitForIdle()
            leave(model)
            // After "Marché" and all its subtasks, which stay with it; a task without subtasks
            awaitItems(
                data,
                id,
                "Marché",
                ">Pain",
                "x>Œufs",
                "x>Beurre",
                "Lait",
                "xTomates",
                "Appeler la banque",
                "Fromage",
                ">Comté",
                "xCafé",
                "x>Grains",
            )
        }

    @Test
    fun aSubtaskDraggedDownStaysInItsTask() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val (model, id) = openList(data)
            // Moved down past "Pain": it stays among the subtasks of "Marché", above the checked
            // ones
            onNodeWithTag(LIST_HANDLE_TAG + ListIds.MILK).performMouseInput {
                moveTo(center)
                press()
                repeat(5) { moveBy(Offset(0f, 15f)) }
                release()
            }
            waitForIdle()
            leave(model)
            val expected =
                saved.toMutableList().apply {
                    this[1] = ">Pain"
                    this[2] = ">Lait"
                }
            awaitItems(data, id, *expected.toTypedArray())
        }

    /** "Marché" with subtasks enough for the list to go out of view, then a task. */
    private val longList =
        Note(
            type = NoteType.LIST,
            title = "Courses",
            items =
                listOf(NoteItem("Marché")) +
                    (1..24).map { NoteItem("Article $it", isChild = true) } +
                    NoteItem("Appeler la banque"),
        )

    /** Whether the row of the item [id] is entirely in view, not scrolled away (clipped). */
    private fun ComposeUiTest.inView(id: Int): Boolean {
        val tag = LIST_ROW_TAG + id
        if (!isShown(tag)) return false
        val row = onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode()
        return row.boundsInRoot.height.toInt() == row.size.height
    }

    @Test
    fun aSubtaskUnindentedWithShiftTabOutOfViewIsBroughtIntoView() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val (model, id) = openList(data, longList)
            assertFalse(inView(24))
            val item = onNodeWithTag(LIST_ITEM_TAG + 2)
            item.performClick()
            keys(2) { withKeyDown(Key.ShiftLeft) { pressKey(Key.Tab) } }
            waitForIdle()
            // After "Article 24", out of view: the note scrolled to it, which kept the focus
            assertTrue(inView(2))
            item.assertIsFocused()
            leave(model)
            awaitItems(
                data,
                id,
                *(listOf("Marché") +
                        (1..24).filter { it != 2 }.map { ">Article $it" } +
                        listOf("Article 2", "Appeler la banque"))
                    .toTypedArray(),
            )
        }

    @Test
    fun aSubtaskDraggedLeftAndDroppedInPlaceOutOfViewIsBroughtIntoView() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val (model, id) = openList(data, longList)
            onNodeWithTag(LIST_HANDLE_TAG + 2).performMouseInput {
                moveTo(center)
                press()
                moveBy(Offset(0f, 12f))
                moveBy(Offset(-30f, -12f))
                release()
            }
            waitForIdle()
            assertTrue(inView(2))
            leave(model)
            awaitItems(
                data,
                id,
                *(listOf("Marché") +
                        (1..24).filter { it != 2 }.map { ">Article $it" } +
                        listOf("Article 2", "Appeler la banque"))
                    .toTypedArray(),
            )
        }

    @Test
    fun aTaskWithoutSubtasksDraggedFoldsAllTheSubtasksUnfoldedOnceDropped() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val (model, id) = openList(data)
            // "Appeler la banque", without subtasks: the subtasks of the others fold as for a task
            // with subtasks, their number on their task
            onNodeWithTag(LIST_HANDLE_TAG + ListIds.BANK).performMouseInput {
                moveTo(center)
                press()
                moveBy(Offset(0f, 12f))
            }
            waitForIdle()
            assertFalse(isShown(LIST_ROW_TAG + ListIds.MILK))
            assertFalse(isShown(LIST_ROW_TAG + ListIds.COMTE))
            assertTrue(isShown(LIST_BADGE_TAG + ListIds.MARKET))
            assertTrue(isShown(LIST_BADGE_TAG + ListIds.CHEESE))
            // All the subtasks move with their task: the checked ones are counted
            onNodeWithText("4 sous-tâches").assertExists()
            assertTrue(isShown(LIST_ROW_TAG + ListIds.BANK))
            // Let go where it was: everything unfolds, nothing changes
            onNodeWithTag(LIST_HANDLE_TAG + ListIds.BANK).performMouseInput {
                moveBy(Offset(0f, -12f))
                release()
            }
            waitForIdle()
            assertTrue(isShown(LIST_ROW_TAG + ListIds.MILK))
            assertTrue(isShown(LIST_ROW_TAG + ListIds.COMTE))
            assertFalse(isShown(LIST_BADGE_TAG + ListIds.MARKET))
            leave(model)
            awaitItems(data, id, *saved)
            // The folds kept with the note are unchanged
            assertTrue(data.items(id).none { it.collapsed })
        }

    @Test
    fun aTaskWithoutSubtasksDraggedUpPassesOverATaskWithItsSubtasks() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val (model, id) = openList(data)
            // Up by a little more than an item: over "Marché" with its subtasks, folded (formerly
            // over the header of the checked subtasks, among the subtasks)
            onNodeWithTag(LIST_HANDLE_TAG + ListIds.BANK).performMouseInput {
                moveTo(center)
                press()
                repeat(4) { moveBy(Offset(0f, -18f)) }
                release()
            }
            waitForIdle()
            leave(model)
            awaitItems(
                data,
                id,
                "Appeler la banque",
                "Marché",
                ">Lait",
                ">Pain",
                "x>Œufs",
                "x>Beurre",
                "xTomates",
                "Fromage",
                ">Comté",
                "xCafé",
                "x>Grains",
            )
        }

    /**
     * The list "Essai17d" of the Pixel 7 (sous-étape 17e): "Marché" and 18 subtasks, "Banque",
     * "Fromagerie" with "Comté" and "Brie", "Poste". Identities: "Marché" 0, the articles 1 to 18,
     * then 19 to 23.
     */
    private fun essai(vararg after: String) =
        Note(
            type = NoteType.LIST,
            title = "Essai17d",
            items =
                listOf(NoteItem("Marché")) +
                    (1..18).map { NoteItem("Article $it", isChild = true) } +
                    listOf(
                        NoteItem("Banque"),
                        NoteItem("Fromagerie"),
                        NoteItem("Comté", isChild = true),
                        NoteItem("Brie", isChild = true),
                        NoteItem("Poste"),
                    ) +
                    after.map { NoteItem(it) },
        )

    private val essaiTexts =
        listOf("Marché") +
            (1..18).map { ">Article $it" } +
            listOf("Banque", "Fromagerie", ">Comté", ">Brie", "Poste")

    /** The pointer, in the root, while it drags an item from its handle. */
    private inner class Pointer(private val test: ComposeUiTest, private val id: Int) {
        var y = 0f

        private val handle
            get() = test.onNodeWithTag(LIST_HANDLE_TAG + id)

        /** Presses the handle and moves a little: the item is picked up, the subtasks fold. */
        fun pickUp() {
            y = handle.fetchSemanticsNode().boundsInRoot.center.y
            handle.performMouseInput {
                moveTo(center)
                press()
            }
            moveBy(12f)
        }

        /** Moves the pointer by [dy], and sideways by [dx] (drifting). */
        fun moveBy(dy: Float, dx: Float = 0f) {
            y += dy
            handle.performMouseInput { moveBy(Offset(dx, dy)) }
            test.waitForIdle()
        }

        fun release() {
            handle.performMouseInput { release() }
            test.waitForIdle()
        }

        /** Whether the row of the item is under the pointer, where it is drawn. */
        fun assertOver(step: String) {
            val row =
                test.onNodeWithTag(LIST_ROW_TAG + id, useUnmergedTree = true).fetchSemanticsNode()
            val bounds = row.boundsInRoot
            assertTrue(
                "$step: pointer at $y, row at ${bounds.top}..${bounds.bottom}",
                y >= bounds.top && y <= bounds.bottom,
            )
        }
    }

    @Test
    fun aTaskPickedUpFarDownALongListStaysUnderThePointer() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val (model, id) = openList(data, essai())
            // "Banque" low in the view (but not at its edge, where the note would scroll), "Marché"
            // and its 18 subtasks above it: more than the note can scroll back
            onNodeWithTag(LIST_ROW_TAG + 23).performScrollTo()
            waitForIdle()
            val pointer = Pointer(this, 19)
            pointer.pickUp()
            assertFalse(isShown(LIST_ROW_TAG + 1))
            pointer.assertOver("picked up")
            pointer.moveBy(-10f)
            pointer.assertOver("moved up")
            // Over "Marché", at the top of the list
            pointer.moveBy(-30f)
            pointer.assertOver("moved up over Marché")
            // Not in the room above the items: "Marché" right under it, slid aside
            pointer.moveBy(-80f)
            val dragged = onNodeWithTag(LIST_ROW_TAG + 19, useUnmergedTree = true)
            val market = onNodeWithTag(LIST_ROW_TAG + 0, useUnmergedTree = true)
            assertEquals(
                market.fetchSemanticsNode().boundsInRoot.top,
                dragged.fetchSemanticsNode().boundsInRoot.bottom,
                1f,
            )
            pointer.release()
            assertTrue(isShown(LIST_ROW_TAG + 1))
            leave(model)
            awaitItems(data, id, *(listOf("Banque") + (essaiTexts - "Banque")).toTypedArray())
        }

    @Test
    fun aTaskPickedUpAtTheBottomOfTheNoteStaysUnderThePointer() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val tasks = (1..8).map { "Tâche $it" }
            val (model, id) =
                openList(
                    data,
                    Note(
                        type = NoteType.LIST,
                        title = "Courses",
                        items =
                            tasks.map { NoteItem(it) } +
                                listOf(NoteItem("Banque"), NoteItem("Marché")) +
                                (1..5).map { NoteItem("Article $it", isChild = true) },
                    ),
                )
            // At the bottom of the note: the subtasks below "Banque" fold, it would get shorter
            // than where it is scrolled to
            onNodeWithTag(LIST_ADD_ITEM_TAG).performScrollTo()
            waitForIdle()
            val pointer = Pointer(this, 8)
            pointer.pickUp()
            assertFalse(isShown(LIST_ROW_TAG + 11))
            pointer.assertOver("picked up")
            // Over "Tâche 8"
            pointer.moveBy(-40f)
            pointer.assertOver("moved up over Tâche 8")
            pointer.release()
            leave(model)
            awaitItems(
                data,
                id,
                *(tasks.dropLast(1) +
                        listOf("Banque", "Tâche 8", "Marché") +
                        (1..5).map { ">Article $it" })
                    .toTypedArray(),
            )
        }

    @Test
    fun aTaskDroppedAboveTheLastTaskLeavesItsSubtasksUnfolded() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val (model, id) = openList(data, essai())
            onNodeWithTag(LIST_ADD_ITEM_TAG).performScrollTo()
            waitForIdle()
            // "Poste" up over "Fromagerie", whose subtasks fold meanwhile
            val pointer = Pointer(this, 23)
            pointer.pickUp()
            pointer.assertOver("picked up")
            pointer.moveBy(-40f)
            pointer.release()
            // Unfolded, as before: a single click on the chevron folds them, another unfolds them
            assertTrue(isShown(LIST_ROW_TAG + 21))
            assertTrue(isShown(LIST_ROW_TAG + 22))
            onNodeWithTag(LIST_FOLD_TAG + 20).performClick()
            waitForIdle()
            assertFalse(isShown(LIST_ROW_TAG + 21))
            onNodeWithTag(LIST_FOLD_TAG + 20).performClick()
            waitForIdle()
            assertTrue(isShown(LIST_ROW_TAG + 21))
            leave(model)
            awaitItems(
                data,
                id,
                *(essaiTexts.dropLast(4) + listOf("Poste", "Fromagerie", ">Comté", ">Brie"))
                    .toTypedArray(),
            )
        }

    /** [saved] with "Appeler la banque" after "Fromage" and its subtask, a task. */
    private val bankAfterCheese =
        arrayOf(
            "Marché",
            ">Lait",
            ">Pain",
            "x>Œufs",
            "x>Beurre",
            "xTomates",
            "Fromage",
            ">Comté",
            "Appeler la banque",
            "xCafé",
            "x>Grains",
        )

    @Test
    fun aTaskMovedDownThePointerDriftingRightStaysATask() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val (model, id) = openList(data)
            // Down over "Fromage" (its subtask folded), the pointer drifting right by an indent on
            // the way (sous-étape 17f): formerly a subtask of "Fromage"
            val pointer = Pointer(this, ListIds.BANK)
            pointer.pickUp()
            repeat(4) { pointer.moveBy(12f, dx = 8f) }
            pointer.release()
            leave(model)
            awaitItems(data, id, *bankAfterCheese)
        }

    @Test
    fun aTaskMovedUpThePointerDriftingRightStaysATask() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val (model, id) = openList(data, essai())
            onNodeWithTag(LIST_ADD_ITEM_TAG).performScrollTo()
            waitForIdle()
            // "Poste" up over "Fromagerie", the pointer drifting right: formerly a subtask of
            // "Banque"
            val pointer = Pointer(this, 23)
            pointer.pickUp()
            repeat(4) { pointer.moveBy(-10f, dx = 8f) }
            pointer.assertOver("moved up over Fromagerie")
            pointer.release()
            leave(model)
            awaitItems(
                data,
                id,
                *(essaiTexts.dropLast(4) + listOf("Poste", "Fromagerie", ">Comté", ">Brie"))
                    .toTypedArray(),
            )
        }

    @Test
    fun aTaskMovedAndBroughtBackThePointerDriftingRightStaysATask() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val (model, id) = openList(data)
            // Down over "Fromage", drifting right, then back to its place: formerly a subtask of
            // "Marché", as if only moved right
            val pointer = Pointer(this, ListIds.BANK)
            pointer.pickUp()
            repeat(4) { pointer.moveBy(12f, dx = 8f) }
            repeat(4) { pointer.moveBy(-12f) }
            pointer.release()
            leave(model)
            awaitItems(data, id, *saved)
        }

    @Test
    fun aTaskIndentedWhereItIsThenMovedLandsAsATask() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val (model, id) = openList(data)
            // Right first, where it is (it would land as a subtask of "Marché"), then down over
            // "Fromage": a task again
            val pointer = Pointer(this, ListIds.BANK)
            pointer.pickUp()
            pointer.moveBy(-12f, dx = 30f)
            repeat(4) { pointer.moveBy(12f) }
            pointer.release()
            leave(model)
            awaitItems(data, id, *bankAfterCheese)
        }

    /** "Banque", then a task long enough to take several lines, then "Poste". */
    private val mixedTexts =
        listOf(
            "Marché",
            "Banque",
            "Assurance : relevés de compte, chéquier, carte, rendez-vous avec la conseillère, " +
                "virement du loyer, attestation pour la mutuelle, résiliation de l'ancien " +
                "contrat, déclaration du sinistre, photos du dégât des eaux, devis du plombier, " +
                "facture de la réparation, courrier recommandé, relance au bout d'un mois",
            "Poste",
        )

    private val mixed =
        Note(type = NoteType.LIST, title = "Courses", items = mixedTexts.map { NoteItem(it) })

    /** The heights of the rows of "Banque" (1), of the long task (2) and of "Poste" (3). */
    private fun ComposeUiTest.mixedHeights(): Triple<Float, Float, Float> {
        val heights =
            (1..3).map {
                onNodeWithTag(LIST_ROW_TAG + it, useUnmergedTree = true)
                    .fetchSemanticsNode()
                    .boundsInRoot
                    .height
            }
        assertTrue("several lines", heights[1] > 2 * heights[0])
        return Triple(heights[0], heights[1], heights[2])
    }

    @Test
    fun aTaskMovedByHalfItsHeightTowardATallerOneThePointerDriftingRightStaysATask() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val (model, id) = openList(data, mixed)
            val (bankHeight, longHeight, _) = mixedHeights()
            // Down by more than half its height, not yet past the long task (half its height), the
            // pointer drifting right: moved, not dropped where it was
            val pointer = Pointer(this, 1)
            pointer.pickUp()
            val dy = bankHeight * 0.75f
            assertTrue(12f + dy < longHeight / 2)
            pointer.moveBy(dy, dx = 32f)
            pointer.release()
            leave(model)
            awaitItems(data, id, *mixedTexts.toTypedArray())
        }

    @Test
    fun aTallTaskMovedPastAShorterOneAndBackThePointerDriftingRightStaysATask() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val (model, id) = openList(data, mixed)
            val (_, longHeight, posteHeight) = mixedHeights()
            // Past "Poste" (half its height) at once, less than half its own height, then back
            val pointer = Pointer(this, 2)
            pointer.pickUp()
            val dy = posteHeight * 0.75f
            assertTrue(12f + dy < longHeight / 2)
            pointer.moveBy(dy, dx = 32f)
            pointer.moveBy(-dy)
            pointer.release()
            leave(model)
            awaitItems(data, id, *mixedTexts.toTypedArray())
        }

    @Test
    fun aTallTaskLetGoAsSoonAsItPassedAShorterOneThePointerDriftingRightLandsAsATask() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val (model, id) = openList(data, mixed)
            val (_, longHeight, posteHeight) = mixedHeights()
            // Past "Poste" by a single move of the pointer, then let go. (The screen gives the
            // pointer again once the items slid aside are laid out, before the release: the drop
            // right after the move is in ListDragTest)
            val pointer = Pointer(this, 2)
            pointer.pickUp()
            val dy = posteHeight * 0.75f
            assertTrue(12f + dy < longHeight / 2)
            pointer.moveBy(dy, dx = 32f)
            pointer.release()
            leave(model)
            awaitItems(data, id, "Marché", "Banque", "Poste", mixedTexts[2])
        }

    /** The items whose text field has the focus. */
    private fun ComposeUiTest.focusedItems(): List<String> =
        onAllNodes(isFocused(), useUnmergedTree = true).fetchSemanticsNodes().mapNotNull { node ->
            node.config.getOrNull(SemanticsProperties.TestTag)?.takeIf {
                it.startsWith(LIST_ITEM_TAG)
            }
        }

    @Test
    fun undoAndRedoOfADragDoNotPutTheCursorInAnItem() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val (model, id) = openList(data)
            onNodeWithTag(LIST_HANDLE_TAG + ListIds.BANK).performMouseInput {
                moveTo(center)
                press()
                repeat(4) { moveBy(Offset(0f, -18f)) }
                release()
            }
            waitForIdle()
            assertEquals(emptyList<String>(), focusedItems())
            onNodeWithContentDescription("Annuler (Ctrl+Z)").performClick()
            waitForIdle()
            assertEquals("after Undo", emptyList<String>(), focusedItems())
            onNodeWithContentDescription("Rétablir (Ctrl+Maj+Z)").performClick()
            waitForIdle()
            assertEquals("after Redo", emptyList<String>(), focusedItems())
            leave(model)
            awaitItems(
                data,
                id,
                "Appeler la banque",
                "Marché",
                ">Lait",
                ">Pain",
                "x>Œufs",
                "x>Beurre",
                "xTomates",
                "Fromage",
                ">Comté",
                "xCafé",
                "x>Grains",
            )
        }

    @Test
    fun undoWhileAnItemIsWrittenGivesItBackTheFocus() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val (model, id) = openList(data)
            val bank = onNodeWithTag(LIST_ITEM_TAG + ListIds.BANK)
            bank.performClick()
            bank.performKeyInput { pressKey(Key.MoveEnd) }
            bank.performTextInput(" demain")
            waitForIdle()
            onNodeWithContentDescription("Annuler (Ctrl+Z)").performClick()
            waitForIdle()
            bank.assertIsFocused()
            leave(model)
            awaitItems(data, id, *saved)
        }

    @Test
    fun theFoldsOfATaskAndOfItsCheckedSubtasks() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val (model, id) = openList(data)
            // The checked subtasks folded under their toggle
            assertFalse(isShown(LIST_ROW_TAG + ListIds.EGGS))
            onNodeWithText("2 sous-tâches cochées").performClick()
            assertTrue(isShown(LIST_ROW_TAG + ListIds.EGGS))
            assertTrue(isShown(LIST_ROW_TAG + ListIds.BUTTER))
            // The task folded over its subtasks, kept with the note: the badge counts those still
            // to do or in progress ("Lait", "Pain"), not the checked ones
            onNodeWithTag(LIST_FOLD_TAG + ListIds.MARKET).performClick()
            assertFalse(isShown(LIST_ROW_TAG + ListIds.MILK))
            onNodeWithText("2 sous-tâches").assertExists()
            onNodeWithText("4 sous-tâches").assertDoesNotExist()
            leave(model)
            waitUntil(timeoutMillis = TIMEOUT) { data.items(id).first().collapsed }
            // The date of a fold only
            assertEquals(2_000L, runBlocking { data.database.note(id) }!!.note.modifiedTimestamp)
        }

    @Test
    fun theBadgeOfAFoldedTaskFollowsItsSubtasksStillToDo() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val (model, _) = openList(data)
            val fold = onNodeWithTag(LIST_FOLD_TAG + ListIds.MARKET)
            // "Lait" checked: only "Pain" is left
            onNodeWithTag(LIST_CHECKBOX_TAG + ListIds.MILK).performClick()
            fold.performClick()
            waitForIdle()
            onNodeWithText("1 sous-tâche").assertExists()
            // Unchecked by "Undo" while the task is folded
            onNodeWithContentDescription("Annuler (Ctrl+Z)").performClick()
            waitForIdle()
            assertFalse(isShown(LIST_ROW_TAG + ListIds.MILK))
            onNodeWithText("2 sous-tâches").assertExists()
            // All its subtasks checked: no badge
            fold.performClick()
            onNodeWithTag(LIST_CHECKBOX_TAG + ListIds.MILK).performClick()
            onNodeWithTag(LIST_CHECKBOX_TAG + ListIds.BREAD).performClick()
            fold.performClick()
            waitForIdle()
            assertFalse(isShown(LIST_ROW_TAG + ListIds.MILK))
            assertFalse(isShown(LIST_BADGE_TAG + ListIds.MARKET))
            leave(model)
        }

    @Test
    fun theCheckedItemsAreDeletedAfterAQuestionAndUndoBringsThemBack() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val (model, id) = openList(data)
            onNodeWithTag(LIST_CHECKED_HEADER_TAG).performScrollTo().performClick()
            onNodeWithTag(LIST_DELETE_CHECKED_TAG).performScrollTo().performClick()
            onNodeWithText("Supprimer").performClick()
            waitForIdle()
            assertFalse(isShown(LIST_CHECKED_HEADER_TAG))
            assertFalse(isShown(LIST_ROW_TAG + ListIds.EGGS))
            onNodeWithContentDescription("Annuler (Ctrl+Z)").performClick()
            waitForIdle()
            onNodeWithText("3 éléments cochés").assertExists()
            onNodeWithContentDescription("Rétablir (Ctrl+Maj+Z)").performClick()
            leave(model)
            awaitItems(
                data,
                id,
                "Marché",
                ">Lait",
                ">Pain",
                "Appeler la banque",
                "Fromage",
                ">Comté",
            )
        }

    @Test
    fun altArrowsMoveTheItemAndCtrlZTakesItBack() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val (model, id) = openList(data)
            onNodeWithTag(LIST_ITEM_TAG + ListIds.BANK).performClick()
            keys(ListIds.BANK) { withKeyDown(Key.AltLeft) { pressKey(Key.DirectionUp) } }
            waitForIdle()
            onNodeWithTag(LIST_ITEM_TAG + ListIds.BANK).assertIsFocused()
            keys(ListIds.BANK) { withKeyDown(Key.CtrlLeft) { pressKey(Key.Z) } }
            keys(ListIds.BANK) { withKeyDown(Key.CtrlLeft) { pressKey(Key.Y) } }
            // A subtask among the subtasks of its task
            onNodeWithTag(LIST_ITEM_TAG + ListIds.BREAD).performClick()
            keys(ListIds.BREAD) { withKeyDown(Key.AltLeft) { pressKey(Key.DirectionUp) } }
            waitForIdle()
            leave(model)
            awaitItems(
                data,
                id,
                "Appeler la banque",
                "Marché",
                ">Pain",
                ">Lait",
                "x>Œufs",
                "x>Beurre",
                "xTomates",
                "Fromage",
                ">Comté",
                "xCafé",
                "x>Grains",
            )
        }

    @Test
    fun aListBecomesANoteFromTheMenu() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val (model, id) = openList(data)
            onNodeWithContentDescription("Plus d’options").performClick()
            onNodeWithText("Convertir en note simple").performClick()
            waitForIdle()
            assertTrue(isShown(EDITOR_BODY_TAG))
            leave(model)
            waitUntil(timeoutMillis = TIMEOUT) {
                runBlocking { data.database.note(id) }!!.note.type == NoteType.NOTE
            }
            assertEquals(
                "Marché\nLait\nPain\nŒufs\nBeurre\nAppeler la banque\nFromage\nComté\nTomates\nCafé\nGrains",
                runBlocking { data.database.note(id) }!!.note.body,
            )
        }

    @Test
    fun aNewListIsReadyToBeWrittenInItsFirstItem() =
        runDesktopComposeUiTest(WINDOW_WIDTH, WINDOW_HEIGHT) {
            val model = showEditorWindow(data) { it.newNote(NoteType.LIST) }
            awaitTag(LIST_TAG)
            waitForIdle()
            onNodeWithTag(LIST_ITEM_TAG + 0).assertIsFocused()
            onNodeWithTag(LIST_ITEM_TAG + 0).performTextInput("Pain")
            keys(0) { pressKey(Key.Enter) }
            onNodeWithTag(LIST_ITEM_TAG + 1).performTextInput("Lait")
            leave(model)
            val id = waitForNote()
            awaitItems(data, id, "Pain", "Lait")
        }

    /** The identity of the only note of the database, once it is created. */
    private fun ComposeUiTest.waitForNote(): String {
        var id: String? = null
        waitUntil(timeoutMillis = TIMEOUT) {
            id = runBlocking { data.database.read { notes(NoteQuery()) } }.firstOrNull()?.id
            id != null
        }
        return id!!
    }
}

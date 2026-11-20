package com.klaver.notes.presentation.activity.note

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewTreeObserver
import androidx.recyclerview.widget.RecyclerView
import androidx.test.ext.junit.runners.AndroidJUnit4
import cn.leaqi.drawer.SwipeDrawer.DIRECTION_LEFT
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import com.klaver.notes.R
import com.klaver.notes.data.ShadowContextImplMedia
import com.klaver.notes.data.imports.google.GoogleKeepImporterTest.Companion.createBaseNote
import com.klaver.notes.data.model.Type
import com.klaver.notes.presentation.view.note.listitem.adapter.ListItemVH
import com.klaver.notes.test.FakeAndroidKeyStore
import com.klaver.notes.test.context
import com.klaver.notes.test.createListItem
import com.klaver.notes.test.database
import com.klaver.notes.test.itemRows
import com.klaver.notes.test.itemsAdapter
import java.time.Duration
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.SQLiteMode

/**
 * A subtask swiped left, out of the middle of the subtasks of its task (sous-étape 17c, seen on a
 * phone): it became a task in place, cutting its task in two and taking the subtasks below it;
 * picked up afterwards, it vanished with the other items, and moving it crashed the app
 * (StackOverflowError while drawing it). Sous-étape 17d: the note follows it to its new place, and
 * a task without subtasks dragged folds the subtasks of the others, as a task with subtasks does.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    manifest = Config.NONE,
    sdk = [36],
    shadows = [ShadowContextImplMedia::class],
    qualifiers = RobolectricDeviceQualifiers.Pixel5,
)
@SQLiteMode(SQLiteMode.Mode.NATIVE)
class EditListUnindentSubtaskTest {

    companion object {
        @JvmStatic
        @BeforeClass
        fun beforeClass() {
            FakeAndroidKeyStore.setup
        }

        private const val FOLDER = "EditListUnindentSubtaskTest"
    }

    @After
    fun tearDown() {
        runBlocking(Dispatchers.IO) { database.clearAllTables() }
    }

    private fun frames() {
        repeat(5) { frame() }
    }

    private fun frame() {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100))
        Thread.sleep(20)
    }

    /**
     * Lets the list show the item [body] moved away and follow it: whether it was highlighted on
     * the way, the note scrolling meanwhile (drawn: a scroll moves as the note is drawn). Each
     * frame is looked at: an animation runs to its end in one idling of the looper.
     */
    private fun Editor.followed(body: String): Boolean {
        var highlighted = false
        val check = ViewTreeObserver.OnPreDrawListener {
            highlighted = highlighted || holderOrNull(body)?.highlighted == true
            true
        }
        list.viewTreeObserver.addOnPreDrawListener(check)
        repeat(10) {
            frame()
            draw()
        }
        list.viewTreeObserver.removeOnPreDrawListener(check)
        return highlighted
    }

    /** "Market" with the [subtasks] (folded when [marketFolded]), then the [tasks]. */
    private fun insertList(
        subtasks: List<String> = listOf("Milk", "Bread", "Eggs", "Butter"),
        marketFolded: Boolean = false,
        tasks: List<String> = listOf("Call the bank"),
    ) =
        runBlocking(Dispatchers.IO) {
            val market = createListItem("Market", order = 0).apply { collapsed = marketFolded }
            database
                .getBaseNoteDao()
                .insert(
                    createBaseNote(
                        type = Type.LIST,
                        title = "Groceries",
                        items =
                            listOf(market) +
                                subtasks.mapIndexed { index, body ->
                                    createListItem(body, isChild = true, order = index + 1)
                                } +
                                tasks.mapIndexed { index, body ->
                                    createListItem(body, order = subtasks.size + 1 + index)
                                },
                    )
                )
        }

    private fun savedItems(id: Long) =
        runBlocking(Dispatchers.IO) { database.getBaseNoteDao().get(id)!! }
            .items
            .sortedBy { it.order }

    private class Editor(val controller: ActivityController<EditListActivity>) {
        val activity: EditListActivity = controller.get()
        val list: RecyclerView = activity.findViewById(R.id.MainListView)

        /** The row of [body], if laid out: the list leaves out the rows of the items folded. */
        fun holderOrNull(body: String): ListItemVH? =
            list.itemRows().firstOrNull { it.binding.EditText.text.toString() == body }

        fun holder(body: String): ListItemVH =
            holderOrNull(body) ?: throw AssertionError("$body not laid out")

        /**
         * Whether the item [body] is folded away: its row left out of the list, or without height.
         */
        fun isFolded(body: String): Boolean =
            holderOrNull(body)?.let { it.collapsed || it.itemView.height == 0 } ?: true

        /** The items of the list, a subtask with ">". */
        fun items(): List<String> =
            list.itemsAdapter.items.map { (if (it.isChild) ">" else "") + it.body }

        /** The items as shown by the rows laid out, a subtask with ">". */
        fun shown(): List<String> =
            list.itemRows().map { holder ->
                (if (holder.boundIsChild) ">" else "") + holder.binding.EditText.text
            }

        /** The rows laid out show the items at their positions. */
        fun assertRowsShowItems() {
            val items = items()
            val rows = list.itemRows()
            assertTrue(rows.isNotEmpty())
            rows.forEach { holder ->
                val shown = (if (holder.boundIsChild) ">" else "") + holder.binding.EditText.text
                assertEquals(items[holder.bindingAdapterPosition], shown)
            }
        }

        /** All the items laid out (a short list), none folded away. */
        fun assertNothingFolded() {
            assertEquals(list.itemsAdapter.itemCount, list.itemRows().size)
            list.itemRows().forEach { holder ->
                assertFalse("item ${holder.bindingAdapterPosition} folded", holder.collapsed)
                assertTrue(holder.itemView.height > 0)
            }
        }

        /** How far the list is scrolled from its top. */
        val scrolled: Int
            get() = list.computeVerticalScrollOffset()

        /**
         * Draws the note as the screen does. A software canvas skips the views without height,
         * which the screen still draws (each item has its display list): each item is drawn too.
         */
        fun draw() {
            val root = activity.window.decorView
            val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            root.draw(canvas)
            for (i in 0 until list.childCount) {
                list.getChildAt(i).draw(canvas)
            }
            bitmap.recycle()
        }

        private var downTime = 0L
        private var x = 0f
        private var lastY = 0f

        private fun touch(action: Int, y: Float) {
            val event = MotionEvent.obtain(downTime, SystemClock.uptimeMillis(), action, x, y, 0)
            list.dispatchTouchEvent(event)
            event.recycle()
        }

        /** Whether the row of [holder] is entirely in sight. */
        fun inSight(holder: ListItemVH): Boolean {
            val row = holder.binding.SwipeLayout
            val visible = Rect()
            return row.getGlobalVisibleRect(visible) && visible.height() == row.height
        }

        /** Moves sideways, as a finger dragging an item left or right. */
        fun moveSideways(dx: Float) {
            x += dx
            touch(MotionEvent.ACTION_MOVE, lastY)
            draw()
        }

        /** Picks up the item of [holder] by its drag zone, at the start of its row. */
        fun pickUp(holder: ListItemVH) {
            val row = holder.binding.SwipeLayout
            downTime = SystemClock.uptimeMillis()
            x = holder.itemView.left + 2f
            lastY = holder.itemView.top + (row.top + row.bottom) / 2f
            touch(MotionEvent.ACTION_DOWN, lastY)
            moveBy(-holder.binding.DragHandle.height / 2f)
            assertTrue("picked up", holder.itemView.elevation > 0f)
        }

        fun moveBy(dy: Float) {
            lastY += dy
            touch(MotionEvent.ACTION_MOVE, lastY)
            // The list draws the dragged item: the drag starts there
            draw()
        }

        fun release() {
            touch(MotionEvent.ACTION_UP, lastY)
        }

        /** Swipes the item of [holder] left, as the user does: out of its task. */
        fun swipeLeft(holder: ListItemVH) {
            holder.binding.SwipeLayout.closeDrawer(DIRECTION_LEFT, false, true)
        }

        fun close() = controller.pause().stop().destroy()
    }

    private fun open(id: Long): Editor {
        val editor =
            Editor(
                Robolectric.buildActivity(
                        EditListActivity::class.java,
                        Intent(context, EditListActivity::class.java)
                            .putExtra(EditActivity.EXTRA_SELECTED_BASE_NOTE, id),
                    )
                    .setup()
            )
        frames()
        return editor
    }

    @Test
    fun `a subtask swiped left out of the middle of its task goes after it, without subtasks`() {
        val id = insertList()
        val editor = open(id)
        try {
            assertEquals(
                listOf("Market", ">Milk", ">Bread", ">Eggs", ">Butter", "Call the bank"),
                editor.shown(),
            )

            // Being written, the cursor at its end
            editor.holder("Bread").binding.EditText.apply {
                requestFocus()
                setSelection(length())
            }
            editor.swipeLeft(editor.holder("Bread"))
            frames()

            // After its task and all its subtasks, which stay with their task
            val expected = listOf("Market", ">Milk", ">Eggs", ">Butter", "Bread", "Call the bank")
            assertEquals(expected, editor.items())
            assertEquals(expected, editor.shown())
            // Still being written, the cursor where it was
            editor.holder("Bread").binding.EditText.apply {
                assertTrue(hasFocus())
                assertEquals(length(), selectionStart)
            }
            // A task without subtasks: no chevron folding any
            assertEquals(View.INVISIBLE, editor.holder("Bread").binding.FoldSubtasks.visibility)
            assertEquals(View.VISIBLE, editor.holder("Market").binding.FoldSubtasks.visibility)
            editor.activity.window.decorView.captureRoboImage("$FOLDER/00_unindented.png")
        } finally {
            editor.activity.finish()
            editor.close()
        }
        frames()
        assertEquals(
            listOf("Market", ">Milk", ">Eggs", ">Butter", "Bread", "Call the bank"),
            savedItems(id).map { (if (it.isChild) ">" else "") + it.body },
        )
    }

    @Test
    fun `the subtask swiped left and picked up stays shown, and the note can be drawn`() {
        val editor = open(insertList())
        try {
            editor.swipeLeft(editor.holder("Bread"))
            frames()

            // Picked up, as the user did: it vanished with the subtasks, then the app crashed
            // while drawing it
            val bread = editor.holder("Bread")
            editor.pickUp(bread)
            frames()
            editor.draw()
            fun assertFolded() {
                assertFalse("Bread folded away", bread.collapsed)
                assertTrue(bread.itemView.height > 0)
                // A task, even without subtasks: the subtasks of the others fold (17d)
                listOf("Milk", "Eggs", "Butter").forEach {
                    assertTrue("$it folded", editor.isFolded(it))
                }
                assertFalse(editor.holder("Market").collapsed)
                assertFalse(editor.holder("Call the bank").collapsed)
            }
            assertFolded()
            editor.activity.window.decorView.captureRoboImage("$FOLDER/01_unindented_dragged.png")

            // Then moved up
            editor.moveBy(-40f)
            editor.moveBy(-40f)
            frames()
            editor.draw()
            assertFolded()
            editor.release()
            frames()
            editor.draw()
            editor.assertNothingFolded()
        } finally {
            editor.close()
        }
    }

    @Test
    fun `a subtask dropped out of its task is shown as the task it becomes`() {
        val editor = open(insertList())
        try {
            // Dragged left, out of its task, then down over the other subtasks of "Market": dropped
            // as a task, after them. (Formerly a task dropped among subtasks, then, since 17e, a
            // task moved down and right, both dropped as a subtask; since 17f a task moved stays a
            // task: a subtask moved out of its task changes its level on drop the same way)
            val milk = editor.holder("Milk")
            editor.pickUp(milk)
            editor.moveSideways(-milk.itemView.resources.getDimension(R.dimen.list_item_indent))
            frames()
            editor.draw()
            editor.moveBy(milk.itemView.height * 2.5f)
            frames()
            editor.draw()
            editor.release()
            frames()
            editor.draw()

            assertEquals(
                listOf("Market", ">Bread", ">Eggs", ">Butter", "Milk", "Call the bank"),
                editor.items(),
            )
            assertEquals(editor.items(), editor.shown())
        } finally {
            editor.close()
        }
    }

    @Test
    fun `a task unindented by a swipe isn't folded away with the subtasks when a task is dragged`() {
        val editor = open(insertList())
        try {
            // The last subtask: a task where it is, shown as one
            editor.swipeLeft(editor.holder("Butter"))
            frames()
            val expected = listOf("Market", ">Milk", ">Bread", ">Eggs", "Butter", "Call the bank")
            assertEquals(expected, editor.items())
            assertEquals(expected, editor.shown())

            // A task with subtasks dragged: all the subtasks fold, the tasks stay
            editor.pickUp(editor.holder("Market"))
            editor.moveBy(20f)
            frames()
            editor.draw()

            assertTrue("Milk folded", editor.isFolded("Milk"))
            assertFalse("Butter, a task, folded away", editor.holder("Butter").collapsed)
            assertTrue(editor.holder("Butter").itemView.height > 0)
            assertFalse(editor.holder("Market").collapsed)
            editor.release()
            frames()
        } finally {
            editor.close()
        }
    }

    @Test
    fun `an item lifted or highlighted is drawn again once its row changes`() {
        val editor = open(insertList())
        try {
            // Lifted, as when picked up, then folded away and unfolded: its row is fitted again
            val milk = editor.holder("Milk")
            milk.onDragStarted()
            editor.draw()
            milk.setCollapsed(true)
            frames()
            editor.draw()
            milk.setCollapsed(false)
            frames()
            editor.draw()
            milk.onDragEnded()

            // Highlighted, as when dropped, while its row changes
            val market = editor.holder("Market")
            market.highlightDrop()
            editor.draw()
            market.setCollapsed(true)
            frames()
            editor.draw()
            market.setCollapsed(false)
            frames()
            editor.draw()
        } finally {
            editor.close()
        }
    }

    /** "Market" with subtasks enough for the list to go out of sight. */
    private val manySubtasks = (1..20).map { "Item $it" }

    @Test
    fun `a subtask swiped left out of sight is followed and highlighted`() {
        val editor = open(insertList(manySubtasks))
        try {
            assertEquals(0, editor.scrolled)
            assertFalse(
                "already in sight",
                editor.holderOrNull("Item 20")?.let { editor.inSight(it) } ?: false,
            )

            editor.swipeLeft(editor.holder("Item 2"))
            val highlighted = editor.followed("Item 2")

            assertEquals(
                listOf("Market") +
                    (manySubtasks - "Item 2").map { ">$it" } +
                    listOf("Item 2", "Call the bank"),
                editor.items(),
            )
            // The note scrolled to its new place, after "Item 20", and it is highlighted as a
            // dropped task
            val moved = editor.holder("Item 2")
            assertTrue("scrolled", editor.scrolled > 0)
            assertTrue("in sight", editor.inSight(moved))
            assertTrue("highlighted", highlighted)
            editor.activity.window.decorView.captureRoboImage("$FOLDER/02_unindented_followed.png")
        } finally {
            editor.close()
        }
    }

    @Test
    fun `a subtask dragged left and dropped in place is followed and highlighted once it settles`() {
        val editor = open(insertList(manySubtasks))
        try {
            val item = editor.holder("Item 2")
            editor.pickUp(item)
            // Left, out of its task, and let go where it was
            editor.moveSideways(-item.itemView.resources.getDimension(R.dimen.list_item_indent))
            frames()
            editor.release()
            val highlighted = editor.followed("Item 2")

            assertEquals(
                listOf("Market") +
                    (manySubtasks - "Item 2").map { ">$it" } +
                    listOf("Item 2", "Call the bank"),
                editor.items(),
            )
            editor.assertRowsShowItems()
            val moved = editor.holder("Item 2")
            assertTrue("scrolled", editor.scrolled > 0)
            assertTrue("in sight", editor.inSight(moved))
            assertTrue("highlighted", highlighted)
            // No longer lifted: settled, then highlighted
            assertEquals(0f, moved.itemView.elevation)
        } finally {
            editor.close()
        }
    }

    @Test
    fun `the last subtask swiped left stays where it is, without being highlighted`() {
        val editor = open(insertList())
        try {
            editor.swipeLeft(editor.holder("Butter"))
            assertFalse(editor.followed("Butter"))
            assertEquals(
                listOf("Market", ">Milk", ">Bread", ">Eggs", "Butter", "Call the bank"),
                editor.items(),
            )
        } finally {
            editor.close()
        }
    }

    @Test
    fun `a task without subtasks dragged folds all the subtasks, unfolded once dropped`() {
        val id = insertList()
        val editor = open(id)
        try {
            val bank = editor.holder("Call the bank")
            editor.pickUp(bank)
            editor.moveBy(-10f)
            frames()
            editor.draw()

            // As for a task with subtasks: all of them fold, never the dragged task
            listOf("Milk", "Bread", "Eggs", "Butter").forEach {
                assertTrue("$it folded", editor.isFolded(it))
            }
            assertFalse(editor.holder("Market").collapsed)
            assertFalse(bank.collapsed)
            assertTrue(bank.itemView.height > 0)
            editor.activity.window.decorView.captureRoboImage("$FOLDER/03_task_dragged.png")

            // Let go where it was: everything unfolds, nothing changes
            editor.moveBy(10f)
            editor.release()
            frames()
            editor.draw()
            editor.assertNothingFolded()
            val expected = listOf("Market", ">Milk", ">Bread", ">Eggs", ">Butter", "Call the bank")
            assertEquals(expected, editor.items())
            assertEquals(expected, editor.shown())
        } finally {
            editor.activity.finish()
            editor.close()
        }
        frames()
        // The folds kept with the note are unchanged
        assertTrue(savedItems(id).none { it.collapsed })
    }

    @Test
    fun `a task without subtasks dragged up passes over a task with its subtasks, not among them`() {
        val editor = open(insertList())
        try {
            val bank = editor.holder("Call the bank")
            editor.pickUp(bank)
            frames()
            editor.draw()
            // The subtasks folded, it is shown under "Market" (the note can't scroll): moved up by
            // one item and a half, over "Market" with its subtasks (formerly over "Butter" and half
            // of "Eggs", among the subtasks)
            repeat(3) { editor.moveBy(-bank.itemView.height / 2f) }
            frames()
            editor.release()
            frames()
            editor.draw()

            // A task, before "Market" and its subtasks
            val expected = listOf("Call the bank", "Market", ">Milk", ">Bread", ">Eggs", ">Butter")
            assertEquals(expected, editor.items())
            assertEquals(expected, editor.shown())
        } finally {
            editor.close()
        }
    }

    @Test
    fun `a task without subtasks picked up and let go stays where it is, between two tasks`() {
        val editor = open(insertList(tasks = listOf("Call the bank", "Post office")))
        try {
            val bank = editor.holder("Call the bank")
            editor.pickUp(bank)
            frames()
            editor.draw()
            editor.moveBy(-4f)
            frames()
            editor.draw()
            editor.release()
            frames()
            editor.draw()

            val expected =
                listOf(
                    "Market",
                    ">Milk",
                    ">Bread",
                    ">Eggs",
                    ">Butter",
                    "Call the bank",
                    "Post office",
                )
            assertEquals(expected, editor.items())
            assertEquals(expected, editor.shown())
        } finally {
            editor.close()
        }
    }

    @Test
    fun `a task folded by the user stays folded once a task without subtasks is dropped`() {
        val id = insertList(marketFolded = true)
        val editor = open(id)
        try {
            listOf("Milk", "Bread", "Eggs", "Butter").forEach {
                assertTrue("$it folded", editor.isFolded(it))
            }
            val bank = editor.holder("Call the bank")
            editor.pickUp(bank)
            editor.moveBy(-10f)
            frames()
            editor.moveBy(10f)
            editor.release()
            frames()
            editor.draw()

            listOf("Milk", "Bread", "Eggs", "Butter").forEach {
                assertTrue("$it still folded", editor.isFolded(it))
            }
            assertFalse(editor.holder("Market").collapsed)
            assertFalse(editor.holder("Call the bank").collapsed)
        } finally {
            editor.activity.finish()
            editor.close()
        }
        frames()
        assertEquals(
            listOf(true),
            savedItems(id).filter { it.body == "Market" }.map { it.collapsed },
        )
    }
}

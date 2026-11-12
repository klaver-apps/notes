package com.klaver.notes.presentation.activity.note

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import androidx.recyclerview.widget.RecyclerView
import androidx.test.ext.junit.runners.AndroidJUnit4
import cn.leaqi.drawer.SwipeDrawer.DIRECTION_LEFT
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import com.klaver.notes.R
import com.klaver.notes.data.ShadowContextImplMedia
import com.klaver.notes.data.imports.google.GoogleKeepImporterTest.Companion.createBaseNote
import com.klaver.notes.data.model.Type
import com.klaver.notes.presentation.view.note.listitem.adapter.ListItemAdapter
import com.klaver.notes.presentation.view.note.listitem.adapter.ListItemVH
import com.klaver.notes.test.FakeAndroidKeyStore
import com.klaver.notes.test.context
import com.klaver.notes.test.createListItem
import com.klaver.notes.test.database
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
 * (StackOverflowError while drawing it).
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
        repeat(5) {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100))
            Thread.sleep(20)
        }
    }

    private fun insertList() =
        runBlocking(Dispatchers.IO) {
            database
                .getBaseNoteDao()
                .insert(
                    createBaseNote(
                        type = Type.LIST,
                        title = "Groceries",
                        items =
                            listOf(
                                createListItem("Market", order = 0),
                                createListItem("Milk", isChild = true, order = 1),
                                createListItem("Bread", isChild = true, order = 2),
                                createListItem("Eggs", isChild = true, order = 3),
                                createListItem("Butter", isChild = true, order = 4),
                                createListItem("Call the bank", order = 5),
                            ),
                    )
                )
        }

    private class Editor(val controller: ActivityController<EditListActivity>) {
        val activity: EditListActivity = controller.get()
        val list: RecyclerView = activity.findViewById(R.id.MainListView)

        fun holder(position: Int) = list.findViewHolderForAdapterPosition(position) as ListItemVH

        fun holder(body: String): ListItemVH =
            (0 until list.adapter!!.itemCount)
                .map { holder(it) }
                .first { it.binding.EditText.text.toString() == body }

        /** The items of the list, a subtask with ">". */
        fun items(): List<String> =
            (list.adapter as ListItemAdapter).items.map { (if (it.isChild) ">" else "") + it.body }

        /** The items as shown by their views, a subtask with ">". */
        fun shown(): List<String> =
            (0 until list.adapter!!.itemCount).map { position ->
                val holder = holder(position)
                (if (holder.boundIsChild) ">" else "") + holder.binding.EditText.text
            }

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
        val saved = runBlocking(Dispatchers.IO) { database.getBaseNoteDao().get(id)!! }
        assertEquals(
            listOf("Market", ">Milk", ">Eggs", ">Butter", "Bread", "Call the bank"),
            saved.items.sortedBy { it.order }.map { (if (it.isChild) ">" else "") + it.body },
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
            fun assertNothingFolded() {
                assertFalse("Bread folded away", bread.collapsed)
                assertTrue(bread.itemView.height > 0)
                // A task without subtasks: nothing folds while it is dragged
                (0 until editor.list.adapter!!.itemCount).forEach { position ->
                    assertFalse("item $position folded", editor.holder(position).collapsed)
                }
            }
            assertNothingFolded()
            editor.activity.window.decorView.captureRoboImage("$FOLDER/01_unindented_dragged.png")

            // Then moved up
            editor.moveBy(-40f)
            editor.moveBy(-40f)
            frames()
            editor.draw()
            assertNothingFolded()
            editor.release()
            frames()
            editor.draw()
        } finally {
            editor.close()
        }
    }

    @Test
    fun `a task dropped among subtasks is shown as the subtask it becomes`() {
        val editor = open(insertList())
        try {
            editor.swipeLeft(editor.holder("Bread"))
            frames()

            // Dragged up over Butter and Eggs, dropped among the subtasks of Market
            val bread = editor.holder("Bread")
            editor.pickUp(bread)
            repeat(5) { editor.moveBy(-bread.itemView.height / 2f) }
            editor.release()
            frames()
            editor.draw()

            assertEquals(
                listOf("Market", ">Milk", ">Bread", ">Eggs", ">Butter", "Call the bank"),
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

            assertTrue("Milk folded", editor.holder("Milk").collapsed)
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
}

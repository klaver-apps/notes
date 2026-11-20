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
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import com.klaver.notes.R
import com.klaver.notes.data.ShadowContextImplMedia
import com.klaver.notes.data.imports.google.GoogleKeepImporterTest.Companion.createBaseNote
import com.klaver.notes.data.model.Type
import com.klaver.notes.presentation.view.note.listitem.adapter.ListItemVH
import com.klaver.notes.presentation.view.note.listitem.positionInList
import com.klaver.notes.test.FakeAndroidKeyStore
import com.klaver.notes.test.context
import com.klaver.notes.test.createListItem
import com.klaver.notes.test.database
import com.klaver.notes.test.itemRows
import com.klaver.notes.test.itemsAdapter
import java.time.Duration
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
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
 * An item dragged to an edge of the screen scrolls the list as far as it can go: a subtask up to
 * the first (or down to the last) subtask of its task, a task up to the top of the list. Seen on
 * the phone with a task of more subtasks than a screen: a subtask dragged up stopped one or two
 * subtasks above the top of the screen, the list no longer scrolling (down, it worked).
 *
 * The finger touches the window and stays at the edge, as on the phone: the list scrolls under it
 * by itself, frame after frame.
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
class EditListDragScrollTest {

    companion object {
        @JvmStatic
        @BeforeClass
        fun beforeClass() {
            FakeAndroidKeyStore.setup
        }

        private const val FOLDER = "EditListDragScrollTest"

        private const val SUBTASKS = 70

        /** Tasks, then "Courses" and its subtasks (">"), then tasks: more than a screen of each. */
        private val LONG_TASK =
            (1..8).map { "Avant $it" } +
                listOf("Courses") +
                (1..SUBTASKS).map { ">Article $it" } +
                (1..40).map { "Après $it" }
    }

    @After
    fun tearDown() {
        runBlocking(Dispatchers.IO) { database.clearAllTables() }
    }

    /** [items]: a subtask with ">", a checked item with "x" (after ">"). */
    private fun insertList(items: List<String>) =
        runBlocking(Dispatchers.IO) {
            database
                .getBaseNoteDao()
                .insert(
                    createBaseNote(
                        type = Type.LIST,
                        title = "Longue tâche",
                        items =
                            items.mapIndexed { index, item ->
                                val isChild = item.startsWith(">")
                                val body = item.removePrefix(">")
                                createListItem(
                                    body.removePrefix("x"),
                                    checked = body.startsWith("x"),
                                    isChild = isChild,
                                    order = index,
                                )
                            },
                    )
                )
        }

    private class Editor(val controller: ActivityController<EditListActivity>) {
        val activity: EditListActivity = controller.get()
        val list: RecyclerView = activity.findViewById(R.id.MainListView)
        private val root: View = activity.window.decorView

        fun holder(body: String): ListItemVH =
            holderOrNull(body) ?: throw AssertionError("$body not laid out")

        fun holderOrNull(body: String): ListItemVH? =
            list.itemRows().firstOrNull { it.binding.EditText.text.toString() == body }

        /** The items of the list, as given to [insertList]. */
        fun items(): List<String> =
            list.itemsAdapter.items.map {
                (if (it.isChild) ">" else "") + (if (it.checked) "x" else "") + it.body
            }

        fun draw() {
            val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            root.draw(canvas)
            for (i in 0 until list.childCount) {
                list.getChildAt(i).draw(canvas)
            }
            bitmap.recycle()
        }

        /** Top of the row of [holder] in the window, as drawn (translation included). */
        fun rowTop(holder: ListItemVH): Int {
            val location = IntArray(2)
            holder.binding.SwipeLayout.getLocationInWindow(location)
            return location[1]
        }

        /** Top and bottom of the list in the window. */
        val listTop: Int
            get() = IntArray(2).also { list.getLocationInWindow(it) }[1]

        val listBottom: Int
            get() = listTop + list.height

        /** Whether the row of [body] is laid out and entirely on screen, as drawn. */
        fun onScreen(body: String): Boolean {
            val holder = holderOrNull(body) ?: return false
            if (holder.itemView.height == 0) return false
            val top = rowTop(holder)
            return top >= listTop && top + holder.binding.SwipeLayout.height <= listBottom
        }

        /**
         * Scrolls the note so that the row of [body] is at [fraction] of the height of the view.
         */
        fun scrollRowTo(body: String, fraction: Float) {
            if (holderOrNull(body) == null) {
                val position = list.itemsAdapter.items.indexOfFirst { it.body == body }
                list.scrollToPosition(list.positionInList(list.itemsAdapter, position))
                frames()
            }
            val target = listTop + list.height * fraction
            list.scrollBy(0, (rowTop(holder(body)) - target).toInt())
            frames()
        }

        private var downTime = 0L
        var fingerX = 0f
        var fingerY = 0f

        private fun touch(action: Int) {
            val event =
                MotionEvent.obtain(
                    downTime,
                    SystemClock.uptimeMillis(),
                    action,
                    fingerX,
                    fingerY,
                    0,
                )
            root.dispatchTouchEvent(event)
            event.recycle()
        }

        /** Puts the finger on the drag zone of [body] and moves it a little, until lifted. */
        fun pickUp(body: String): ListItemVH {
            val holder = holder(body)
            val location = IntArray(2)
            holder.itemView.getLocationInWindow(location)
            downTime = SystemClock.uptimeMillis()
            fingerX = location[0] + 2f
            fingerY = rowTop(holder) + holder.binding.SwipeLayout.height / 2f
            touch(MotionEvent.ACTION_DOWN)
            repeat(8) {
                if (holder.itemView.elevation == 0f) {
                    moveBy(-4f)
                }
            }
            assertTrue("picked up", holder.itemView.elevation > 0f)
            frames()
            draw()
            return holder
        }

        /** Moves the finger by [dy], a few pixels at a time, as a finger does. */
        fun moveBy(dy: Float) {
            val steps = (abs(dy) / 6f).toInt().coerceAtLeast(1)
            repeat(steps) {
                fingerY += dy / steps
                touch(MotionEvent.ACTION_MOVE)
                draw()
            }
        }

        /**
         * Keeps the finger where it is, the list scrolling by itself, until [done] or for at most
         * [seconds]: one frame at a time, the list drawn after each.
         */
        fun hold(seconds: Int, done: () -> Boolean) {
            repeat(seconds * 30) {
                if (done()) return
                shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(33))
                draw()
            }
        }

        fun release() {
            touch(MotionEvent.ACTION_UP)
        }

        val scrolled: Int
            get() = list.computeVerticalScrollOffset()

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

    private fun Editor.settle() {
        frames()
        draw()
        frames()
        draw()
    }

    /**
     * Picks up [dragged] and holds it at the top edge of the view until [target] is on screen (or
     * 20 seconds), then a little longer (the item shown over [target], as far up as it can go), and
     * lets go.
     */
    private fun Editor.dragUpTo(dragged: String, target: String, capture: String? = null) {
        scrollRowTo(dragged, 0.6f)
        val holder = pickUp(dragged)
        // To the top edge of the view, and held there
        moveBy(listTop + holder.itemView.height / 4f - fingerY)
        hold(seconds = 20) { onScreen(target) }
        assertTrue(
            "$target reached, the list scrolled by $scrolled, rows laid out: " +
                list.itemRows().joinToString { it.binding.EditText.text.toString() },
            onScreen(target),
        )
        // Still held at the edge: shown over it, at the top of the subtasks (or of the items)
        frames()
        draw()
        capture?.let { activity.window.decorView.captureRoboImage("$FOLDER/$it.png") }
        release()
        settle()
    }

    private fun Editor.dragDownTo(dragged: String, target: String) {
        scrollRowTo(dragged, 0.4f)
        val holder = pickUp(dragged)
        moveBy(listBottom - holder.itemView.height / 4f - fingerY)
        hold(seconds = 20) { onScreen(target) }
        assertTrue("$target reached, the list scrolled by $scrolled", onScreen(target))
        frames()
        draw()
        release()
        settle()
    }

    @Test
    fun `a subtask dragged up to the top of the screen scrolls up to the first subtask of its task`() {
        val editor = open(insertList(LONG_TASK))
        try {
            editor.dragUpTo("Article 50", "Article 1", capture = "00_subtask_up_to_the_first")

            val expected = LONG_TASK.toMutableList()
            expected.remove(">Article 50")
            expected.add(expected.indexOf("Courses") + 1, ">Article 50")
            assertEquals(expected, editor.items())
        } finally {
            editor.close()
        }
    }

    @Test
    fun `a subtask dragged down to the bottom of the screen scrolls down to the last subtask of its task`() {
        val editor = open(insertList(LONG_TASK))
        try {
            editor.dragDownTo("Article 20", "Article $SUBTASKS")

            val expected = LONG_TASK.toMutableList()
            expected.remove(">Article 20")
            expected.add(expected.indexOf(">Article $SUBTASKS") + 1, ">Article 20")
            assertEquals(expected, editor.items())
        } finally {
            editor.close()
        }
    }

    @Test
    fun `a subtask among checked subtasks kept at the bottom, dragged up, scrolls up to the first subtask`() {
        // Auto-sort (the default): the checked subtasks closing the task, folded
        val items =
            (1..8).map { "Avant $it" } +
                listOf("Courses") +
                (1..SUBTASKS).map { ">Article $it" } +
                (1..5).map { ">xFait $it" } +
                (1..40).map { "Après $it" }
        val editor = open(insertList(items))
        try {
            editor.dragUpTo("Article 60", "Article 1")

            val expected = items.toMutableList()
            expected.remove(">Article 60")
            expected.add(expected.indexOf("Courses") + 1, ">Article 60")
            assertEquals(expected, editor.items())
        } finally {
            editor.close()
        }
    }

    @Test
    fun `a task dragged up to the top of the screen scrolls up to the first task`() {
        val items = (1..60).map { "Tâche $it" } + LONG_TASK
        val editor = open(insertList(items))
        try {
            editor.dragUpTo("Après 10", "Tâche 1")

            val expected = items.toMutableList()
            expected.remove("Après 10")
            expected.add(0, "Après 10")
            assertEquals(expected, editor.items())
        } finally {
            editor.close()
        }
    }
}

private fun frames() {
    repeat(5) {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100))
        Thread.sleep(20)
    }
}

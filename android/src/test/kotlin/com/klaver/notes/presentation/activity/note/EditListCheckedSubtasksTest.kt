package com.klaver.notes.presentation.activity.note

import android.content.Intent
import android.os.Looper
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import androidx.test.ext.junit.runners.AndroidJUnit4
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
import com.klaver.notes.test.itemRow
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
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.SQLiteMode

/**
 * The subtasks of a task fold under it, from the chevron left of it, and the checked subtasks
 * closing a task are folded under a toggle, folded by default, with "Subtask" above them.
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
class EditListCheckedSubtasksTest {

    companion object {
        private const val SAVE_TIMEOUT_MILLIS = 15_000L

        @JvmStatic
        @BeforeClass
        fun beforeClass() {
            FakeAndroidKeyStore.setup
        }

        private const val FOLDER = "EditListCheckedSubtasksTest"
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
                                createListItem("Eggs", checked = true, isChild = true, order = 3),
                                createListItem("Butter", checked = true, isChild = true, order = 4),
                                createListItem("Call the bank", order = 5),
                            ),
                    )
                )
        }

    @Test
    fun `checked subtasks are folded under a toggle, with Subtask above them`() {
        val controller =
            Robolectric.buildActivity(
                    EditListActivity::class.java,
                    Intent(context, EditListActivity::class.java)
                        .putExtra(EditActivity.EXTRA_SELECTED_BASE_NOTE, insertList()),
                )
                .setup()
        try {
            val activity = controller.get()
            val list = activity.findViewById<RecyclerView>(R.id.MainListView)
            fun holder(position: Int) = list.itemRow(position)!!
            // Folded away: not laid out
            fun height(position: Int) = list.itemRow(position)?.itemView?.height ?: 0
            fun ListItemVH.header() = itemView.findViewById<View>(R.id.CheckedSubtasks)

            fun ListItemVH.isAddSubtaskShown() =
                itemView.findViewById<View>(R.id.AddSubtask)?.visibility == View.VISIBLE
            frames()

            // Folded by default: only the header of the first one, the others take no room
            val first = holder(3)
            assertEquals(View.VISIBLE, first.header().visibility)
            assertEquals(
                "2 checked subtasks",
                first.itemView.findViewById<TextView>(R.id.CheckedSubtasksText).text.toString(),
            )
            assertEquals(View.GONE, first.binding.SwipeLayout.visibility)
            assertEquals(0, height(4))
            // "Subtask" in the header, above them, no longer under the last unchecked subtask
            assertFalse(holder(2).isAddSubtaskShown())
            assertEquals(
                View.VISIBLE,
                first.itemView.findViewById<View>(R.id.CheckedSubtasksAdd).visibility,
            )
            activity.window.decorView.captureRoboImage("$FOLDER/00_folded.png")

            // Unfolded
            first.itemView.findViewById<View>(R.id.CheckedSubtasksToggle).performClick()
            frames()
            assertEquals(View.VISIBLE, holder(3).binding.SwipeLayout.visibility)
            assertTrue(height(4) > 0)
            assertEquals(View.VISIBLE, holder(3).header().visibility)
            activity.window.decorView.captureRoboImage("$FOLDER/01_unfolded.png")

            // Folded again
            holder(3).itemView.findViewById<View>(R.id.CheckedSubtasksToggle).performClick()
            frames()
            assertEquals(View.GONE, holder(3).binding.SwipeLayout.visibility)
            assertEquals(0, height(4))

            // "Subtask" adds an unchecked subtask before the checked ones, which keep the header
            holder(3).itemView.findViewById<View>(R.id.CheckedSubtasksAdd).performClick()
            frames()
            assertEquals(7, list.itemsAdapter.itemCount)
            assertEquals(View.VISIBLE, holder(3).binding.SwipeLayout.visibility)
            assertFalse(holder(3).binding.CheckBox.isChecked)
            assertTrue(holder(3).boundIsChild)
            assertEquals(View.GONE, holder(3).header()?.visibility ?: View.GONE)
            assertEquals(View.VISIBLE, holder(4).header().visibility)
            assertEquals(0, height(5))
        } finally {
            controller.pause().stop().destroy()
        }
    }

    @Test
    fun `a task folds its subtasks under it, kept with the note`() {
        val id = insertList()
        val controller =
            Robolectric.buildActivity(
                    EditListActivity::class.java,
                    Intent(context, EditListActivity::class.java)
                        .putExtra(EditActivity.EXTRA_SELECTED_BASE_NOTE, id),
                )
                .setup()
        val activity = controller.get()
        val list = activity.findViewById<RecyclerView>(R.id.MainListView)
        fun holder(position: Int) = list.itemRow(position)!!
        // Folded away: not laid out
        fun height(position: Int) = list.itemRow(position)?.itemView?.height ?: 0
        fun badge() = holder(0).itemView.findViewById<TextView>(R.id.DragBadge)
        frames()

        // The chevron only on the task with subtasks, pointing to them
        assertEquals(View.VISIBLE, holder(0).binding.FoldSubtasks.visibility)
        assertEquals(90f, holder(0).binding.FoldSubtasks.rotation)
        assertEquals(View.INVISIBLE, holder(1).binding.FoldSubtasks.visibility)
        assertEquals(View.INVISIBLE, holder(5).binding.FoldSubtasks.visibility)

        // Folded: its subtasks take no room, it shows how many are still to do (Milk, Bread; Eggs
        // and Butter are checked)
        holder(0).binding.FoldSubtasks.performClick()
        frames()
        (1..4).forEach { assertEquals("subtask $it", 0, height(it)) }
        assertEquals(0f, holder(0).binding.FoldSubtasks.rotation)
        assertEquals(View.VISIBLE, badge().visibility)
        assertEquals("2 subtasks", badge().text.toString())
        activity.window.decorView.captureRoboImage("$FOLDER/02_task_folded.png")

        // "Next" on it: a task after its subtasks, it stays folded
        holder(0).binding.EditText.onEditorAction(EditorInfo.IME_ACTION_NEXT)
        frames()
        assertEquals(7, list.itemsAdapter.itemCount)
        assertFalse(holder(5).boundIsChild)
        assertEquals(View.VISIBLE, holder(5).binding.SwipeLayout.visibility)
        assertTrue(height(5) > 0)
        assertEquals(0, height(1))

        // Saved folded: in the background once the editor is closed, which can take more than a
        // few frames under load (a full run of the tests)
        activity.finish()
        controller.pause().stop().destroy()
        val deadline = System.currentTimeMillis() + SAVE_TIMEOUT_MILLIS
        var saved = runBlocking(Dispatchers.IO) { database.getBaseNoteDao().get(id)!! }
        while (
            !saved.items.first { it.body == "Market" }.collapsed &&
                System.currentTimeMillis() < deadline
        ) {
            frames()
            saved = runBlocking(Dispatchers.IO) { database.getBaseNoteDao().get(id)!! }
        }
        assertTrue(saved.items.first { it.body == "Market" }.collapsed)
        assertFalse(saved.items.first { it.body == "Milk" }.collapsed)

        // Opened again: still folded; unfolded from the chevron
        val reopened =
            Robolectric.buildActivity(
                    EditListActivity::class.java,
                    Intent(context, EditListActivity::class.java)
                        .putExtra(EditActivity.EXTRA_SELECTED_BASE_NOTE, id),
                )
                .setup()
        try {
            val list2 = reopened.get().findViewById<RecyclerView>(R.id.MainListView)
            fun holder2(position: Int) = list2.itemRow(position)!!
            fun height2(position: Int) = list2.itemRow(position)?.itemView?.height ?: 0
            frames()
            assertEquals(0, height2(1))
            holder2(0).binding.FoldSubtasks.performClick()
            frames()
            assertTrue(height2(1) > 0)
            assertEquals(90f, holder2(0).binding.FoldSubtasks.rotation)
        } finally {
            reopened.pause().stop().destroy()
        }
    }

    @Test
    fun `the badge of a folded task counts its subtasks still to do, as they change`() {
        val id = insertList()
        val controller =
            Robolectric.buildActivity(
                    EditListActivity::class.java,
                    Intent(context, EditListActivity::class.java)
                        .putExtra(EditActivity.EXTRA_SELECTED_BASE_NOTE, id),
                )
                .setup()
        try {
            val activity = controller.get()
            val list = activity.findViewById<RecyclerView>(R.id.MainListView)
            fun row(body: String) =
                list.itemRows().first { it.binding.EditText.text.toString() == body }
            fun badge() = row("Market").itemView.findViewById<TextView>(R.id.DragBadge)
            fun fold() = row("Market").binding.FoldSubtasks.performClick()
            frames()

            // Milk checked: Bread is left
            row("Milk").binding.CheckBox.performClick()
            frames()
            fold()
            frames()
            assertEquals(View.VISIBLE, badge().visibility)
            assertEquals("1 subtask", badge().text.toString())

            // Milk unchecked by "Undo", the task folded: counted again
            activity.changeHistory.undo()
            frames()
            assertEquals(0f, row("Market").binding.FoldSubtasks.rotation)
            assertEquals(View.VISIBLE, badge().visibility)
            assertEquals("2 subtasks", badge().text.toString())

            // All its subtasks checked: no badge
            fold()
            frames()
            row("Milk").binding.CheckBox.performClick()
            frames()
            row("Bread").binding.CheckBox.performClick()
            frames()
            fold()
            frames()
            assertEquals(0f, row("Market").binding.FoldSubtasks.rotation)
            assertTrue(badge() == null || badge().visibility != View.VISIBLE)
        } finally {
            controller.pause().stop().destroy()
        }
    }
}

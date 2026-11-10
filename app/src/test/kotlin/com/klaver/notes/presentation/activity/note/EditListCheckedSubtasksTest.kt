package com.klaver.notes.presentation.activity.note

import android.content.Intent
import android.os.Looper
import android.view.View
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
 * The checked subtasks closing a task are folded under a toggle, folded by default, with "Subtask"
 * above them.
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
            fun holder(position: Int) =
                list.findViewHolderForAdapterPosition(position) as ListItemVH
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
            assertEquals(0, holder(4).itemView.height)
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
            assertTrue(holder(4).itemView.height > 0)
            assertEquals(View.VISIBLE, holder(3).header().visibility)
            activity.window.decorView.captureRoboImage("$FOLDER/01_unfolded.png")

            // Folded again
            holder(3).itemView.findViewById<View>(R.id.CheckedSubtasksToggle).performClick()
            frames()
            assertEquals(View.GONE, holder(3).binding.SwipeLayout.visibility)
            assertEquals(0, holder(4).itemView.height)

            // "Subtask" adds an unchecked subtask before the checked ones, which keep the header
            holder(3).itemView.findViewById<View>(R.id.CheckedSubtasksAdd).performClick()
            frames()
            assertEquals(7, list.adapter!!.itemCount)
            assertEquals(View.VISIBLE, holder(3).binding.SwipeLayout.visibility)
            assertFalse(holder(3).binding.CheckBox.isChecked)
            assertTrue(holder(3).boundIsChild)
            assertEquals(View.GONE, holder(3).header()?.visibility ?: View.GONE)
            assertEquals(View.VISIBLE, holder(4).header().visibility)
            assertEquals(0, holder(5).itemView.height)
        } finally {
            controller.pause().stop().destroy()
        }
    }
}

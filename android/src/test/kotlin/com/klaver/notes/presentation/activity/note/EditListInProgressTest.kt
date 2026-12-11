package com.klaver.notes.presentation.activity.note

import android.content.Intent
import android.os.Looper
import android.view.View
import androidx.recyclerview.widget.RecyclerView
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import com.google.android.material.checkbox.MaterialCheckBox
import com.klaver.notes.R
import com.klaver.notes.data.ShadowContextImplMedia
import com.klaver.notes.data.imports.google.GoogleKeepImporterTest.Companion.createBaseNote
import com.klaver.notes.data.model.ListItem
import com.klaver.notes.data.model.Type
import com.klaver.notes.presentation.view.note.listitem.adapter.ListItemVH
import com.klaver.notes.presentation.view.note.listitem.inProgressSinceText
import com.klaver.notes.test.FakeAndroidKeyStore
import com.klaver.notes.test.checkedRows
import com.klaver.notes.test.context
import com.klaver.notes.test.database
import com.klaver.notes.test.itemRow
import com.klaver.notes.test.itemRows
import java.time.Duration
import java.util.Calendar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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
 * The state "in progress" of the items of a list in the editor (`design/listes-en-cours-plan.md`):
 * the half box, the text in bold, "In progress since" under it, the long press on the box, a task
 * shown in progress while one of its subtasks is.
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
class EditListInProgressTest {

    companion object {
        private const val SAVE_TIMEOUT_MILLIS = 15_000L
        private const val FOLDER = "EditListInProgressTest"

        @JvmStatic
        @BeforeClass
        fun beforeClass() {
            FakeAndroidKeyStore.setup
        }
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

    /** Today at 9:40, a time that shows the same whatever the time of the run. */
    private val todayAt940 =
        Calendar.getInstance()
            .apply {
                set(Calendar.HOUR_OF_DAY, 9)
                set(Calendar.MINUTE, 40)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            .timeInMillis

    private val yesterday =
        Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }.timeInMillis

    private fun item(
        body: String,
        order: Int,
        isChild: Boolean = false,
        checked: Boolean = false,
        started: Long? = null,
    ) =
        ListItem(
            body,
            checked,
            isChild,
            order,
            mutableListOf(),
            checkedTimestamp = if (checked) 1_000L + order else null,
            startedTimestamp = started,
        )

    private fun insertList() =
        runBlocking(Dispatchers.IO) {
            database
                .getBaseNoteDao()
                .insert(
                    createBaseNote(
                        type = Type.LIST,
                        title = "Weekend",
                        items =
                            listOf(
                                item("Market", 0),
                                item("Milk", 1, isChild = true, started = todayAt940),
                                item("Bread", 2, isChild = true),
                                item("Call the bank", 3, started = yesterday),
                                item("Fix the bike", 4, started = 0),
                                item("Water the plants", 5),
                                item("Pay the rent", 6, checked = true, started = 500),
                            ),
                    )
                )
        }

    private fun open(id: Long) =
        Robolectric.buildActivity(
                EditListActivity::class.java,
                Intent(context, EditListActivity::class.java)
                    .putExtra(EditActivity.EXTRA_SELECTED_BASE_NOTE, id),
            )
            .setup()

    private fun ListItemVH.since(): String? =
        binding.InProgressSince.takeIf { it.visibility == View.VISIBLE }?.text?.toString()

    private fun ListItemVH.boxState() = binding.CheckBox.checkedState

    private fun ListItemVH.isBold() = binding.EditText.typeface.weight == 600

    private fun screenshot(name: String) {
        val controller = open(insertList())
        try {
            frames()
            controller.get().window.decorView.captureRoboImage("$FOLDER/$name.png")
        } finally {
            controller.pause().stop().destroy()
        }
    }

    @Test fun inProgressLight() = screenshot("00_in_progress_light")

    @Test @Config(qualifiers = "+night") fun inProgressDark() = screenshot("01_in_progress_dark")

    @Test
    fun `items in progress show the half box, the text in bold and since when`() {
        val controller = open(insertList())
        try {
            val list = controller.get().findViewById<RecyclerView>(R.id.MainListView)
            fun holder(position: Int) = list.itemRow(position)!!
            frames()

            // Milk in progress since 9:40: its task Market is shown in progress by it. A subtask:
            // "since" only while it is written (decision of 2026-12-11), said by its box meanwhile
            val milk = holder(1)
            assertEquals(MaterialCheckBox.STATE_INDETERMINATE, milk.boxState())
            assertTrue(milk.isBold())
            assertNull(milk.since())
            assertEquals(
                context.inProgressSinceText(todayAt940),
                milk.binding.CheckBox.stateDescription,
            )
            val market = holder(0)
            assertEquals(MaterialCheckBox.STATE_INDETERMINATE, market.boxState())
            assertEquals(context.inProgressSinceText(todayAt940), market.since())
            // Bread not started
            assertEquals(MaterialCheckBox.STATE_UNCHECKED, holder(2).boxState())
            assertNull(holder(2).since())
            assertTrue(!holder(2).isBold())
            // Yesterday; unknown time: no "since"
            assertEquals("In progress since yesterday", holder(3).since())
            assertEquals(MaterialCheckBox.STATE_INDETERMINATE, holder(4).boxState())
            assertNull(holder(4).since())
            assertTrue(holder(4).isBold())

            // Milk written: "since" under it, its box only says "In progress"; the row is taller,
            // and so is the note for the scrollbar
            val height = milk.itemView.height
            val range = list.computeVerticalScrollRange()
            milk.binding.EditText.requestFocus()
            frames()
            assertEquals(context.inProgressSinceText(todayAt940), holder(1).since())
            assertEquals(
                context.getString(R.string.list_item_in_progress),
                holder(1).binding.CheckBox.stateDescription,
            )
            val taller = holder(1).itemView.height
            assertTrue("$taller > $height", taller > height)
            assertEquals(range + taller - height, list.computeVerticalScrollRange())
            // Bread written instead: hidden again, the row and the note as before
            holder(2).binding.EditText.requestFocus()
            frames()
            assertNull(holder(1).since())
            assertEquals(height, holder(1).itemView.height)
            assertEquals(range, list.computeVerticalScrollRange())
            // A task always shows it
            assertEquals(context.inProgressSinceText(todayAt940), holder(0).since())
        } finally {
            controller.pause().stop().destroy()
        }
    }

    @Test
    fun `long press on the box, touch, undo`() {
        val id = insertList()
        val controller = open(id)
        val activity = controller.get()
        val list = activity.findViewById<RecyclerView>(R.id.MainListView)
        fun holder(body: String) =
            list.itemRows().first { it.binding.EditText.text.toString() == body }
        fun checkedHolder(body: String): ListItemVH =
            list.checkedRows().first { it.binding.EditText.text.toString() == body }
        frames()

        // The checked items shown
        activity.findViewById<View>(R.id.CheckedHeader).performClick()
        frames()

        // Long press: not started → in progress → not started
        holder("Water the plants").binding.CheckBox.performLongClick()
        frames()
        assertEquals(MaterialCheckBox.STATE_INDETERMINATE, holder("Water the plants").boxState())
        assertNotNull(holder("Water the plants").since())
        holder("Water the plants").binding.CheckBox.performLongClick()
        frames()
        assertEquals(MaterialCheckBox.STATE_UNCHECKED, holder("Water the plants").boxState())

        // A touch on an item in progress checks it
        holder("Call the bank").binding.CheckBox.performClick()
        frames()
        assertEquals(MaterialCheckBox.STATE_CHECKED, checkedHolder("Call the bank").boxState())

        // A touch on a checked item sets it back to to do (decision of 2026-12-11)
        checkedHolder("Call the bank").binding.CheckBox.performClick()
        frames()
        assertEquals(MaterialCheckBox.STATE_UNCHECKED, holder("Call the bank").boxState())
        assertNull(holder("Call the bank").since())

        // A long press on a checked item sets it back to not started
        checkedHolder("Pay the rent").binding.CheckBox.performLongClick()
        frames()
        assertEquals(MaterialCheckBox.STATE_UNCHECKED, holder("Pay the rent").boxState())
        assertNull(holder("Pay the rent").since())

        // Undone: checked again
        activity.changeHistory.undo()
        frames()
        assertEquals(MaterialCheckBox.STATE_CHECKED, checkedHolder("Pay the rent").boxState())

        // Saved with the note
        activity.finish()
        controller.pause().stop().destroy()
        val deadline = System.currentTimeMillis() + SAVE_TIMEOUT_MILLIS
        fun saved() = runBlocking(Dispatchers.IO) { database.getBaseNoteDao().get(id)!! }
        while (
            saved().items.first { it.body == "Call the bank" }.checked &&
                System.currentTimeMillis() < deadline
        ) {
            frames()
        }
        val bank = saved().items.first { it.body == "Call the bank" }
        assertFalse(bank.checked)
        assertNull(bank.startedTimestamp)
        val rent = saved().items.first { it.body == "Pay the rent" }
        assertTrue(rent.checked)
        assertEquals(500L, rent.startedTimestamp)
    }
}

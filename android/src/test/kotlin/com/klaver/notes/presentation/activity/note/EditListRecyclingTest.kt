package com.klaver.notes.presentation.activity.note

import android.content.Intent
import android.os.Looper
import android.view.View
import androidx.recyclerview.widget.RecyclerView
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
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
import com.klaver.notes.utils.Probe
import java.time.Duration
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.annotation.SQLiteMode

/**
 * A long list in the editor only creates, binds and lays out the rows of the screen, whatever its
 * length: when it opens, and after each action (fold, check, "in progress", scroll). Measured on a
 * Pixel 9a with a list of 148 items, all its rows were created and bound when the list opened (2 s
 * of the main thread), and every action laid out all of them again (the list was in a scroll view,
 * measured without height limit), 2 to 3 times slower with an accessibility and an autofill service
 * enabled.
 */
@RunWith(AndroidJUnit4::class)
@Config(
    manifest = Config.NONE,
    sdk = [36],
    shadows = [ShadowContextImplMedia::class],
    qualifiers = RobolectricDeviceQualifiers.Pixel5,
)
@SQLiteMode(SQLiteMode.Mode.NATIVE)
class EditListRecyclingTest {

    companion object {
        @JvmStatic
        @BeforeClass
        fun beforeClass() {
            FakeAndroidKeyStore.setup
        }

        /** "Task 0" with [SUBTASKS] subtasks, then tasks up to [ITEMS] items in all. */
        private const val ITEMS = 300
        private const val SUBTASKS = 120

        /** Rows of a screen of the Pixel 5 (about 15), with room for the rows prepared ahead. */
        private const val SCREEN_ROWS = 40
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

    private fun insertLongList() =
        runBlocking(Dispatchers.IO) {
            database
                .getBaseNoteDao()
                .insert(
                    createBaseNote(
                        type = Type.LIST,
                        title = "Long list",
                        items =
                            (0 until ITEMS).map {
                                if (it in 1..SUBTASKS) {
                                    createListItem("Subtask $it", isChild = true, order = it)
                                } else {
                                    createListItem("Task $it", order = it)
                                }
                            },
                    )
                )
        }

    private class Editor(val controller: ActivityController<EditListActivity>) {
        val activity: EditListActivity = controller.get()
        val list: RecyclerView = activity.findViewById(R.id.MainListView)

        /** The rows of the items laid out in the list (not those of the checked section). */
        fun rows(): List<ListItemVH> =
            (0 until list.childCount)
                .map { list.getChildViewHolder(list.getChildAt(it)) }
                .filterIsInstance<ListItemVH>()
                .filter { it.bindingAdapter is ListItemAdapter }

        fun row(body: String): ListItemVH =
            rows().firstOrNull { it.binding.EditText.text.toString() == body }
                ?: throw AssertionError("$body not laid out")

        fun close() = controller.pause().stop().destroy()
    }

    private fun open(id: Long) =
        Editor(
            Robolectric.buildActivity(
                    EditListActivity::class.java,
                    Intent(context, EditListActivity::class.java)
                        .putExtra(EditActivity.EXTRA_SELECTED_BASE_NOTE, id),
                )
                .setup()
        )

    private fun created() = Probe.totals["create"] ?: 0

    private fun bound() = Probe.totals["bind"] ?: 0

    /**
     * Runs [action] on the editor, then asserts that it bound at most [maxBound] rows and that the
     * list lays out only the rows of the screen.
     */
    private fun Editor.measure(name: String, maxBound: Int = SCREEN_ROWS, action: () -> Unit) {
        val boundBefore = bound()
        action()
        frames()
        val boundByAction = bound() - boundBefore
        val laidOut = rows().size
        println("$name: $boundByAction rows bound, $laidOut rows laid out")
        assertTrue("$name: $boundByAction rows bound", boundByAction <= maxBound)
        assertTrue("$name: $laidOut rows laid out", laidOut in 1..SCREEN_ROWS)
    }

    @Test
    fun `a long list opens with the rows of its first screen only`() {
        val id = insertLongList()
        Probe.totals.clear()
        val editor = open(id)
        try {
            frames()
            val created = created()
            val bound = bound()
            val laidOut = editor.rows().size
            println("Opening: $created rows created, $bound bound, $laidOut laid out")
            assertTrue("created: $created", created in 1..SCREEN_ROWS)
            assertTrue("bound: $bound", bound in 1..SCREEN_ROWS)
            assertTrue("laid out: $laidOut", laidOut in 1..SCREEN_ROWS)
            assertNotNull(editor.row("Task 0"))
        } finally {
            editor.close()
        }
    }

    @Test
    fun `an action on a long list binds and lays out the rows of the screen only`() {
        val editor = open(insertLongList())
        try {
            frames()

            // The 120 subtasks of the first task folded, then the tasks after them shown
            editor.measure("fold") { editor.row("Task 0").binding.FoldSubtasks.performClick() }
            assertNotNull(editor.row("Task 121"))

            // Checked: it goes to the checked section, the items below it close up
            editor.measure("check") { editor.row("Task 121").binding.CheckBox.performClick() }

            // "In progress": the item alone is bound again
            editor.measure("in progress", maxBound = 5) {
                editor.row("Task 122").binding.CheckBox.performLongClick()
            }

            // Unfolded again
            editor.measure("unfold") { editor.row("Task 0").binding.FoldSubtasks.performClick() }
            assertNotNull(editor.row("Subtask 1"))

            // To the end of the list: its last item shown
            editor.measure("scroll") {
                val scrollView = editor.activity.findViewById<View>(R.id.ScrollView)
                if (scrollView.isShown) {
                    scrollView.scrollTo(0, Int.MAX_VALUE / 2)
                } else {
                    editor.list.scrollToPosition(editor.list.adapter!!.itemCount - 1)
                }
            }
            assertNotNull(editor.row("Task ${ITEMS - 1}"))
        } finally {
            editor.close()
        }
    }
}

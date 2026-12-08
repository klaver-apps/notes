package com.klaver.notes.presentation.activity.note

import android.content.Intent
import android.os.Looper
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import androidx.recyclerview.widget.RecyclerView
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.klaver.notes.R
import com.klaver.notes.data.ShadowContextImplMedia
import com.klaver.notes.data.imports.google.GoogleKeepImporterTest.Companion.createBaseNote
import com.klaver.notes.data.model.ListItem
import com.klaver.notes.data.model.Type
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
 * The list editor scrolls the whole note in its list, which only lays out the rows on screen: the
 * title and the progress go to the top bar once scrolled away, a search result or an item to write
 * out of sight is scrolled to (its row laid out then).
 */
@RunWith(AndroidJUnit4::class)
@Config(
    manifest = Config.NONE,
    sdk = [36],
    shadows = [ShadowContextImplMedia::class],
    qualifiers = RobolectricDeviceQualifiers.Pixel5,
)
@SQLiteMode(SQLiteMode.Mode.NATIVE)
class EditListScrollingTest {

    companion object {
        @JvmStatic
        @BeforeClass
        fun beforeClass() {
            FakeAndroidKeyStore.setup
        }

        private const val ITEMS = 60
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

    private fun insertList(items: List<ListItem> = (0 until ITEMS).map { item("Item $it", it) }) =
        runBlocking(Dispatchers.IO) {
            database
                .getBaseNoteDao()
                .insert(createBaseNote(type = Type.LIST, title = "Courses", items = items))
        }

    private fun item(body: String, order: Int, isChild: Boolean = false) =
        createListItem(body, isChild = isChild, order = order)

    private class Editor(val controller: ActivityController<EditListActivity>) {
        val activity: EditListActivity = controller.get()
        val list: RecyclerView = activity.findViewById(R.id.MainListView)

        fun view(id: Int): View = activity.findViewById(id)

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

    /**
     * Lets the search find its results: it looks at each item off the main thread, one item a
     * message of the main thread.
     */
    private fun Editor.awaitSearch() {
        val results = activity.findViewById<android.widget.TextView>(R.id.SearchResults)
        repeat(500) {
            if (results.text.isNotEmpty()) return@repeat
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(10))
            Thread.sleep(5)
        }
        assertEquals("1/1", results.text.toString())
        frames()
    }

    /** Whether the row of the item at [position] is laid out and entirely on screen. */
    private fun Editor.onScreen(position: Int): Boolean {
        val row = list.itemRow(position) ?: return false
        return row.itemView.top >= 0 && row.itemView.bottom <= list.height
    }

    @Test
    fun `the title and the progress go to the top bar once scrolled away`() {
        val editor = open(insertList())
        try {
            assertEquals(View.INVISIBLE, editor.view(R.id.CompactHeader).visibility)
            assertEquals(View.INVISIBLE, editor.view(R.id.ToolbarDivider).visibility)

            // Down: the header of the note (title, progress) scrolled out of view, its row let go
            editor.list.scrollBy(0, editor.list.height)
            frames()
            assertEquals(View.VISIBLE, editor.view(R.id.CompactHeader).visibility)
            assertEquals(View.VISIBLE, editor.view(R.id.CompactProgressLayout).visibility)
            assertEquals(
                "Courses",
                editor.activity.findViewById<android.widget.TextView>(R.id.CompactTitle).text,
            )
            assertEquals(View.VISIBLE, editor.view(R.id.ToolbarDivider).visibility)

            // Back to the top
            editor.list.scrollToPosition(0)
            frames()
            assertEquals(View.INVISIBLE, editor.view(R.id.CompactHeader).visibility)
            assertEquals(View.INVISIBLE, editor.view(R.id.ToolbarDivider).visibility)
        } finally {
            editor.close()
        }
    }

    /**
     * A1 of 21f: as in a note, the title goes to the top bar as soon as it is out of view, without
     * waiting for the progress under it to leave too.
     */
    @Test
    fun `the title goes to the top bar as soon as it is scrolled away, the progress still in view`() {
        val editor = open(insertList())
        try {
            val header = editor.view(R.id.NoteHeader)
            val title = editor.view(R.id.EnterTitle)
            val progress = editor.view(R.id.ListProgressLayout)
            // Just past the bottom of the text of the title: the progress is still on screen
            editor.list.scrollBy(0, header.top + title.bottom - title.paddingBottom + 1)
            frames()
            assertTrue(
                "the progress is still in view",
                header.parent === editor.list && header.top + progress.bottom > 0,
            )
            assertEquals(
                "title out of view, not in the top bar",
                View.VISIBLE,
                editor.view(R.id.CompactHeader).visibility,
            )
            assertEquals(
                "Courses",
                editor.activity.findViewById<android.widget.TextView>(R.id.CompactTitle).text,
            )

            // Back up: the title in view again leaves the top bar
            editor.list.scrollToPosition(0)
            frames()
            assertEquals(View.INVISIBLE, editor.view(R.id.CompactHeader).visibility)
        } finally {
            editor.close()
        }
    }

    @Test
    fun `a search result out of sight is scrolled to`() {
        val editor = open(insertList())
        try {
            assertTrue(editor.list.itemRow(ITEMS - 5) == null)
            editor.activity.startSearch()
            editor.activity
                .findViewById<EditText>(R.id.EnterSearchKeyword)
                .setText("Item ${ITEMS - 5}")
            editor.awaitSearch()

            assertTrue("result on screen", editor.onScreen(ITEMS - 5))
        } finally {
            editor.close()
        }
    }

    @Test
    fun `a search result among folded subtasks out of sight is unfolded and scrolled to`() {
        val items =
            (0 until 40).map { item("Item $it", it) } +
                item("Market", 40).apply { collapsed = true } +
                item("Milk", 41, isChild = true) +
                item("Hidden flour", 42, isChild = true) +
                (43 until ITEMS).map { item("Item $it", it) }
        val editor = open(insertList(items))
        try {
            editor.activity.startSearch()
            editor.activity.findViewById<EditText>(R.id.EnterSearchKeyword).setText("flour")
            editor.awaitSearch()

            assertTrue("result on screen", editor.onScreen(42))
            // Its task unfolded
            assertTrue(!editor.list.itemsAdapter.items[40].collapsed)
            assertTrue(editor.list.itemRow(42)!!.itemView.height > 0)
        } finally {
            editor.close()
        }
    }

    @Test
    fun `next on the last item laid out gives the focus to the new item, out of sight`() {
        val editor = open(insertList())
        try {
            // The last row laid out: the one after it isn't, at the bottom of the screen
            val last = editor.list.itemRows().last()
            val position = last.bindingAdapterPosition
            assertTrue(position < ITEMS - 1)
            last.binding.EditText.requestFocus()
            last.binding.EditText.onEditorAction(EditorInfo.IME_ACTION_NEXT)
            frames()

            assertEquals(ITEMS + 1, editor.list.itemsAdapter.itemCount)
            val added = editor.list.itemRow(position + 1)
            assertNotNull("new item laid out", added)
            assertEquals("", added!!.binding.EditText.text.toString())
            assertTrue("new item focused", added.binding.EditText.hasFocus())
            assertTrue("new item on screen", editor.onScreen(position + 1))
        } finally {
            editor.close()
        }
    }
}

package com.klaver.notes.presentation.activity.note

import android.content.Intent
import android.os.Looper
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.ImageButton
import androidx.appcompat.widget.Toolbar
import androidx.core.view.children
import androidx.recyclerview.widget.RecyclerView
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import com.klaver.commons.R as CommonsR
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
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.SQLiteMode
import org.robolectric.shadows.ShadowChoreographer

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
        private const val FOLDER = "EditListScrollingTest"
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

    /**
     * With [ShadowChoreographer.setPaused]: a frame each time the clock passes the next one, for
     * [millis] (the clock advanced at once gives only one frame).
     */
    private fun pausedFrames(millis: Int) {
        val frame = ShadowChoreographer.getFrameDelay()
        repeat((millis / frame.toMillis()).toInt()) {
            shadowOf(Looper.getMainLooper()).idleFor(frame)
        }
    }

    private fun insertList(
        items: List<ListItem> = (0 until ITEMS).map { item("Item $it", it) },
        title: String = "Courses",
    ) =
        runBlocking(Dispatchers.IO) {
            database
                .getBaseNoteDao()
                .insert(createBaseNote(type = Type.LIST, title = title, items = items))
        }

    private fun item(body: String, order: Int, isChild: Boolean = false) =
        createListItem(body, isChild = isChild, order = order)

    private class Editor(val controller: ActivityController<EditListActivity>) {
        val activity: EditListActivity = controller.get()
        val list: RecyclerView = activity.findViewById(R.id.MainListView)

        fun view(id: Int): View = activity.findViewById(id)

        fun close() = controller.pause().stop().destroy()

        /** The header of the note: kept, it isn't found in the window once its row is let go. */
        val header: View = view(R.id.NoteHeader)

        /** The progress of the list under the title, in [header]. */
        val progress: View = view(R.id.ListProgressLayout)

        /** The title and the progress in the top bar. */
        val compact: View = view(R.id.CompactHeader)

        /** Scrolls just past the bottom of the text of the title: the progress still in view. */
        fun scrollTitleAway() {
            val title = view(R.id.EnterTitle)
            list.scrollBy(0, header.top + title.bottom - title.paddingBottom + 1)
        }

        /** Whether the progress under the title is laid out, at least in part on screen. */
        fun progressInView(): Boolean = header.parent === list && header.top + progress.bottom > 0

        /** Closes the search with the "close" button of the top bar. */
        fun closeSearch() {
            val toolbar = activity.findViewById<Toolbar>(R.id.Toolbar)
            toolbar.children
                .filterIsInstance<ImageButton>()
                .first { it.drawable === toolbar.navigationIcon }
                .performClick()
        }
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

    /**
     * The progress under the title fades out as the top bar shows its own (the title scrolled away,
     * the progress still in view), with the same duration and curve: never twice on screen, nor
     * read twice. Alpha only, its row keeps its height (the scrollbar remembers it). Back in as the
     * top bar lets it go.
     */
    @Test
    fun `the progress under the title fades out as the top bar shows it, back in when scrolled up`() {
        val editor = open(insertList())
        try {
            val height = editor.header.height
            assertEquals(1f, editor.progress.alpha)

            // Frames only as the clock is advanced: halfway through the fades
            ShadowChoreographer.setPaused(true)
            editor.scrollTitleAway()
            assertTrue("the progress is still in view", editor.progressInView())
            val duration =
                editor.activity.resources.getInteger(CommonsR.integer.ardoise_duration_state)
            pausedFrames(duration / 2)
            assertEquals(View.VISIBLE, editor.compact.visibility)
            val alpha = editor.progress.alpha
            assertTrue("progress fading out: $alpha", alpha > 0f && alpha < 1f)
            assertEquals(
                "same duration and curve as the top bar",
                1f,
                alpha + editor.compact.alpha,
                0.02f,
            )
            ShadowChoreographer.setPaused(false)
            frames()
            assertTrue("the progress is still in view", editor.progressInView())
            assertEquals(View.VISIBLE, editor.compact.visibility)
            assertEquals(0f, editor.progress.alpha)
            assertEquals(View.VISIBLE, editor.progress.visibility)
            assertEquals(height, editor.header.height)
            assertEquals(
                "read in the top bar only",
                View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS,
                editor.progress.importantForAccessibility,
            )

            // Back up: the title in view again, the progress back under it as the top bar fades out
            ShadowChoreographer.setPaused(true)
            editor.list.scrollToPosition(0)
            pausedFrames(duration / 2)
            val back = editor.progress.alpha
            assertTrue("progress fading in: $back", back > 0f && back < 1f)
            assertEquals(1f, back + editor.compact.alpha, 0.02f)
            ShadowChoreographer.setPaused(false)
            frames()
            assertEquals(View.INVISIBLE, editor.compact.visibility)
            assertEquals(1f, editor.progress.alpha)
            assertEquals(
                View.IMPORTANT_FOR_ACCESSIBILITY_AUTO,
                editor.progress.importantForAccessibility,
            )
        } finally {
            editor.close()
        }
    }

    /**
     * The header of the note is a row of the list, let go of once scrolled away: back under the top
     * bar, its progress is faded from its first frame (no flash); straight to the top, shown again.
     */
    @Test
    fun `the progress stays faded when its row comes back under the top bar, shown at the top`() {
        val editor = open(insertList())
        try {
            editor.scrollTitleAway()
            frames()
            assertEquals(0f, editor.progress.alpha)

            // Far down: the row of the header let go of
            val far = editor.list.height * 2
            editor.list.scrollBy(0, far)
            frames()
            assertTrue("row let go of", editor.header.parent !== editor.list)
            assertEquals(View.VISIBLE, editor.compact.visibility)

            // Back where the title is away, the progress in view
            editor.list.scrollBy(0, -far)
            assertTrue("the progress is back in view", editor.progressInView())
            assertEquals("no flash", 0f, editor.progress.alpha)
            frames()
            assertEquals(View.VISIBLE, editor.compact.visibility)
            assertEquals(0f, editor.progress.alpha)

            // Far down again, then straight to the top: the progress under the title again
            editor.list.scrollBy(0, far)
            frames()
            assertTrue("row let go of", editor.header.parent !== editor.list)
            editor.list.scrollToPosition(0)
            frames()
            assertEquals(View.INVISIBLE, editor.compact.visibility)
            assertEquals(1f, editor.progress.alpha)
            assertEquals(
                View.IMPORTANT_FOR_ACCESSIBILITY_AUTO,
                editor.progress.importantForAccessibility,
            )
        } finally {
            editor.close()
        }
    }

    /**
     * Without a title, the top bar waits for the progress to leave the screen: the progress is left
     * as it is, and comes back in view as it was, without fading in.
     */
    @Test
    fun `without a title the progress is left as it is`() {
        val editor = open(insertList(title = ""))
        try {
            editor.list.scrollBy(0, editor.header.top + editor.progress.bottom)
            frames()
            assertEquals(View.VISIBLE, editor.compact.visibility)
            assertEquals(1f, editor.progress.alpha)

            // Back in view by a pixel: the top bar lets the progress go, as it was
            editor.list.scrollBy(0, -1)
            assertTrue(editor.progressInView())
            assertEquals(1f, editor.progress.alpha)
            frames()
            assertEquals(View.INVISIBLE, editor.compact.visibility)
            assertEquals(1f, editor.progress.alpha)
            assertEquals(
                View.IMPORTANT_FOR_ACCESSIBILITY_AUTO,
                editor.progress.importantForAccessibility,
            )
        } finally {
            editor.close()
        }
    }

    /**
     * The search takes the place of the title and the progress in the top bar: the progress under
     * the title is shown again meanwhile, and goes back to the top bar once the search is closed.
     */
    @Test
    fun `a search shows the faded progress again, back in the top bar once closed`() {
        val editor = open(insertList())
        try {
            editor.scrollTitleAway()
            frames()
            assertEquals(0f, editor.progress.alpha)

            // At once, as the top bar gives way to the search
            editor.activity.startSearch()
            assertEquals(View.GONE, editor.compact.visibility)
            assertEquals(1f, editor.progress.alpha)
            frames()
            assertEquals(View.GONE, editor.compact.visibility)
            assertTrue("the progress is still in view", editor.progressInView())
            assertEquals(1f, editor.progress.alpha)
            assertEquals(
                View.IMPORTANT_FOR_ACCESSIBILITY_AUTO,
                editor.progress.importantForAccessibility,
            )

            editor.closeSearch()
            frames()
            assertTrue("the progress is still in view", editor.progressInView())
            assertEquals(View.VISIBLE, editor.compact.visibility)
            assertEquals(0f, editor.progress.alpha)
        } finally {
            editor.close()
        }
    }

    /** The title away, the progress still in view under the top bar that shows both. */
    private fun titleAwayScreenshot(name: String) {
        val editor = open(insertList())
        try {
            editor.scrollTitleAway()
            frames()
            editor.activity.window.decorView.captureRoboImage("$FOLDER/$name.png")
        } finally {
            editor.close()
        }
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun titleAwayLight() = titleAwayScreenshot("00_title_away_light")

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "+night")
    fun titleAwayDark() = titleAwayScreenshot("01_title_away_dark")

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

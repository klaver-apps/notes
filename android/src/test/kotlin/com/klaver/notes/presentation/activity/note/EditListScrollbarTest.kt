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
import com.klaver.notes.data.model.ListItem
import com.klaver.notes.data.model.Type
import com.klaver.notes.presentation.view.note.listitem.positionInList
import com.klaver.notes.test.FakeAndroidKeyStore
import com.klaver.notes.test.checkedItemsAdapter
import com.klaver.notes.test.context
import com.klaver.notes.test.createListItem
import com.klaver.notes.test.database
import com.klaver.notes.test.itemRow
import com.klaver.notes.test.itemsAdapter
import java.time.Duration
import kotlin.math.abs
import kotlin.math.roundToInt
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
 * The fast scroller of the list editor follows the note as the scroll view of a note did (it knew
 * the exact height of the note): its thumb moves on steadily as the list scrolls, without a jump,
 * is at the top at the top of the note and at the bottom at its end, and dragged, it takes the note
 * along steadily. The list only lays out the rows on screen, of very different heights (the header
 * of the note, items of several lines, folded subtasks with no height): the size of the note is
 * estimated from the rows seen.
 *
 * The thumb is computed as the fast scroller computes it (`me.zhanghai.android.fastscroll`), from
 * [EditListActivity.scrollHelper]: its offset is `thumbRange * scrollOffset / (scrollRange -
 * height)`, and dragged to an offset, it scrolls the list to `(scrollRange - height) * thumb /
 * thumbRange`.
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
class EditListScrollbarTest {

    companion object {
        @JvmStatic
        @BeforeClass
        fun beforeClass() {
            FakeAndroidKeyStore.setup
        }

        /** Position of the folded task among the items. */
        private const val FOLDED_TASK = 52

        /** Height of the thumb, see `ScrollThumbDrawable`. */
        private const val THUMB_HEIGHT_DP = 48
    }

    @After
    fun tearDown() {
        runBlocking(Dispatchers.IO) { database.clearAllTables() }
    }

    private fun frame() {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(16))
    }

    private fun frames() {
        repeat(5) {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100))
            Thread.sleep(20)
        }
    }

    /**
     * A long list of rows of very different heights: items of one line, of three lines, long texts
     * wrapped on several lines, tasks with subtasks, a task folded on 15 subtasks, and 15 checked
     * items (in the checked section, expanded).
     */
    private fun longList(): List<ListItem> {
        val items = mutableListOf<ListItem>()
        fun add(body: String, isChild: Boolean = false, checked: Boolean = false) =
            createListItem(body, checked = checked, isChild = isChild, order = items.size).also {
                items.add(it)
            }
        for (index in 0 until 110) {
            val body =
                when {
                    index % 7 == 3 ->
                        "Item $index " + "a long text that wraps on several lines ".repeat(5)
                    index % 5 == 1 -> "Item $index\nsecond line\nthird line"
                    else -> "Item $index"
                }
            add(body)
            if (index % 12 == 4) repeat(3) { add("Subtask $index.$it", isChild = true) }
        }
        add("Folded task").collapsed = true
        repeat(15) { add("Folded subtask $it", isChild = true) }
        for (index in 0 until 15) {
            add(
                if (index % 4 == 0) "Checked $index " + "a long checked text ".repeat(6)
                else "Checked $index",
                checked = true,
            )
        }
        // The folded task among the others
        val folded = items.subList(items.size - 31, items.size - 15).toList()
        items.removeAll(folded)
        items.addAll(FOLDED_TASK, folded)
        items.forEachIndexed { index, item -> item.order = index }
        return items
    }

    private fun insertList(items: List<ListItem> = longList()) =
        runBlocking(Dispatchers.IO) {
            database
                .getBaseNoteDao()
                .insert(createBaseNote(type = Type.LIST, title = "Courses", items = items))
        }

    private class Editor(val controller: ActivityController<EditListActivity>) {
        val activity: EditListActivity = controller.get()
        val list: RecyclerView = activity.findViewById(R.id.MainListView)
        private val helper = activity.scrollHelper
        private val thumbHeight =
            (THUMB_HEIGHT_DP * activity.resources.displayMetrics.density).roundToInt()

        /** The pixels the list scrolled since it opened (at its top). */
        var scrolled = 0
            private set

        init {
            list.addOnScrollListener(
                object : RecyclerView.OnScrollListener() {
                    override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                        scrolled += dy
                    }
                }
            )
        }

        val thumbRange: Int
            get() = list.height - thumbHeight

        /** The offset of the thumb, as the fast scroller places it. */
        fun thumb(): Int {
            val offsetRange = helper.scrollRange - list.height
            if (offsetRange <= 0) return 0
            return (thumbRange.toLong() * helper.scrollOffset / offsetRange).toInt()
        }

        /** The thumb dragged to [thumb], as the fast scroller scrolls the list. */
        fun dragThumbTo(thumb: Int) {
            val offset = ((helper.scrollRange - list.height).toLong() * thumb / thumbRange).toInt()
            helper.scrollTo(offset)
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

    /** Opens the list, with its checked section expanded. */
    private fun openExpanded(id: Long): Editor {
        val editor = open(id)
        if (editor.list.checkedItemsAdapter == null) {
            editor.activity.findViewById<View>(R.id.CheckedHeader).performClick()
            frames()
        }
        return editor
    }

    /**
     * The real layout of the note: the top of each row in the note (from the top of the list
     * scrolled to the top), by position in the list, and the end of the note. Measured by scrolling
     * through the whole note.
     */
    private class Layout(val tops: Map<Int, Int>, val scrollMax: Int) {

        /** How far [editor] is scrolled in the note, from the rows it shows. */
        fun scrolled(editor: Editor): Int {
            val list = editor.list
            val first =
                (0 until list.childCount)
                    .map { list.getChildAt(it) }
                    .filter { list.layoutManager!!.getDecoratedBottom(it) > list.paddingTop }
                    .minBy { list.getChildAdapterPosition(it) }
            val position = list.getChildAdapterPosition(first)
            return tops.getValue(position) -
                (list.layoutManager!!.getDecoratedTop(first) - list.paddingTop)
        }
    }

    private fun layoutOf(id: Long): Layout {
        val editor = openExpanded(id)
        try {
            val tops = mutableMapOf<Int, Int>()
            val list = editor.list
            while (true) {
                for (index in 0 until list.childCount) {
                    val child = list.getChildAt(index)
                    tops[list.getChildAdapterPosition(child)] =
                        editor.scrolled + list.layoutManager!!.getDecoratedTop(child) -
                            list.paddingTop
                }
                if (!list.canScrollVertically(1) && list.computeVerticalScrollRange() > 0) {
                    // Same bottom from the rows, whatever the scroll metrics say
                    val before = editor.scrolled
                    list.scrollBy(0, 100)
                    if (editor.scrolled == before) break
                } else {
                    list.scrollBy(0, 300)
                }
            }
            return Layout(tops, editor.scrolled)
        } finally {
            editor.close()
        }
    }

    /**
     * Fails on the thumb moving backwards, or by more than [maxJump] pixels in a step: [thumbs] are
     * its offsets, step after step of a scroll in one direction.
     */
    private fun assertSteady(what: String, thumbs: List<Int>, down: Boolean, maxJump: Int) {
        val steps = thumbs.zipWithNext { a, b -> if (down) b - a else a - b }
        val backwards = steps.withIndex().filter { it.value < 0 }
        assertTrue(
            "$what: the thumb goes back ${backwards.size} times, by up to " +
                "${-(backwards.minOfOrNull { it.value } ?: 0)} px (steps ${backwards.take(5)})",
            backwards.isEmpty(),
        )
        val jumps = steps.withIndex().filter { it.value > maxJump }
        assertTrue(
            "$what: the thumb jumps ${jumps.size} times by more than $maxJump px, up to " +
                "${jumps.maxOfOrNull { it.value }} px (steps ${jumps.take(5)})",
            jumps.isEmpty(),
        )
    }

    @Test
    fun `the thumb follows a slow scroll down and up steadily, from top to bottom`() {
        val id = insertList()
        val editor = openExpanded(id)
        try {
            val list = editor.list
            assertEquals("at the top", 0, editor.thumb())
            val thumbs = mutableListOf(editor.thumb())
            val scrolled = mutableListOf(0)
            while (
                list.canScrollVertically(1) ||
                    run {
                        // The metrics may be wrong about the end: the rows tell
                        val before = editor.scrolled
                        list.scrollBy(0, 1)
                        editor.scrolled != before
                    }
            ) {
                list.scrollBy(0, 24)
                thumbs.add(editor.thumb())
                scrolled.add(editor.scrolled)
            }
            val scrollMax = editor.scrolled
            // About 2 px a step for the whole note
            val expectedStep = editor.thumbRange * 24 / scrollMax
            assertSteady("down", thumbs, down = true, maxJump = 3 * expectedStep + 2)
            assertEquals("at the bottom", editor.thumbRange, editor.thumb())
            // Where the note is: never far from it
            val worst =
                thumbs.indices.maxBy {
                    abs(thumbs[it] - editor.thumbRange.toLong() * scrolled[it] / scrollMax)
                }
            val off = abs(thumbs[worst] - editor.thumbRange.toLong() * scrolled[worst] / scrollMax)
            assertTrue(
                "down: the thumb is $off px from its place at ${scrolled[worst]} px of $scrollMax",
                off <= editor.thumbRange / 20,
            )

            val thumbsUp = mutableListOf(editor.thumb())
            while (list.canScrollVertically(-1) || editor.scrolled > 0) {
                list.scrollBy(0, -24)
                thumbsUp.add(editor.thumb())
                if (thumbsUp.size > 10_000) break
            }
            assertSteady("up", thumbsUp, down = false, maxJump = 3 * expectedStep + 2)
            assertEquals("back at the top", 0, editor.scrolled)
            assertEquals("thumb back at the top", 0, editor.thumb())

            // All the rows seen: the height of the note is exact, and stays so as the list scrolls
            val ranges = mutableListOf(list.computeVerticalScrollRange())
            repeat(200) {
                list.scrollBy(0, 120)
                ranges.add(list.computeVerticalScrollRange())
            }
            assertEquals(
                "height of the note",
                listOf(scrollMax + list.height),
                ranges.distinct(),
            )
        } finally {
            editor.close()
        }
    }

    @Test
    fun `the thumb follows a fling steadily`() {
        val id = insertList()
        val editor = openExpanded(id)
        try {
            val list = editor.list
            val thumbs = mutableListOf(editor.thumb())
            list.fling(0, 6000)
            repeat(300) {
                frame()
                thumbs.add(editor.thumb())
            }
            assertTrue("the list moved", editor.scrolled > list.height)
            // A fling moves at most a screen a frame
            assertSteady("fling down", thumbs, down = true, maxJump = editor.thumbRange / 6)
            val thumbsUp = mutableListOf(editor.thumb())
            list.fling(0, -6000)
            repeat(300) {
                frame()
                thumbsUp.add(editor.thumb())
            }
            assertSteady("fling up", thumbsUp, down = false, maxJump = editor.thumbRange / 6)
        } finally {
            editor.close()
        }
    }

    @Test
    fun `the thumb dragged takes the note along steadily, to its end`() {
        val id = insertList()
        val layout = layoutOf(id)
        val editor = openExpanded(id)
        try {
            val positions = mutableListOf(layout.scrolled(editor))
            val thumbs = mutableListOf(editor.thumb())
            val step = 8
            for (thumb in step..editor.thumbRange step step) {
                editor.dragThumbTo(thumb)
                frame()
                positions.add(layout.scrolled(editor))
                thumbs.add(editor.thumb())
                // The thumb stays under the finger
                assertTrue(
                    "thumb at ${editor.thumb()} px once dragged to $thumb px",
                    abs(editor.thumb() - thumb) <= 2,
                )
            }
            editor.dragThumbTo(editor.thumbRange)
            frame()
            positions.add(layout.scrolled(editor))
            assertEquals("at the end of the note", layout.scrollMax, positions.last())

            // The note moves on with the thumb, by about as much at each step
            val expected = layout.scrollMax.toLong() * step / editor.thumbRange
            val steps = positions.zipWithNext { a, b -> b - a }
            val back = steps.withIndex().filter { it.value < 0 }
            assertTrue("the note goes back at ${back.take(5)}", back.isEmpty())
            val jumps = steps.withIndex().filter { it.value > 3 * expected }
            assertTrue(
                "the note jumps by more than ${3 * expected} px at ${jumps.take(5)}",
                jumps.isEmpty(),
            )
            // Where the thumb says: never far from it
            val worst =
                thumbs.indices.maxBy {
                    abs(positions[it] - layout.scrollMax.toLong() * thumbs[it] / editor.thumbRange)
                }
            val off =
                abs(
                    positions[worst] - layout.scrollMax.toLong() * thumbs[worst] / editor.thumbRange
                )
            assertTrue(
                "the thumb at ${thumbs[worst]} px shows the note at ${positions[worst]} px, " +
                    "$off px from where it says",
                off <= layout.scrollMax / 20,
            )
        } finally {
            editor.close()
        }
    }

    @Test
    fun `the thumb dragged far at once takes the note there, and stays under the finger`() {
        val id = insertList()
        val layout = layoutOf(id)
        val editor = openExpanded(id)
        try {
            for (thumb in listOf(editor.thumbRange / 2, editor.thumbRange / 5, editor.thumbRange)) {
                editor.dragThumbTo(thumb)
                frame()
                frame()
                assertTrue(
                    "thumb at ${editor.thumb()} px once dragged to $thumb px",
                    abs(editor.thumb() - thumb) <= 2,
                )
                val position = layout.scrolled(editor)
                val expected = layout.scrollMax.toLong() * thumb / editor.thumbRange
                assertTrue(
                    "the note at $position px for the thumb at $thumb px ($expected px)",
                    abs(position - expected) <= layout.scrollMax / 10,
                )
            }
            assertEquals("at the end of the note", layout.scrollMax, layout.scrolled(editor))
        } finally {
            editor.close()
        }
    }

    @Test
    fun `the ends of the track are those of the note, through rows never seen`() {
        // Items of one line, then checked items of many lines: the rows near the end are much
        // taller than those seen first
        val items =
            (0 until 120).map { createListItem("Item $it", order = it) } +
                (0 until 15).map {
                    createListItem(
                        "Checked $it " + "a long checked text ".repeat(12),
                        checked = true,
                        order = 120 + it,
                    )
                }
        val id = insertList(items)
        val layout = layoutOf(id)
        val editor = openExpanded(id)
        try {
            editor.dragThumbTo(editor.thumbRange - 30)
            frame()
            editor.dragThumbTo(editor.thumbRange)
            frame()
            assertEquals("at the end of the note", layout.scrollMax, layout.scrolled(editor))
            assertEquals("thumb at the end", editor.thumbRange, editor.thumb())
            editor.dragThumbTo(30)
            frame()
            editor.dragThumbTo(0)
            frame()
            assertEquals("at the top of the note", 0, layout.scrolled(editor))
            assertEquals("thumb at the top", 0, editor.thumb())
        } finally {
            editor.close()
        }
    }

    @Test
    fun `the thumb barely moves as a task is folded or an item checked`() {
        val id = insertList()
        val layout = layoutOf(id)
        val editor = openExpanded(id)
        try {
            val list = editor.list
            // The folded task near the top of the screen
            list.scrollBy(0, layout.tops.getValue(list.positionOf(FOLDED_TASK)) - 200)
            frames()
            val task = list.itemRow(FOLDED_TASK)!!
            val before = editor.thumb()
            task.binding.FoldSubtasks.performClick()
            frames()
            // 15 subtasks of one line: a small part of the note
            val unfolded = editor.thumb()
            assertTrue(
                "the thumb moves from $before to $unfolded px as the task is unfolded",
                abs(unfolded - before) <= editor.thumbRange / 20,
            )
            list.itemRow(FOLDED_TASK)!!.binding.FoldSubtasks.performClick()
            frames()
            val folded = editor.thumb()
            assertTrue(
                "the thumb moves from $unfolded to $folded px as the task is folded again",
                abs(folded - before) <= 3,
            )

            // An item on screen checked: it goes to the checked section
            val item = list.itemRow(FOLDED_TASK + 18)!!
            item.binding.CheckBox.performClick()
            frames()
            val checked = editor.thumb()
            assertTrue(
                "the thumb moves from $folded to $checked px as an item is checked",
                abs(checked - folded) <= editor.thumbRange / 50,
            )
            // Then the scroll goes on steadily
            val thumbs = mutableListOf(checked)
            repeat(100) {
                list.scrollBy(0, 24)
                thumbs.add(editor.thumb())
            }
            assertSteady(
                "after the changes",
                thumbs,
                down = true,
                maxJump = 3 * editor.thumbRange * 24 / layout.scrollMax + 2,
            )
        } finally {
            editor.close()
        }
    }

    /** Position in the list of the item at [position] (the header of the note comes first). */
    private fun RecyclerView.positionOf(position: Int) = positionInList(itemsAdapter, position)
}

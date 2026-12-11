package com.klaver.notes.presentation.activity.note

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.widget.TextView
import androidx.core.view.children
import androidx.recyclerview.widget.RecyclerView
import androidx.test.ext.junit.runners.AndroidJUnit4
import cn.leaqi.drawer.SwipeDrawer.DIRECTION_LEFT
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import com.klaver.commons.R as CommonsR
import com.klaver.notes.R
import com.klaver.notes.data.ShadowContextImplMedia
import com.klaver.notes.data.imports.google.GoogleKeepImporterTest.Companion.createBaseNote
import com.klaver.notes.data.model.ListItem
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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
 * A task dragged in a long list (sous-étape 17e, seen on the Pixel 7 with the list "Essai17d"): all
 * the subtasks fold as it is picked up, and it left the finger, shown at the top of the screen, the
 * finger no longer moving it; after a drop, a task showed its chevron unfolded without its
 * subtasks; "Undo" opened the keyboard.
 *
 * The finger touches the window, as on the phone: when the note scrolls under it, it stays where it
 * is on screen, and so moves in the list.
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
class EditListDragTaskTest {

    companion object {
        @JvmStatic
        @BeforeClass
        fun beforeClass() {
            FakeAndroidKeyStore.setup
        }

        private const val FOLDER = "EditListDragTaskTest"

        /** The list "Essai17d" of the Pixel 7: the subtasks with ">". */
        private val ESSAI =
            listOf("Marché") +
                (1..18).map { ">Article $it" } +
                listOf("Banque", "Fromagerie", ">Comté", ">Brie", "Poste")
    }

    @After
    fun tearDown() {
        runBlocking(Dispatchers.IO) { database.clearAllTables() }
    }

    private fun insertList(items: List<String> = ESSAI) =
        runBlocking(Dispatchers.IO) {
            database
                .getBaseNoteDao()
                .insert(
                    createBaseNote(
                        type = Type.LIST,
                        title = "Essai17d",
                        items =
                            items.mapIndexed { index, item ->
                                val unchecked = item.removePrefix("x")
                                createListItem(
                                    unchecked.removePrefix(">"),
                                    checked = item.startsWith("x"),
                                    isChild = unchecked.startsWith(">"),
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

        /**
         * The row of [body], if laid out: the list only lays out the rows on screen, never those of
         * the items folded away.
         */
        fun holderOrNull(body: String): ListItemVH? =
            list.itemRows().firstOrNull { it.binding.EditText.text.toString() == body }

        fun item(body: String): ListItem = list.itemsAdapter.items.first { it.body == body }

        /** The items of the list, a subtask with ">". */
        fun items(): List<String> =
            list.itemsAdapter.items.map { (if (it.isChild) ">" else "") + it.body }

        /** The rows laid out show the items at their positions, a screen of them at least. */
        fun assertRowsShowItems() {
            val items = items()
            val rows = list.itemRows()
            assertTrue("rows laid out: ${rows.size}", rows.size >= minOf(items.size, 5))
            rows.forEach { holder ->
                val shown = (if (holder.boundIsChild) ">" else "") + holder.binding.EditText.text
                assertEquals(items[holder.bindingAdapterPosition], shown)
            }
        }

        /** The room the drag adds above and below the items, see ListItemDragCallback. */
        val roomAbove: Int
            get() = list.itemsAdapter.dragCallback.roomAbove

        val roomBelow: Int
            get() = list.itemsAdapter.dragCallback.roomBelow

        /** How far the list is scrolled from its top. */
        val scrolled: Int
            get() = list.computeVerticalScrollOffset()

        /** Scrolls the list to its end. */
        fun scrollToEnd() {
            list.scrollToPosition(list.adapter!!.itemCount - 1)
            frames()
        }

        /** Draws the note as the screen does, each item too (see `EditListUnindentSubtaskTest`). */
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

        /**
         * Scrolls the note so that the row of [body] is at [fraction] of the height of the view.
         */
        fun scrollRowTo(body: String, fraction: Float) {
            if (holderOrNull(body) == null) {
                val position = list.itemsAdapter.items.indexOfFirst { it.body == body }
                list.scrollToPosition(list.positionInList(list.itemsAdapter, position))
                frames()
            }
            val location = IntArray(2)
            list.getLocationInWindow(location)
            val target = location[1] + list.height * fraction
            list.scrollBy(0, (rowTop(holder(body)) - target).toInt())
            frames()
        }

        private var downTime = 0L

        /** The finger, in the window. */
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

        /**
         * Puts the finger on the drag zone of the item [body], at the start of its row, and moves
         * it up a little, as a finger does, until the item is lifted.
         */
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
            // The subtasks fold, the note scrolls
            frames()
            draw()
            return holder
        }

        /**
         * Moves the finger by [dy], and sideways by [dx] on the way (as it drifts), a few pixels at
         * a time, as a finger does.
         */
        fun moveBy(dy: Float, dx: Float = 0f) {
            val steps = (maxOf(abs(dx), abs(dy)) / 6f).toInt().coerceAtLeast(1)
            repeat(steps) {
                fingerX += dx / steps
                fingerY += dy / steps
                touch(MotionEvent.ACTION_MOVE)
                draw()
            }
        }

        /**
         * Moves the finger by [dy] and [dx] at once, in a single touch event (a fast finger), and
         * lets the list draw once.
         */
        fun jumpBy(dy: Float, dx: Float = 0f) {
            fingerX += dx
            fingerY += dy
            touch(MotionEvent.ACTION_MOVE)
            draw()
        }

        /** The indent of a subtask: the finger drifting right by as much would indent an item. */
        val indent: Float
            get() = activity.resources.getDimension(R.dimen.list_item_indent)

        fun release() {
            touch(MotionEvent.ACTION_UP)
        }

        /** Whether the row of [holder] is under the finger, where it is drawn. */
        fun underFinger(holder: ListItemVH): Boolean {
            val top = rowTop(holder)
            return fingerY >= top && fingerY <= top + holder.binding.SwipeLayout.height
        }

        fun assertUnderFinger(holder: ListItemVH, step: String) {
            assertTrue(
                "$step: ${holder.binding.EditText.text} under the finger at $fingerY, its row at " +
                    "${rowTop(holder)}..${rowTop(holder) + holder.binding.SwipeLayout.height}",
                underFinger(holder),
            )
        }

        /** The button of the bottom bar described by [description]. */
        fun bottomButton(description: Int): View =
            activity.findViewById<ViewGroup>(R.id.BottomAppBarRight).children.first {
                it.contentDescription == activity.getString(description)
            }

        val keyboardShown: Boolean
            get() =
                shadowOf(activity.getSystemService(InputMethodManager::class.java))
                    .isSoftInputVisible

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

    /** Lets the dropped item settle, the subtasks unfold. */
    private fun Editor.settle() {
        frames()
        draw()
        frames()
        draw()
    }

    private fun Editor.assertNothingFolded() {
        val adapter = list.itemsAdapter
        (0 until adapter.itemCount).forEach { position ->
            assertFalse("item $position folded away", adapter.isHidden(position))
        }
        list.itemRows().forEach { holder ->
            val position = holder.bindingAdapterPosition
            assertFalse("item $position folded", holder.collapsed)
            assertTrue("item $position without height", holder.itemView.height > 0)
        }
    }

    @Test
    fun `a task picked up far down a long list stays under the finger, which keeps moving it`() {
        val editor = open(insertList())
        try {
            // As the user did: "Banque" low on the screen, "Marché" and its 18 subtasks above it,
            // more than the note can scroll back
            editor.scrollRowTo("Banque", 0.7f)
            val banque = editor.pickUp("Banque")
            assertTrue("Article 1 folded", editor.holderOrNull("Article 1")?.collapsed != false)
            editor.assertUnderFinger(banque, "picked up")
            editor.activity.window.decorView.captureRoboImage("$FOLDER/00_picked_up.png")
            // Room above the items, the note scrolled to its top
            assertTrue(editor.roomAbove > 0)

            // It follows the finger, down then up
            editor.moveBy(banque.itemView.height / 3f)
            editor.assertUnderFinger(banque, "moved down")
            editor.moveBy(-banque.itemView.height / 3f)
            editor.assertUnderFinger(banque, "moved back")

            // Over "Marché" (its subtasks folded under it), at the top of the list
            editor.moveBy(-banque.itemView.height.toFloat())
            editor.assertUnderFinger(banque, "moved up over Marché")
            // Not in the room above the items: below the header of the note and the room
            editor.moveBy(-banque.itemView.height * 2f)
            val location = IntArray(2)
            editor.activity.findViewById<View>(R.id.NoteHeader).getLocationInWindow(location)
            val header = editor.activity.findViewById<View>(R.id.NoteHeader)
            assertTrue(
                "in the room",
                editor.rowTop(banque) >= location[1] + header.height + editor.roomAbove - 1,
            )
            editor.release()
            editor.settle()

            assertEquals(listOf("Banque") + (ESSAI - "Banque"), editor.items())
            editor.assertRowsShowItems()
            editor.assertNothingFolded()
        } finally {
            editor.close()
        }
    }

    @Test
    fun `a task picked up far down a long list and let go stays where it is`() {
        val editor = open(insertList())
        try {
            editor.scrollRowTo("Banque", 0.7f)
            val place = editor.rowTop(editor.holder("Banque"))
            val banque = editor.pickUp("Banque")
            editor.moveBy(6f)
            editor.assertUnderFinger(banque, "moved a little")
            editor.release()
            editor.settle()

            assertEquals(ESSAI, editor.items())
            editor.assertRowsShowItems()
            editor.assertNothingFolded()
            // The list is as it was, the item back in its place on screen
            assertEquals(0, editor.roomAbove)
            assertEquals(0, editor.roomBelow)
            assertTrue(abs(editor.rowTop(banque) - place) <= 1)
        } finally {
            editor.close()
        }
    }

    @Test
    fun `a task dragged in a long list closed up scrolls the note only at the edges of the view`() {
        // Tasks enough after "Poste" for the list closed up to go out of sight
        val editor = open(insertList(ESSAI + (1..8).map { "Tâche $it" }))
        try {
            editor.scrollRowTo("Banque", 0.7f)
            val banque = editor.pickUp("Banque")
            val location = IntArray(2)
            editor.list.getLocationInWindow(location)
            val top = location[1].toFloat()
            val bottom = top + editor.list.height

            // Down to the bottom of the view: the note scrolls
            val scrollY = editor.scrolled
            editor.moveBy(bottom - 20f - editor.fingerY)
            frames()
            editor.draw()

            assertTrue("scrolled down", editor.scrolled > scrollY)

            // Back to the middle of the view: it no longer does
            editor.moveBy(top + editor.list.height / 2f - editor.fingerY)
            editor.assertUnderFinger(banque, "in the middle")
            val scrolled = editor.scrolled
            frames()
            editor.moveBy(-2f)
            frames()
            editor.draw()
            assertEquals("scrolled by itself", scrolled, editor.scrolled)
            editor.assertUnderFinger(banque, "still in the middle")
            editor.release()
            editor.settle()
            editor.assertNothingFolded()
            editor.assertRowsShowItems()
        } finally {
            editor.close()
        }
    }

    @Test
    fun `a task picked up at the bottom of the note stays under the finger as the subtasks below it fold`() {
        val tasks = listOf("A", "B", "C", "D", "E", "F")
        val subtasks = (1..6).map { ">Article $it" }
        val items = tasks + listOf("Banque", "Marché") + subtasks
        val editor = open(insertList(items))
        try {
            // At the bottom of the note: folded, the subtasks below "Banque" would make it shorter
            // than where it is scrolled to
            editor.scrollToEnd()
            assertTrue(editor.scrolled > 0)
            val banque = editor.pickUp("Banque")
            assertTrue("Article 1 folded", editor.holderOrNull("Article 1")?.collapsed != false)
            editor.assertUnderFinger(banque, "picked up")
            editor.moveBy(-banque.itemView.height / 3f)
            editor.assertUnderFinger(banque, "moved up")

            // Over "F"
            editor.moveBy(-banque.itemView.height * 0.8f)
            editor.assertUnderFinger(banque, "moved up over F")
            editor.release()
            editor.settle()

            assertEquals(tasks - "F" + listOf("Banque", "F", "Marché") + subtasks, editor.items())
            editor.assertRowsShowItems()
            editor.assertNothingFolded()
        } finally {
            editor.close()
        }
    }

    /**
     * Unfolded, the subtasks of "Fromagerie" are shown and its chevron says so; folded, they are
     * hidden (not even laid out, after the last item shown).
     */
    private fun Editor.assertFromagerie(folded: Boolean) {
        assertEquals(folded, item("Fromagerie").collapsed)
        listOf("Comté", "Brie").forEach {
            val holder = if (folded) holderOrNull(it) else holder(it)
            if (holder != null) {
                assertEquals("$it folded", folded, holder.collapsed)
                assertEquals("$it without height", folded, holder.itemView.height == 0)
            }
        }
        assertEquals(if (folded) 0f else 90f, holder("Fromagerie").binding.FoldSubtasks.rotation)
    }

    /** A single tap on the chevron of "Fromagerie" folds its subtasks, another unfolds them. */
    private fun Editor.assertFromagerieFoldsWithOneTap() {
        holder("Fromagerie").binding.FoldSubtasks.performClick()
        settle()
        assertFromagerie(folded = true)
        holder("Fromagerie").binding.FoldSubtasks.performClick()
        settle()
        assertFromagerie(folded = false)
    }

    @Test
    fun `while a task is dragged, the badge of a task counts all its subtasks, checked ones too`() {
        val items = listOf("Banque", "Fromagerie", ">Comté", "x>Brie", "Poste")
        val editor = open(insertList(items))
        try {
            editor.pickUp("Poste")

            // All of them move with it, folded meanwhile
            val badge = editor.holder("Fromagerie").itemView.findViewById<TextView>(R.id.DragBadge)
            assertEquals(View.VISIBLE, badge.visibility)
            assertEquals("2 subtasks", badge.text.toString())
            editor.release()
            editor.settle()
        } finally {
            editor.close()
        }
    }

    @Test
    fun `a task dropped above the last task leaves its subtasks unfolded, as its chevron says`() {
        val items = listOf("Banque", "Fromagerie", ">Comté", ">Brie", "Poste")
        val editor = open(insertList(items))
        try {
            // Up over "Fromagerie": its subtasks, folded meanwhile, end the list
            val poste = editor.pickUp("Poste")
            editor.moveBy(-poste.itemView.height * 0.9f)
            editor.release()
            editor.settle()

            val expected = listOf("Banque", "Poste", "Fromagerie", ">Comté", ">Brie")
            assertEquals(expected, editor.items())
            editor.assertRowsShowItems()
            editor.assertFromagerie(folded = false)
            editor.assertFromagerieFoldsWithOneTap()
        } finally {
            editor.close()
        }
    }

    @Test
    fun `a task dropped above the last task, at the bottom of a long list, leaves its subtasks unfolded`() {
        val tasks = (1..15).map { "Tâche $it" }
        val editor = open(insertList(tasks + listOf("Fromagerie", ">Comté", ">Brie", "Poste")))
        try {
            // The note scrolls back by all the height the subtasks free above "Poste": the list
            // gets shorter, the subtasks after the last item shown are left out of it once "Poste"
            // is dropped above them
            editor.scrollToEnd()
            val poste = editor.pickUp("Poste")
            editor.assertUnderFinger(poste, "picked up")
            editor.moveBy(-poste.itemView.height * 0.9f)
            editor.release()
            editor.settle()

            val expected = tasks + listOf("Poste", "Fromagerie", ">Comté", ">Brie")
            assertEquals(expected, editor.items())
            editor.assertRowsShowItems()
            editor.assertNothingFolded()
            editor.assertFromagerie(folded = false)
            editor.assertFromagerieFoldsWithOneTap()
        } finally {
            editor.close()
        }
    }

    @Test
    fun `a task dropped above a task with subtasks in a long list leaves them unfolded`() {
        val editor = open(insertList())
        try {
            // As the user did: "Poste" up over "Fromagerie", whose subtasks fold meanwhile
            editor.scrollRowTo("Poste", 0.7f)
            val poste = editor.pickUp("Poste")
            editor.assertUnderFinger(poste, "picked up")
            editor.moveBy(-poste.itemView.height * 1.2f)
            editor.assertUnderFinger(poste, "moved up over Fromagerie")
            editor.release()
            editor.settle()

            val expected =
                ESSAI - "Poste" - "Fromagerie" - ">Comté" - ">Brie" +
                    listOf("Poste", "Fromagerie", ">Comté", ">Brie")
            assertEquals(expected, editor.items())
            editor.assertRowsShowItems()
            editor.assertNothingFolded()
            editor.assertFromagerie(folded = false)
            editor.assertFromagerieFoldsWithOneTap()
        } finally {
            editor.close()
        }
    }

    /** [ESSAI] with "Banque" after "Fromagerie" and its subtasks, a task. */
    private val banqueAfterFromagerie = ESSAI - "Banque" - "Poste" + listOf("Banque", "Poste")

    @Test
    fun `a task moved down, the finger drifting right, stays a task between two tasks`() {
        val editor = open(insertList())
        try {
            // As the user did (17f): "Banque" moved down over "Fromagerie", the finger drifting
            // right by an indent on the way
            editor.scrollRowTo("Banque", 0.5f)
            val banque = editor.pickUp("Banque")
            editor.moveBy(banque.itemView.height * 1.2f, dx = editor.indent)
            frames()
            editor.draw()
            editor.assertUnderFinger(banque, "moved down over Fromagerie")
            assertEquals("shown indented", 0f, banque.itemView.translationX)
            editor.release()
            editor.settle()

            // After "Fromagerie" and its subtasks, a task, not the last subtask of "Fromagerie"
            assertEquals(banqueAfterFromagerie, editor.items())
            editor.assertRowsShowItems()
            editor.assertNothingFolded()
        } finally {
            editor.close()
        }
    }

    @Test
    fun `a task moved up, the finger drifting right, stays a task between two tasks`() {
        val editor = open(insertList())
        try {
            // "Poste" up over "Fromagerie", the finger drifting right: formerly a subtask of
            // "Banque", above it
            editor.scrollRowTo("Poste", 0.7f)
            val poste = editor.pickUp("Poste")
            editor.moveBy(-poste.itemView.height * 1.2f, dx = editor.indent)
            frames()
            editor.draw()
            editor.assertUnderFinger(poste, "moved up over Fromagerie")
            assertEquals("shown indented", 0f, poste.itemView.translationX)
            editor.release()
            editor.settle()

            val expected =
                ESSAI - "Poste" - "Fromagerie" - ">Comté" - ">Brie" +
                    listOf("Poste", "Fromagerie", ">Comté", ">Brie")
            assertEquals(expected, editor.items())
            editor.assertRowsShowItems()
            editor.assertNothingFolded()
        } finally {
            editor.close()
        }
    }

    @Test
    fun `a task moved and brought back to its place, the finger drifting right, stays a task`() {
        val editor = open(insertList())
        try {
            editor.scrollRowTo("Banque", 0.5f)
            val banque = editor.pickUp("Banque")
            // Down over "Fromagerie", the finger drifting right, then back to its place: formerly
            // the last subtask of "Marché", as if only moved right
            editor.moveBy(banque.itemView.height * 1.2f, dx = editor.indent)
            editor.moveBy(-banque.itemView.height * 1.2f)
            frames()
            editor.draw()
            editor.assertUnderFinger(banque, "back to its place")
            editor.release()
            editor.settle()

            assertEquals(ESSAI, editor.items())
            editor.assertRowsShowItems()
            editor.assertNothingFolded()
        } finally {
            editor.close()
        }
    }

    @Test
    fun `a task shown indented where it is, then moved, lands as a task`() {
        val editor = open(insertList())
        try {
            editor.scrollRowTo("Banque", 0.5f)
            val banque = editor.pickUp("Banque")
            // Right first, where it is: shown indented, as it would land
            editor.moveBy(0f, dx = editor.indent)
            frames()
            editor.draw()
            assertEquals(editor.indent, banque.itemView.translationX)
            // Then moved down over "Fromagerie": a task again
            editor.moveBy(banque.itemView.height * 1.2f)
            frames()
            editor.draw()
            assertEquals("shown indented", 0f, banque.itemView.translationX)
            editor.release()
            editor.settle()

            assertEquals(banqueAfterFromagerie, editor.items())
            editor.assertRowsShowItems()
        } finally {
            editor.close()
        }
    }

    /** "Banque", then a task long enough to take several lines, then "Poste". */
    private val mixed =
        listOf(
            "Marché",
            "Banque",
            "Assurance : relevés de compte, chéquier, carte, rendez-vous avec la conseillère, " +
                "virement du loyer, attestation pour la mutuelle, résiliation de l'ancien " +
                "contrat, déclaration du sinistre, photos du dégât des eaux, devis du plombier",
            "Poste",
        )

    private val long = mixed[2]

    /** The heights of the rows of "Banque", of the long task and of "Poste", as laid out. */
    private fun Editor.heights(): Triple<Int, Int, Int> {
        val heights = listOf("Banque", long, "Poste").map { holder(it).itemView.height }
        assertTrue("several lines: $heights", heights[1] > 2 * heights[0])
        return Triple(heights[0], heights[1], heights[2])
    }

    @Test
    fun `a task moved by half its height toward a taller one, the finger drifting right, stays a task`() {
        val editor = open(insertList(mixed))
        try {
            val (banqueHeight, longHeight, _) = editor.heights()
            val banque = editor.pickUp("Banque")
            // Down by more than half its height, not yet past the long task (half its height), the
            // finger drifting right: moved, not dropped where it was
            editor.moveBy(banqueHeight * 0.75f, dx = editor.indent)
            assertTrue(banqueHeight * 0.75f < longHeight / 2f)
            frames()
            editor.draw()
            assertEquals("shown indented", 0f, banque.itemView.translationX)
            editor.release()
            editor.settle()

            assertEquals(mixed, editor.items())
            editor.assertRowsShowItems()
        } finally {
            editor.close()
        }
    }

    @Test
    fun `a tall task moved past a shorter one and back, the finger drifting right, stays a task`() {
        val editor = open(insertList(mixed))
        try {
            val (_, longHeight, posteHeight) = editor.heights()
            val task = editor.pickUp(long)
            // Past "Poste" (half its height) at once, less than half its own height
            val dy = posteHeight * 0.75f
            assertTrue(dy < longHeight / 2f)
            editor.jumpBy(dy, dx = editor.indent)
            // The next frames: the item passed over "Poste"
            editor.draw()
            frames()
            editor.draw()
            assertEquals("shown indented", 0f, task.itemView.translationX)
            // Back where it was: moved, not dropped where it was
            editor.jumpBy(-dy)
            frames()
            editor.draw()
            editor.release()
            editor.settle()

            assertEquals(mixed, editor.items())
            editor.assertRowsShowItems()
        } finally {
            editor.close()
        }
    }

    @Test
    fun `a tall task let go as soon as it passed a shorter one, the finger drifting right, lands as a task`() {
        val editor = open(insertList(mixed))
        try {
            val (_, longHeight, posteHeight) = editor.heights()
            editor.pickUp(long)
            // Past "Poste" by a single touch event, let go before the list is drawn again
            val dy = posteHeight * 0.75f
            assertTrue(dy < longHeight / 2f)
            editor.jumpBy(dy, dx = editor.indent)
            editor.release()
            editor.settle()

            val expected = listOf("Marché", "Banque", "Poste", long)
            assertEquals(expected, editor.items())
            editor.assertRowsShowItems()
        } finally {
            editor.close()
        }
    }

    /** [ESSAI] with "Banque" the last subtask of "Marché". */
    private val banqueInMarche =
        listOf("Marché") +
            (1..18).map { ">Article $it" } +
            listOf(">Banque", "Fromagerie", ">Comté", ">Brie", "Poste")

    @Test
    fun `a task dragged right where it is becomes a subtask of the task above`() {
        val editor = open(insertList())
        try {
            // The gesture that indents, kept: right, without moving up or down
            editor.scrollRowTo("Banque", 0.5f)
            val banque = editor.pickUp("Banque")
            editor.moveBy(0f, dx = editor.indent)
            frames()
            editor.draw()
            assertEquals(editor.indent, banque.itemView.translationX)
            editor.release()
            editor.settle()

            assertEquals(banqueInMarche, editor.items())
            editor.assertRowsShowItems()
            editor.assertNothingFolded()
        } finally {
            editor.close()
        }
    }

    @Test
    fun `a task swiped right becomes a subtask of the task above`() {
        val editor = open(insertList())
        try {
            editor.scrollRowTo("Banque", 0.5f)
            editor.holder("Banque").binding.SwipeLayout.openDrawer(DIRECTION_LEFT, false, true)
            editor.settle()

            assertEquals(banqueInMarche, editor.items())
            editor.assertRowsShowItems()
        } finally {
            editor.close()
        }
    }

    @Test
    fun `undo and redo of a drag don't open the keyboard`() {
        val items = listOf("Banque", "Fromagerie", ">Comté", ">Brie", "Poste")
        val editor = open(insertList(items))
        try {
            assertFalse(editor.keyboardShown)
            val poste = editor.pickUp("Poste")
            editor.moveBy(-poste.itemView.height * 0.9f)
            editor.release()
            editor.settle()
            val moved = listOf("Banque", "Poste", "Fromagerie", ">Comté", ">Brie")
            assertEquals(moved, editor.items())

            editor.bottomButton(CommonsR.string.undo).performClick()
            editor.settle()
            assertEquals(items, editor.items())
            assertFalse("keyboard opened by Undo", editor.keyboardShown)
            assertNull("item focused by Undo", editor.list.focusedChild)

            editor.bottomButton(CommonsR.string.redo).performClick()
            editor.settle()
            assertEquals(moved, editor.items())
            assertFalse("keyboard opened by Redo", editor.keyboardShown)
            assertNull("item focused by Redo", editor.list.focusedChild)
        } finally {
            editor.close()
        }
    }

    @Test
    fun `undo while an item is written, the keyboard closed, doesn't open it`() {
        val editor = open(insertList(listOf("Marché", ">Lait", "Banque")))
        try {
            // Being written, the keyboard closed by the user: the item keeps the focus
            val banque = editor.holder("Banque").binding.EditText
            banque.requestFocus()
            banque.setSelection(banque.length())
            banque.append(" postale")
            editor.activity
                .getSystemService(InputMethodManager::class.java)
                .hideSoftInputFromWindow(banque.windowToken, 0)
            frames()
            assertFalse(editor.keyboardShown)

            editor.bottomButton(CommonsR.string.undo).performClick()
            editor.settle()
            assertEquals(listOf("Marché", ">Lait", "Banque"), editor.items())
            assertTrue("still written", editor.holder("Banque").binding.EditText.hasFocus())
            assertFalse("keyboard opened by Undo", editor.keyboardShown)
        } finally {
            editor.close()
        }
    }

    @Test
    fun `undo while an item is written gives it back its text and the cursor`() {
        val editor = open(insertList(listOf("Marché", ">Lait", "Banque")))
        try {
            // Being written, the keyboard open: it stays so
            val banque = editor.holder("Banque").binding.EditText
            banque.requestFocus()
            banque.setSelection(banque.length())
            editor.activity
                .getSystemService(InputMethodManager::class.java)
                .showSoftInput(banque, InputMethodManager.SHOW_IMPLICIT)
            banque.append(" postale")
            frames()
            assertEquals("Banque postale", editor.item("Banque postale").body)

            editor.bottomButton(CommonsR.string.undo).performClick()
            editor.settle()
            assertEquals(listOf("Marché", ">Lait", "Banque"), editor.items())
            val written = editor.holder("Banque").binding.EditText
            assertTrue("still written", written.hasFocus())
            assertEquals(written.length(), written.selectionStart)
            assertTrue("keyboard still shown", editor.keyboardShown)
        } finally {
            editor.close()
        }
    }
}

private fun frames() {
    repeat(5) { frame() }
}

private fun frame() {
    shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100))
    Thread.sleep(20)
}

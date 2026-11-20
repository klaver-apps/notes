package com.klaver.notes.presentation.activity.note

import android.content.Intent
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.view.menu.ActionMenuItemView
import androidx.appcompat.widget.Toolbar
import androidx.core.view.children
import androidx.fragment.app.DialogFragment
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
import com.klaver.notes.presentation.view.note.listitem.adapter.ListItemVH
import com.klaver.notes.test.FakeAndroidKeyStore
import com.klaver.notes.test.ShadowServedInputMethodManager
import com.klaver.notes.test.context
import com.klaver.notes.test.createListItem
import com.klaver.notes.test.database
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
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.SQLiteMode

/**
 * The search of the editors, as the user does it: "Search" from the "More options" sheet, the
 * keyboard opens on the field, the query typed a letter at a time, the arrows of the top bar. Seen
 * on the phone in a long list: the keyboard didn't open, and with the result in a folded task out
 * of sight ("1/1"), neither the typing nor the arrows went to it (the task stayed folded, the list
 * didn't scroll).
 *
 * The keyboard is only shown for a view of the window that has the focus, as on the phone (see
 * [ShadowServedInputMethodManager]): the sheet has it until it is gone.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    manifest = Config.NONE,
    sdk = [36],
    shadows = [ShadowContextImplMedia::class, ShadowServedInputMethodManager::class],
    qualifiers = RobolectricDeviceQualifiers.Pixel5,
)
@SQLiteMode(SQLiteMode.Mode.NATIVE)
class EditorSearchTest {

    companion object {
        @JvmStatic
        @BeforeClass
        fun beforeClass() {
            FakeAndroidKeyStore.setup
        }

        private const val FOLDER = "EditorSearchTest"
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

    /** [items]: a subtask with ">", a checked item with "x" (after ">"), "-" a folded task. */
    private fun insertList(items: List<String>) =
        runBlocking(Dispatchers.IO) {
            database
                .getBaseNoteDao()
                .insert(
                    createBaseNote(
                        type = Type.LIST,
                        title = "Courses",
                        items =
                            items.mapIndexed { index, item ->
                                val isChild = item.startsWith(">")
                                var body = item.removePrefix(">")
                                val checked = body.startsWith("x")
                                body = body.removePrefix("x")
                                val collapsed = body.startsWith("-")
                                createListItem(
                                        body.removePrefix("-"),
                                        checked = checked,
                                        isChild = isChild,
                                        order = index,
                                    )
                                    .apply { this.collapsed = collapsed }
                            },
                    )
                )
        }

    private fun insertNote(body: String) =
        runBlocking(Dispatchers.IO) {
            database
                .getBaseNoteDao()
                .insert(createBaseNote(type = Type.NOTE, title = "Recette", body = body))
        }

    private open class Editor<T : EditActivity>(val controller: ActivityController<T>) {
        val activity: T = controller.get()
        val field: EditText = activity.findViewById(R.id.EnterSearchKeyword)
        val results: TextView = activity.findViewById(R.id.SearchResults)
        private val toolbar: Toolbar = activity.findViewById(R.id.Toolbar)

        /** The button of the top bar for [title], as tapped. */
        fun barButton(title: Int): View {
            val text = activity.getString(title)
            return toolbar.descendants().filterIsInstance<ActionMenuItemView>().single {
                it.itemData.title.toString() == text
            }
        }

        /**
         * "More options", then "Search" in the sheet: the sheet has the focus of the window until
         * it is gone, as on the phone.
         */
        fun openSearchFromMenu(frames: () -> Unit) {
            barButton(R.string.tap_for_more_options).performClick()
            frames()
            controller.windowFocusChanged(false)
            val sheet =
                (activity as AppCompatActivity)
                    .supportFragmentManager
                    .fragments
                    .filterIsInstance<DialogFragment>()
                    .single()
            val search = activity.getString(CommonsR.string.search)
            sheet
                .requireDialog()
                .window!!
                .decorView
                .descendants()
                .filterIsInstance<Button>()
                .single { it.text.toString() == search }
                .performClick()
            frames()
            // The sheet gone, the window of the editor has the focus again
            controller.windowFocusChanged(true)
            frames()
        }

        /** Types [text] in the search field a letter at a time, the search running in between. */
        fun type(text: String, frames: () -> Unit) {
            text.forEach { letter ->
                field.append(letter.toString())
                awaitSearch(frames)
            }
        }

        /** Lets the search find its results (one item a message of the main thread). */
        fun awaitSearch(frames: () -> Unit) {
            repeat(200) { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(10)) }
            frames()
        }

        val keyboardShown: Boolean
            get() =
                shadowOf(
                        activity.getSystemService(
                            android.view.inputmethod.InputMethodManager::class.java
                        )
                    )
                    .isSoftInputVisible

        fun close() = controller.pause().stop().destroy()
    }

    private class ListEditor(controller: ActivityController<EditListActivity>) :
        Editor<EditListActivity>(controller) {
        val list: RecyclerView = activity.findViewById(R.id.MainListView)

        /** The row of the item [body] (an item or a checked item), if laid out with a height. */
        fun row(body: String): ListItemVH? =
            list.children
                .mapNotNull { list.getChildViewHolder(it) as? ListItemVH }
                .firstOrNull {
                    it.binding.EditText.text.toString() == body && it.itemView.height > 0
                }

        /** Whether the item [body] is shown, entirely on screen. */
        fun onScreen(body: String): Boolean {
            val row = row(body) ?: return false
            if (row.binding.SwipeLayout.visibility != View.VISIBLE) return false
            return row.itemView.top >= 0 && row.itemView.bottom <= list.height
        }

        fun assertShown(body: String, step: String) {
            assertTrue(
                "$step: $body on screen, results ${results.text}, rows " +
                    list.children
                        .mapNotNull { list.getChildViewHolder(it) as? ListItemVH }
                        .joinToString { it.binding.EditText.text.toString() },
                onScreen(body),
            )
        }

        fun scrollToTop(frames: () -> Unit) {
            list.scrollToPosition(0)
            frames()
        }
    }

    private fun openList(id: Long): ListEditor {
        val editor =
            ListEditor(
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

    private fun openNote(id: Long): Editor<EditNoteActivity> {
        val editor =
            Editor(
                Robolectric.buildActivity(
                        EditNoteActivity::class.java,
                        Intent(context, EditNoteActivity::class.java)
                            .putExtra(EditActivity.EXTRA_SELECTED_BASE_NOTE, id),
                    )
                    .setup()
            )
        frames()
        return editor
    }

    @Test
    fun `search from the menu opens the keyboard on its field, in a list`() {
        val editor = openList(insertList((0 until 10).map { "Tâche $it" }))
        try {
            assertFalse(editor.keyboardShown)
            editor.openSearchFromMenu(::frames)

            assertEquals(View.VISIBLE, editor.field.visibility)
            assertTrue("field focused", editor.field.hasFocus())
            assertTrue("keyboard shown", editor.keyboardShown)
        } finally {
            editor.close()
        }
    }

    @Test
    fun `search from the menu opens the keyboard on its field, in a note`() {
        val editor = openNote(insertNote("Farine, sucre, beurre"))
        try {
            assertFalse(editor.keyboardShown)
            editor.openSearchFromMenu(::frames)

            assertTrue("field focused", editor.field.hasFocus())
            assertTrue("keyboard shown", editor.keyboardShown)
        } finally {
            editor.close()
        }
    }

    /** "Café" near the top, "Farine cachée" in the folded task "Marché", far below. */
    private val foldedFarine =
        (0 until 40).map { if (it == 2) "Café" else "Tâche $it" } +
            listOf("-Marché", ">Lait", ">Farine cachée") +
            (43 until 80).map { "Tâche $it" }

    private fun ListEditor.marche(): ListItem =
        list.itemsAdapter.items.first { it.body == "Marché" }

    @Test
    fun `typing a single result in a folded task out of sight unfolds it and scrolls to it`() {
        val editor = openList(insertList(foldedFarine))
        try {
            editor.openSearchFromMenu(::frames)
            // "f" finds "Café" first, then only "Farine cachée"
            editor.type("farine", ::frames)

            assertEquals("1/1", editor.results.text.toString())
            assertFalse("Marché unfolded", editor.marche().collapsed)
            editor.assertShown("Farine cachée", "typed")
            editor.activity.window.decorView.captureRoboImage("$FOLDER/00_typed_result.png")
        } finally {
            editor.close()
        }
    }

    @Test
    fun `the arrows go to a single result, unfolding its task again`() {
        val editor = openList(insertList(foldedFarine))
        try {
            editor.openSearchFromMenu(::frames)
            editor.type("farine", ::frames)
            assertEquals("1/1", editor.results.text.toString())

            for (arrow in listOf(CommonsR.string.next, CommonsR.string.previous)) {
                // Folded again and scrolled away, by hand
                editor.row("Marché")?.binding?.FoldSubtasks?.performClick()
                frames()
                editor.scrollToTop(::frames)
                assertFalse(editor.onScreen("Farine cachée"))

                editor.barButton(arrow).performClick()
                frames()

                assertEquals("1/1", editor.results.text.toString())
                assertFalse("Marché unfolded", editor.marche().collapsed)
                editor.assertShown("Farine cachée", "arrow ${editor.activity.getString(arrow)}")
            }
        } finally {
            editor.close()
        }
    }

    @Test
    fun `the arrows go to each result, in a folded task, among folded checked subtasks, in the folded checked section`() {
        val items =
            (0 until 30).map { "Tâche $it" } +
                listOf("-Marché", ">Lait", ">Farine cachée") +
                (33 until 60).map { "Tâche $it" } +
                listOf("Boulangerie", ">Pain", ">xBaguette cachée") +
                (63 until 90).map { "Tâche $it" } +
                listOf("xSel caché")
        val editor = openList(insertList(items))
        try {
            editor.openSearchFromMenu(::frames)
            editor.type("caché", ::frames)
            assertEquals("1/3", editor.results.text.toString())
            editor.assertShown("Farine cachée", "typed")

            val next = editor.barButton(CommonsR.string.next)
            next.performClick()
            frames()
            assertEquals("2/3", editor.results.text.toString())
            editor.assertShown("Baguette cachée", "next")

            next.performClick()
            frames()
            assertEquals("3/3", editor.results.text.toString())
            editor.assertShown("Sel caché", "next")

            next.performClick()
            frames()
            assertEquals("1/3", editor.results.text.toString())
            editor.assertShown("Farine cachée", "next, back to the first")

            editor.barButton(CommonsR.string.previous).performClick()
            frames()
            assertEquals("3/3", editor.results.text.toString())
            editor.assertShown("Sel caché", "previous")
        } finally {
            editor.close()
        }
    }

    @Test
    fun `in a note, typing and the arrows go to a single result far below`() {
        val lines = (0 until 200).map { if (it == 2) "Café" else "Ligne $it" }.toMutableList()
        lines[180] = "Farine"
        val editor = openNote(insertNote(lines.joinToString("\n")))
        try {
            val scrollView = editor.activity.findViewById<View>(R.id.ScrollView)
            editor.openSearchFromMenu(::frames)
            editor.type("farine", ::frames)
            assertEquals("1/1", editor.results.text.toString())
            // Far below "Café", found first by "f"
            assertTrue(
                "scrolled to it: ${scrollView.scrollY}",
                scrollView.scrollY > scrollView.height,
            )

            scrollView.scrollTo(0, 0)
            frames()
            editor.barButton(CommonsR.string.next).performClick()
            frames()
            assertTrue("scrolled to it by the arrow", scrollView.scrollY > scrollView.height)
        } finally {
            editor.close()
        }
    }
}

/** All the views under this one, depth first. */
private fun View.descendants(): Sequence<View> = sequence {
    yield(this@descendants)
    if (this@descendants is ViewGroup) {
        for (child in children) yieldAll(child.descendants())
    }
}

package com.klaver.notes.presentation.activity.note

import android.content.Intent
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
import kotlin.random.Random
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.BeforeClass
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.annotation.Config
import org.robolectric.annotation.SQLiteMode
import org.robolectric.shadows.ShadowLooper

/**
 * Fuzzing of BUG-7-08 (lines of list markers only, pasted in an item, shown but not saved): in the
 * real editor of lists, random pastes of lines made of markers, spaces, empty lines, and sometimes
 * one line of text, at any place of any item, or over a selection. What each item shows is what the
 * list holds, and what is saved when the editor is closed.
 */
@RunWith(AndroidJUnit4::class)
@Config(
    manifest = Config.NONE,
    sdk = [36],
    shadows = [ShadowContextImplMedia::class],
    qualifiers = RobolectricDeviceQualifiers.Pixel5,
)
@SQLiteMode(SQLiteMode.Mode.NATIVE)
class ListPasteMarkersOnlyFuzzTest {

    companion object {
        @JvmStatic
        @BeforeClass
        fun beforeClass() {
            FakeAndroidKeyStore.setup
        }

        private const val CASES = 20

        private val markers =
            listOf("-", "*", "+", "- [ ]", "- [x]", "[ ]", "[x]", "•", "1.", "1)", "", " ", "\t")
    }

    @After
    fun tearDown() {
        runBlocking(Dispatchers.IO) { database.clearAllTables() }
    }

    private fun idle() {
        repeat(3) {
            ShadowLooper.idleMainLooper()
            Thread.sleep(50)
        }
        ShadowLooper.idleMainLooper()
    }

    private fun Random.pasted(): String =
        (0 until nextInt(2, 5))
            .joinToString("\n") {
                val marker = markers.random(this)
                val gap = listOf("", " ", "  ").random(this)
                when (nextInt(8)) {
                    // A line of text: not checked (the checked items go to another list)
                    0 -> "${marker.replace("[x]", "[ ]")}${gap}Lait"
                    else -> "$marker$gap"
                }
            }
            .let { if (nextInt(4) == 0) "\n$it" else it }
            .let { if (it.contains('\n')) it else "$it\n-" }

    @Test
    fun `lines of markers pasted anywhere are saved as shown`() {
        val failures = mutableListOf<String>()
        for (seed in 0 until CASES) {
            val random = Random(seed)
            val bodies = List(random.nextInt(1, 4)) { listOf("Pain", "Œufs 😀", "a", "x y")[it] }
            val id =
                runBlocking(Dispatchers.IO) {
                    database
                        .getBaseNoteDao()
                        .insert(
                            createBaseNote(
                                type = Type.LIST,
                                items =
                                    bodies.mapIndexed { index, body ->
                                        createListItem(body, order = index)
                                    },
                            )
                        )
                }
            val controller =
                Robolectric.buildActivity(
                        EditListActivity::class.java,
                        Intent(context, EditListActivity::class.java)
                            .putExtra(EditActivity.EXTRA_SELECTED_BASE_NOTE, id),
                    )
                    .setup()
            val pastes = mutableListOf<String>()
            try {
                idle()
                val list = controller.get().findViewById<RecyclerView>(R.id.MainListView)
                repeat(random.nextInt(1, 3)) {
                    list.measure(0, 0)
                    list.layout(0, 0, 1080, 4000)
                    val adapter = list.adapter as ListItemAdapter
                    val position = random.nextInt(adapter.items.size)
                    val holder = list.findViewHolderForAdapterPosition(position) as ListItemVH
                    val editText = holder.binding.EditText
                    val text = editText.text!!
                    val a = random.nextInt(text.length + 1)
                    val b = if (random.nextInt(3) == 0) random.nextInt(text.length + 1) else a
                    val (start, end) = minOf(a, b) to maxOf(a, b)
                    val pasted = random.pasted()
                    pastes += "item $position [$start, $end) ${pasted.replace("\n", "⏎")}"
                    editText.requestFocus()
                    editText.setSelection(start, end)
                    text.replace(start, end, pasted)
                    idle()
                }
                list.measure(0, 0)
                list.layout(0, 0, 1080, 4000)
                val adapter = list.adapter as ListItemAdapter
                val shown = adapter.items.map { it.body }
                val inViews =
                    adapter.items.indices.mapNotNull { position ->
                        (list.findViewHolderForAdapterPosition(position) as? ListItemVH)
                            ?.binding
                            ?.EditText
                            ?.text
                            ?.toString()
                    }
                val case = "seed $seed ${bodies}: ${pastes.joinToString(" ; ")}"
                if (inViews.size == shown.size && inViews != shown) {
                    failures += "$case\n  views $inViews\n  list  $shown"
                }
                controller.get().finish()
                idle()
                val saved =
                    runBlocking(Dispatchers.IO) { database.getBaseNoteDao().get(id) }
                        ?.items
                        ?.map { it.body }
                if (saved != shown.filter { it.isNotEmpty() }) {
                    failures += "$case\n  saved $saved\n  shown $shown"
                }
            } finally {
                controller.close()
                idle()
            }
            runBlocking(Dispatchers.IO) { database.clearAllTables() }
            if (failures.size > 5) break
        }
        assertEquals(failures.joinToString("\n"), 0, failures.size)
    }
}

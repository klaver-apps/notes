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
 * Fuzzing of the paste of several lines in an item (BUG-6-01) and of its undo and redo: random
 * lists (tasks and subtasks, Unicode), lines pasted at a random place of a random item, or over a
 * selection. Undone, the list is exactly as before the paste (each item whole, with its state);
 * redone, exactly as after it; saved, as shown.
 */
@RunWith(AndroidJUnit4::class)
@Config(
    manifest = Config.NONE,
    sdk = [36],
    shadows = [ShadowContextImplMedia::class],
    qualifiers = RobolectricDeviceQualifiers.Pixel5,
)
@SQLiteMode(SQLiteMode.Mode.NATIVE)
class ListPasteUndoFuzzTest {

    companion object {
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

    private fun idle() {
        // The editor saves on Dispatchers.IO, then goes back to the main thread
        repeat(3) {
            ShadowLooper.idleMainLooper()
            Thread.sleep(50)
        }
        ShadowLooper.idleMainLooper()
    }

    private fun RecyclerView.state(): List<String> {
        val items = (adapter as ListItemAdapter).items
        return items.map {
            "${if (it.isChild) "  " else ""}${if (it.checked) "[x] " else ""}${it.body}"
        }
    }

    @Test
    fun `random pastes undone and redone give back the list as it was`() {
        val failures = mutableListOf<String>()
        val words = listOf("Pain", "lait", "x2", "é", "😀", "de", "mie", "中文")
        for (seed in 0 until 12) {
            val random = Random(500 + seed)
            val items =
                (0 until random.nextInt(1, 5)).map { index ->
                    createListItem(
                        (0 until random.nextInt(1, 4)).joinToString(" ") { words.random(random) },
                        isChild = index > 0 && random.nextInt(3) == 0,
                        order = index,
                    )
                }
            val id =
                runBlocking(Dispatchers.IO) {
                    database
                        .getBaseNoteDao()
                        .insert(createBaseNote(type = Type.LIST, items = items))
                }
            val controller =
                Robolectric.buildActivity(
                        EditListActivity::class.java,
                        Intent(context, EditListActivity::class.java)
                            .putExtra(EditActivity.EXTRA_SELECTED_BASE_NOTE, id),
                    )
                    .setup()
            try {
                idle()
                val list = controller.get().findViewById<RecyclerView>(R.id.MainListView)
                list.measure(0, 0)
                list.layout(0, 0, 1080, 4000)
                val before = list.state()
                val position = random.nextInt(items.size)
                val editText =
                    (list.findViewHolderForAdapterPosition(position) as ListItemVH).binding.EditText
                val body = editText.text.toString()
                val start = random.nextInt(body.length + 1)
                val end =
                    if (random.nextBoolean()) start else random.nextInt(start, body.length + 1)
                val pasted =
                    (0 until random.nextInt(2, 4)).joinToString("\n") {
                        listOf("", "", "- [ ] ", "- [x] ", "* ", "  - ").random(random) +
                            words.random(random)
                    }
                editText.requestFocus()
                editText.setSelection(start, end)
                editText.text!!.replace(start, end, pasted)
                idle()
                val afterPaste = list.state()
                val history = controller.get().changeHistory
                history.undo()
                idle()
                val undone = list.state()
                history.redo()
                idle()
                val redone = list.state()
                controller.get().finish()
                idle()
                val saved =
                    runBlocking(Dispatchers.IO) { database.getBaseNoteDao().get(id)!!.items }
                        .map {
                            "${if (it.isChild) "  " else ""}${if (it.checked) "[x] " else ""}${it.body}"
                        }
                val case =
                    "seed ${500 + seed}: $before, item $position $start-$end, pasted ${pasted.replace("\n", "⏎")}"
                if (undone != before) failures += "$case\n  undone $undone"
                if (redone != afterPaste)
                    failures += "$case\n  after paste $afterPaste\n  redone $redone"
                if (saved != redone) failures += "$case\n  shown $redone\n  saved $saved"
            } finally {
                controller.close()
                idle()
            }
            runBlocking(Dispatchers.IO) { database.clearAllTables() }
        }
        assertEquals(
            "${failures.size} failures:\n" + failures.take(5).joinToString("\n"),
            0,
            failures.size,
        )
    }
}

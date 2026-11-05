package com.klaver.notes.presentation.activity.note

import android.content.Intent
import androidx.recyclerview.widget.RecyclerView
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.klaver.notes.R
import com.klaver.notes.data.ShadowContextImplMedia
import com.klaver.notes.data.imports.google.GoogleKeepImporterTest.Companion.createBaseNote
import com.klaver.notes.data.model.ListItem
import com.klaver.notes.data.model.Type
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
import org.junit.Ignore
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.annotation.SQLiteMode
import org.robolectric.shadows.ShadowLooper

/**
 * A text of several lines pasted into an item of a list (ListItemVH.checkListPasted): it becomes
 * one item per line, the first line going into the item pasted into. What the item had before and
 * after the place of the paste is kept: nothing typed is lost.
 */
@RunWith(AndroidJUnit4::class)
@Config(
    manifest = Config.NONE,
    sdk = [36],
    shadows = [ShadowContextImplMedia::class],
    qualifiers = RobolectricDeviceQualifiers.Pixel5,
)
@SQLiteMode(SQLiteMode.Mode.NATIVE)
class ListPasteFuzzTest {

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
            Thread.sleep(100)
        }
        ShadowLooper.idleMainLooper()
    }

    private fun open(items: List<ListItem>): Pair<Long, ActivityController<EditListActivity>> {
        val id =
            runBlocking(Dispatchers.IO) {
                database.getBaseNoteDao().insert(createBaseNote(type = Type.LIST, items = items))
            }
        val controller =
            Robolectric.buildActivity(
                    EditListActivity::class.java,
                    Intent(context, EditListActivity::class.java)
                        .putExtra(EditActivity.EXTRA_SELECTED_BASE_NOTE, id),
                )
                .setup()
        idle()
        return id to controller
    }

    /**
     * Pastes [text] over the selection [start]-[end] of the item at [position], as the keyboard
     * does (one replace of the text of the field), then closes the editor: the items saved.
     */
    private fun pasteAndSave(
        items: List<String>,
        position: Int,
        start: Int,
        end: Int,
        text: String,
    ): List<String> {
        val (id, controller) =
            open(items.mapIndexed { index, body -> createListItem(body, order = index) })
        val list = controller.get().findViewById<RecyclerView>(R.id.MainListView)
        val editText =
            (list.findViewHolderForAdapterPosition(position) as ListItemVH).binding.EditText
        editText.requestFocus()
        editText.setSelection(start, end)
        editText.text!!.replace(start, end, text)
        idle()
        controller.get().finish()
        idle()
        val saved = runBlocking(Dispatchers.IO) { database.getBaseNoteDao().get(id)!!.items }
        // Destroyed (ActivityController.close): an editor left open keeps its memory
        controller.close()
        idle()
        return saved.map { it.body }
    }

    // BUG-6-01

    @Ignore("BUG-6-01: un collage de plusieurs lignes au milieu d'un item efface la fin de l'item")
    @Test
    fun `lines pasted in the middle of an item keep the end of the item`() {
        val items = pasteAndSave(listOf("Pain de mie", "Lait"), 0, 5, 5, "frais\nbeurre ")

        assertEquals(listOf("Pain frais", "beurre de mie", "Lait"), items)
    }

    @Ignore("BUG-6-01: un collage de plusieurs lignes au début d'un item efface tout l'item")
    @Test
    fun `lines pasted at the start of an item keep the item`() {
        val items = pasteAndSave(listOf("Lait"), 0, 0, 0, "Pain\nBeurre ")

        assertEquals(listOf("Pain", "Beurre Lait"), items)
    }

    /** Control: pasted at the end of an item, or into an empty one, nothing is lost. */
    @Test
    fun `lines pasted at the end of an item or into an empty one keep everything`() {
        assertEquals(
            listOf("Pain frais", "beurre", "Lait"),
            pasteAndSave(listOf("Pain ", "Lait"), 0, 5, 5, "frais\nbeurre"),
        )
        assertEquals(
            listOf("Pain", "Beurre", "Lait"),
            pasteAndSave(listOf("", "Lait"), 0, 0, 0, "Pain\nBeurre"),
        )
    }

    /**
     * Fuzz: lines (with or without list syntax) pasted at a random place of a random item, or over
     * a random selection of it. Every character of the other items, and of the item outside the
     * selection, is still in the list once saved, with every line pasted.
     */
    @Test
    fun `random pastes keep every character outside the selection`() {
        val failures = mutableListOf<String>()
        val known = mutableListOf<String>()
        val words = listOf("Pain", "lait", "x2", "é", "😀", "de", "mie")
        for (seed in 0 until 16) {
            val random = Random(seed)
            val items =
                (0 until random.nextInt(1, 4)).map {
                    (0 until random.nextInt(0, 4)).joinToString(" ") { words.random(random) }
                }
            val position = random.nextInt(items.size)
            val body = items[position]
            val start = random.nextInt(body.length + 1)
            val end = if (random.nextBoolean()) start else random.nextInt(start, body.length + 1)
            val lines =
                (0 until random.nextInt(2, 4)).map {
                    listOf("", "- [ ] ", "- [x] ", "* ").random(random) + words.random(random)
                }
            val pasted = lines.joinToString("\n")
            val saved = pasteAndSave(items, position, start, end, pasted)
            // Characters that must still be there, whatever the item they end in
            val kept =
                (items.filterIndexed { index, _ -> index != position } +
                        body.take(start) +
                        body.drop(end) +
                        lines.map {
                            it.removePrefix("- [ ] ").removePrefix("- [x] ").removePrefix("* ")
                        })
                    .joinToString("")
                    .filterNot { it.isWhitespace() }
                    .toList()
                    .sorted()
            val actual = saved.joinToString("").filterNot { it.isWhitespace() }.toList().sorted()
            if (kept != actual) {
                val description =
                    "seed $seed: $items, item $position, $start-$end, pasted ${lines} -> $saved"
                // BUG-6-01: text of the item after the place of the paste
                if (body.drop(end).isNotBlank()) {
                    known += description
                } else failures += description
            }
        }
        println("${known.size} pastes with BUG-6-01:\n" + known.joinToString("\n"))
        assertEquals(
            "${failures.size} failures:\n" + failures.take(5).joinToString("\n"),
            0,
            failures.size,
        )
    }
}

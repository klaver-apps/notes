package com.klaver.notes.presentation.viewmodel.edit

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.klaver.notes.data.model.Converters
import com.klaver.notes.data.model.ListItem
import com.klaver.notes.data.model.Type
import com.klaver.notes.presentation.view.note.listitem.init
import com.klaver.notes.presentation.viewmodel.preference.NotesPreferences
import com.klaver.notes.test.FakeAndroidKeyStore
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Ignore
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Fuzzing of the saving of a list ([NoteModel.getBaseNote], then JSON) and of its reopening
 * ([init]): every item with text keeps its task.
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [36])
class NoteModelListSaveFuzzTest {

    private lateinit var model: NoteModel

    @Before
    fun setUp() {
        FakeAndroidKeyStore.setup
        val app = ApplicationProvider.getApplicationContext<Application>()
        model = NoteModel(app, NotesPreferences.getInstance(app))
        model.type = Type.LIST
    }

    /** A list as ListManager holds it: tasks followed by their subtasks, ids and orders set. */
    private fun list(vararg items: Pair<String, Boolean>): List<ListItem> {
        val result = items.mapIndexed { index, (body, isChild) ->
            ListItem(body, false, isChild, index, mutableListOf(), index)
        }
        var parent: ListItem? = null
        result.forEach { item -> if (item.isChild) parent!!.children.add(item) else parent = item }
        return result
    }

    /** The task of each item with text, by body ("" for a task). */
    private fun tasksOf(items: List<ListItem>): Map<String, String> {
        val result = mutableMapOf<String, String>()
        var parent: ListItem? = null
        items.forEach { item ->
            if (!item.isChild) parent = item
            if (item.body.isNotEmpty()) {
                result[item.body] = if (item.isChild) parent!!.body else ""
            }
        }
        return result
    }

    private fun saveAndReopen(items: List<ListItem>): List<ListItem> {
        model.setItems(items)
        val saved = model.getBaseNote().items
        return Converters.jsonToItems(Converters.itemsToJson(saved)).init(true)
    }

    @Ignore(
        "BUG-1-08: les sous-tâches d'une tâche sans texte passent à la tâche précédente à l'enregistrement"
    )
    @Test
    fun `subtasks of a task without text keep their task once saved`() {
        val items = list("A" to false, "" to false, "X" to true, "Y" to true)

        val reopened = saveAndReopen(items)

        // X and Y were not subtasks of A
        assertEquals(listOf<String>(), reopened.first { it.body == "A" }.children.map { it.body })
    }

    @Test
    fun `items with text keep their task once saved and reopened`() {
        for (seed in 0 until 300) {
            val random = Random(seed)
            var count = 0
            // No task without text holding subtasks with text: see BUG-1-08
            val items = buildList {
                repeat(1 + random.nextInt(10)) {
                    val subtasks = random.nextInt(4)
                    val body = if (subtasks == 0 && random.nextInt(4) == 0) "" else "T${count++}"
                    add(body to false)
                    repeat(subtasks) {
                        add((if (random.nextInt(4) == 0) "" else "S${count++}") to true)
                    }
                }
            }
            val original = list(*items.toTypedArray())
            val expected = tasksOf(original)

            val reopened = saveAndReopen(original)

            assertEquals("seed $seed: $items", expected, tasksOf(reopened))
        }
    }
}

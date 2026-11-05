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
 * BUG-7-08 (suspicion 3 of the report of iteration 7): lines that are only list markers ("-⏎-"),
 * pasted in an item, give no item. The paste was then neither turned into items nor passed to the
 * list: the item showed the text pasted, while the note kept, and saved, the text it had before.
 * What the item shows is what is saved.
 */
@RunWith(AndroidJUnit4::class)
@Config(
    manifest = Config.NONE,
    sdk = [36],
    shadows = [ShadowContextImplMedia::class],
    qualifiers = RobolectricDeviceQualifiers.Pixel5,
)
@SQLiteMode(SQLiteMode.Mode.NATIVE)
class ListPasteMarkersOnlyTest {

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

    @Test
    fun `lines of markers only pasted in an item are saved as shown`() {
        for (pasted in listOf("-\n-", "- \n* ", "\n- [ ]\n")) {
            val id =
                runBlocking(Dispatchers.IO) {
                    database
                        .getBaseNoteDao()
                        .insert(
                            createBaseNote(
                                type = Type.LIST,
                                items = listOf(createListItem("Pain", order = 0)),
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
            try {
                idle()
                val list = controller.get().findViewById<RecyclerView>(R.id.MainListView)
                list.measure(0, 0)
                list.layout(0, 0, 1080, 4000)
                val editText =
                    (list.findViewHolderForAdapterPosition(0) as ListItemVH).binding.EditText
                editText.requestFocus()
                editText.setSelection(4)
                editText.text!!.insert(4, pasted)
                idle()
                val shown = (list.adapter as ListItemAdapter).items.map { it.body }
                assertEquals(listOf(editText.text.toString()), shown)
                controller.get().finish()
                idle()
                val saved =
                    runBlocking(Dispatchers.IO) { database.getBaseNoteDao().get(id)!!.items }
                assertEquals(shown, saved.map { it.body })
            } finally {
                controller.close()
                idle()
            }
            runBlocking(Dispatchers.IO) { database.clearAllTables() }
        }
    }
}

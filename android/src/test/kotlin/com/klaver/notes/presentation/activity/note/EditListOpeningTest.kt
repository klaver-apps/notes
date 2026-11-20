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
import com.klaver.notes.data.model.Type
import com.klaver.notes.test.FakeAndroidKeyStore
import com.klaver.notes.test.context
import com.klaver.notes.test.createListItem
import com.klaver.notes.test.database
import com.klaver.notes.test.itemRows
import java.time.Duration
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
import org.robolectric.annotation.Config
import org.robolectric.annotation.SQLiteMode

/**
 * A long list is displayed in the first frame of the editor, whatever the moment the note is loaded
 * (read ahead while the editor is created, it is loaded before the window is attached): with the
 * rows of its first screen, never all of them (see `EditListRecyclingTest`).
 */
@RunWith(AndroidJUnit4::class)
@Config(
    manifest = Config.NONE,
    sdk = [36],
    shadows = [ShadowContextImplMedia::class],
    qualifiers = RobolectricDeviceQualifiers.Pixel5,
)
@SQLiteMode(SQLiteMode.Mode.NATIVE)
class EditListOpeningTest {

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
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(20))
            Thread.sleep(20)
        }
    }

    private fun insertLongList() =
        runBlocking(Dispatchers.IO) {
            database
                .getBaseNoteDao()
                .insert(
                    createBaseNote(
                        type = Type.LIST,
                        items = (0 until ITEMS).map { createListItem("Item $it", order = it) },
                    )
                )
        }

    @Test
    fun `a long list is displayed in its first frame, with the rows of its first screen`() {
        val id = insertLongList()
        val controller =
            Robolectric.buildActivity(
                    EditListActivity::class.java,
                    Intent(context, EditListActivity::class.java)
                        .putExtra(EditActivity.EXTRA_SELECTED_BASE_NOTE, id),
                )
                .create()
        try {
            val activity = controller.get()
            val list = activity.findViewById<RecyclerView>(R.id.MainListView)
            // Items laid out in the first frame drawn
            var firstFrameItems = -1
            list.viewTreeObserver.addOnPreDrawListener {
                if (firstFrameItems == -1) firstFrameItems = list.itemRows().size
                true
            }
            controller.start().resume().visible()
            frames()
            assertEquals(View.VISIBLE, list.visibility)
            assertTrue("first frame: $firstFrameItems items", firstFrameItems in 1 until ITEMS)
            // From the first item, and still the rows of the screen only
            val rows = list.itemRows()
            assertEquals(0, rows.first().bindingAdapterPosition)
            assertTrue("laid out: ${rows.size} items", rows.size in 1 until ITEMS / 2)
        } finally {
            controller.pause().stop().destroy()
        }
    }
}

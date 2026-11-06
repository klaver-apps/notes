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
 * A long list opens with only the items of its first screen laid out, then all of them: it is
 * displayed, whatever the moment the note is loaded (read ahead while the editor is created, it is
 * loaded before the window is attached).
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

    @Test
    fun `a long list is displayed, its first screen first then all its items`() {
        val id =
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
            val scrollView = activity.findViewById<View>(R.id.ScrollView)
            // Items laid out in the first frame drawn
            var firstFrameItems = -1
            list.viewTreeObserver.addOnPreDrawListener {
                if (firstFrameItems == -1) firstFrameItems = list.childCount
                true
            }
            controller.start().resume().visible()
            frames()
            assertEquals(View.VISIBLE, scrollView.visibility)
            assertTrue("first frame: $firstFrameItems items", firstFrameItems in 1 until ITEMS)
            assertEquals(ITEMS, list.childCount)
        } finally {
            controller.pause().stop().destroy()
        }
    }
}

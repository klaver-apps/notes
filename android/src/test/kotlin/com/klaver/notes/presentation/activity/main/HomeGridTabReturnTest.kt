package com.klaver.notes.presentation.activity.main

import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import androidx.core.view.children
import androidx.recyclerview.widget.RecyclerView
import androidx.recyclerview.widget.StaggeredGridLayoutManager
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.google.android.material.button.MaterialButton
import com.klaver.notes.R
import com.klaver.notes.data.ShadowContextImplMedia
import com.klaver.notes.data.imports.google.GoogleKeepImporterTest.Companion.createBaseNote
import com.klaver.notes.data.model.Type
import com.klaver.notes.presentation.viewmodel.preference.NotesView
import com.klaver.notes.test.FakeAndroidKeyStore
import com.klaver.notes.test.database
import com.klaver.notes.test.preferences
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
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.SQLiteMode
import org.robolectric.shadows.ShadowLooper

/**
 * Crash of the Pixel 9a, grid view: back on the tab Notes after the tab Documents, a short drag of
 * the list at its top closed the app (`IndexOutOfBoundsException` in
 * `StaggeredGridLayoutManager$Span.calculateCachedStart`, from `checkForGaps` when the scroll went
 * back to `IDLE`).
 *
 * ViewPager2 keeps one page on each side of the displayed one: the page two tabs away is detached
 * from the window. The grid then empties its columns and asks for a layout, which the view root
 * drops (a view detached during the layout pass loses its request). Attached again with its cards
 * when its tab comes back, the grid was never laid out: its cards pointed to empty columns, and the
 * check for gaps at the end of the first scroll read the first card of an empty column. Real tabs
 * and real [MotionEvent]s on the real home screen.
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
class HomeGridTabReturnTest {

    companion object {
        /** Time between two moves of the finger, as the touches of the phones (logs). */
        private const val MOVE_MS = 11L

        @JvmStatic
        @BeforeClass
        fun beforeClass() {
            FakeAndroidKeyStore.setup
        }
    }

    @After
    fun tearDown() {
        runBlocking(Dispatchers.IO) {
            database.clearAllTables()
            preferences.overviewTab.save(Type.NOTE.name)
            preferences.notesView.save(NotesView.LIST)
        }
    }

    private fun insertNotes() =
        runBlocking(Dispatchers.IO) {
            val dao = database.getBaseNoteDao()
            for (type in Type.entries) {
                for (index in 1..30) {
                    dao.insert(
                        createBaseNote(
                            type = type,
                            title = "$type $index",
                            body = "Body of the note $index",
                            timestamp = 1_000_000L + index,
                            modifiedTimestamp = 1_000_000L + index,
                        )
                    )
                }
            }
        }

    private fun idle() {
        repeat(3) {
            ShadowLooper.idleMainLooper()
            Thread.sleep(100)
        }
        ShadowLooper.idleMainLooper()
    }

    /** Lets [millis] pass on the main thread: touches, animations and frames due run. */
    private fun advance(millis: Long) {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(millis))
    }

    private fun descendants(view: View): List<View> =
        listOf(view) +
            if (view is ViewGroup) view.children.flatMap { descendants(it) }.toList()
            else emptyList()

    /** The list of notes displayed: the current page of the overview. */
    private fun MainActivity.shownList(): RecyclerView =
        descendants(window.decorView).filterIsInstance<RecyclerView>().single {
            it.id == R.id.MainListView &&
                it.isShown &&
                it.getGlobalVisibleRect(android.graphics.Rect()) &&
                it.adapter?.itemCount?.let { count -> count > 0 } == true
        }

    private fun MainActivity.segment(type: Type) =
        findViewById<MaterialButton>(
            when (type) {
                Type.NOTE -> R.id.OverviewTabNotes
                Type.LIST -> R.id.OverviewTabLists
                Type.DOCUMENT -> R.id.OverviewTabDocuments
            }
        )

    /** Touches the segment of [type] and lets its page slide in. */
    private fun ActivityScenario<MainActivity>.selectTab(type: Type) {
        onActivity { it.segment(type).performClick() }
        idle()
        advance(1_000)
        idle()
        onActivity { assertTrue("the tab $type is not displayed", it.segment(type).isChecked) }
    }

    /**
     * The grid of [start] is left for the tab [away], two tabs away, then displayed again: the
     * finger drags it up a little, slowly, and is lifted without a fling. The header folds, the
     * list stays at its top and its scroll ends: nothing crashes, and both columns of the grid
     * still hold their cards.
     */
    private fun backToTab(start: Type, away: Type) {
        insertNotes()
        runBlocking(Dispatchers.IO) {
            preferences.notesView.save(NotesView.GRID)
            preferences.overviewTab.save(start.name)
        }
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            idle()
            scenario.selectTab(away)
            scenario.selectTab(start)
            lateinit var activity: MainActivity
            scenario.onActivity { activity = it }
            val list = activity.shownList()
            val grid = list.layoutManager as StaggeredGridLayoutManager
            assertFalse("the list is not at its top", list.canScrollVertically(-1))

            val root = activity.window.decorView
            val x = root.width / 2f
            val downTime = SystemClock.uptimeMillis()
            fun send(action: Int, y: Float) {
                val event =
                    MotionEvent.obtain(downTime, SystemClock.uptimeMillis(), action, x, y, 0)
                root.dispatchTouchEvent(event)
                event.recycle()
            }
            var y = root.height * 0.8f
            send(MotionEvent.ACTION_DOWN, y)
            repeat(10) {
                advance(MOVE_MS)
                y -= 12f
                send(MotionEvent.ACTION_MOVE, y)
            }
            // still long enough that no velocity is left for a fling
            repeat(15) {
                advance(MOVE_MS)
                send(MotionEvent.ACTION_MOVE, y)
            }
            // the scroll of the list ends here (IDLE): the grid checks its gaps
            send(MotionEvent.ACTION_UP, y)
            idle()

            assertEquals(RecyclerView.SCROLL_STATE_IDLE, list.scrollState)
            val firstPositions = grid.findFirstVisibleItemPositions(null).toList()
            assertTrue(
                "a column of the grid has no card: $firstPositions",
                firstPositions.none { it == RecyclerView.NO_POSITION },
            )
        }
    }

    @Test
    fun `the grid of the notes scrolls after the tab Documents`() =
        backToTab(start = Type.NOTE, away = Type.DOCUMENT)

    @Test
    fun `the grid of the documents scrolls after the tab Notes`() =
        backToTab(start = Type.DOCUMENT, away = Type.NOTE)
}

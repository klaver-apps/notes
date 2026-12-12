package com.klaver.notes.presentation.activity.main

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import androidx.core.view.children
import androidx.recyclerview.widget.RecyclerView
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.klaver.notes.R
import com.klaver.notes.data.ShadowContextImplMedia
import com.klaver.notes.data.imports.google.GoogleKeepImporterTest.Companion.createBaseNote
import com.klaver.notes.data.model.Type
import com.klaver.notes.presentation.viewmodel.preference.NotesView
import com.klaver.notes.test.FakeAndroidKeyStore
import com.klaver.notes.test.database
import com.klaver.notes.test.preferences
import java.time.Duration
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.random.Random
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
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
 * The user: "home: the scrollbar is broken like after the performance optimisations in the lists".
 *
 * The lists of notes of the home screen only lay out the cards on screen, of very different heights
 * (a title alone, eight lines of text, labels, section headers): the height of the list is not
 * known in advance. The thumb has to move on steadily as the list scrolls, never backwards, be at
 * the top of its track with the list at its top and at the bottom with the list at its end, and
 * dragged, take the list along steadily while staying under the finger. In list view and in grid
 * view (staggered, two columns, full-width section headers).
 *
 * The thumb is read as the user sees it: the rows of pixels it is drawn on at the edge of the list
 * (the list drawn alone, nothing else is drawn there), whatever draws it.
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
class HomeScrollbarTest {

    companion object {
        /** Notes of the list: about 25 screens in list view. */
        private const val NOTES = 120

        /** Pixels of a step of a slow scroll. */
        private const val STEP = 32

        /** Time between two moves of the finger, as the touches of the phones (logs). */
        private const val MOVE_MS = 11L

        /** Middle of the thumb at rest, from the edge of the list: 5 dp inset, 6 dp wide. */
        private const val THUMB_COLUMN_DP = 8

        /** Where the finger touches the thumb, from the edge of the list. */
        private const val FINGER_DP = 7

        /** Alpha of a pixel of the thumb: translucent, at least 30 % of its color. */
        private const val MIN_ALPHA = 40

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

    /**
     * Notes of very different heights, in a random order: a title alone, up to ten lines of text
     * (eight shown), lines wrapped, no title, one or four labels, and a few pinned notes (the
     * sections "Pinned" and "Others", full width in the grid).
     */
    private fun insertNotes(view: NotesView) =
        runBlocking(Dispatchers.IO) {
            preferences.notesView.save(view)
            preferences.overviewTab.save(Type.NOTE.name)
            val dao = database.getBaseNoteDao()
            val random = Random(7)
            for (index in 1..NOTES) {
                val noTitle = index % 6 == 5
                val lines = random.nextInt(if (noTitle) 1 else 0, 11)
                val body =
                    (1..lines).joinToString("\n") { line ->
                        if (random.nextInt(4) == 0) {
                            "Line $line " + "of a long text that wraps ".repeat(4)
                        } else "Line $line"
                    }
                dao.insert(
                    createBaseNote(
                        title = if (noTitle) "" else "Note $index",
                        body = body,
                        labels =
                            when {
                                index % 9 == 0 -> listOf("Work", "Home", "Ideas", "Later")
                                index % 5 == 2 -> listOf("Work")
                                else -> emptyList()
                            },
                        pinned = index % 23 == 4,
                        timestamp = 1_000_000L + index,
                        modifiedTimestamp = 1_000_000L + index,
                    )
                )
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

    /** The home screen, its list of notes displayed (the tab Notes). */
    private inner class Home(val activity: MainActivity) {
        val list: RecyclerView =
            descendants(activity.window.decorView).filterIsInstance<RecyclerView>().single {
                it.id == R.id.MainListView &&
                    it.isShown &&
                    it.getGlobalVisibleRect(android.graphics.Rect()) &&
                    it.adapter?.itemCount?.let { count -> count > 0 } == true
            }
        private val density = list.resources.displayMetrics.density

        /** The pixels the list scrolled since it was shown (at its top), its jumps not counted. */
        var scrolled = 0
            private set

        init {
            list.addOnScrollListener(
                object : RecyclerView.OnScrollListener() {
                    override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                        scrolled += dy
                    }
                }
            )
        }

        /**
         * A frame: the scroll, the layout and the animations of then, and the pre-draw pass, where
         * the header and the list below it are placed one after the other (not run by Robolectric
         * without drawing).
         */
        fun frame() {
            advance(16)
            activity.window.decorView.viewTreeObserver.dispatchOnPreDraw()
        }

        /**
         * The rows of pixels of the list the thumb is drawn on, from its top to its bottom: null if
         * it is not drawn.
         */
        fun thumb(): IntRange? {
            val x = list.width - (THUMB_COLUMN_DP * density).roundToInt()
            val bitmap = Bitmap.createBitmap(1, list.height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            canvas.translate(-x.toFloat(), 0f)
            list.draw(canvas)
            val pixels = IntArray(list.height)
            bitmap.getPixels(pixels, 0, 1, 0, 0, 1, list.height)
            bitmap.recycle()
            val rows = pixels.indices.filter { Color.alpha(pixels[it]) >= MIN_ALPHA }
            if (rows.isEmpty()) return null
            return rows.first()..rows.last()
        }

        fun shownThumb(what: String): IntRange =
            thumb().also { assertNotNull("$what: the thumb is not drawn", it) }!!

        /**
         * Shows the scroll bar (it appears as the list scrolls), the list back at its top: a scroll
         * of a pixel, and the time for the thumb to fade in.
         */
        fun showScrollbar() {
            // A first drawing: a scroller may only learn the size of the list there
            thumb()
            list.scrollBy(0, 1)
            frame()
            list.scrollBy(0, -1)
            repeat(40) { frame() }
        }

        /** Scrolls by [dy] pixels in a frame, false if the list did not move. */
        fun step(dy: Int): Boolean {
            val before = scrolled
            list.scrollBy(0, dy)
            frame()
            return scrolled != before
        }

        /** Top of the list on the screen. */
        fun screenTop(): Int {
            val location = IntArray(2)
            list.getLocationInWindow(location)
            return location[1]
        }

        fun screenLeft(): Int {
            val location = IntArray(2)
            list.getLocationInWindow(location)
            return location[0]
        }

        /** A finger on the thumb, at [y] of the list: its events go to the window. */
        fun fingerOnThumb(y: Int): Finger =
            Finger(
                    activity.window.decorView,
                    (screenLeft() + list.width - FINGER_DP * density).toFloat(),
                    this,
                )
                .also { it.down(y) }
    }

    /** A finger on the screen: its events go to the window, as the touches of the phone. */
    private inner class Finger(private val root: View, private val x: Float, val home: Home) {
        private val downTime = SystemClock.uptimeMillis()

        /** Where the finger is on the list, as the list read it at the last event. */
        var y = 0
            private set

        private fun send(action: Int, listY: Int) {
            y = listY
            val event =
                MotionEvent.obtain(
                    downTime,
                    SystemClock.uptimeMillis(),
                    action,
                    x,
                    (home.screenTop() + listY).toFloat(),
                    0,
                )
            root.dispatchTouchEvent(event)
            event.recycle()
        }

        fun down(listY: Int) = send(MotionEvent.ACTION_DOWN, listY)

        fun move(listY: Int) {
            advance(MOVE_MS)
            send(MotionEvent.ACTION_MOVE, listY)
        }

        fun up() {
            advance(MOVE_MS)
            send(MotionEvent.ACTION_UP, y)
        }
    }

    private fun <T> launch(block: (Home) -> T): T =
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            idle()
            lateinit var activity: MainActivity
            scenario.onActivity { activity = it }
            block(Home(activity))
        }

    /** How far the list scrolls from its top to its end, scrolled step by step. */
    private fun scrollMaxOf(): Int = launch { home ->
        while (home.step(600)) {}
        home.scrolled
    }

    private fun IntRange.center() = (first + last + 1) / 2.0

    /**
     * Fails on the thumb moving backwards, or by more than [maxJump] pixels in a step: [thumbs] are
     * its places, step after step of a scroll in one direction.
     */
    private fun assertSteady(what: String, thumbs: List<IntRange>, down: Boolean, maxJump: Int) {
        val steps = thumbs.zipWithNext { a, b ->
            if (down) b.center() - a.center() else a.center() - b.center()
        }
        val backwards = steps.withIndex().filter { it.value < 0 }
        assertTrue(
            "$what: the thumb goes back ${backwards.size} times in ${steps.size} steps, by up to " +
                "${-(backwards.minOfOrNull { it.value } ?: 0.0)} px (steps ${backwards.take(5)})",
            backwards.isEmpty(),
        )
        val jumps = steps.withIndex().filter { it.value > maxJump }
        assertTrue(
            "$what: the thumb jumps ${jumps.size} times by more than $maxJump px, up to " +
                "${jumps.maxOfOrNull { it.value }} px (steps ${jumps.take(5)})",
            jumps.isEmpty(),
        )
    }

    /**
     * The list scrolled slowly down to its end, then up to its top: the thumb moves on steadily,
     * never backwards, never far from where the list is, and reaches each end of its track with the
     * list, not before.
     */
    private fun followsSlowScroll(view: NotesView) {
        insertNotes(view)
        launch { home ->
            val list = home.list
            home.showScrollbar()
            assertEquals("thumb at the top, the list at its top", 0, home.shownThumb("top").first)

            val thumbs = mutableListOf(home.shownThumb("top"))
            val scrolled = mutableListOf(0)
            while (home.step(STEP)) {
                thumbs.add(home.shownThumb("down at ${home.scrolled} px"))
                scrolled.add(home.scrolled)
            }
            val scrollMax = home.scrolled
            val thumbHeight = thumbs.last().last + 1 - thumbs.last().first
            val thumbRange = list.height - thumbHeight
            val expectedStep = thumbRange.toDouble() * STEP / scrollMax
            assertSteady("down", thumbs, down = true, maxJump = (3 * expectedStep + 2).toInt())
            assertEquals(
                "bottom of the thumb with the list at its end ($scrollMax px)",
                list.height - 1,
                thumbs.last().last,
            )
            // Not before: a pixel of the track is about 25 px of the list
            val pixel = scrollMax / thumbRange
            val early = thumbs.indexOfFirst { it.last == list.height - 1 }
            assertTrue(
                "the thumb reaches the end of its track at ${scrolled[early]} px of $scrollMax",
                scrollMax - scrolled[early] <= pixel,
            )
            // Where the list is: never far from it
            val worst =
                thumbs.indices.maxBy {
                    abs(thumbs[it].first - thumbRange.toDouble() * scrolled[it] / scrollMax)
                }
            val off = abs(thumbs[worst].first - thumbRange.toDouble() * scrolled[worst] / scrollMax)
            assertTrue(
                "down: the thumb is ${off.toInt()} px from its place at ${scrolled[worst]} px " +
                    "of $scrollMax",
                off <= thumbRange / 20.0,
            )

            val thumbsUp = mutableListOf(thumbs.last())
            val scrolledUp = mutableListOf(scrollMax)
            while (home.step(-STEP)) {
                thumbsUp.add(home.shownThumb("up at ${home.scrolled} px"))
                scrolledUp.add(home.scrolled)
            }
            assertEquals("back at the top", 0, home.scrolled)
            assertSteady("up", thumbsUp, down = false, maxJump = (3 * expectedStep + 2).toInt())
            assertEquals("thumb back at the top with the list", 0, thumbsUp.last().first)
            val earlyUp = thumbsUp.indexOfFirst { it.first == 0 }
            assertTrue(
                "the thumb reaches the top of its track at ${scrolledUp[earlyUp]} px",
                scrolledUp[earlyUp] <= pixel,
            )
        }
    }

    @Test
    fun `list view, the thumb follows a slow scroll steadily, from top to bottom`() =
        followsSlowScroll(NotesView.LIST)

    @Test
    fun `grid view, the thumb follows a slow scroll steadily, from top to bottom`() =
        followsSlowScroll(NotesView.GRID)

    /** A fling down then up: the thumb follows it frame by frame, never backwards. */
    private fun followsFling(view: NotesView) {
        insertNotes(view)
        launch { home ->
            val list = home.list
            home.showScrollbar()
            val thumbs = mutableListOf(home.shownThumb("top"))
            list.fling(0, 15000)
            home.frame()
            while (list.scrollState != RecyclerView.SCROLL_STATE_IDLE) {
                thumbs.add(home.shownThumb("fling down at ${home.scrolled} px"))
                home.frame()
            }
            assertTrue("the list moved by ${home.scrolled} px", home.scrolled > list.height)
            assertSteady("fling down", thumbs, down = true, maxJump = list.height / 6)
            val thumbsUp = mutableListOf(thumbs.last())
            list.fling(0, -15000)
            home.frame()
            while (list.scrollState != RecyclerView.SCROLL_STATE_IDLE) {
                thumbsUp.add(home.shownThumb("fling up at ${home.scrolled} px"))
                home.frame()
            }
            assertSteady("fling up", thumbsUp, down = false, maxJump = list.height / 6)
        }
    }

    @Test fun `list view, the thumb follows a fling steadily`() = followsFling(NotesView.LIST)

    @Test fun `grid view, the thumb follows a fling steadily`() = followsFling(NotesView.GRID)

    /**
     * The thumb dragged slowly from the top of its track to its bottom: it stays under the finger,
     * the list goes along steadily, never backwards, and reaches its end with the thumb.
     */
    private fun followsDrag(view: NotesView) {
        insertNotes(view)
        val scrollMax = scrollMaxOf()
        launch { home ->
            val list = home.list
            home.showScrollbar()
            val start = home.shownThumb("top")
            val thumbHeight = start.last + 1 - start.first
            val thumbRange = list.height - thumbHeight
            val finger = home.fingerOnThumb(start.center().toInt())
            val grabbedAt = finger.y
            val positions = mutableListOf(home.scrolled)
            val fingerStep = 6
            val misses = mutableListOf<String>()
            var worstMiss = 0
            while (finger.y < grabbedAt + thumbRange + fingerStep) {
                finger.move(finger.y + fingerStep)
                home.frame()
                val thumb = home.shownThumb("dragged to ${finger.y} px")
                val expected = (start.first + finger.y - grabbedAt).coerceIn(0, thumbRange)
                if (abs(thumb.first - expected) > 2) {
                    misses.add("${thumb.first} px for the finger at $expected px")
                    worstMiss = maxOf(worstMiss, abs(thumb.first - expected))
                }
                positions.add(home.scrolled)
            }
            finger.up()
            home.frame()
            assertTrue(
                "the thumb is not under the finger ${misses.size} times of ${positions.size - 1}" +
                    ", up to $worstMiss px from it: ${misses.take(5)}",
                misses.isEmpty(),
            )
            val steps = positions.zipWithNext { a, b -> b - a }
            val back = steps.withIndex().filter { it.value < 0 }
            assertTrue("the list goes back at ${back.take(5)}", back.isEmpty())
            // About 90 px a move: the list moves on with the thumb, by about as much at each move
            val expected = scrollMax.toDouble() * fingerStep / thumbRange
            val jumps = steps.withIndex().filter { it.value > 3 * expected + 2 }
            assertTrue(
                "the list jumps ${jumps.size} times by more than ${(3 * expected).toInt()} px," +
                    " at ${jumps.take(5)}",
                jumps.isEmpty(),
            )
            assertEquals("the list at its end with the thumb", scrollMax, home.scrolled)
        }
    }

    @Test
    fun `list view, the thumb dragged takes the list along steadily, under the finger`() =
        followsDrag(NotesView.LIST)

    @Test
    fun `grid view, the thumb dragged takes the list along steadily, under the finger`() =
        followsDrag(NotesView.GRID)

    /**
     * The thumb dragged far at once (half its track, back to a fifth, then to its end): it stays
     * under the finger, and the list is near where the thumb says, at its end at the end.
     */
    private fun followsFarDrag(view: NotesView) {
        insertNotes(view)
        // The top of each card in the list scrolled from its top, by position
        val tops = mutableMapOf<Int, Int>()
        val scrollMax = launch { home ->
            val list = home.list
            do {
                for (child in list.children) {
                    tops[list.getChildAdapterPosition(child)] =
                        home.scrolled + list.layoutManager!!.getDecoratedTop(child) -
                            list.paddingTop
                }
            } while (home.step(300))
            home.scrolled
        }
        launch { home ->
            val list = home.list
            home.showScrollbar()
            val start = home.shownThumb("top")
            val thumbHeight = start.last + 1 - start.first
            val thumbRange = list.height - thumbHeight
            val finger = home.fingerOnThumb(start.center().toInt())
            val grabbedAt = finger.y
            for (target in listOf(thumbRange / 2, thumbRange / 5, thumbRange)) {
                finger.move(grabbedAt + target - start.first)
                home.frame()
                home.frame()
                val thumb = home.shownThumb("dragged to $target px")
                assertTrue(
                    "thumb at ${thumb.first} px once dragged to $target px",
                    abs(thumb.first - target) <= 2,
                )
                // Where the list is: from the first card on screen
                val first =
                    list.children
                        .filter { list.layoutManager!!.getDecoratedBottom(it) > list.paddingTop }
                        .minBy { list.getChildAdapterPosition(it) }
                val position =
                    tops.getValue(list.getChildAdapterPosition(first)) -
                        (list.layoutManager!!.getDecoratedTop(first) - list.paddingTop)
                val expected = scrollMax.toLong() * target / thumbRange
                assertTrue(
                    "the list at $position px for the thumb at $target px ($expected px)",
                    abs(position - expected) <= scrollMax / 10,
                )
            }
            finger.up()
            home.frame()
            assertTrue("the list at its end", !home.step(1))
        }
    }

    @Test
    fun `list view, the thumb dragged far at once takes the list there, under the finger`() =
        followsFarDrag(NotesView.LIST)

    @Test
    fun `grid view, the thumb dragged far at once takes the list there, under the finger`() =
        followsFarDrag(NotesView.GRID)

    /**
     * Short cards (a title), then, at the end, cards of eight lines with labels, never seen: the
     * thumb dragged at once to the end of its track takes the list to its end, whatever the
     * estimates said, and back to its top.
     */
    private fun reachesEndsThroughCardsNeverSeen(view: NotesView) {
        runBlocking(Dispatchers.IO) {
            preferences.notesView.save(view)
            preferences.overviewTab.save(Type.NOTE.name)
            val dao = database.getBaseNoteDao()
            // The newest first: the long notes, the oldest, at the end
            for (index in 1..100) {
                val long = index <= 20
                dao.insert(
                    createBaseNote(
                        title = "Note $index",
                        body =
                            if (long) (1..8).joinToString("\n") { "Line $it of a long note" }
                            else "",
                        labels = if (long) listOf("Work", "Home", "Ideas", "Later") else listOf(),
                        timestamp = 1_000_000L + index,
                        modifiedTimestamp = 1_000_000L + index,
                    )
                )
            }
        }
        launch { home ->
            val list = home.list
            home.showScrollbar()
            val start = home.shownThumb("top")
            val thumbRange = list.height - (start.last + 1 - start.first)
            val finger = home.fingerOnThumb(start.center().toInt())
            val grabbedAt = finger.y
            finger.move(grabbedAt + thumbRange)
            home.frame()
            home.frame()
            val atEnd = home.shownThumb("at the end").first
            // Held, the thumb is wider: its rounded ends cover a pixel less of the column read
            assertTrue(
                "thumb at $atEnd px, at the end ($thumbRange px)",
                abs(atEnd - thumbRange) <= 2,
            )
            finger.up()
            home.frame()
            val before = home.scrolled
            while (home.step(500)) {}
            assertEquals(
                "the list at its end, not ${home.scrolled - before} px before",
                before,
                home.scrolled,
            )
            home.step(-1)

            val thumb = home.shownThumb("at the end")
            val back = home.fingerOnThumb(thumb.center().toInt())
            back.move(back.y - thumbRange)
            home.frame()
            home.frame()
            val atTop = home.shownThumb("at the top").first
            assertTrue("thumb at $atTop px, at the top", atTop <= 2)
            back.up()
            home.frame()
            assertTrue("the list at its top", !list.canScrollVertically(-1))
        }
    }

    @Test
    fun `list view, the ends of the track are those of the list, through cards never seen`() =
        reachesEndsThroughCardsNeverSeen(NotesView.LIST)

    @Test
    fun `grid view, the ends of the track are those of the list, through cards never seen`() =
        reachesEndsThroughCardsNeverSeen(NotesView.GRID)

    /**
     * A finger dragging the list up along its edge, away from the thumb: the list follows the
     * finger, the scroll bar does not take it to where the finger is on its track.
     */
    @Test
    fun `the list dragged along its edge, away from the thumb, scrolls with the finger`() {
        insertNotes(NotesView.LIST)
        launch { home ->
            val list = home.list
            // A few screens down, the header folded: the finger only scrolls the list
            repeat(10) { home.step(list.height / 3) }
            home.showScrollbar()
            val thumb = home.shownThumb("a few screens down")
            // Far below the thumb, at the edge
            val from = list.height * 7 / 8
            assertTrue(from > thumb.last + list.height / 4)
            val before = home.scrolled
            val finger = home.fingerOnThumb(from)
            repeat(30) { finger.move(finger.y - 10) }
            // Held: no fling at the release
            repeat(15) { finger.move(finger.y) }
            finger.up()
            home.frame()
            val scrolled = home.scrolled - before
            assertTrue(
                "the list scrolled by $scrolled px for the finger moving up by 300 px",
                scrolled in 200..300,
            )
        }
    }
}

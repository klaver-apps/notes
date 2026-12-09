package com.klaver.notes.presentation.activity.main

import android.content.Intent
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import androidx.core.view.children
import androidx.recyclerview.widget.RecyclerView
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.matcher.ViewMatchers.isRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import com.google.android.material.appbar.AppBarLayout
import com.klaver.notes.R
import com.klaver.notes.data.ShadowContextImplMedia
import com.klaver.notes.data.imports.google.GoogleKeepImporterTest.Companion.createBaseNote
import com.klaver.notes.data.model.Type
import com.klaver.notes.presentation.activity.main.MainActivity.Companion.EXTRA_FRAGMENT_TO_OPEN
import com.klaver.notes.presentation.viewmodel.preference.NotesView
import com.klaver.notes.test.FakeAndroidKeyStore
import com.klaver.notes.test.FakeBiometricAuthenticator
import com.klaver.notes.test.context
import com.klaver.notes.test.database
import com.klaver.notes.test.preferences
import com.klaver.notes.utils.HomeScrollLog
import com.klaver.notes.utils.security.AuthenticatorProvider
import com.klaver.notes.utils.security.HiddenNotes
import java.time.Duration
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.SQLiteMode
import org.robolectric.shadows.ShadowChoreographer
import org.robolectric.shadows.ShadowLooper

/**
 * The user: "sur l'écran d'accueil quand je scrolle vers le haut et que le header "Notes" se
 * réaffiche, ça fait sauter l'interface car le header monte puis descend vite ; si au même moment
 * où il descend je relâche le doigt, l'app croit que j'ai mis un grand coup vers le bas et fait
 * scroller tout en bas de l'écran".
 *
 * The finger slowly drags the list down until it reaches its top. The header was unfolded with an
 * animation under the finger still down: the animation moved the list under it, the list read these
 * moves as moves of the finger (its touches are local to it), folded the header again ("monte puis
 * descend") and, at the release, flung itself towards its bottom. Real [MotionEvent]s on the real
 * list of the home screen, for its three segments and for the hidden notes.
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
class HomeHeaderDragTest {

    companion object {
        private const val FOLDER = "HomeHeaderDragTest"

        /** Time between two moves of the finger, as the touches of the Pixel 7 (logs). */
        private const val MOVE_MS = 11L

        /** Moves of the finger once the list is at its top, until the release (logs: 21). */
        private const val MOVES_AFTER_TOP = 20

        @JvmStatic
        @BeforeClass
        fun beforeClass() {
            FakeAndroidKeyStore.setup
        }
    }

    private val logEnabledBefore = HomeScrollLog.enabled
    private val logSinkBefore = HomeScrollLog.sink
    private val logLines = mutableListOf<String>()
    private val choreographerPausedBefore = ShadowChoreographer.isPaused()
    private val frameDelayBefore = ShadowChoreographer.getFrameDelay()

    @After
    fun tearDown() {
        ShadowChoreographer.setPaused(choreographerPausedBefore)
        ShadowChoreographer.setFrameDelay(frameDelayBefore)
        HomeScrollLog.enabled = logEnabledBefore
        HomeScrollLog.sink = logSinkBefore
        runBlocking(Dispatchers.IO) {
            database.clearAllTables()
            preferences.overviewTab.save(Type.NOTE.name)
            preferences.hiddenOverviewTab.save(Type.NOTE.name)
            preferences.notesView.save(NotesView.LIST)
        }
        AuthenticatorProvider.reset()
        HiddenNotes.lock()
    }

    private fun insertNotes(type: Type, hidden: Boolean = false) =
        runBlocking(Dispatchers.IO) {
            val dao = database.getBaseNoteDao()
            for (index in 1..40) {
                dao.insert(
                    createBaseNote(
                            type = type,
                            title = "Note $index",
                            body = "Body of the note $index",
                            timestamp = 1_000_000L + index,
                            modifiedTimestamp = 1_000_000L + index,
                        )
                        .copy(hidden = hidden)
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

    /**
     * Lets [millis] pass frame by frame: with the Choreographer paused, a single long [advance]
     * jumps over the frames, the flings and animations stand still.
     */
    private fun frames(millis: Long) = repeat((millis / MOVE_MS).toInt()) { advance(MOVE_MS) }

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

    /** A finger on the screen: its events go to the window, as the touches of the phone. */
    private inner class Finger(private val root: View, private val x: Float) {
        private val downTime = SystemClock.uptimeMillis()

        fun send(action: Int, y: Float) {
            val event = MotionEvent.obtain(downTime, SystemClock.uptimeMillis(), action, x, y, 0)
            root.dispatchTouchEvent(event)
            event.recycle()
        }

        /** Moves from [from] to [to] by [step] pixels every [MOVE_MS], [onMove] after each. */
        fun drag(from: Float, to: Float, step: Float, onMove: () -> Unit = {}) {
            var y = from
            val sign = if (to > from) 1 else -1
            while ((to - y) * sign > 0) {
                advance(MOVE_MS)
                y = if ((to - y) * sign > step) y + sign * step else to
                send(MotionEvent.ACTION_MOVE, y)
                onMove()
            }
        }

        /** Moves to [y] [MOVE_MS] after the event before. */
        fun move(y: Float) {
            advance(MOVE_MS)
            send(MotionEvent.ACTION_MOVE, y)
        }

        /** Stays still [moves] moves long: no velocity is left for a fling. */
        fun hold(y: Float, moves: Int) =
            repeat(moves) {
                advance(MOVE_MS)
                send(MotionEvent.ACTION_MOVE, y)
            }
    }

    private fun appBarOffset(appBar: AppBarLayout) = appBar.top

    /**
     * The finger drags the list down from below its top until the list is at its top and the header
     * comes back, [movesAfterTop] moves long, and is released while still moving or, if
     * [stopBeforeRelease], once stopped: the header follows the finger down without going up, the
     * list does not fling towards its bottom at the release, and the header ends unfolded.
     */
    private fun dragDownToTheTop(
        scenario: ActivityScenario<MainActivity>,
        image: String? = null,
        movesAfterTop: Int = MOVES_AFTER_TOP,
        stopBeforeRelease: Boolean = false,
    ) {
        HomeScrollLog.enabled = true
        HomeScrollLog.sink = { logLines += it }
        lateinit var activity: MainActivity
        scenario.onActivity { activity = it }
        val appBar = activity.findViewById<AppBarLayout>(R.id.AppBar)
        val list = activity.shownList()
        val root = activity.window.decorView
        val x = root.width / 2f
        val flings = mutableListOf<Int>()
        val previous = list.onFlingListener
        list.onFlingListener =
            object : RecyclerView.OnFlingListener() {
                override fun onFling(velocityX: Int, velocityY: Int): Boolean {
                    flings += velocityY
                    return previous?.onFling(velocityX, velocityY) ?: false
                }
            }
        val offsets = mutableListOf<Int>()
        // Frames come with the time, one per move of the finger as on the phone: left running
        // (the screen is launched so), the Choreographer of Robolectric moves the clock on by
        // itself and plays a whole animation between two moves. Running again before anything of
        // Espresso (the capture), which waits for frames and would wait for ever.
        ShadowChoreographer.setPaused(true)
        ShadowChoreographer.setFrameDelay(Duration.ofMillis(MOVE_MS))
        try {
            // 1. The finger drags the list up slowly: the header folds, the list leaves its top
            val bottom = root.height * 0.8f
            Finger(root, x).apply {
                send(MotionEvent.ACTION_DOWN, bottom)
                drag(bottom, bottom - 650f, step = 20f)
                hold(bottom - 650f, moves = 12)
                send(MotionEvent.ACTION_UP, bottom - 650f)
            }
            frames(1500)
            idle()
            val scrolled = list.computeVerticalScrollOffset()
            assertTrue("the list did not leave its top: $scrolled", scrolled in 1..600)
            assertEquals(
                "the header is not folded",
                -appBar.totalScrollRange,
                appBarOffset(appBar),
            )
            flings.clear()
            logLines.clear()

            // 2. The finger drags it down slowly, 12 pixels every 11 ms (about 1 100 pixels/s,
            // as in the logs of the user) until the list is at its top, and goes on down while
            // the header comes back.
            val offsetListener = AppBarLayout.OnOffsetChangedListener { _, offset ->
                offsets += offset
            }
            var y = root.height * 0.3f
            Finger(root, x).apply {
                send(MotionEvent.ACTION_DOWN, y)
                var moves = 0
                while (list.canScrollVertically(-1)) {
                    assertTrue("the list never reached its top", ++moves < 100)
                    y += 12f
                    move(y)
                }
                appBar.addOnOffsetChangedListener(offsetListener)
                repeat(movesAfterTop) {
                    y += 12f
                    move(y)
                }
                // longer than the 100 ms the velocity is measured on: released without a fling
                if (stopBeforeRelease) hold(y, moves = 15)
                send(MotionEvent.ACTION_UP, y)
            }
            appBar.removeOnOffsetChangedListener(offsetListener)
            frames(1500)
            idle()
        } finally {
            ShadowChoreographer.setPaused(choreographerPausedBefore)
            ShadowChoreographer.setFrameDelay(frameDelayBefore)
        }

        val logs = { logLines.filter { "setExpanded" in it || "FLING" in it }.joinToString("\n") }
        val wrongFlings = flings.filter { it > 0 }
        assertTrue(
            "the list flung towards its bottom (vy=$wrongFlings) while the finger went down\n" +
                logs(),
            wrongFlings.isEmpty(),
        )
        val folds = offsets.zipWithNext().filter { (before, after) -> after < before }
        assertTrue(
            "the header went up while the finger went down: $folds in $offsets\n${logs()}",
            folds.isEmpty(),
        )
        assertEquals(
            "the list left its top\n${logs()}",
            0,
            list.computeVerticalScrollOffset(),
        )
        assertEquals("the header is not unfolded\n${logs()}", 0, appBarOffset(appBar))
        image?.let { onView(isRoot()).captureRoboImage("$FOLDER/$it.png") }
    }

    private fun overviewTab(
        type: Type,
        image: String? = null,
        movesAfterTop: Int = MOVES_AFTER_TOP,
        stopBeforeRelease: Boolean = false,
    ) {
        insertNotes(type)
        runBlocking(Dispatchers.IO) {
            preferences.notesView.save(NotesView.LIST)
            preferences.overviewTab.save(type.name)
        }
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            idle()
            dragDownToTheTop(scenario, image, movesAfterTop, stopBeforeRelease)
        }
    }

    @Test
    fun `the tab Notes dragged down to its top keeps up with the finger`() =
        overviewTab(Type.NOTE, image = "00_notes_back_at_top")

    /**
     * The finger stops just past the top before its release, the header barely shown: it comes back
     * in full once the finger is lifted (it would snap back up), as when the list comes back to its
     * top by a fling.
     */
    @Test
    fun `the header comes back in full when the finger stops just past the top`() =
        overviewTab(Type.NOTE, movesAfterTop = 4, stopBeforeRelease = true)

    @Test
    fun `the tab Lists dragged down to its top keeps up with the finger`() = overviewTab(Type.LIST)

    @Test
    fun `the tab Documents dragged down to its top keeps up with the finger`() =
        overviewTab(Type.DOCUMENT)

    @Test
    fun `the hidden notes dragged down to their top keep up with the finger`() {
        insertNotes(Type.NOTE, hidden = true)
        AuthenticatorProvider.instance = FakeBiometricAuthenticator()
        val intent =
            Intent(context, MainActivity::class.java).apply {
                putExtra(EXTRA_FRAGMENT_TO_OPEN, R.id.Hidden)
            }
        ActivityScenario.launch<MainActivity>(intent).use { scenario ->
            idle()
            dragDownToTheTop(scenario)
        }
    }
}

package com.klaver.notes.desktop.main

import com.klaver.notes.desktop.cancelAndWait
import com.klaver.notes.desktop.data.SampleData
import com.klaver.notes.shared.model.NoteColor
import com.klaver.notes.shared.model.NoteFolder
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Runnable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * The writes of the actions of the main window outlive it (remark 1 of the final review of
 * `archive/document-scanning`, `deleteLabel` and the others): they run among the writes the app
 * waits for before it closes its data ([PendingWrites], `RunningApp.close`), so that a gesture made
 * just before the app is quit is never lost, even when the window goes (the scope of its
 * composition cancelled) before the coroutine of the gesture ran.
 */
class WindowWritesTest {
    private lateinit var data: MainTestData
    private val dispatcher = HeldDispatcher()
    private val window = CoroutineScope(SupervisorJob() + dispatcher)
    private val writes = PendingWrites()
    private lateinit var model: MainModel

    @Before
    fun setUp() {
        data = MainTestData()
        model = MainModel(data.database, window, clock = { data.now }, writes = writes)
    }

    @After
    fun tearDown() {
        dispatcher.release()
        window.cancelAndWait()
        writes.awaitAll(TIMEOUT)
        data.close()
    }

    private fun <T> await(flow: Flow<T>, predicate: (T) -> Boolean): T = runBlocking {
        withTimeout(TIMEOUT) { flow.first(predicate) }
    }

    private val lectures = MainTestData.id("Lectures")
    private val memo = MainTestData.id("Mémo vocal")
    private val dentist = MainTestData.id("Rendez-vous dentiste")

    @Test
    fun theGesturesMadeJustBeforeTheWindowGoesAreWrittenAndAwaited() {
        await(model.notes) { it != null }
        val labels = await(model.labels) { it.isNotEmpty() }.map { it.value }
        // From now on, nothing launched in the scope of the window runs before it goes
        dispatcher.hold()
        model.toggleSelection(lectures)
        model.togglePinned()
        model.toggleSelection(memo)
        model.setColor(NoteColor.CORAL.light)
        model.toggleSelection(dentist)
        model.archive()
        model.deleteLabel(SampleData.LABEL_UNUSED)
        model.reorderLabels((labels - SampleData.LABEL_UNUSED).reversed())
        // The window goes (its composition disposed: its scope cancelled), then the app closes
        window.cancel()
        dispatcher.release()
        assertTrue("writes still running", writes.awaitAll(TIMEOUT))

        runBlocking {
            assertTrue("pinned", data.database.note(lectures)!!.note.pinned)
            assertEquals("color", NoteColor.CORAL.light, data.database.note(memo)!!.note.color)
            assertEquals("archived", NoteFolder.ARCHIVED, data.database.note(dentist)!!.note.folder)
            val stored = data.database.read { labels() }.map { it.value }
            assertFalse("label deleted", SampleData.LABEL_UNUSED in stored)
            assertEquals("labels reordered", (labels - SampleData.LABEL_UNUSED).reversed(), stored)
        }
    }

    /**
     * A write the window waits for (an import, a page worked again: [PendingWrites.await]) goes on
     * when the window goes while it runs, and the app waits for it.
     */
    @Test
    fun aWriteAwaitedByTheWindowGoesOnWhenTheWindowGoes() {
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val done = AtomicBoolean(false)
        window.launch {
            writes.await {
                started.complete(Unit)
                release.await()
                done.set(true)
            }
        }
        runBlocking { withTimeout(TIMEOUT) { started.await() } }
        window.cancel()
        release.complete(Unit)
        assertTrue("writes still running", writes.awaitAll(TIMEOUT))
        assertTrue("the write stopped with the window", done.get())
    }

    /**
     * Runs what is dispatched to it on [Dispatchers.Default], but holds it while [hold] is in
     * force: what the window launched then has not run when the window goes.
     */
    private class HeldDispatcher : CoroutineDispatcher() {
        @Volatile private var held = false
        private val queue = ConcurrentLinkedQueue<Pair<CoroutineContext, Runnable>>()

        fun hold() {
            held = true
        }

        fun release() {
            held = false
            while (true) {
                val (context, block) = queue.poll() ?: break
                Dispatchers.Default.dispatch(context, block)
            }
        }

        override fun dispatch(context: CoroutineContext, block: Runnable) {
            if (held) queue.add(context to block) else Dispatchers.Default.dispatch(context, block)
        }
    }

    private companion object {
        const val TIMEOUT = 10_000L
    }
}

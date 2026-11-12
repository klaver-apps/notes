package com.klaver.notes.desktop.reminders

import com.klaver.notes.desktop.data.StoredNote
import com.klaver.notes.desktop.integration.DesktopNotification
import com.klaver.notes.desktop.integration.DesktopNotifier
import com.klaver.notes.shared.model.Note
import com.klaver.notes.shared.model.NoteFolder
import com.klaver.notes.shared.model.NoteReminder
import com.klaver.notes.shared.model.NoteRepetition
import com.klaver.notes.shared.model.RepetitionUnit
import java.io.File
import java.nio.file.Files
import java.util.TimeZone
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The notifications of the reminders on the PC (sous-étape 17), on a clock of the test: when they
 * are shown, once, late, never twice, taken away; the policy with the phone.
 */
class ReminderAlarmsTest {
    private val zone = TimeZone.getTimeZone("Europe/Paris")
    private val start = 1_800_000_000_000L // 2027-01-15

    /** Notifications of a test: what was shown, replaced, taken away. */
    private class FakeNotifier : DesktopNotifier {
        val shown = mutableListOf<Pair<Int, DesktopNotification>>()
        val replaced = mutableListOf<Int>()
        val closed = mutableListOf<Int>()
        var next = 1
        var available = true
        var failing = emptySet<String>()
        override var onAction: (Int, String) -> Unit = { _, _ -> }
        override var onClosed: (Int) -> Unit = {}

        override fun show(notification: DesktopNotification, replaces: Int): Int? {
            if (!available || notification.title in failing) return null
            if (replaces != 0) replaced += replaces
            val id = next++
            shown += id to notification
            return id
        }

        override fun close(id: Int) {
            closed += id
        }

        override fun close() {}
    }

    private var now = start
    private val notifier = FakeNotifier()
    private val watch = ReminderWatch.inMemory(start)
    private val opened = mutableListOf<String>()
    private val lateOnes = mutableListOf<Boolean>()

    private val alarms =
        ReminderAlarms(
            notifier,
            watch,
            texts = { due, late ->
                lateOnes += late
                DesktopNotification(due.note.title, "", emptyList())
            },
            clock = { now },
            zone = { zone },
            onOpen = { opened += it },
        )

    private fun note(
        id: String,
        vararg reminders: NoteReminder,
        folder: NoteFolder = NoteFolder.NOTES,
        hidden: Boolean = false,
    ) =
        StoredNote(
            id,
            Note(title = id, folder = folder, hidden = hidden, reminders = reminders.toList()),
            1,
            null,
        )

    private fun at(offsetMinutes: Long, repetition: NoteRepetition? = null, id: Long = 0) =
        NoteReminder(id, start + offsetMinutes * MINUTE, repetition)

    private fun check(vararg notes: StoredNote, enabled: Boolean = true) =
        kotlinx.coroutines.runBlocking { alarms.check(notes.toList(), enabled) }

    @Test
    fun aReminderIsNotifiedOnceWhenDue() {
        val note = note("a", at(10))
        assertEquals(start + 10 * MINUTE, check(note))
        assertTrue(notifier.shown.isEmpty())
        now = start + 10 * MINUTE
        assertNull(check(note))
        assertEquals(listOf("a"), notifier.shown.map { it.second.title })
        assertEquals(listOf(false), lateOnes)
        now += MINUTE
        check(note)
        assertEquals("never twice", 1, notifier.shown.size)
        alarms.stop()
        assertEquals(now, watch.watchedUntil)
    }

    @Test
    fun aRepeatedReminderReplacesItsNotification() {
        val note = note("a", at(10, NoteRepetition(1, RepetitionUnit.HOURS)))
        now = start + 10 * MINUTE
        assertEquals(start + 70 * MINUTE, check(note))
        now = start + 70 * MINUTE
        check(note)
        assertEquals(2, notifier.shown.size)
        assertEquals(listOf(1), notifier.replaced)
    }

    @Test
    fun aReminderMissedWhileTheAppWasStoppedIsNotifiedLateOnce() {
        // Every 30 minutes, the app stopped from start to start + 3 h: the last occurrence only
        val note = note("a", at(10, NoteRepetition(30, RepetitionUnit.MINUTES)))
        now = start + 3 * 60 * MINUTE
        check(note)
        assertEquals(1, notifier.shown.size)
        assertEquals(listOf(true), lateOnes)
    }

    @Test
    fun aReminderMissedMoreThanADayAgoIsNotNotified() {
        val note = note("a", at(10))
        now = start + 10 * MINUTE + ReminderAlarms.CATCH_UP_MILLIS + MINUTE
        check(note)
        assertTrue(notifier.shown.isEmpty())
    }

    @Test
    fun theFirstStartNotifiesNothingOfThePast() {
        val first = ReminderWatch.inMemory(null)
        val alarms =
            ReminderAlarms(
                notifier,
                first,
                { due, _ -> DesktopNotification(due.note.title, "") },
                { now },
                { zone },
            )
        now = start + 60 * MINUTE
        kotlinx.coroutines.runBlocking { alarms.check(listOf(note("a", at(10))), true) }
        assertTrue(notifier.shown.isEmpty())
        assertEquals(now, first.watchedUntil)
    }

    @Test
    fun aReminderAlreadyPastWhenItArrivesIsNotNotified() {
        // The phone set it, then the synchronisation brought it: the phone notified it
        now = start + 30 * MINUTE
        check()
        now += MINUTE
        check(note("a", at(20)))
        assertTrue(notifier.shown.isEmpty())
    }

    @Test
    fun turnedOffNothingIsNotifiedNorCaughtUpLater() {
        val note = note("a", at(10))
        now = start + 10 * MINUTE
        check(note, enabled = false)
        now += MINUTE
        check(note, enabled = true)
        assertTrue(notifier.shown.isEmpty())
    }

    @Test
    fun onlyTheNotesOfTheFolderNotesNotify() {
        now = start + 10 * MINUTE
        check(
            note("a", at(10), folder = NoteFolder.ARCHIVED),
            note("b", at(10), folder = NoteFolder.DELETED),
        )
        assertTrue(notifier.shown.isEmpty())
    }

    @Test
    fun theNotificationGoesAwayWithItsReminderOrItsNote() {
        now = start + 10 * MINUTE
        check(note("a", at(10)), note("b", at(10)))
        assertEquals(2, notifier.shown.size)
        // a: its reminder deleted; b: moved to the bin
        check(note("a"), note("b", at(10), folder = NoteFolder.DELETED))
        assertEquals(listOf(1, 2), notifier.closed.sorted())
    }

    @Test
    fun aNewNumberGivenByAMergeChangesNothing() {
        now = start + 10 * MINUTE
        check(note("a", at(10, id = 0)))
        check(note("a", at(10, id = 3)))
        assertEquals(1, notifier.shown.size)
        assertTrue(notifier.closed.isEmpty())
    }

    @Test
    fun aClickOpensTheNote() {
        now = start + 10 * MINUTE
        check(note("a", at(10)))
        notifier.onAction(notifier.shown.single().first, DesktopNotifier.DEFAULT_ACTION)
        notifier.onAction(42, DesktopNotifier.DEFAULT_ACTION)
        assertEquals(listOf("a"), opened)
        // Closed by the user: not taken away again later
        notifier.onClosed(notifier.shown.single().first)
        check(note("a"))
        assertTrue(notifier.closed.isEmpty())
    }

    @Test
    fun aNotificationTheDesktopCouldNotShowIsTriedAgainLate() {
        notifier.available = false
        now = start + 10 * MINUTE
        check(note("a", at(10)), note("b", at(9)))
        assertEquals(0, alarms.shownCount)
        assertEquals(
            "kept before the first one not shown",
            start + 9 * MINUTE - 1,
            watch.watchedUntil,
        )
        // The server answers again two minutes later: both shown, late, once
        notifier.available = true
        now += 2 * MINUTE
        check(note("a", at(10)), note("b", at(9)))
        assertEquals(listOf("b", "a"), notifier.shown.map { it.second.title })
        assertEquals(listOf(true, true), lateOnes.takeLast(2))
        now += MINUTE
        check(note("a", at(10)), note("b", at(9)))
        assertEquals(2, notifier.shown.size)
        alarms.stop()
        assertEquals(now, watch.watchedUntil)
    }

    @Test
    fun oneShownOneNotTheShownOneIsNotShownAgain() {
        now = start + 10 * MINUTE
        notifier.failing = setOf("a")
        check(note("a", at(10)), note("b", at(9)))
        assertEquals(listOf("b"), notifier.shown.map { it.second.title })
        notifier.failing = emptySet()
        now += MINUTE
        check(note("a", at(10)), note("b", at(9)))
        assertEquals(listOf("b", "a"), notifier.shown.map { it.second.title })
    }

    @Test
    fun stoppingKeepsTheLastLook() {
        val file = Files.createTempFile("reminders", ".properties").toFile()
        file.delete()
        try {
            val watch = FileReminderWatch(file)
            assertNull(watch.watchedUntil)
            val alarms =
                ReminderAlarms(
                    notifier,
                    watch,
                    { due, _ -> DesktopNotification(due.note.title, "") },
                    { now },
                    { zone },
                )
            kotlinx.coroutines.runBlocking { alarms.check(emptyList(), true) }
            now += 5 * MINUTE
            kotlinx.coroutines.runBlocking { alarms.check(emptyList(), true) }
            now += 5 * MINUTE
            alarms.stop()
            // Saved at the first look, then every 10 minutes; at the stop, the last look
            assertEquals(start + 5 * MINUTE, FileReminderWatch(file).watchedUntil)
            assertFalse(File(file.parentFile, "${file.name}.tmp").exists())
        } finally {
            file.delete()
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun runningTheAlarmsNotifyAtTheirTimeAndFollowTheChanges() = runTest {
        now = start
        val clockAlarms =
            ReminderAlarms(
                notifier,
                watch,
                { due, _ -> DesktopNotification(due.note.title, "") },
                clock = { start + testScheduler.currentTime },
                zone = { zone },
            )
        val notes = MutableStateFlow(listOf(note("a", at(90))))
        val enabled = MutableStateFlow(true)
        val job = launch { clockAlarms.run(notes, enabled) }
        runCurrent()
        advanceTimeBy(89 * MINUTE)
        runCurrent()
        assertTrue(notifier.shown.isEmpty())
        advanceTimeBy(MINUTE + 1)
        runCurrent()
        assertEquals(listOf("a"), notifier.shown.map { it.second.title })
        // A reminder added later, a few minutes ahead
        notes.value = listOf(note("a", at(90)), note("b", at(96)))
        runCurrent()
        advanceTimeBy(5 * MINUTE)
        runCurrent()
        assertEquals(1, notifier.shown.size)
        advanceTimeBy(MINUTE)
        runCurrent()
        assertEquals(listOf("a", "b"), notifier.shown.map { it.second.title })
        job.cancel()
    }

    private companion object {
        const val MINUTE = 60_000L
    }
}

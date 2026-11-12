package com.klaver.notes.desktop.lock

import java.nio.file.Files
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The locks of the hidden notes and of the app, with a fake password of the session and a clock of
 * the test: what unlocks them, what locks them again and when.
 */
class NotesLockTest {
    private val auth = FakeAuthenticator()
    private var now = 1_000_000L

    private fun lock(settings: LockSettings = LockSettings()) =
        NotesLock(auth, LockSettingsStore.inMemory(settings), clock = { now })

    /** The problem told by [block], `null` if none. */
    private fun NotesLock.problemOf(block: suspend NotesLock.() -> Unit): LockProblem? =
        runBlocking {
            val problem =
                async(Dispatchers.Default, CoroutineStart.UNDISPATCHED) {
                    withTimeout(SHORT) { problems.first() }
                }
            block()
            try {
                problem.await()
            } catch (_: kotlinx.coroutines.TimeoutCancellationException) {
                null
            }
        }

    @Test
    fun theHiddenNotesStartLockedAndOpenWithThePasswordOfTheSession() = runBlocking {
        val lock = lock()
        assertTrue(lock.hiddenNotesLocked.value)
        assertTrue(lock.unlockHiddenNotes())
        assertFalse(lock.hiddenNotesLocked.value)
        assertEquals(listOf(AuthPurpose.HIDDEN_NOTES), auth.asked)
        // Already open: not asked again
        assertTrue(lock.unlockHiddenNotes())
        assertEquals(1, auth.asked.size)
        lock.lockHiddenNotes()
        assertTrue(lock.hiddenNotesLocked.value)
    }

    @Test
    fun aDialogClosedOrAWrongPasswordLeavesThemLockedWithoutAMessage() {
        val lock = lock()
        auth.answer = AuthResult.Cancelled
        assertEquals(null, lock.problemOf { assertFalse(unlockHiddenNotes()) })
        assertTrue(lock.hiddenNotesLocked.value)
    }

    @Test
    fun withoutTheActionOfNotesADialogSaysWhy() {
        val lock = lock()
        auth.answer = AuthResult.Unavailable(AuthAvailability.NOT_INSTALLED)
        assertEquals(LockProblem.NOT_INSTALLED, lock.problemOf { unlockHiddenNotes() })
        auth.answer = AuthResult.NoAgent
        assertEquals(LockProblem.NO_AGENT, lock.problemOf { unlockHiddenNotes() })
        auth.answer = AuthResult.Failed
        assertEquals(LockProblem.FAILED, lock.problemOf { unlockHiddenNotes() })
        assertTrue(lock.hiddenNotesLocked.value)
    }

    @Test
    fun notesAreHiddenOnlyWhereTheirPasswordCanBeAsked() {
        val lock = lock()
        assertEquals(null, lock.problemOf { assertTrue(checkCanHide()) })
        auth.availability = AuthAvailability.NOT_INSTALLED
        assertEquals(LockProblem.NOT_INSTALLED, lock.problemOf { assertFalse(checkCanHide()) })
        auth.availability = AuthAvailability.NO_POLKIT
        assertEquals(LockProblem.NO_POLKIT, lock.problemOf { checkCanHide() })
        // Nothing was asked
        assertTrue(auth.asked.isEmpty())
    }

    @Test
    fun oneQuestionAtATime() = runBlocking {
        val lock = lock()
        val gate = CompletableDeferred<Unit>()
        auth.gate = gate
        val first = async(Dispatchers.Default) { lock.unlockHiddenNotes() }
        withTimeout(SHORT) { lock.authenticating.first { it == AuthPurpose.HIDDEN_NOTES } }
        // A second click while the dialog is shown asks nothing more
        assertFalse(lock.unlockHiddenNotes())
        assertEquals(1, auth.asked.size)
        gate.complete(Unit)
        assertTrue(first.await())
        assertEquals(null, lock.authenticating.value)
    }

    @Test
    fun theAppIsNotLockedByDefault() {
        val lock = lock()
        assertFalse(lock.appLocked.value)
        lock.lockApp()
        assertFalse(lock.appLocked.value)
        now += LockDelay.HOUR_1.millis * 2
        lock.check()
        assertFalse(lock.appLocked.value)
    }

    @Test
    fun theAppLockedStartsLockedAndHidesTheHiddenNotesUntilUnlocked() = runBlocking {
        val lock = lock(LockSettings(appLock = true))
        assertTrue(lock.appLocked.value)
        // The hidden notes can't be asked for while the app is locked
        assertFalse(lock.unlockHiddenNotes())
        assertTrue(auth.asked.isEmpty())
        auth.answer = AuthResult.Cancelled
        assertFalse(lock.unlockApp())
        assertTrue(lock.appLocked.value)
        auth.answer = AuthResult.Success
        assertTrue(lock.unlockApp())
        assertFalse(lock.appLocked.value)
        assertEquals(listOf(AuthPurpose.APP, AuthPurpose.APP), auth.asked)
    }

    @Test
    fun theAppLocksAfterItsDelayWithoutUseAndTheHiddenNotesWithIt() = runBlocking {
        val lock = lock(LockSettings(appLock = true, delay = LockDelay.MINUTES_5))
        lock.unlockApp()
        lock.unlockHiddenNotes()
        now += LockDelay.MINUTES_5.millis - 1
        lock.onActivity()
        now += LockDelay.MINUTES_5.millis - 1
        lock.check()
        // Used a moment ago: still open; the hidden notes have their own, shorter delay
        assertFalse(lock.appLocked.value)
        assertTrue(lock.hiddenNotesLocked.value)
        now += 1
        lock.check()
        assertTrue(lock.appLocked.value)

        // Locking the app locks the hidden notes
        lock.unlockApp()
        lock.unlockHiddenNotes()
        lock.lockApp()
        assertTrue(lock.appLocked.value)
        assertTrue(lock.hiddenNotesLocked.value)
    }

    @Test
    fun theHiddenNotesLockAfterTwoMinutesWithoutUseOrWhenTheWindowIsMinimised() = runBlocking {
        val lock = lock()
        lock.unlockHiddenNotes()
        now += NotesLock.HIDDEN_NOTES_IDLE_MILLIS - 1
        lock.check()
        assertFalse(lock.hiddenNotesLocked.value)
        lock.onActivity()
        now += NotesLock.HIDDEN_NOTES_IDLE_MILLIS - 1
        lock.check()
        assertFalse(lock.hiddenNotesLocked.value)
        now += 1
        lock.check()
        assertTrue(lock.hiddenNotesLocked.value)

        lock.unlockHiddenNotes()
        // Another window: they stay open for a moment
        lock.onWindowFocus(false)
        assertFalse(lock.hiddenNotesLocked.value)
        lock.onWindowMinimized(true)
        assertTrue(lock.hiddenNotesLocked.value)
    }

    @Test
    fun immediatelyLocksTheAppWhenTheWindowIsLeftButNotForTheDialogOfThePassword() = runBlocking {
        val lock = lock(LockSettings(appLock = true, delay = LockDelay.IMMEDIATELY))
        val gate = CompletableDeferred<Unit>()
        auth.gate = gate
        val unlocking = async(Dispatchers.Default) { lock.unlockApp() }
        withTimeout(SHORT) { lock.authenticating.first { it != null } }
        // The dialog of the system takes the focus
        lock.onWindowFocus(false)
        gate.complete(Unit)
        assertTrue(unlocking.await())
        lock.onWindowFocus(true)
        lock.check()
        assertFalse(lock.appLocked.value)
        // Never by the time alone
        now += LockDelay.HOUR_1.millis
        lock.check()
        assertFalse(lock.appLocked.value)
        lock.onWindowFocus(false)
        assertTrue(lock.appLocked.value)
        yield()
    }

    @Test
    fun turningTheLockOnAsksThePasswordFirstAndKeepsTheChoice() = runBlocking {
        val store = LockSettingsStore.inMemory()
        val lock = NotesLock(auth, store, clock = { now })
        auth.answer = AuthResult.Cancelled
        assertFalse(lock.setAppLock(true))
        assertFalse(store.settings.value.appLock)
        auth.answer = AuthResult.Success
        assertTrue(lock.setAppLock(true))
        assertTrue(store.settings.value.appLock)
        // Turned on while used: not locked at once
        assertFalse(lock.appLocked.value)
        lock.setDelay(LockDelay.MINUTE_1)
        assertEquals(LockDelay.MINUTE_1, store.settings.value.delay)
        // Off: no question
        assertTrue(lock.setAppLock(false))
        assertFalse(store.settings.value.appLock)
        assertEquals(listOf(AuthPurpose.APP, AuthPurpose.APP), auth.asked)
    }

    @Test
    fun theOptionsAreKeptInTheDataFolder() = runBlocking {
        val dir = Files.createTempDirectory("notes-lock-test").toFile()
        try {
            val store = FileLockSettingsStore.inDataDir(dir)
            assertEquals(LockSettings(), store.settings.value)
            store.update { LockSettings(appLock = true, delay = LockDelay.MINUTES_15) }
            assertEquals(
                LockSettings(appLock = true, delay = LockDelay.MINUTES_15),
                FileLockSettingsStore.inDataDir(dir).settings.value,
            )
            // A file that can't be understood: the defaults, nothing locked for ever
            dir.resolve(FileLockSettingsStore.FILE_NAME).writeText("appLock=peut-être\ndelay=?")
            assertEquals(LockSettings(), FileLockSettingsStore.inDataDir(dir).settings.value)
        } finally {
            dir.deleteRecursively()
        }
    }

    private companion object {
        const val SHORT = 2_000L
    }
}

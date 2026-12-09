package com.klaver.notes.desktop.main

import com.klaver.notes.desktop.cancelAndWait
import com.klaver.notes.desktop.data.NoteQuery
import com.klaver.notes.desktop.data.SampleData
import com.klaver.notes.desktop.data.StoredNote
import com.klaver.notes.desktop.lock.AuthAvailability
import com.klaver.notes.desktop.lock.AuthResult
import com.klaver.notes.desktop.lock.FakeAuthenticator
import com.klaver.notes.desktop.lock.LockProblem
import com.klaver.notes.desktop.lock.LockSettings
import com.klaver.notes.desktop.lock.LockSettingsStore
import com.klaver.notes.desktop.lock.NotesLock
import com.klaver.notes.shared.model.NoteFolder
import com.klaver.notes.shared.model.NoteType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * The hidden notes in the main window (sous-étape 13), on the sample notes with a fake password of
 * the session: never listed, searched or counted while locked; their own screens once unlocked
 * (tabs, archived notes, bin, search); locked again when left; hide and show again with "Undo".
 */
class HiddenNotesModelTest {
    private lateinit var data: MainTestData
    private lateinit var scope: CoroutineScope
    private lateinit var auth: FakeAuthenticator
    private lateinit var lock: NotesLock
    private lateinit var model: MainModel

    private val hiddenIds by lazy {
        runBlocking { data.database.read { allNotes() } }
            .filter { it.note.hidden }
            .map { it.id }
            .toSet()
    }

    @Before
    fun setUp() {
        data = MainTestData()
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        auth = FakeAuthenticator()
        lock = NotesLock(auth, LockSettingsStore.inMemory())
        model = MainModel(data.database, scope, clock = { data.now }, lock = lock)
    }

    @After
    fun tearDown() {
        scope.cancelAndWait()
        data.close()
    }

    private fun <T> await(flow: Flow<T>, predicate: (T) -> Boolean): T = runBlocking {
        withTimeout(TIMEOUT) { flow.first(predicate) }
    }

    private fun titlesOf(predicate: (List<StoredNote>) -> Boolean): List<String> =
        await(model.notes) { it != null && predicate(it) }!!.map { it.note.title }

    private fun awaitTitles(expected: List<String>) {
        await(model.notes) { notes -> notes?.map { it.note.title } == expected }
    }

    private fun unlockAndOpen() {
        model.openHiddenNotes()
        await(model.screen) { it == Screen.HiddenNotes() }
    }

    private fun shown(): List<StoredNote> = await(model.notes) { it != null }!!

    @Test
    fun lockedNoListSearchOrLabelShowsAHiddenNote() {
        assertEquals(5, hiddenIds.size)
        fun check() = assertTrue(shown().none { it.id in hiddenIds })
        check()
        model.selectType(NoteType.LIST)
        check()
        // The label of a hidden note shows its other notes only
        model.navigate(Screen.LabelNotes(SampleData.LABEL_HOME))
        await(model.notes) { notes ->
            notes != null && notes.all { SampleData.LABEL_HOME in it.note.labels }
        }
        check()
        model.navigate(Screen.Overview)
        // The words of every hidden note, in every folder
        listOf("Codes", "cadeaux", "Journal de mai", "Ancien mot de passe", "masquée").forEach {
            model.setKeyword(it)
            NoteFolder.entries.forEach { folder ->
                model.setSearchFolder(folder)
                await(model.notes) { notes -> notes != null && notes.isEmpty() }
            }
        }
        model.setKeyword("")
        // Their screen opened without the password (never by the interface): empty
        model.open(Screen.HiddenNotes())
        await(model.notes) { it != null && it.isEmpty() }
        assertEquals(HiddenSummary(), model.hiddenSummary.value)
        // Nor by a link or at start (--open-note)
        assertFalse(runBlocking { model.openNote(MainTestData.id("Codes de la maison")) })
        // Nor counted in the tabs or the labels
        val summary = await(model.overview) { it.counts.isNotEmpty() }
        assertEquals(14, summary.counts.values.sum())
        assertEquals(2, summary.labelCounts[SampleData.LABEL_HOME])
    }

    @Test
    fun theyOpenWithThePasswordAndHaveTheirOwnTabsAndChips() {
        unlockAndOpen()
        awaitTitles(listOf("Codes de la maison"))
        val summary = await(model.hiddenSummary) { it.counts.isNotEmpty() }
        assertEquals(
            mapOf(NoteType.NOTE to 1, NoteType.LIST to 1, NoteType.DOCUMENT to 1),
            summary.counts,
        )
        assertEquals(
            setOf(NoteFolder.NOTES, NoteFolder.ARCHIVED, NoteFolder.DELETED),
            summary.folders,
        )
        model.selectType(NoteType.LIST)
        awaitTitles(listOf("Idées de cadeaux"))
        // The overview keeps its own tab
        assertEquals(NoteType.NOTE, model.overviewType.value)
        assertEquals(NoteType.LIST, model.fabType())

        model.showHiddenFolder(NoteFolder.ARCHIVED)
        awaitTitles(listOf("Journal de mai"))
        model.showHiddenFolder(NoteFolder.DELETED)
        awaitTitles(listOf("Ancien mot de passe"))
        // Back from their bin: their notes
        model.back()
        assertEquals(Screen.HiddenNotes(), model.screen.value)
        model.showHiddenFolder(NoteFolder.ARCHIVED)
        // The chip touched again: their notes
        model.showHiddenFolder(NoteFolder.ARCHIVED)
        assertEquals(Screen.HiddenNotes(), model.screen.value)
    }

    @Test
    fun theirSearchFindsOnlyThem() {
        unlockAndOpen()
        model.setKeyword("masquée")
        await(model.searching) { it }
        model.setSearchFolder(NoteFolder.ARCHIVED)
        awaitTitles(listOf("Journal de mai"))
        model.setSearchFolder(NoteFolder.NOTES)
        // A word of the notes that are not hidden
        model.setKeyword("Réunion")
        await(model.notes) { it != null && it.isEmpty() }
        // Their labels are searched too, as on Android
        model.setKeyword("jardin")
        awaitTitles(listOf("Codes de la maison"))
    }

    @Test
    fun aClosedDialogOpensNothingAndLeavingThemLocksThemAgain() {
        auth.answer = AuthResult.Cancelled
        model.openHiddenNotes()
        waitFor { auth.asked.size == 1 && lock.authenticating.value == null }
        runBlocking { delay(100) }
        assertEquals(Screen.Overview, model.screen.value)

        auth.answer = AuthResult.Success
        unlockAndOpen()
        model.setKeyword("Codes")
        assertFalse(lock.hiddenNotesLocked.value)
        model.back()
        assertTrue(lock.hiddenNotesLocked.value)
        // Their search was their own
        assertEquals("", model.keyword.value)
        // Asked again
        unlockAndOpen()
        assertEquals(3, auth.asked.size)
    }

    @Test
    fun lockedWhileShownTheirScreensAndTheirNotesAreLeft() {
        model.open(Screen.Archived)
        unlockAndOpen()
        // Their notes, not those of the archived notes still listed a moment
        val codes =
            await(model.notes) { !it.isNullOrEmpty() && it.all { n -> n.note.hidden } }!!.first()
        model.openNote(codes)
        assertEquals(codes.id, model.editors.active.value?.noteId)
        // Two minutes without use, or the app locked: the overview (opened from the menu, they
        // took the place of the screen shown before)
        lock.lockHiddenNotes()
        await(model.screen) { it == Screen.Overview }
        assertEquals(listOf<Screen>(Screen.Overview), model.backStack.value)
        // The tab of the hidden note closed with their screens
        await(model.editors.tabs) { it.isEmpty() }
    }

    @Test
    fun theAppLockedLocksThemToo() {
        lock = NotesLock(auth, LockSettingsStore.inMemory(LockSettings(appLock = true)))
        model = MainModel(data.database, scope, clock = { data.now }, lock = lock)
        // Locked app: the hidden notes are not even asked for (waited to its end: unlocked just
        // after, a late answer would open them over the screen)
        runBlocking { model.openHiddenNotes().join() }
        assertTrue(auth.asked.isEmpty())
        assertEquals(Screen.Overview, model.screen.value)
        runBlocking { lock.unlockApp() }
        unlockAndOpen()
        lock.lockApp()
        await(model.screen) { it == Screen.Overview }
    }

    @Test
    fun hiddenNotesLeaveTheListWithUndoAndKeepTheirDate() {
        val meeting = MainTestData.id("Réunion d'équipe")
        val before = runBlocking { data.database.note(meeting)!!.note }
        await(model.notes) { notes -> notes?.any { it.id == meeting } == true }
        val feedback = runBlocking {
            val next =
                async(Dispatchers.Default, CoroutineStart.UNDISPATCHED) {
                    withTimeout(TIMEOUT) { model.feedback.first() }
                }
            model.toggleSelection(meeting)
            model.hide(true)
            next.await()
        }
        await(model.notes) { notes -> notes != null && notes.none { it.id == meeting } }
        val hidden = runBlocking { data.database.note(meeting)!!.note }
        assertTrue(hidden.hidden)
        assertEquals(before.modifiedTimestamp, hidden.modifiedTimestamp)
        assertEquals(FeedbackKind.HIDDEN to 1, feedback.kind to feedback.count)
        runBlocking { feedback.undo!!() }
        await(model.notes) { notes -> notes?.any { it.id == meeting } == true }
        assertEquals(before, runBlocking { data.database.note(meeting)!!.note })
    }

    @Test
    fun shownAgainFromTheHiddenNotes() {
        unlockAndOpen()
        val codes = MainTestData.id("Codes de la maison")
        awaitTitles(listOf("Codes de la maison"))
        model.toggleSelection(codes)
        model.hide(false)
        await(model.notes) { it != null && it.isEmpty() }
        assertFalse(runBlocking { data.database.note(codes)!!.note.hidden })
    }

    @Test
    fun withoutThePasswordOfTheSessionNothingIsHidden() {
        auth.availability = AuthAvailability.NOT_INSTALLED
        val meeting = MainTestData.id("Réunion d'équipe")
        await(model.notes) { notes -> notes?.any { it.id == meeting } == true }
        val problem = runBlocking {
            val next =
                async(Dispatchers.Default, CoroutineStart.UNDISPATCHED) {
                    withTimeout(TIMEOUT) { lock.problems.first() }
                }
            model.toggleSelection(meeting)
            model.hide(true)
            next.await()
        }
        assertEquals(LockProblem.NOT_INSTALLED, problem)
        assertFalse(runBlocking { data.database.note(meeting)!!.note.hidden })
        // The selection stays: nothing was done
        assertEquals(setOf(meeting), model.selection.value)
    }

    @Test
    fun aNoteCreatedAmongTheHiddenNotesIsHidden() {
        unlockAndOpen()
        model.selectType(NoteType.LIST)
        model.newNote(model.fabType())
        val draft = model.editors.active.value!!.note
        assertTrue(draft.hidden)
        assertEquals(NoteType.LIST, draft.type)
        // Its tab closed, then the hidden notes left
        model.back()
        model.back()
        model.newNote(NoteType.NOTE)
        assertFalse(model.editors.active.value!!.note.hidden)
    }

    @Test
    fun theirBinIsEmptiedAloneAndTheOtherBinKeepsThem() {
        unlockAndOpen()
        model.showHiddenFolder(NoteFolder.DELETED)
        awaitTitles(listOf("Ancien mot de passe"))
        assertEquals(1, model.binCount())
        model.emptyBin()
        await(model.notes) { it != null && it.isEmpty() }
        val bin = runBlocking {
            data.database.read { notes(NoteQuery(folders = setOf(NoteFolder.DELETED))) }
        }
        assertEquals(2, bin.size)
        assertTrue(
            runBlocking {
                data.database.read {
                    notes(NoteQuery(folders = setOf(NoteFolder.DELETED), hidden = true))
                }
            }
                .isEmpty()
        )
    }

    private fun waitFor(condition: () -> Boolean) = runBlocking {
        withTimeout(TIMEOUT) { while (!condition()) delay(10) }
    }
}

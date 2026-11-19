package com.klaver.notes.desktop.editor

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.klaver.notes.desktop.data.SampleData
import com.klaver.notes.desktop.data.StoredNote
import com.klaver.notes.desktop.lock.FakeAuthenticator
import com.klaver.notes.desktop.lock.LockSettings
import com.klaver.notes.desktop.lock.LockSettingsStore
import com.klaver.notes.desktop.lock.NotesLock
import com.klaver.notes.desktop.main.Feedback
import com.klaver.notes.desktop.main.FeedbackKind
import com.klaver.notes.desktop.main.MainModel
import com.klaver.notes.desktop.main.MainTestData
import com.klaver.notes.desktop.main.PendingWrites
import com.klaver.notes.desktop.main.Screen
import com.klaver.notes.desktop.settings.AppSettings
import com.klaver.notes.desktop.settings.SettingsStore
import com.klaver.notes.shared.model.NoteFolder
import com.klaver.notes.shared.model.NoteType
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Several notes open at once, one a tab ([EditorTabs] in [MainModel.editors], nouveau design,
 * sous-étape 03), without the interface, on a real database filled with the sample notes: nothing
 * typed is ever lost, whatever the tab shown.
 *
 * The scope of the window runs on the thread of the test and its time stands still: the save "a
 * moment after the last change" only runs when a test moves the time ([laterSaves]). What is
 * written without it was written by the rule under test (a tab left, closed, the app locked).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class EditorTabsTest {
    private lateinit var data: MainTestData
    private val scheduler = TestCoroutineScheduler()
    private val scope = CoroutineScope(SupervisorJob() + StandardTestDispatcher(scheduler))
    private val writes = PendingWrites()
    private val auth = FakeAuthenticator()
    private lateinit var lock: NotesLock
    private lateinit var model: MainModel
    private val appSettings = SettingsStore.inMemory()

    private val tabs
        get() = model.editors

    private val meeting = MainTestData.id("Réunion d'équipe")
    private val readings = MainTestData.id("Lectures")
    private val garden = MainTestData.id("Travaux du jardin")
    private val weekend = MainTestData.id("Week-end à la mer")
    private val codes = MainTestData.id("Codes de la maison")

    @Before
    fun setUp() {
        data = MainTestData()
        model(LockSettings())
    }

    private fun model(settings: LockSettings) {
        lock = NotesLock(auth, LockSettingsStore.inMemory(settings))
        model =
            MainModel(
                data.database,
                scope,
                clock = { data.now },
                writes = writes,
                lock = lock,
                settings = appSettings,
            )
    }

    @After
    fun tearDown() {
        // What a test that failed left open
        model.closeEditors()
        val end = System.nanoTime() + TEAR_DOWN_MILLIS * 1_000_000
        while (!writes.awaitAll(PAUSE) && System.nanoTime() < end) scheduler.runCurrent()
        scope.cancel()
        data.close()
    }

    /** Runs what the window has to run now (never what waits for a later time) until [done]. */
    private fun await(done: () -> Boolean) {
        val end = System.nanoTime() + TIMEOUT * 1_000_000
        while (true) {
            scheduler.runCurrent()
            if (done()) return
            check(System.nanoTime() < end) { "Never happened" }
            Thread.sleep(PAUSE)
        }
    }

    /** Waits for the last saves of the tabs closed, as `Main.kt` does before it closes the data. */
    private fun awaitWrites() = await { writes.awaitAll(PAUSE) }

    /** The saves "a moment after the last change" run. */
    private fun laterSaves() {
        scheduler.advanceTimeBy(NoteEditorState.SAVE_DELAY_MILLIS + 1)
        scheduler.runCurrent()
    }

    private fun stored(id: String): StoredNote? = runBlocking { data.database.note(id) }

    private fun open(id: String): EditorTab {
        model.openNote(stored(id)!!)
        return tabs.tabOf(id)!!
    }

    /** Types [text] at the cursor of the text of the tab. */
    private fun EditorTab.type(text: String) {
        val body = state.body
        state.onBodyChange(
            TextFieldValue(
                body.text.substring(0, body.selection.min) +
                    text +
                    body.text.substring(body.selection.max),
                TextRange(body.selection.min + text.length),
            )
        )
    }

    private fun ids() = tabs.tabs.value.map { it.noteId }

    /**
     * The window closes (its tabs with it, their last saves waited for, as `Main.kt` does) and
     * opens again, on the same database and settings (the app stays, or is launched again).
     */
    private fun reopenWindow() {
        model.closeEditors()
        awaitWrites()
        model(LockSettings())
    }

    private fun unlockHiddenNotes() {
        model.openHiddenNotes()
        await { model.screen.value == Screen.HiddenNotes() }
    }

    @Test
    fun threeTabsChangedThenTheAppIsQuitEverythingIsWritten() {
        val opened = listOf(meeting, readings, garden).map(::open)
        opened[0].type("Onglet 0. ")
        opened[1].type("Onglet 1. ")
        // (a list: its title)
        opened[2].state.onTitleChange(TextFieldValue("Jardin", TextRange(6)))
        assertEquals(listOf(meeting, readings, garden), ids())
        opened.forEach { assertTrue(it.noteId!! in data.database.editing) }
        // The window goes away: Ctrl+Q, the window closed, "Quit" of the system tray
        model.closeEditors()
        assertTrue(tabs.tabs.value.isEmpty())
        assertNull(tabs.active.value)
        awaitWrites()
        opened.forEach { tab ->
            assertTrue(tab.state.isClosed)
            assertFalse(tab.noteId!! in data.database.editing)
        }
        assertTrue(stored(meeting)!!.note.body.startsWith("Onglet 0. "))
        assertTrue(stored(readings)!!.note.body.startsWith("Onglet 1. "))
        assertEquals("Jardin", stored(garden)!!.note.title)
        // Only the last saves wrote them: no time went by
        assertEquals(0, scheduler.currentTime)
    }

    @Test
    fun leavingATabSavesItAtOnce() {
        val first = open(meeting)
        first.type("Avant de partir. ")
        assertSame(first, tabs.active.value)
        // Another note opened: its tab is shown, the one left is saved without waiting
        val second = open(readings)
        assertSame(second, tabs.active.value)
        await { stored(meeting)!!.note.body.startsWith("Avant de partir. ") }
        await { meeting !in data.database.editing }
        assertEquals(0, scheduler.currentTime)
        // Its tab stays open, with its editor
        assertFalse(first.state.isClosed)
        assertEquals(listOf(meeting, readings), ids())
        // The same back to the first tab
        second.type("Lu. ")
        tabs.activate(first)
        assertEquals(meeting, tabs.activeNoteId.value)
        await { stored(readings)!!.note.body.startsWith("Lu. ") }
        assertEquals(0, scheduler.currentTime)
    }

    /**
     * Nouveau design, sous-étape 04: the settings, the devices and the labels take the place of the
     * list and of the editor; the tab shown is left then, saved at once, and stays open.
     */
    @Test
    fun aScreenInPlaceOfTheEditorSavesTheTabAtOnceAndKeepsIt() {
        val tab = open(meeting)
        tab.type("Avant les réglages. ")
        model.navigate(Screen.Settings)
        await { stored(meeting)!!.note.body.startsWith("Avant les réglages. ") }
        await { meeting !in data.database.editing }
        assertEquals(0, scheduler.currentTime)
        assertSame(tab, tabs.active.value)
        assertFalse(tab.state.isClosed)
        // Back to the notes: the same tab, beside the list
        model.showType(NoteType.NOTE)
        assertSame(tab, tabs.active.value)
        tab.type("Retour. ")
        // Another list of notes (the editor stays beside it): nothing to save at once
        model.navigate(Screen.Archived)
        scheduler.runCurrent()
        assertTrue(meeting in data.database.editing)
        laterSaves()
        await { stored(meeting)!!.note.body.startsWith("Avant les réglages. Retour. ") }
    }

    /**
     * The menu and "Back" (Alt+←) change the screen, never the tabs: the editor has its own panel
     * beside the list (nouveau design, sous-étape 04).
     */
    @Test
    fun theMenuAndBackLeaveTheTabsOpen() {
        val first = open(meeting)
        val second = open(readings)
        model.navigate(Screen.Deleted)
        assertSame(second, tabs.active.value)
        assertTrue(model.back())
        assertEquals(Screen.Overview, model.screen.value)
        assertFalse(model.back())
        assertEquals(listOf(first, second), tabs.tabs.value)
        assertSame(second, tabs.active.value)
    }

    /**
     * In a window too narrow for both, the editor takes the place of the list: a choice of the menu
     * (or "Back", a search) puts the list in front, a note opened puts its editor back.
     */
    @Test
    fun theListComesInFrontOfTheEditorByTheMenuAndANoteOpenedPutsItBack() {
        assertFalse(model.listInFront.value)
        open(meeting)
        assertFalse(model.listInFront.value)
        model.navigate(Screen.Archived)
        assertTrue(model.listInFront.value)
        open(meeting)
        assertFalse(model.listInFront.value)
        model.startSearch()
        assertTrue(model.listInFront.value)
        model.newNote(NoteType.NOTE)
        assertFalse(model.listInFront.value)
        model.open(Screen.Labels)
        assertTrue(model.listInFront.value)
        // The tabs stayed open all along
        assertEquals(2, tabs.tabs.value.size)
    }

    @Test
    fun aTabNotShownSavesAMomentAfterItsChangeToo() {
        val first = open(meeting)
        open(readings)
        // (typed just as its tab was left: it is not shown any more)
        first.type("Dernier mot. ")
        scheduler.runCurrent()
        assertFalse(stored(meeting)!!.note.body.startsWith("Dernier mot. "))
        laterSaves()
        await { stored(meeting)!!.note.body.startsWith("Dernier mot. ") }
        await { meeting !in data.database.editing }
    }

    @Test
    fun aNoteOpenedTwiceHasOneTab() {
        val first = open(meeting)
        open(readings)
        assertSame(first, open(meeting))
        assertEquals(listOf(meeting, readings), ids())
        assertSame(first, tabs.active.value)
        // By a link to it too
        tabs.activate(tabs.tabOf(readings)!!)
        assertTrue(runBlocking { model.openNote(meeting) })
        assertEquals(listOf(meeting, readings), ids())
        assertSame(first, tabs.active.value)
    }

    @Test
    fun aNewNoteClosedEmptyCreatesNothingAndNewNotesInARowDoNotPileUp() {
        val count = runBlocking { data.database.read { noteCount() } }
        model.newNote(NoteType.NOTE)
        val empty = tabs.active.value!!
        assertNull(empty.noteId)
        assertNull(tabs.activeNoteId.value)
        // Asked again, the other type: it takes the place of the empty one
        model.newNote(NoteType.LIST)
        assertEquals(1, tabs.tabs.value.size)
        assertEquals(NoteType.LIST, tabs.active.value!!.note.type)
        assertTrue(empty.state.isClosed)
        assertTrue(tabs.closeActive())
        assertTrue(tabs.tabs.value.isEmpty())
        awaitWrites()
        laterSaves()
        assertEquals(count, runBlocking { data.database.read { noteCount() } })
    }

    @Test
    fun aNewNoteIsCreatedOnceItHasContentThenFollowedAsTheOthers() {
        model.newNote(NoteType.NOTE)
        val tab = tabs.active.value!!
        tab.type("Idée")
        // Another new note: this one is not empty, it keeps its tab
        model.newNote(NoteType.NOTE)
        assertEquals(2, tabs.tabs.value.size)
        // Left: created at once
        await { tab.noteId != null }
        val id = tab.noteId!!
        assertEquals("Idée", stored(id)!!.note.body)
        assertSame(tab, tabs.tabOf(id))
        // Its tab follows it in the database from then on
        runBlocking { data.database.updateNotes(listOf(id)) { it.copy(pinned = true) } }
        await { tab.note.pinned }
        // Shown again: its card is the open one
        tabs.activate(tab)
        assertEquals(id, tabs.activeNoteId.value)
    }

    @Test
    fun aChangeOfTheDatabaseIsMergedIntoATabNotShownAndNothingTypedIsLost() {
        val first = open(meeting)
        open(readings)
        // Nothing unsaved in the tab not shown: it shows the change
        runBlocking { data.database.renameLabel("Travail", "Bureau") }
        await { first.note.labels == listOf("Bureau") }
        // Something unsaved in it: both are kept, in the tab and in the database
        first.type("Tapé hors écran. ")
        runBlocking { data.database.updateNotes(listOf(meeting)) { it.copy(pinned = false) } }
        await { !first.note.pinned }
        assertTrue(first.state.body.text.startsWith("Tapé hors écran. "))
        laterSaves()
        await { stored(meeting)!!.note.body.startsWith("Tapé hors écran. ") }
        val saved = stored(meeting)!!.note
        assertFalse(saved.pinned)
        assertEquals(listOf("Bureau"), saved.labels)
        await { meeting !in data.database.editing }
    }

    @Test
    fun aNoteDeletedForGoodElsewhereClosesItsTabAndANoteMovedKeepsIt() {
        val first = open(meeting)
        val second = open(readings)
        // Moved to the bin by the list (or the other device): the tab follows its note
        runBlocking {
            data.database.updateNotes(listOf(meeting)) { it.copy(folder = NoteFolder.DELETED) }
        }
        await { first.note.folder == NoteFolder.DELETED }
        assertEquals(listOf(meeting, readings), ids())
        // Deleted for good: its tab closes, shown or not, and it is never written again
        first.type("Trop tard. ")
        runBlocking { data.database.deleteNotes(listOf(meeting)) }
        await { ids() == listOf(readings) }
        assertSame(second, tabs.active.value)
        runBlocking { data.database.deleteNotes(listOf(readings)) }
        await { tabs.tabs.value.isEmpty() }
        assertNull(tabs.active.value)
        assertNull(tabs.activeNoteId.value)
        awaitWrites()
        laterSaves()
        assertNull(stored(meeting))
        assertNull(stored(readings))
        assertFalse(meeting in data.database.editing)
    }

    /** Waits until the list of the window has the notes [ids] (so that they can be selected). */
    private fun awaitListed(vararg ids: String) = await {
        model.notes.value.orEmpty().map { it.id }.containsAll(ids.toList())
    }

    /**
     * A note put in the bin by the user from the selection of the column closes its tab, after what
     * is typed in it is saved (11, décision de l'utilisateur, changement du choix 7 de 03); the
     * other tabs stay.
     */
    @Test
    fun aNoteMovedToTheBinByTheUserClosesItsTabSaved() {
        val first = open(meeting)
        val second = open(readings)
        first.type("Avant la corbeille. ")
        awaitListed(meeting, readings)
        model.toggleSelection(meeting)
        model.askDelete()
        model.confirm()
        await { ids() == listOf(readings) }
        assertSame(second, tabs.active.value)
        awaitWrites()
        val inBin = stored(meeting)!!.note
        assertEquals(NoteFolder.DELETED, inBin.folder)
        assertTrue(inBin.body.startsWith("Avant la corbeille. "))
        assertFalse(meeting in data.database.editing)
    }

    /**
     * A note put in the bin by the synchronisation (the phone) keeps its tab, read only; so does an
     * archive made from the selection (unchanged by 11).
     */
    @Test
    fun aNoteMovedToTheBinByTheSynchronisationKeepsItsTabAndAnArchiveToo() {
        val first = open(meeting)
        val second = open(readings)
        runBlocking {
            data.database.updateNotes(listOf(meeting)) { it.copy(folder = NoteFolder.DELETED) }
        }
        await { first.note.folder == NoteFolder.DELETED }
        assertEquals(listOf(meeting, readings), ids())
        awaitListed(readings)
        model.toggleSelection(readings)
        model.archive()
        await { second.note.folder == NoteFolder.ARCHIVED }
        assertEquals(listOf(meeting, readings), ids())
    }

    @Test
    fun theTabClosedGivesBackTheOneShownBeforeIt() {
        val first = open(meeting)
        val second = open(readings)
        val third = open(garden)
        tabs.activate(first)
        tabs.activate(second)
        // The tabs keep the order they were opened in
        assertEquals(listOf(meeting, readings, garden), ids())
        // Closed: the one shown before it (the first), not its neighbour
        tabs.close(second)
        assertSame(first, tabs.active.value)
        assertEquals(meeting, tabs.activeNoteId.value)
        // Next and previous go around the ends
        tabs.activateNext()
        assertSame(third, tabs.active.value)
        tabs.activateNext()
        assertSame(first, tabs.active.value)
        tabs.activatePrevious()
        assertSame(third, tabs.active.value)
        // A tab not shown closed: the one shown stays
        tabs.close(first)
        assertSame(third, tabs.active.value)
        assertTrue(tabs.closeActive())
        assertNull(tabs.active.value)
        assertFalse(tabs.closeActive())
    }

    @Test
    fun hiddenNotesLockedAgainCloseTheirTabsSaved() {
        // Locked: a hidden note is never opened, not even said to exist
        model.openNote(stored(codes)!!)
        assertTrue(tabs.tabs.value.isEmpty())
        assertFalse(runBlocking { model.openNote(codes) })
        val shown = open(meeting)
        unlockHiddenNotes()
        val hidden = open(codes)
        hidden.type("Nouveau code. ")
        model.newNote(NoteType.NOTE)
        val hiddenDraft = tabs.active.value!!
        assertTrue(hiddenDraft.note.hidden)
        hiddenDraft.type("Masquée dès sa création")
        assertEquals(3, tabs.tabs.value.size)
        // Two minutes without use, the window minimised, the app locked
        lock.lockHiddenNotes()
        await { ids() == listOf(meeting) }
        assertSame(shown, tabs.active.value)
        assertEquals(Screen.Overview, model.screen.value)
        assertTrue(hidden.state.isClosed)
        awaitWrites()
        assertTrue(stored(codes)!!.note.body.startsWith("Nouveau code. "))
        assertFalse(codes in data.database.editing)
        val created = runBlocking {
            data.database.read { allNotes() }
        }
            .single { it.note.body == "Masquée dès sa création" }
        assertTrue(created.note.hidden)
    }

    @Test
    fun aNoteHiddenElsewhereWhileTheyAreLockedClosesItsTabAndItsImagesAreForgotten() {
        val forgotten = CopyOnWriteArrayList<String>()
        val collector =
            CoroutineScope(Dispatchers.Unconfined).launch {
                model.hiddenImages.collect { forgotten += it }
            }
        try {
            val tab = open(weekend)
            open(meeting)
            // As the synchronisation writes a note hidden on the phone
            data.database.writeBlocking(origin = "phone000000000000000000000000001") {
                updateNote(weekend) { it.copy(hidden = true) }
            }
            await { ids() == listOf(meeting) }
            assertTrue(tab.state.isClosed)
            // What keeps its images in memory is told to forget them
            await { forgotten.containsAll(listOf(SampleData.IMAGE_BEACH, SampleData.IMAGE_MAP)) }
            awaitWrites()
            assertTrue(stored(weekend)!!.note.hidden)
            // Unlocked, a tab on a note hidden meanwhile stays (they are being looked at)
            unlockHiddenNotes()
            val kept = open(readings)
            runBlocking { data.database.updateNotes(listOf(readings)) { it.copy(hidden = true) } }
            await { kept.note.hidden }
            assertEquals(listOf(meeting, readings), ids())
            lock.lockHiddenNotes()
            await { ids() == listOf(meeting) }
        } finally {
            collector.cancel()
        }
    }

    /**
     * The tab of a note hidden by something else closes once the window says its lists don't show
     * the note any more: closed before, the screen under the editor would be drawn with the note
     * still among the others, and its images read and kept again.
     */
    @Test
    fun aTabOnANoteHiddenElsewhereWaitsForTheListsBeforeItCloses() {
        val unlisted = CompletableDeferred<Unit>()
        val asked = CopyOnWriteArrayList<String>()
        val tabs =
            EditorTabs(
                EditorStore(data.database),
                scope,
                writes::launch,
                clock = { data.now },
                hiddenNotesLocked = { true },
                awaitUnlisted = { id ->
                    asked += id
                    unlisted.await()
                },
            )
        val tab = tabs.open(weekend, stored(weekend)!!.note)!!
        data.database.writeBlocking(origin = "phone000000000000000000000000001") {
            updateNote(weekend) { it.copy(hidden = true) }
        }
        await { asked == listOf(weekend) }
        scheduler.runCurrent()
        assertEquals(listOf(tab), tabs.tabs.value)
        unlisted.complete(Unit)
        await { tabs.tabs.value.isEmpty() }
        assertTrue(tab.state.isClosed)
    }

    @Test
    fun theAppLockedSavesEveryTabAndKeepsThemButThoseOfTheHiddenNotes() {
        model(LockSettings(appLock = true))
        assertTrue(runBlocking { lock.unlockApp() })
        val shown = open(meeting)
        unlockHiddenNotes()
        val hidden = open(codes)
        // Both typed in after the last time a tab was left: only the lock can save them
        tabs.activate(shown)
        shown.type("Avant le verrou. ")
        hidden.type("Secret. ")
        lock.lockApp()
        assertTrue(lock.appLocked.value)
        // Saved at once, without waiting: nobody is typing behind the lock screen
        await { stored(meeting)!!.note.body.startsWith("Avant le verrou. ") }
        await { ids() == listOf(meeting) }
        awaitWrites()
        assertTrue(stored(codes)!!.note.body.startsWith("Secret. "))
        assertEquals(0, scheduler.currentTime)
        await { meeting !in data.database.editing }
        // Unlocked (the app only): the tab is there as it was, and nothing of a hidden note
        assertTrue(runBlocking { lock.unlockApp() })
        assertFalse(shown.state.isClosed)
        assertSame(shown, tabs.active.value)
        assertTrue(tabs.tabs.value.none { it.note.hidden })
        assertTrue(lock.hiddenNotesLocked.value)
        assertEquals(Screen.Overview, model.screen.value)
    }

    @Test
    fun aLinkToANoteOpensItInATabAndSavesTheOneLeft() {
        val feedback = CopyOnWriteArrayList<Feedback>()
        val collector =
            CoroutineScope(Dispatchers.Unconfined).launch {
                model.feedback.collect { feedback += it }
            }
        try {
            val first = open(meeting)
            first.type("Voir aussi. ")
            // note://<identité>/NOTE of the editor
            assertTrue(runBlocking { model.openNote(readings) })
            assertEquals(listOf(meeting, readings), ids())
            assertEquals(readings, tabs.activeNoteId.value)
            await { stored(meeting)!!.note.body.startsWith("Voir aussi. ") }
            // A link back to the first note shows its tab
            assertTrue(runBlocking { model.openNote(meeting) })
            assertSame(first, tabs.active.value)
            assertEquals(2, tabs.tabs.value.size)
            // A note that is not there any more
            assertFalse(runBlocking { model.openNote("0".repeat(ID_LENGTH)) })
            assertEquals(FeedbackKind.CANT_FIND_NOTE, feedback.single().kind)
            assertSame(first, tabs.active.value)
            assertNotNull(tabs.tabOf(readings))
        } finally {
            collector.cancel()
        }
    }

    @Test
    fun theTabsOpenWhenTheWindowClosesAreOpenAgainWhenItReopens() {
        open(meeting)
        val second = open(readings)
        open(garden)
        tabs.activate(second)
        // Kept as they change (the app may be killed without closing its window)
        scheduler.runCurrent()
        assertEquals(listOf(meeting, readings, garden), appSettings[AppSettings.OpenTabs])
        assertEquals(readings, appSettings[AppSettings.ActiveTab])
        reopenWindow()
        await { ids() == listOf(meeting, readings, garden) }
        assertEquals(readings, tabs.activeNoteId.value)
        // Opened again, not chosen: the editor decides what takes the focus
        assertFalse(tabs.active.value!!.takeTextFocusRequest())
        // Each one follows its note again
        val tab = tabs.tabOf(garden)!!
        runBlocking { data.database.updateNotes(listOf(garden)) { it.copy(pinned = true) } }
        await { tab.note.pinned }
        // Closed one by one, then the window closed again: nothing to open the next time
        tabs.tabs.value.forEach(tabs::close)
        reopenWindow()
        scheduler.runCurrent()
        assertTrue(tabs.tabs.value.isEmpty())
    }

    @Test
    fun aNewNoteTypedJustBeforeTheWindowClosesIsOpenAgain() {
        open(meeting)
        model.newNote(NoteType.NOTE)
        tabs.active.value!!.type("Idée de dernière minute")
        // Closed before its save "a moment after": created by the last save of its tab
        reopenWindow()
        await { tabs.tabs.value.size == 2 }
        assertEquals(meeting, ids()[0])
        assertEquals("Idée de dernière minute", tabs.tabs.value[1].note.body)
        assertSame(tabs.tabs.value[1], tabs.active.value)
        // An empty new note is not kept
        model.newNote(NoteType.NOTE)
        reopenWindow()
        await { tabs.tabs.value.size == 2 }
        scheduler.runCurrent()
        assertEquals(2, tabs.tabs.value.size)
        assertTrue(tabs.tabs.value.all { it.noteId != null })
    }

    @Test
    fun theTabsOfHiddenNotesAndOfNotesDeletedMeanwhileAreNotOpenAgain() {
        unlockHiddenNotes()
        open(codes)
        open(meeting)
        open(readings)
        reopenWindow()
        // Not even written in the settings (the file is not encrypted)
        assertFalse(codes in appSettings[AppSettings.OpenTabs])
        await { ids() == listOf(meeting, readings) }
        // Deleted for good while the window is closed: left out
        model.closeEditors()
        awaitWrites()
        runBlocking { data.database.deleteNotes(listOf(meeting)) }
        model(LockSettings())
        await { ids() == listOf(readings) }
        assertEquals(readings, tabs.activeNoteId.value)
    }

    private companion object {
        const val TIMEOUT = 10_000L
        const val PAUSE = 5L
        const val TEAR_DOWN_MILLIS = 2_000L
        const val ID_LENGTH = 32
    }
}

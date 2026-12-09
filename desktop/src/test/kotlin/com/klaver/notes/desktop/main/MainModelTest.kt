package com.klaver.notes.desktop.main

import com.klaver.notes.desktop.cancelAndWait
import com.klaver.notes.desktop.data.NoteQuery
import com.klaver.notes.desktop.data.NoteSort
import com.klaver.notes.desktop.data.NoteSortBy
import com.klaver.notes.desktop.data.SampleData
import com.klaver.notes.desktop.data.SortDirection
import com.klaver.notes.desktop.data.StoredNote
import com.klaver.notes.shared.model.Note
import com.klaver.notes.shared.model.NoteColor
import com.klaver.notes.shared.model.NoteFolder
import com.klaver.notes.shared.model.NoteType
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * What the main screen shows and what its actions do, on a real database filled with the sample
 * notes (no interface): same rules as the main screen of Notes Android.
 */
class MainModelTest {
    private lateinit var data: MainTestData
    private lateinit var scope: CoroutineScope
    private lateinit var model: MainModel

    @Before
    fun setUp() {
        data = MainTestData()
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        model = MainModel(data.database, scope, clock = { data.now })
    }

    @After
    fun tearDown() {
        scope.cancelAndWait()
        data.close()
    }

    private fun <T> await(flow: Flow<T>, predicate: (T) -> Boolean): T = runBlocking {
        withTimeout(TIMEOUT) { flow.first(predicate) }
    }

    /** The titles of the displayed list, once it is [expected]. */
    private fun awaitTitles(expected: List<String>) {
        await(model.notes) { notes -> notes?.map { it.note.title } == expected }
    }

    private fun displayed(): List<StoredNote> = await(model.notes) { it != null }!!

    private fun titles() = displayed().map { it.note.title }

    private fun stored(title: String): StoredNote = runBlocking {
        data.database.note(MainTestData.id(title))!!
    }

    @Test
    fun theOverviewShowsTheNotesOfItsTabPinnedFirstThenTheLastCreated() {
        val notes = titles()
        assertEquals("Réunion d'équipe", notes.first())
        assertEquals(9, notes.size)
        // Never a list, an archived, deleted or hidden note
        assertTrue(displayed().all { it.note.type == NoteType.NOTE && !it.note.hidden })
        assertTrue(displayed().all { it.note.folder == NoteFolder.NOTES })
        val others = displayed().drop(1).map { it.note.timestamp }
        assertEquals(others.sortedDescending(), others)

        model.selectType(NoteType.LIST)
        awaitTitles(titlesOfLists())
        assertEquals(3, titles().size)
        val summary = await(model.overview) { it.counts.isNotEmpty() }
        assertEquals(
            mapOf(NoteType.NOTE to 9, NoteType.LIST to 3, NoteType.DOCUMENT to 2),
            summary.counts,
        )
    }

    private fun titlesOfLists(): List<String> = runBlocking {
        data.database
            .read { notes(NoteQuery()) }
            .filter { it.note.type == NoteType.LIST }
            .map { it.note.title }
    }

    @Test
    fun theChipsOfATabAreTheLabelsOfItsNotes() {
        val summary = await(model.overview) { it.counts.isNotEmpty() }
        assertEquals(
            setOf(
                SampleData.LABEL_WORK,
                SampleData.LABEL_TRAVEL,
                SampleData.LABEL_IDEAS,
                SampleData.LABEL_HOME,
            ),
            summary.labelsByType[NoteType.NOTE],
        )
        assertEquals(
            setOf(SampleData.LABEL_SHOPPING, SampleData.LABEL_HOME),
            summary.labelsByType[NoteType.LIST],
        )
        assertEquals(2, summary.labelCounts[SampleData.LABEL_TRAVEL])
        assertNull(summary.labelCounts[SampleData.LABEL_UNUSED])
        // "Rendez-vous dentiste" has reminders: chip "Reminders"
        assertTrue(summary.hasReminders)
    }

    @Test
    fun aLabelShowsItsNotesAndListsThenItsArchivedNotesAndBackLeadsToAllTheNotes() {
        model.navigate(Screen.LabelNotes(SampleData.LABEL_HOME))
        val notes = await(model.notes) { it != null && it.size == 3 }!!
        assertEquals(
            listOf(NoteFolder.NOTES, NoteFolder.NOTES, NoteFolder.ARCHIVED),
            notes.map { it.note.folder },
        )
        assertEquals(setOf(NoteType.NOTE, NoteType.LIST), notes.map { it.note.type }.toSet())
        // No pinned note: no header "Others", as Android
        assertEquals(
            listOf(NoteSection.ARCHIVED),
            sectioned(notes).filterIsInstance<ListEntry.Header>().map { it.section },
        )
        // Chosen again in the menu, it stays; "Back": all the notes
        model.navigate(Screen.LabelNotes(SampleData.LABEL_HOME))
        assertEquals(
            listOf(Screen.Overview, Screen.LabelNotes(SampleData.LABEL_HOME)),
            model.backStack.value,
        )
        assertTrue(model.back())
        assertEquals(listOf<Screen>(Screen.Overview), model.backStack.value)
    }

    /**
     * The chip "Reminders" as Android (`NavigationCounts.hasReminders`): once a note of the folder
     * Notes has a reminder, upcoming or elapsed, even with a label hidden from home; never for an
     * archived, deleted or hidden note.
     */
    @Test
    fun theChipOfTheRemindersOnceANoteOfTheFolderNotesHasOne() =
        runBlocking<Unit> {
            val dentist = MainTestData.id("Rendez-vous dentiste")
            val reminders = stored("Rendez-vous dentiste").note.reminders
            assertTrue(reminders.isNotEmpty())
            await(model.overview) { it.hasReminders }
            model.setReminders(dentist, emptyList())
            await(model.overview) { it.counts.isNotEmpty() && !it.hasReminders }
            // Elsewhere than in the folder Notes, or hidden: no chip (the note leaves the tab)
            val elapsed = reminders.map { it.copy(dateTime = data.now - 60_000) }
            for (elsewhere in
                listOf<(Note) -> Note>(
                    { it.copy(folder = NoteFolder.ARCHIVED) },
                    { it.copy(folder = NoteFolder.DELETED) },
                    { it.copy(hidden = true) },
                )) {
                data.database.write {
                    updateNote(dentist) { elsewhere(it.copy(reminders = elapsed)) }
                }
                assertFalse(await(model.overview) { it.counts[NoteType.NOTE] == 8 }.hasReminders)
                data.database.write {
                    updateNote(dentist) { it.copy(folder = NoteFolder.NOTES, hidden = false) }
                }
                assertTrue(await(model.overview) { it.counts[NoteType.NOTE] == 9 }.hasReminders)
                model.setReminders(dentist, emptyList())
                await(model.overview) { !it.hasReminders }
            }
            // An elapsed reminder, the note under a label hidden from home: chip all the same
            model.setLabelHidden(SampleData.LABEL_TRAVEL, true)
            data.database.write {
                updateNote(dentist) {
                    it.copy(reminders = elapsed, labels = listOf(SampleData.LABEL_TRAVEL))
                }
            }
            await(model.overview) { summary ->
                summary.hasReminders &&
                    SampleData.LABEL_TRAVEL !in summary.labelsByType[NoteType.NOTE].orEmpty()
            }
        }

    @Test
    fun theSearchLooksInTheChosenFolderWhateverTheCaseAndTheType() {
        displayed()
        model.setKeyword("JARDIN")
        val found =
            await(model.notes) { notes ->
                notes != null && notes.any { it.note.type == NoteType.LIST }
            }!!
        // The label "Maison/Jardin" is found too
        assertEquals(
            setOf("Bivouac : matériel", "Travaux du jardin"),
            found.map { it.note.title }.toSet(),
        )
        assertTrue(model.searching.value)
        model.setSearchFolder(NoteFolder.ARCHIVED)
        model.setKeyword("impôts")
        awaitTitles(listOf("Déclaration d'impôts 2025"))
        model.setKeyword("")
        assertFalse(await(model.searching) { !it })
    }

    @Test
    fun ctrlFOnTheArchivedNotesSearchesTheArchive() {
        model.open(Screen.Archived)
        model.startSearch(NoteFolder.ARCHIVED)
        assertEquals(listOf<Screen>(Screen.Overview), model.backStack.value)
        assertEquals(NoteFolder.ARCHIVED, model.searchFolder.value)
    }

    @Test
    fun theSortChangesTheOrderButThePinnedNotesStayFirst() {
        displayed()
        model.setSort(NoteSort(NoteSortBy.TITLE, SortDirection.ASC))
        val notes =
            await(model.notes) {
                it != null &&
                    it.drop(1).map { n -> n.note.title } ==
                        it.drop(1).map { n -> n.note.title }.sorted()
            }!!
        assertEquals("Réunion d'équipe", notes.first().note.title)
    }

    @Test
    fun selectionByClickRangeAndAll() {
        val notes = displayed()
        model.toggleSelection(notes[1].id)
        model.selectRange(notes[3].id)
        assertEquals(
            notes.subList(1, 4).map { it.id }.toSet(),
            await(model.selection) { it.size == 3 },
        )
        model.toggleSelection(notes[2].id)
        assertEquals(2, await(model.selection) { it.size == 2 }.size)
        model.selectAll()
        assertEquals(notes.size, await(model.selection) { it.size == notes.size }.size)
        // Another tab ends the selection
        model.selectType(NoteType.LIST)
        assertTrue(await(model.selection) { it.isEmpty() }.isEmpty())
    }

    @Test
    fun pinUnpinsWhenEverySelectedNoteIsPinned() {
        val meeting = MainTestData.id("Réunion d'équipe")
        val lectures = MainTestData.id("Lectures")
        displayed()
        model.toggleSelection(meeting)
        model.toggleSelection(lectures)
        await(model.selection) { it.size == 2 }
        model.togglePinned()
        await(model.notes) { notes -> notes?.first { it.id == lectures }?.note?.pinned == true }
        assertTrue(model.selection.value.isEmpty())
        model.toggleSelection(meeting)
        model.toggleSelection(lectures)
        await(model.selection) { it.size == 2 }
        model.togglePinned()
        await(model.notes) { notes -> notes?.none { it.note.pinned } == true }
    }

    @Test
    fun colorAndLabelsOfTheSelection() {
        val lectures = MainTestData.id("Lectures")
        val memo = MainTestData.id("Mémo vocal")
        displayed()
        model.toggleSelection(lectures)
        model.toggleSelection(memo)
        await(model.selection) { it.size == 2 }
        model.setLabelOfSelection(SampleData.LABEL_WORK, true)
        await(model.notes) { notes ->
            notes
                ?.filter { it.id in setOf(lectures, memo) }
                ?.all { SampleData.LABEL_WORK in it.note.labels } == true
        }
        // The selection stays while the labels dialog is open
        assertEquals(2, model.selection.value.size)
        model.setLabelOfSelection(SampleData.LABEL_IDEAS, false)
        await(model.notes) { notes ->
            notes
                ?.filter { it.id in setOf(lectures, memo) }
                ?.none { SampleData.LABEL_IDEAS in it.note.labels } == true
        }
        model.createLabelForSelection("Nouvelle")
        await(model.labels) { labels -> labels.any { it.value == "Nouvelle" } }
        await(model.notes) { notes ->
            notes
                ?.filter { it.id in setOf(lectures, memo) }
                ?.all { "Nouvelle" in it.note.labels } == true
        }
        val modified = stored("Lectures").note.modifiedTimestamp
        model.setColor(NoteColor.CORAL.light)
        await(model.notes) { notes ->
            notes
                ?.filter { it.id in setOf(lectures, memo) }
                ?.all { it.note.color == NoteColor.CORAL.light } == true
        }
        // Colouring is not a change of the content (as Android)
        assertEquals(modified, stored("Lectures").note.modifiedTimestamp)
    }

    @Test
    fun archiveAndUndo() {
        val lectures = MainTestData.id("Lectures")
        displayed()
        model.toggleSelection(lectures)
        await(model.selection) { it.size == 1 }
        val feedback = collectFeedback { model.archive() }
        assertEquals(FeedbackKind.ARCHIVED, feedback.kind)
        assertEquals(1, feedback.count)
        assertEquals(NoteFolder.ARCHIVED, stored("Lectures").note.folder)
        await(model.notes) { notes -> notes?.none { it.id == lectures } == true }
        runBlocking { feedback.undo!!() }
        await(model.notes) { notes -> notes?.any { it.id == lectures } == true }
        assertEquals(NoteFolder.NOTES, stored("Lectures").note.folder)
    }

    @Test
    fun theBinTakesTheDateOfNowAndUndoGivesItBack() {
        val before = stored("Lectures").note
        displayed()
        model.toggleSelection(MainTestData.id("Lectures"))
        await(model.selection) { it.size == 1 }
        data.now = SampleData.NOW + 1_000
        model.askDelete()
        assertEquals(Confirmation.MoveToBin(1), model.confirmation.value)
        val feedback = collectFeedback { model.confirm() }
        assertNull(model.confirmation.value)
        assertEquals(FeedbackKind.MOVED_TO_BIN, feedback.kind)
        val inBin = stored("Lectures").note
        assertEquals(NoteFolder.DELETED, inBin.folder)
        assertEquals(SampleData.NOW + 1_000, inBin.modifiedTimestamp)
        runBlocking { feedback.undo!!() }
        assertEquals(before, stored("Lectures").note)
    }

    @Test
    fun restoreFromTheBinGivesBackTheDate() {
        model.open(Screen.Deleted)
        val notes = await(model.notes) { it != null && it.size == 2 }!!
        val draft = notes.first { it.note.title == "Brouillon à jeter" }
        model.toggleSelection(draft.id)
        await(model.selection) { it.size == 1 }
        val feedback = collectFeedback { model.restore() }
        assertEquals(FeedbackKind.RESTORED, feedback.kind)
        assertEquals(NoteFolder.NOTES, stored("Brouillon à jeter").note.folder)
        runBlocking { feedback.undo!!() }
        assertEquals(draft.note, stored("Brouillon à jeter").note)
    }

    @Test
    fun deleteForeverAndUndoThenEmptyTheBin() {
        model.open(Screen.Deleted)
        val notes = await(model.notes) { it != null && it.size == 2 }!!
        model.toggleSelection(notes.first().id)
        await(model.selection) { it.size == 1 }
        model.askDelete()
        assertEquals(Confirmation.DeleteForever(1), model.confirmation.value)
        val feedback = collectFeedback { model.confirm() }
        assertEquals(FeedbackKind.DELETED_FOREVER, feedback.kind)
        await(model.notes) { it?.size == 1 }
        runBlocking { feedback.undo!!() }
        await(model.notes) { it?.size == 2 }

        model.askEmptyBin()
        assertEquals(Confirmation.EmptyBin(2), model.confirmation.value)
        model.confirm()
        await(model.notes) { it?.isEmpty() == true }
        // The hidden note of the bin stays (its own bin, sous-étape 13)
        val hiddenInBin = runBlocking {
            data.database.read {
                notes(NoteQuery(folders = setOf(NoteFolder.DELETED), hidden = true))
            }
        }
        assertEquals(1, hiddenInBin.size)
    }

    @Test
    fun theHiddenNotesAreNeverShown() {
        val hidden = runBlocking {
            data.database.read { allNotes() }
        }
            .filter { it.note.hidden }
            .map { it.id }
            .toSet()
        assertEquals(5, hidden.size)
        fun check() = assertTrue(displayed().none { it.id in hidden })
        check()
        model.selectType(NoteType.LIST)
        await(model.notes) { notes -> notes?.all { it.note.type == NoteType.LIST } == true }
        check()
        model.setKeyword("e")
        await(model.searching) { it }
        check()
        listOf(NoteFolder.ARCHIVED, NoteFolder.DELETED).forEach { folder ->
            model.setSearchFolder(folder)
            await(model.notes) { notes -> notes?.all { it.note.folder == folder } == true }
            check()
        }
        model.setKeyword("")
        model.open(Screen.Archived)
        await(model.notes) { notes -> notes?.all { it.note.folder == NoteFolder.ARCHIVED } == true }
        check()
        val summary = await(model.overview) { it.counts.isNotEmpty() }
        assertEquals(14, summary.counts.values.sum())
    }

    @Test
    fun aChangeOfTheDatabaseShowsAtOnce() {
        displayed()
        // As the synchronisation does: a write that the interface didn't make
        runBlocking {
            data.database.createNote(
                Note(
                    title = "Reçue du téléphone",
                    timestamp = SampleData.NOW + 1,
                    modifiedTimestamp = SampleData.NOW + 1,
                )
            )
        }
        await(model.notes) { notes -> notes?.getOrNull(1)?.note?.title == "Reçue du téléphone" }
        assertEquals(
            10,
            await(model.overview) { it.counts[NoteType.NOTE] == 10 }.counts[NoteType.NOTE],
        )
    }

    @Test
    fun labelsAreAddedRenamedMovedAndDeleted() {
        await(model.labels) { it.size == 6 }
        assertTrue(runBlocking { model.addLabel("  Lecture  ") })
        await(model.labels) { labels -> labels.any { it.value == "Lecture" } }
        val feedback = collectFeedback {
            assertFalse(runBlocking { model.addLabel(SampleData.LABEL_WORK) })
        }
        assertEquals(FeedbackKind.LABEL_EXISTS, feedback.kind)

        model.navigate(Screen.LabelNotes(SampleData.LABEL_TRAVEL))
        assertTrue(runBlocking { model.renameLabel(SampleData.LABEL_TRAVEL, "Vacances") })
        // The displayed label follows its new name, and its notes have it
        assertEquals(Screen.LabelNotes("Vacances"), model.screen.value)
        assertTrue(SampleData.LABEL_TRAVEL !in stored("Bivouac : matériel").note.labels)
        assertTrue("Vacances" in stored("Bivouac : matériel").note.labels)
        assertFalse(runBlocking { model.renameLabel("Vacances", SampleData.LABEL_WORK) })

        val order =
            await(model.labels) { labels -> labels.any { it.value == "Vacances" } }.map { it.value }
        model.moveLabel(order[1], -1)
        await(model.labels) { labels ->
            labels.map { it.value } == listOf(order[1], order[0]) + order.drop(2)
        }
        model.reorderLabels(order.reversed())
        await(model.labels) { labels -> labels.map { it.value } == order.reversed() }

        model.deleteLabel("Vacances")
        assertEquals(listOf<Screen>(Screen.Overview), model.backStack.value)
        await(model.labels) { labels -> labels.none { it.value == "Vacances" } }
        await(model.notes) { notes -> notes?.none { "Vacances" in it.note.labels } == true }
    }

    @Test
    fun aNewNoteIsSavedOnlyOnceItHasContentAndInALabelItHasTheLabel() {
        model.navigate(Screen.LabelNotes(SampleData.LABEL_IDEAS))
        model.newNote(NoteType.LIST)
        // In a tab of the editor, over the screen of the label
        val editor = model.editors.active.value!!
        val draft = editor.note
        assertNull(editor.noteId)
        assertEquals(NoteType.LIST, draft.type)
        assertEquals(listOf(SampleData.LABEL_IDEAS), draft.labels)
        assertEquals(Screen.LabelNotes(SampleData.LABEL_IDEAS), model.screen.value)
        runBlocking {
            assertNull(model.saveNote(null, draft))
            val id = model.saveNote(null, draft.copy(title = "Idée"))!!
            assertEquals(id, model.saveNote(id, draft.copy(title = "Idée !")))
            assertEquals("Idée !", data.database.note(id)!!.note.title)
        }
        assertEquals(15, runBlocking { data.database.read { notes(NoteQuery()).size } })
        // Its tab closed: the screen of the label, which stayed beside it
        assertTrue(model.editors.closeActive())
        assertNull(model.editors.active.value)
        assertEquals(Screen.LabelNotes(SampleData.LABEL_IDEAS), model.screen.value)
    }

    @Test
    fun theTypeOfANewNoteFollowsTheTab() {
        assertEquals(NoteType.NOTE, model.fabType())
        model.selectType(NoteType.LIST)
        assertEquals(NoteType.LIST, model.fabType())
        model.navigate(Screen.LabelNotes(SampleData.LABEL_HOME))
        assertEquals(NoteType.NOTE, model.fabType())
    }

    /** The message of the snackbar that [action] gives. */
    private fun collectFeedback(action: () -> Unit): Feedback = runBlocking {
        val received = CompletableDeferred<Feedback>()
        val job = scope.launchCollect { received.complete(it) }
        try {
            action()
            withTimeout(TIMEOUT) { received.await() }
        } finally {
            job.cancel()
        }
    }

    private fun CoroutineScope.launchCollect(onFeedback: (Feedback) -> Unit) =
        launch(start = CoroutineStart.UNDISPATCHED) { model.feedback.collect { onFeedback(it) } }

    private companion object {
        const val TIMEOUT = 10_000L
    }
}

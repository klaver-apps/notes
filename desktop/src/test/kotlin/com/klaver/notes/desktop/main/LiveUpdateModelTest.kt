package com.klaver.notes.desktop.main

import com.klaver.notes.desktop.cancelAndWait
import com.klaver.notes.desktop.data.SampleData
import com.klaver.notes.desktop.editor.millisBeforeDatesChange
import com.klaver.notes.desktop.settings.AppSettings
import com.klaver.notes.shared.model.Note
import com.klaver.notes.shared.model.NoteColor
import com.klaver.notes.shared.model.NoteFolder
import com.klaver.notes.shared.model.NoteReminder
import com.klaver.notes.shared.model.NoteType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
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
 * Nouveau design, sous-étape 08: what the frame shows follows the database without any action of
 * the user. The phone is played by writes of another origin (what the synchronisation does to the
 * database of the computer), the model has no interface.
 */
class LiveUpdateModelTest {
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

    /** A write made as the synchronisation does it, from the phone. */
    private fun <T> fromThePhone(block: com.klaver.notes.desktop.data.NotesWriter.() -> T): T =
        data.database.writeBlocking(PHONE, block)

    private val meeting = MainTestData.id("Réunion d'équipe")
    private val dentist = MainTestData.id("Rendez-vous dentiste")

    @Test
    fun theCountsOfTheMenuFollowTheNotesTheyAreWrittenAndDeletedByThePhone() {
        val before = await(model.overview) { it.counts.isNotEmpty() }
        val notes = before.counts.getValue(NoteType.NOTE)
        val lists = before.counts.getValue(NoteType.LIST)
        val travel = before.labelCounts.getValue(SampleData.LABEL_TRAVEL)
        val reminders = before.reminderCount

        val created = fromThePhone {
            createNote(
                Note(
                    type = NoteType.LIST,
                    title = "Du téléphone",
                    labels = listOf(SampleData.LABEL_TRAVEL),
                    reminders = listOf(NoteReminder(id = 0, dateTime = data.now + 1_000)),
                    timestamp = data.now,
                    modifiedTimestamp = data.now,
                )
            )
        }
        val after = await(model.overview) { it.counts[NoteType.LIST] == lists + 1 }
        assertEquals(notes, after.counts.getValue(NoteType.NOTE))
        assertEquals(travel + 1, after.labelCounts.getValue(SampleData.LABEL_TRAVEL))
        assertEquals(reminders + 1, after.reminderCount)

        // Its reminder and its label taken away: back to what it was
        fromThePhone {
            updateNote(created.id) { it.copy(reminders = emptyList(), labels = emptyList()) }
        }
        val without = await(model.overview) { it.reminderCount == reminders }
        assertEquals(travel, without.labelCounts.getValue(SampleData.LABEL_TRAVEL))
        assertEquals(lists + 1, without.counts.getValue(NoteType.LIST))

        // In the bin, then deleted for good: no longer counted
        fromThePhone { updateNote(created.id) { it.copy(folder = NoteFolder.DELETED) } }
        assertEquals(
            lists,
            await(model.overview) { it.counts[NoteType.LIST] == lists }.counts[NoteType.LIST],
        )
        fromThePhone { deleteNote(created.id) }
        assertEquals(
            lists,
            await(model.overview) { it.counts[NoteType.LIST] == lists }.counts[NoteType.LIST],
        )
    }

    @Test
    fun theRemindersEntryComesAndGoesWithTheRemindersOfThePhone() {
        // The notes with a reminder go to the bin on the phone: no entry
        val withReminder =
            data.database.readBlocking { allNotes() }.filter { it.note.reminders.isNotEmpty() }
        assertTrue(await(model.overview) { it.counts.isNotEmpty() }.hasReminders)
        fromThePhone {
            withReminder.forEach { stored ->
                updateNote(stored.id) { it.copy(folder = NoteFolder.ARCHIVED) }
            }
        }
        assertFalse(await(model.overview) { !it.hasReminders }.hasReminders)
        // A reminder set on the phone brings it back
        fromThePhone {
            updateNote(meeting) {
                it.copy(reminders = listOf(NoteReminder(id = 0, dateTime = data.now + 5_000)))
            }
        }
        assertEquals(1, await(model.overview) { it.hasReminders }.reminderCount)
    }

    @Test
    fun theLabelsOfTheMenuFollowTheLabelsCreatedRenamedAndDeletedByThePhone() {
        val before = await(model.labels) { it.isNotEmpty() }.map { it.value }
        assertTrue(SampleData.LABEL_TRAVEL in before)

        fromThePhone { addLabel("Lecture") }
        assertEquals(
            (before + "Lecture").toSet(),
            await(model.labels) { labels -> labels.any { it.value == "Lecture" } }
                .map { it.value }
                .toSet(),
        )
        fromThePhone { renameLabel("Lecture", "Livres") }
        assertEquals(
            (before + "Livres").toSet(),
            await(model.labels) { labels -> labels.none { it.value == "Lecture" } }
                .map { it.value }
                .toSet(),
        )
        fromThePhone { deleteLabel("Livres") }
        assertEquals(
            before,
            await(model.labels) { labels -> labels.none { it.value == "Livres" } }.map { it.value },
        )
        // The count of a label renamed follows with its notes
        fromThePhone { renameLabel(SampleData.LABEL_TRAVEL, "Voyages") }
        val renamed = await(model.overview) { "Voyages" in it.labelCounts }
        assertFalse(SampleData.LABEL_TRAVEL in renamed.labelCounts)
    }

    /**
     * The label shown is renamed on the phone: the screen follows its new name (the label keeps its
     * identity); deleted there, the screen goes back to the notes (before: it stayed on a label
     * that no longer exists, with an empty list and a title that named nothing).
     */
    @Test
    fun theLabelShownFollowsItsRenamingByThePhoneAndGoesBackToTheNotesWhenItIsDeleted() {
        await(model.labels) { it.isNotEmpty() }
        model.navigate(Screen.LabelNotes(SampleData.LABEL_TRAVEL))
        fromThePhone { renameLabel(SampleData.LABEL_TRAVEL, "Voyages") }
        await(model.screen) { it == Screen.LabelNotes("Voyages") }
        // Its notes are listed under the new name
        await(model.notes) { notes ->
            !notes.isNullOrEmpty() && notes.all { "Voyages" in it.note.labels }
        }

        fromThePhone { deleteLabel("Voyages") }
        await(model.screen) { it == Screen.Overview }
        // Back goes nowhere: the label is not in the history either
        assertFalse(model.back())
    }

    @Test
    fun aLabelHiddenFromHomeFollowsItsRenamingAndItsDeletionByThePhone() {
        await(model.labels) { it.isNotEmpty() }
        model.setLabelHidden(SampleData.LABEL_TRAVEL, true)
        await(model.hiddenLabels) { SampleData.LABEL_TRAVEL in it }

        fromThePhone { renameLabel(SampleData.LABEL_TRAVEL, "Voyages") }
        await(model.hiddenLabels) { it == setOf("Voyages") }
        assertEquals(setOf("Voyages"), model.settings[AppSettings.LabelsHiddenInNavigation])

        fromThePhone { deleteLabel("Voyages") }
        await(model.hiddenLabels) { it.isEmpty() }
    }

    @Test
    fun theTabsFollowTheTitleTheColourAndTheFolderOfTheirNoteChangedByThePhone() {
        model.openNote(stored(meeting))
        val tab = model.editors.tabOf(meeting)!!
        assertEquals("Réunion d'équipe", tab.note.title)
        fromThePhone {
            updateNote(meeting) {
                it.copy(
                    title = "Réunion déplacée",
                    color = NoteColor.STORM.light,
                    modifiedTimestamp = data.now + 60_000,
                )
            }
        }
        awaitUntil { tab.note.title == "Réunion déplacée" }
        assertEquals(NoteColor.STORM.light, tab.note.color)

        // Archived there: the tab stays and shows the folder
        fromThePhone { updateNote(meeting) { it.copy(folder = NoteFolder.ARCHIVED) } }
        awaitUntil { tab.note.folder == NoteFolder.ARCHIVED }
        assertEquals(listOf(tab), model.editors.tabs.value)
        // Deleted for good there: the tab closes
        fromThePhone { deleteNote(meeting) }
        awaitUntil { model.editors.tabs.value.isEmpty() }
        assertEquals(null, model.editors.activeNoteId.value)
    }

    @Test
    fun theTabTakesTheTypeOfItsNoteWhenItChanges() {
        model.openNote(stored(dentist))
        val tab = model.editors.tabOf(dentist)!!
        assertEquals(NoteType.NOTE, tab.note.type)
        fromThePhone {
            updateNote(dentist) {
                it.copy(type = NoteType.LIST, modifiedTimestamp = data.now + 60_000)
            }
        }
        awaitUntil { tab.note.type == NoteType.LIST }
    }

    @Test
    fun theLineOfTheDatesIsReadAgainAfterAMinuteThenAtEachMidnight() {
        val zone = java.time.ZoneId.of("Europe/Paris")
        val ten =
            java.time.ZonedDateTime.of(2026, 11, 16, 10, 0, 0, 0, zone).toInstant().toEpochMilli()
        // "Just now" lasts a minute from the date of the note
        assertEquals(60_000L, millisBeforeDatesChange(ten, ten, zone))
        assertEquals(15_000L, millisBeforeDatesChange(ten, ten + 45_000, zone))
        // Then the time of today, until midnight (14 hours later), then "yesterday"
        assertEquals(14 * 3_600_000L, millisBeforeDatesChange(ten - 3_600_000, ten, zone))
        // A note dated in the future by a clock that is ahead: waits for its minute
        assertEquals(120_000L, millisBeforeDatesChange(ten + 60_000, ten, zone))
    }

    private fun stored(id: String) = runBlocking { data.database.note(id)!! }

    private fun awaitUntil(condition: () -> Boolean) {
        val deadline = System.nanoTime() + TIMEOUT * 1_000_000
        while (!condition()) {
            check(System.nanoTime() < deadline) { "Not done in ${TIMEOUT} ms" }
            Thread.sleep(20)
        }
    }

    private companion object {
        const val PHONE = "0123456789abcdef0123456789abcdef"
    }
}

package com.klaver.notes.desktop.reminders

import com.klaver.notes.desktop.data.StoredNote
import com.klaver.notes.desktop.main.ReminderFilter
import com.klaver.notes.desktop.resources.Res
import com.klaver.notes.desktop.resources.desktop_hidden_note_notification
import com.klaver.notes.desktop.resources.desktop_reminder_late
import com.klaver.notes.desktop.resources.hidden_note
import com.klaver.notes.desktop.resources.note
import com.klaver.notes.desktop.resources.open_note
import com.klaver.notes.shared.model.Note
import com.klaver.notes.shared.model.NoteItem
import com.klaver.notes.shared.model.NoteReminder
import com.klaver.notes.shared.model.NoteRepetition
import com.klaver.notes.shared.model.NoteType
import com.klaver.notes.shared.model.RepetitionUnit
import com.klaver.notes.shared.reminder.ReminderPeriod
import java.util.Calendar
import java.util.TimeZone
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.StringResource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The screen of the reminders (its lines) and the text of the notifications. */
class ReminderListTest {
    private val zone = TimeZone.getTimeZone("Europe/Paris")

    private fun date(day: Int, hour: Int) =
        Calendar.getInstance(zone)
            .apply {
                clear()
                set(2030, Calendar.MAY, day, hour, 0)
            }
            .timeInMillis

    /** Friday 3 May 2030, 12:00. */
    private val now = date(3, 12)

    private fun note(id: String, vararg reminders: NoteReminder) =
        StoredNote(id, Note(title = id, reminders = reminders.toList()), 1, null)

    private fun reminder(dateTime: Long, repetition: NoteRepetition? = null) =
        NoteReminder(0, dateTime, repetition)

    private val notes =
        listOf(
            note("later", reminder(date(20, 9))),
            note("today", reminder(date(3, 16))),
            note("past", reminder(date(1, 9))),
            note("tomorrow", reminder(date(4, 9))),
            note("weekly", reminder(date(1, 8), NoteRepetition(1, RepetitionUnit.WEEKS))),
            note("older", reminder(date(2, 9))),
            note("none"),
        )

    private fun List<ReminderEntry>.keys() = map {
        when (it) {
            is ReminderEntry.Header -> "[${it.period}]"
            is ReminderEntry.Row -> it.note.id
        }
    }

    @Test
    fun theUpcomingRemindersByPeriod() {
        val entries = reminderEntries(notes, ReminderFilter.UPCOMING, now, zone)
        assertEquals(
            listOf(
                "[TODAY]",
                "today",
                "[TOMORROW]",
                "tomorrow",
                "[THIS_WEEK]",
                "weekly",
                "[LATER]",
                "later",
            ),
            entries.keys(),
        )
        val weekly = entries.filterIsInstance<ReminderEntry.Row>().first { it.note.id == "weekly" }
        assertEquals(date(8, 8), weekly.date)
        assertFalse(weekly.elapsed)
        assertTrue(weekly.repeating != null)
    }

    @Test
    fun theElapsedRemindersTheLastFirst() {
        val entries = reminderEntries(notes, ReminderFilter.ELAPSED, now, zone)
        assertEquals(listOf("older", "past"), entries.keys())
        assertTrue(entries.filterIsInstance<ReminderEntry.Row>().all { it.elapsed })
        assertEquals(date(2, 9), (entries.first() as ReminderEntry.Row).date)
    }

    @Test
    fun allTheRemindersTheLatestFirst() {
        val entries = reminderEntries(notes, ReminderFilter.ALL, now, zone)
        assertEquals(
            listOf("later", "weekly", "tomorrow", "today", "older", "past"),
            entries.keys(),
        )
    }

    @Test
    fun aPeriodIsSeenFromNow() {
        assertEquals(ReminderPeriod.TODAY, ReminderPeriod.of(date(3, 23), now, zone))
    }

    /** The texts by their resource, in a fixed language: "name(arguments)". */
    private val texts =
        object : Texts {
            override suspend fun string(resource: StringResource, vararg args: Any): String =
                when (resource) {
                    Res.string.note -> "Note"
                    Res.string.open_note -> "Ouvrir la note"
                    Res.string.hidden_note -> "Note masquée"
                    Res.string.desktop_hidden_note_notification -> "Cliquez pour l'afficher"
                    Res.string.desktop_reminder_late -> "Rappel manqué : ${args.single()}"
                    else -> error("unexpected $resource")
                }
        }

    private fun due(note: Note) = DueReminder(ReminderKey("a", 0, null), note, date(3, 9))

    @Test
    fun theNotificationOfANote() {
        val notification = runBlocking {
            reminderNotification(
                due(Note(title = "Dentiste", body = "Cabinet <2e> & co")),
                false,
                texts,
            )
        }
        assertEquals("Dentiste", notification.title)
        assertEquals("Cabinet &lt;2e&gt; &amp; co", notification.body)
        assertEquals(listOf(OPEN_ACTION to "Ouvrir la note"), notification.actions)
    }

    @Test
    fun theNotificationOfAListWithoutTitleLate() {
        val list =
            Note(
                type = NoteType.LIST,
                items = listOf(NoteItem("Pain", checked = true), NoteItem("Lait")),
            )
        val notification = runBlocking { reminderNotification(due(list), true, texts) }
        assertEquals("Note", notification.title)
        val lines = notification.body.lines()
        assertTrue(lines[0], lines[0].startsWith("Rappel manqué : "))
        assertEquals(listOf("✅ Pain", "🔳 Lait"), lines.drop(1))
    }

    @Test
    fun theNotificationOfADocumentIsThatOfANoteAndHiddenShowsNothingOfIt() {
        val document = Note(type = NoteType.DOCUMENT, title = "Facture", body = "À payer")
        val shown = runBlocking { reminderNotification(due(document), false, texts) }
        assertEquals("Facture", shown.title)
        assertEquals("À payer", shown.body)
        val hidden = runBlocking {
            reminderNotification(due(document.copy(hidden = true)), false, texts)
        }
        assertEquals("Note masquée", hidden.title)
        assertFalse("Facture" in hidden.toString() || "payer" in hidden.toString())
    }

    @Test
    fun aHiddenNoteShowsNothingOfItself() {
        val hidden = Note(title = "Secret", body = "Code 1234", hidden = true)
        val notification = runBlocking { reminderNotification(due(hidden), false, texts) }
        assertEquals("Note masquée", notification.title)
        assertEquals("Cliquez pour l'afficher", notification.body)
        assertFalse("Secret" in notification.toString() || "1234" in notification.toString())
    }
}

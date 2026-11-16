package com.klaver.notes.desktop.reminders

import com.klaver.notes.desktop.main.MainTestData
import com.klaver.notes.shared.model.Note
import com.klaver.notes.shared.model.NoteColor
import com.klaver.notes.shared.model.NoteReminder
import com.klaver.notes.shared.model.NoteRepetition
import com.klaver.notes.shared.model.RepetitionUnit
import java.util.Calendar
import java.util.TimeZone
import kotlinx.coroutines.runBlocking

/** The zone of the tests of the reminders: their times don't depend on the computer. */
internal val PARIS: TimeZone = TimeZone.getTimeZone("Europe/Paris")

/** [data] at [hour] o'clock, [days] after its "now" (Tuesday 10 November 2026, 10:00 in Paris). */
internal fun MainTestData.at(days: Int, hour: Int): Long =
    Calendar.getInstance(PARIS)
        .apply {
            timeInMillis = now
            add(Calendar.DAY_OF_YEAR, days)
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        .timeInMillis

/**
 * Notes with reminders added to the sample notes (which have one: "Rendez-vous dentiste"), for the
 * screen of the reminders: today, tomorrow, this week (repeated), later, and past. Their ids by
 * title.
 */
internal fun MainTestData.addReminderNotes(): Map<String, String> = runBlocking {
    val notes =
        listOf(
            Note(
                title = "Appeler le plombier",
                reminders = listOf(NoteReminder(0, at(0, 14))),
                labels = listOf("Maison/Jardin"),
            ),
            Note(
                title = "Anniversaire de Léa",
                color = NoteColor.SAND.light,
                reminders =
                    listOf(NoteReminder(0, at(1, 18), NoteRepetition(1, RepetitionUnit.YEARS))),
            ),
            Note(
                title = "Sortir les poubelles",
                color = NoteColor.SAGE.light,
                reminders =
                    listOf(NoteReminder(0, at(-6, 20), NoteRepetition(1, RepetitionUnit.WEEKS))),
            ),
            Note(
                title = "Rendre les livres",
                reminders = listOf(NoteReminder(0, at(-2, 9))),
                labels = listOf("Idées"),
            ),
        )
    notes.withIndex().associate { (index, note) ->
        // Dates of their own: the column of the notes, shown beside the editor, keeps one order
        val date = now - DAY - index * MINUTE
        note.title to
            database.write { createNote(note.copy(timestamp = date, modifiedTimestamp = date)) }.id
    }
}

private const val DAY = 24 * 60 * 60 * 1000L
private const val MINUTE = 60 * 1000L

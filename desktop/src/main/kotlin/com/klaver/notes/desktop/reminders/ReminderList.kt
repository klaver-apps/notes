package com.klaver.notes.desktop.reminders

import com.klaver.notes.desktop.data.StoredNote
import com.klaver.notes.desktop.main.ReminderFilter
import com.klaver.notes.shared.model.NoteReminder
import com.klaver.notes.shared.reminder.ReminderPeriod
import com.klaver.notes.shared.reminder.ReminderTimes
import java.util.TimeZone

/** A line of the screen of the reminders: the header of a period, or a note. */
sealed interface ReminderEntry {
    val key: String

    data class Header(val period: ReminderPeriod) : ReminderEntry {
        override val key = "period-$period"
    }

    /**
     * A note: [date] is its next notification, or its last one when none is to come ([elapsed]);
     * [repeating] its first repeated reminder, `null` if none repeats.
     */
    data class Row(
        val note: StoredNote,
        val date: Long?,
        val elapsed: Boolean,
        val repeating: NoteReminder?,
    ) : ReminderEntry {
        override val key = note.id
    }
}

/**
 * The lines of the screen of the reminders for the notes [notes] (with reminders), seen at [now],
 * as `RemindersFragment` of Android:
 * - [ReminderFilter.UPCOMING]: the notes with a notification to come, by period ("Today",
 *   "Tomorrow", "This week", "Later"), the next first;
 * - [ReminderFilter.ELAPSED]: the others, the last notified first;
 * - [ReminderFilter.ALL]: all of them, the latest notification (to come, then past) first.
 */
fun reminderEntries(
    notes: List<StoredNote>,
    filter: ReminderFilter,
    now: Long,
    zone: TimeZone = TimeZone.getDefault(),
): List<ReminderEntry> {
    fun next(note: StoredNote) = ReminderTimes.nextOf(note.note.reminders, now, zone)
    fun last(note: StoredNote) = ReminderTimes.lastOf(note.note.reminders, now, zone)
    fun row(note: StoredNote): ReminderEntry.Row {
        val next = next(note)
        return ReminderEntry.Row(
            note,
            next ?: last(note),
            elapsed = next == null,
            repeating = note.note.reminders.firstOrNull { it.repetition != null },
        )
    }
    val withReminders = notes.filter { it.note.reminders.isNotEmpty() }
    return when (filter) {
        ReminderFilter.UPCOMING -> {
            val upcoming =
                withReminders
                    .mapNotNull { note -> next(note)?.let { note to it } }
                    .sortedBy { it.second }
            buildList {
                var period: ReminderPeriod? = null
                for ((note, date) in upcoming) {
                    val itsPeriod = ReminderPeriod.of(date, now, zone)
                    if (itsPeriod != period) {
                        add(ReminderEntry.Header(itsPeriod))
                        period = itsPeriod
                    }
                    add(row(note))
                }
            }
        }
        ReminderFilter.ELAPSED ->
            withReminders
                .filter { !ReminderTimes.anyUpcoming(it.note.reminders, now) }
                .sortedByDescending { last(it) ?: Long.MIN_VALUE }
                .map(::row)
        ReminderFilter.ALL ->
            withReminders
                .sortedWith(
                    compareBy<StoredNote>(
                            { next(it) != null },
                            { next(it) ?: Long.MIN_VALUE },
                            { last(it) ?: Long.MIN_VALUE },
                        )
                        .reversed()
                )
                .map(::row)
    }
}

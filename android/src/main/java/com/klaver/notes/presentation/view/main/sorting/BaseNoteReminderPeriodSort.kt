package com.klaver.notes.presentation.view.main.sorting

import androidx.recyclerview.widget.RecyclerView
import com.klaver.commons.R as CommonsR
import com.klaver.notes.R
import com.klaver.notes.data.model.BaseNote
import com.klaver.notes.data.model.Header
import com.klaver.notes.data.model.Item
import com.klaver.notes.data.model.findNextNotificationDate
import com.klaver.notes.data.model.toCalendar
import com.klaver.notes.presentation.viewmodel.preference.SortDirection
import java.util.Calendar
import java.util.Date

/** Period of the next notification of a reminder, used to group the upcoming reminders. */
enum class ReminderPeriod(val labelResId: Int) {
    TODAY(CommonsR.string.today),
    TOMORROW(CommonsR.string.tomorrow),
    THIS_WEEK(R.string.this_week),
    LATER(CommonsR.string.later);

    companion object {
        fun of(date: Date, now: Calendar = Calendar.getInstance()): ReminderPeriod {
            val startOfToday =
                (now.clone() as Calendar).apply {
                    set(Calendar.HOUR_OF_DAY, 0)
                    set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }
            fun startOfDayIn(days: Int) =
                (startOfToday.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, days) }.time
            return when {
                date.before(startOfDayIn(1)) -> TODAY
                date.before(startOfDayIn(2)) -> TOMORROW
                date.before(startOfDayIn(7)) -> THIS_WEEK
                else -> LATER
            }
        }
    }
}

val BaseNote.reminderPeriod: ReminderPeriod?
    get() = reminderPeriodAt(Date())

/** The period of the next notification of the note after [now]. */
fun BaseNote.reminderPeriodAt(now: Date): ReminderPeriod? =
    reminders.findNextNotificationDate(now)?.let { ReminderPeriod.of(it, now.toCalendar()) }

/**
 * Upcoming reminders grouped by period ("Today", "Tomorrow", …): each header is placed before the
 * notes of its period, notes are sorted by their next notification.
 */
class BaseNoteReminderPeriodSort(
    adapter: RecyclerView.Adapter<*>?,
    private val headers: Map<Header, ReminderPeriod>,
    clock: () -> Long = System::currentTimeMillis,
) : ItemSort(adapter, SortDirection.ASC, clock) {

    override fun compare(note1: BaseNote, note2: BaseNote, sortDirection: SortDirection): Int =
        note1.compareNextNotification(note2, now)

    override fun compare(item1: Item?, item2: Item?): Int {
        if (item1 == null || item2 == null) return super.compare(item1, item2)
        val rankCompare = rank(item1).compareTo(rank(item2))
        return when {
            rankCompare != 0 -> rankCompare
            item1 is BaseNote && item2 is BaseNote -> compare(item1, item2, SortDirection.ASC)
            else -> 0
        }
    }

    private fun rank(item: Item): Int =
        when (item) {
            is Header -> (headers[item]?.ordinal ?: 0) * 2
            is BaseNote -> (item.reminderPeriodAt(now) ?: ReminderPeriod.LATER).ordinal * 2 + 1
            else -> 0
        }
}

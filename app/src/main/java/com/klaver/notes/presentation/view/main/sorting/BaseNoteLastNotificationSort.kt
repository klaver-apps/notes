package com.klaver.notes.presentation.view.main.sorting

import androidx.recyclerview.widget.RecyclerView
import com.klaver.notes.data.model.BaseNote
import com.klaver.notes.data.model.findLastNotificationDate
import com.klaver.notes.presentation.viewmodel.preference.SortDirection
import java.util.Date

class BaseNoteLastNotificationSort(
    adapter: RecyclerView.Adapter<*>?,
    sortDirection: SortDirection,
    clock: () -> Long = System::currentTimeMillis,
) : ItemSort(adapter, sortDirection, clock) {

    override fun compare(note1: BaseNote, note2: BaseNote, sortDirection: SortDirection): Int {
        val sort = note1.compareLastNotification(note2, now)
        return if (sortDirection == SortDirection.ASC) sort else -1 * sort
    }
}

/** Compares the notifications of the notes at [now] (see [ItemSort.now]). */
fun BaseNote.compareLastNotification(other: BaseNote, now: Date = Date()): Int {
    if (other.reminders.isEmpty() && reminders.isNotEmpty()) {
        return 1
    }
    if (other.reminders.isNotEmpty() && reminders.isEmpty()) {
        return -1
    }
    if (other.reminders.isEmpty() && reminders.isEmpty()) {
        return 0
    }
    val lastNotification = reminders.findLastNotificationDate(now)
    val otherLastNotification = other.reminders.findLastNotificationDate(now)
    if (lastNotification == null && otherLastNotification != null) {
        return -1
    }
    if (lastNotification != null && otherLastNotification == null) {
        return 1
    }
    if (lastNotification == null && otherLastNotification == null) {
        return 0
    }
    return lastNotification!!.compareTo(otherLastNotification!!)
}

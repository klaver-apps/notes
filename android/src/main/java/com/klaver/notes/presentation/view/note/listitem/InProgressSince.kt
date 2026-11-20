package com.klaver.notes.presentation.view.note.listitem

import android.content.Context
import android.text.format.DateFormat
import android.text.format.DateUtils
import com.klaver.notes.R
import java.util.Calendar
import java.util.Date

/**
 * "In progress since 9:40" under an item in progress started at [since] (milliseconds): the time if
 * it is today, "yesterday", otherwise the short date. `null` when the time is unknown (`0`, an
 * imported item).
 */
fun Context.inProgressSinceText(since: Long, now: Long = System.currentTimeMillis()): String? {
    if (since <= 0) return null
    val day = Calendar.getInstance().apply { timeInMillis = since }
    val today = Calendar.getInstance().apply { timeInMillis = now }
    val yesterday = (today.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -1) }
    fun Calendar.sameDayAs(other: Calendar) =
        get(Calendar.YEAR) == other.get(Calendar.YEAR) &&
            get(Calendar.DAY_OF_YEAR) == other.get(Calendar.DAY_OF_YEAR)
    return when {
        day.sameDayAs(today) ->
            getString(
                R.string.list_item_in_progress_since,
                DateFormat.getTimeFormat(this).format(Date(since)),
            )
        day.sameDayAs(yesterday) -> getString(R.string.list_item_in_progress_since_yesterday)
        else ->
            getString(
                R.string.list_item_in_progress_since,
                DateUtils.formatDateTime(
                    this,
                    since,
                    DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_MONTH,
                ),
            )
    }
}

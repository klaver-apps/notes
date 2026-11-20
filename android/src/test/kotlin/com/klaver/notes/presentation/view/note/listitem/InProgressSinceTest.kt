package com.klaver.notes.presentation.view.note.listitem

import android.text.format.DateFormat
import android.text.format.DateUtils
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.klaver.notes.test.context
import java.util.Calendar
import java.util.Date
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(manifest = Config.NONE, sdk = [36])
class InProgressSinceTest {

    private fun at(daysAgo: Int, hour: Int, minute: Int, now: Long): Long =
        Calendar.getInstance()
            .apply {
                timeInMillis = now
                add(Calendar.DAY_OF_YEAR, -daysAgo)
                set(Calendar.HOUR_OF_DAY, hour)
                set(Calendar.MINUTE, minute)
            }
            .timeInMillis

    /** 20 November 2026, 15:00. */
    private val now =
        Calendar.getInstance().apply { set(2026, Calendar.NOVEMBER, 20, 15, 0) }.timeInMillis

    @Test
    fun `today the time`() {
        val since = at(0, 9, 40, now)
        assertEquals(
            "In progress since ${DateFormat.getTimeFormat(context).format(Date(since))}",
            context.inProgressSinceText(since, now),
        )
    }

    @Test
    fun `yesterday, also just before midnight`() {
        assertEquals(
            "In progress since yesterday",
            context.inProgressSinceText(at(1, 23, 59, now), now),
        )
        assertEquals(
            "In progress since yesterday",
            context.inProgressSinceText(at(1, 0, 1, now), now),
        )
    }

    @Test
    fun `before yesterday the short date`() {
        val since = at(2, 9, 40, now)
        assertEquals(
            "In progress since " +
                DateUtils.formatDateTime(
                    context,
                    since,
                    DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_MONTH,
                ),
            context.inProgressSinceText(since, now),
        )
    }

    @Test
    fun `unknown time, nothing`() {
        assertNull(context.inProgressSinceText(0, now))
    }

    @Test
    fun `yesterday across the new year`() {
        val newYear =
            Calendar.getInstance().apply { set(2027, Calendar.JANUARY, 1, 8, 0) }.timeInMillis
        val since =
            Calendar.getInstance().apply { set(2026, Calendar.DECEMBER, 31, 22, 0) }.timeInMillis
        assertEquals("In progress since yesterday", context.inProgressSinceText(since, newYear))
    }
}

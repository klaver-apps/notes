package com.klaver.notes.utils

import com.klaver.notes.data.model.Reminder
import com.klaver.notes.data.model.Repetition
import com.klaver.notes.data.model.RepetitionTimeUnit
import com.klaver.notes.data.model.lastNotification
import com.klaver.notes.data.model.nextNotification
import com.klaver.notes.presentation.activity.note.reminders.RemindersActivity.Companion.toRepetitionValue
import java.util.Calendar
import java.util.Date
import java.util.TimeZone
import kotlin.random.Random
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Repeated reminders computed from their first date (iteration 3): any repetition the editor can
 * create, any first date (very old included), any reference date. The next occurrence is after the
 * reference date, the last one at or before it, and both are found quickly.
 */
class ReminderRepetitionFuzzTest {

    private lateinit var defaultZone: TimeZone

    @Before
    fun setUp() {
        defaultZone = TimeZone.getDefault()
        TimeZone.setDefault(TimeZone.getTimeZone("Europe/Paris"))
    }

    @After
    fun tearDown() {
        TimeZone.setDefault(defaultZone)
    }

    private fun date(year: Int, month: Int, day: Int, hour: Int = 9, minute: Int = 0) =
        Calendar.getInstance()
            .apply {
                clear()
                set(year, month - 1, day, hour, minute)
            }
            .time

    @Test
    fun `random repetitions give an occurrence after and one before the reference date`() {
        val failures = mutableListOf<String>()
        for (seed in 0 until 400) {
            val random = Random(seed)
            val unit = RepetitionTimeUnit.entries[random.nextInt(RepetitionTimeUnit.entries.size)]
            val value =
                when (random.nextInt(4)) {
                    0 -> 1
                    1 -> random.nextInt(2, 13)
                    2 -> random.nextInt(13, 400)
                    else -> random.nextInt(400, 100_000)
                }
            val monthlyDay = unit == RepetitionTimeUnit.MONTHS && value == 1 && random.nextBoolean()
            val repetition =
                if (monthlyDay) {
                    Repetition(
                        1,
                        unit,
                        listOf(-1, 1, 2, 3, 4)[random.nextInt(5)],
                        random.nextInt(1, 8),
                    )
                } else Repetition(value, unit)
            val first =
                date(
                    random.nextInt(1971, 2040),
                    random.nextInt(1, 13),
                    random.nextInt(1, 32).coerceAtMost(28 + random.nextInt(4)),
                    random.nextInt(0, 24),
                    random.nextInt(0, 60),
                )
            val from =
                Date(first.time + random.nextLong(-5L * 365 * 86_400_000, 60L * 365 * 86_400_000))
            val reminder = Reminder(0, first, repetition)
            val start = System.nanoTime()
            val next = runCatching { reminder.nextNotification(from) }
            val last = runCatching { reminder.lastNotification(from) }
            val millis = (System.nanoTime() - start) / 1_000_000
            val case = "seed $seed: $repetition from $first, reference $from"
            when {
                next.isFailure -> failures += "$case: next ${next.exceptionOrNull()}"
                last.isFailure -> failures += "$case: last ${last.exceptionOrNull()}"
                next.getOrNull()?.after(from) != true ->
                    failures += "$case: next ${next.getOrNull()} not after"
                from.after(first) && last.getOrNull()?.after(from) != false ->
                    failures += "$case: last ${last.getOrNull()} not before"
                millis > 500 -> failures += "$case: $millis ms"
            }
        }
        assertEquals(listOf<String>(), failures)
    }

    @Test
    fun `a reminder repeated every minute since 1971 is computed quickly`() {
        val reminder = Reminder(0, date(1971, 1, 1), Repetition(1, RepetitionTimeUnit.MINUTES))
        val from = date(2026, 11, 5, 10, 30)
        val start = System.nanoTime()
        val next = reminder.nextNotification(from)!!
        val millis = (System.nanoTime() - start) / 1_000_000
        assertEquals(date(2026, 11, 5, 10, 31), next)
        assertTrue("$millis ms", millis < 500)
    }

    // BUG-4-04

    @Test
    fun `a repetition of 0 typed in the custom dialog does not make the app fail`() {
        val failures = mutableListOf<String>()
        for (unit in RepetitionTimeUnit.entries) {
            val reminder = Reminder(0, date(2026, 1, 1), Repetition(0, unit))
            val from = date(2026, 3, 1)
            val next = runCatching { reminder.nextNotification(from) }
            val last = runCatching { reminder.lastNotification(from) }
            next.exceptionOrNull()?.let { failures += "$unit: next $it" }
            last.exceptionOrNull()?.let { failures += "$unit: last $it" }
        }
        assertEquals(listOf<String>(), failures)
    }

    @Test
    fun `the custom repetition dialog only accepts a number above 0`() {
        assertEquals(1, "1".toRepetitionValue())
        assertEquals(12, "12".toRepetitionValue())
        assertEquals(7, "007".toRepetitionValue())
        for (invalid in listOf("0", "00", "", " ", "-1", "abc", "99999999999", null)) {
            assertEquals("'$invalid'", null, invalid.toRepetitionValue())
        }
    }

    // BUG-4-08

    @Test
    fun `the last occurrence of a reminder on the nth weekday of the month is on that weekday`() {
        // The second Tuesday of January 2026, every month
        val reminder =
            Reminder(
                0,
                date(2026, 1, 13),
                Repetition(1, RepetitionTimeUnit.MONTHS, 2, Calendar.TUESDAY),
            )
        val from = date(2026, 3, 20)
        assertEquals("next", date(2026, 4, 14), reminder.nextNotification(from))
        assertEquals("last", date(2026, 3, 10), reminder.lastNotification(from))
    }

    @Test
    fun `a reminder on the nth weekday of the month first rings at its date`() {
        // Set on Tuesday 20 January 2026, every second Tuesday of the month (13 January is before)
        val reminder =
            Reminder(
                0,
                date(2026, 1, 20),
                Repetition(1, RepetitionTimeUnit.MONTHS, 2, Calendar.TUESDAY),
            )
        assertEquals(date(2026, 2, 10), reminder.nextNotification(date(2026, 1, 20)))
        assertEquals(date(2026, 1, 20), reminder.lastNotification(date(2026, 2, 1)))
        assertEquals(date(2026, 1, 20), reminder.lastNotification(date(2026, 2, 10)))
        assertEquals(date(2026, 2, 10), reminder.lastNotification(date(2026, 2, 11)))
        // Every 2 months, the last Friday: 30 January, 27 March, 29 May
        val everyTwo =
            Reminder(
                0,
                date(2026, 1, 30),
                Repetition(2, RepetitionTimeUnit.MONTHS, -1, Calendar.FRIDAY),
            )
        assertEquals(date(2026, 3, 27), everyTwo.nextNotification(date(2026, 2, 1)))
        assertEquals(date(2026, 5, 29), everyTwo.nextNotification(date(2026, 3, 27)))
        assertEquals(date(2026, 3, 27), everyTwo.lastNotification(date(2026, 5, 1)))
    }
}

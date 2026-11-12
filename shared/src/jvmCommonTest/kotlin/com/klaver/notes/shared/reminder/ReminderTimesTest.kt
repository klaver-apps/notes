package com.klaver.notes.shared.reminder

import com.klaver.notes.shared.model.NoteReminder
import com.klaver.notes.shared.model.NoteRepetition
import com.klaver.notes.shared.model.RepetitionUnit
import java.util.Calendar
import java.util.TimeZone
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The dates of the reminders, as the Android app computes them (the module android checks that both
 * give the same dates on random reminders: `SharedReminderTimesTest`).
 */
class ReminderTimesTest {
    private val paris = TimeZone.getTimeZone("Europe/Paris")

    private fun date(year: Int, month: Int, day: Int, hour: Int = 9, minute: Int = 0): Long =
        Calendar.getInstance(paris)
            .apply {
                clear()
                set(year, month - 1, day, hour, minute)
            }
            .timeInMillis

    private fun reminder(dateTime: Long, repetition: NoteRepetition? = null) =
        NoteReminder(0, dateTime, repetition)

    @Test
    fun aReminderWithoutRepetitionNotifiesOnce() {
        val at = date(2030, 5, 3, 16)
        val reminder = reminder(at)
        assertEquals(at, ReminderTimes.next(reminder, at - 1, paris))
        assertNull(ReminderTimes.next(reminder, at, paris))
        assertNull(ReminderTimes.last(reminder, at, paris))
        assertEquals(at, ReminderTimes.last(reminder, at + 1, paris))
        assertTrue(ReminderTimes.isUpcoming(reminder, at))
        assertFalse(ReminderTimes.isUpcoming(reminder, at + 1))
    }

    @Test
    fun aDailyReminderKeepsItsTimeAcrossAChangeOfTime() {
        // 30 March 2030: the clocks of Paris go forward one hour
        val reminder = reminder(date(2030, 3, 29, 9), NoteRepetition(1, RepetitionUnit.DAYS))
        assertEquals(
            date(2030, 3, 31, 9),
            ReminderTimes.next(reminder, date(2030, 3, 30, 10), paris),
        )
        assertEquals(
            date(2030, 3, 30, 9),
            ReminderTimes.last(reminder, date(2030, 3, 30, 10), paris),
        )
    }

    @Test
    fun aMonthlyReminderOnThe31stKeepsItsDay() {
        val reminder = reminder(date(2030, 1, 31), NoteRepetition(1, RepetitionUnit.MONTHS))
        // February has no 31st: the last day, then the 31st again in March
        assertEquals(date(2030, 2, 28), ReminderTimes.next(reminder, date(2030, 2, 1), paris))
        assertEquals(date(2030, 3, 31), ReminderTimes.next(reminder, date(2030, 3, 1), paris))
    }

    @Test
    fun theLastFridayOfTheMonth() {
        // Friday 3 May 2030
        val reminder =
            reminder(
                date(2030, 5, 3, 16),
                NoteRepetition(
                    1,
                    RepetitionUnit.MONTHS,
                    occurrence = -1,
                    dayOfWeek = Calendar.FRIDAY,
                ),
            )
        assertEquals(date(2030, 5, 31, 16), ReminderTimes.next(reminder, date(2030, 5, 4), paris))
        assertEquals(date(2030, 6, 28, 16), ReminderTimes.next(reminder, date(2030, 6, 1), paris))
    }

    @Test
    fun everyNinetyMinutes() {
        val start = date(2030, 5, 3, 8)
        val reminder = reminder(start, NoteRepetition(90, RepetitionUnit.MINUTES))
        assertEquals(
            start + 3 * 90 * 60_000L,
            ReminderTimes.next(reminder, start + 4 * 60 * 60_000L, paris),
        )
        assertEquals(
            start + 2 * 90 * 60_000L,
            ReminderTimes.last(reminder, start + 3 * 90 * 60_000L, paris),
        )
    }

    @Test
    fun aRepetitionOfZeroIsReadAsOne() {
        val start = date(2030, 5, 3, 8)
        val reminder = reminder(start, NoteRepetition(0, RepetitionUnit.HOURS))
        assertEquals(start + 60 * 60_000L, ReminderTimes.next(reminder, start, paris))
    }

    @Test
    fun theNotesOfSeveralReminders() {
        val first = reminder(date(2030, 5, 3, 16))
        val second = reminder(date(2030, 5, 4, 16))
        val reminders = listOf(second, first)
        assertEquals(first.dateTime, ReminderTimes.nextOf(reminders, date(2030, 5, 1), paris))
        assertEquals(first.dateTime, ReminderTimes.lastOf(reminders, date(2030, 5, 4), paris))
        assertNull(ReminderTimes.nextOf(reminders, date(2030, 5, 5), paris))
        assertFalse(ReminderTimes.anyUpcoming(reminders, date(2030, 5, 5)))
    }

    @Test
    fun randomRepetitionsGiveAnOccurrenceOnEachSideOfADate() {
        for (seed in 0 until 300) {
            val random = Random(seed)
            val unit = RepetitionUnit.entries[random.nextInt(RepetitionUnit.entries.size)]
            val value = if (random.nextBoolean()) 1 else random.nextInt(2, 400)
            val repetition =
                if (unit == RepetitionUnit.MONTHS && value == 1 && random.nextBoolean()) {
                    NoteRepetition(
                        1,
                        unit,
                        listOf(-1, 1, 2, 3, 4).random(random),
                        random.nextInt(1, 8),
                    )
                } else NoteRepetition(value, unit)
            val first =
                date(random.nextInt(1990, 2040), random.nextInt(1, 13), random.nextInt(1, 29))
            val from = first + random.nextLong(0, 20L * 365 * 86_400_000)
            val reminder = reminder(first, repetition)
            val next = ReminderTimes.next(reminder, from, paris)!!
            val last = ReminderTimes.last(reminder, next, paris)
            assertTrue(next > from, "seed $seed")
            assertTrue(last == null || last <= from || last == first, "seed $seed")
            assertEquals(next, ReminderTimes.next(reminder, next - 1, paris), "seed $seed")
        }
    }

    @Test
    fun thePeriods() {
        val now = date(2030, 5, 3, 16) // a Friday
        assertEquals(ReminderPeriod.TODAY, ReminderPeriod.of(date(2030, 5, 3, 23, 59), now, paris))
        assertEquals(ReminderPeriod.TOMORROW, ReminderPeriod.of(date(2030, 5, 4, 0), now, paris))
        assertEquals(ReminderPeriod.THIS_WEEK, ReminderPeriod.of(date(2030, 5, 9, 23), now, paris))
        assertEquals(ReminderPeriod.LATER, ReminderPeriod.of(date(2030, 5, 10, 0), now, paris))
    }
}

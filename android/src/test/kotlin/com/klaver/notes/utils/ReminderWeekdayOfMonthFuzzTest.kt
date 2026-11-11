package com.klaver.notes.utils

import com.klaver.notes.data.model.Reminder
import com.klaver.notes.data.model.Repetition
import com.klaver.notes.data.model.RepetitionTimeUnit
import com.klaver.notes.data.model.lastNotification
import com.klaver.notes.data.model.nextNotification
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.temporal.TemporalAdjusters
import java.util.Calendar
import java.util.Date
import java.util.TimeZone
import kotlin.random.Random
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

/**
 * Reminders repeated on the nth weekday of the month ("the 2nd Tuesday", "the last Friday"), every
 * 1 to 24 months, from any first date (the 5th weekday of a month, the end of a month, February,
 * December before a new year), compared with an independent computation (java.time): the
 * notifications one after the other, the next one after any date and the last one before it.
 */
class ReminderWeekdayOfMonthFuzzTest {

    private lateinit var defaultZone: TimeZone
    private val zone = ZoneId.of("Europe/Paris")

    @Before
    fun setUp() {
        defaultZone = TimeZone.getDefault()
        TimeZone.setDefault(TimeZone.getTimeZone(zone))
    }

    @After
    fun tearDown() {
        TimeZone.setDefault(defaultZone)
    }

    /** [occurrence] (1 to 4, or -1: the last) [dayOfWeek] (of Calendar) of this month. */
    private fun LocalDate.nthWeekday(occurrence: Int, dayOfWeek: Int): LocalDate {
        // Calendar.SUNDAY is 1, DayOfWeek.MONDAY is 1
        val day = DayOfWeek.of((dayOfWeek + 5) % 7 + 1)
        return if (occurrence == -1) with(TemporalAdjusters.lastInMonth(day))
        else with(TemporalAdjusters.dayOfWeekInMonth(occurrence, day))
    }

    /**
     * The notifications expected: the first date, then the weekday of each repeated month after.
     */
    private fun expected(first: ZonedDateTime, repetition: Repetition, count: Int): List<Date> {
        val month = first.toLocalDate().withDayOfMonth(1)
        val time = first.toLocalTime()
        val after =
            generateSequence(0L) { it + 1 }
                .map { n ->
                    val date =
                        month
                            .plusMonths(n * repetition.value)
                            .nthWeekday(repetition.occurrence!!, repetition.dayOfWeek!!)
                    ZonedDateTime.of(date, time, zone)
                }
                .filter { it.isAfter(first) }
                .take(count - 1)
                .map { Date.from(it.toInstant()) }
        return listOf(Date.from(first.toInstant())) + after
    }

    @Test
    fun `random reminders on the nth weekday of the month notify on that weekday of each repeated month`() {
        val failures = mutableListOf<String>()
        for (seed in 0 until 500) {
            val random = Random(seed)
            val day =
                LocalDate.of(1990 + random.nextInt(60), 1 + random.nextInt(12), 1).let {
                    it.withDayOfMonth(1 + random.nextInt(it.lengthOfMonth()))
                }
            // Not 02:xx: its time is moved, or doubled, by the changes of time
            val hour = listOf(0, 1, 3, 9, 12, 18, 23).random(random)
            val first = ZonedDateTime.of(day, LocalTime.of(hour, random.nextInt(60)), zone)
            val calendar = Calendar.getInstance().apply { time = Date.from(first.toInstant()) }
            val repetition =
                Repetition(
                    listOf(1, 1, 2, 3, 6, 12, 13, 24).random(random),
                    RepetitionTimeUnit.MONTHS,
                    listOf(1, 2, 3, 4, -1).random(random),
                    // The editor offers the weekday of the first date
                    calendar.get(Calendar.DAY_OF_WEEK),
                )
            val reminder = Reminder(0, Date.from(first.toInstant()), repetition)
            val expected = expected(first, repetition, 30)
            val description = "seed $seed: $first, $repetition"

            // One notification after the other, as the alarms are scheduled
            val actual = generateSequence(reminder.dateTime) { reminder.nextNotification(it) }
            val shown = actual.take(expected.size).toList()
            if (shown != expected) {
                failures += "$description: notifications\n  $shown\n  expected $expected"
                continue
            }
            // Any reference date
            repeat(20) {
                val reference =
                    Date(
                        expected.first().time - 40L * 86_400_000 +
                            (random.nextDouble() * (expected.last().time - expected.first().time))
                                .toLong()
                    )
                val next = expected.firstOrNull { it.after(reference) }
                val last = expected.lastOrNull { it.before(reference) }
                val actualNext = reminder.nextNotification(reference)
                val actualLast = reminder.lastNotification(reference)
                if (actualNext != next || actualLast != last) {
                    failures +=
                        "$description, at $reference: next $actualNext (expected $next), " +
                            "last $actualLast (expected $last)"
                }
            }
        }
        assertEquals(
            "${failures.size} failures:\n" + failures.take(8).joinToString("\n"),
            0,
            failures.size,
        )
    }
}

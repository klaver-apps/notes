package com.klaver.notes.utils

import com.klaver.notes.data.model.Reminder
import com.klaver.notes.data.model.Repetition
import com.klaver.notes.data.model.RepetitionTimeUnit
import com.klaver.notes.data.model.lastNotification
import com.klaver.notes.data.model.nextNotification
import java.util.Calendar
import java.util.Date
import java.util.TimeZone
import kotlin.random.Random
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test

/**
 * Repeated reminders across the changes of time (DST) of several time zones, fixed seeds: a
 * reminder repeated every day, week, month or year rings at its local time (hour and minute) on
 * each date where this time exists; one repeated every N minutes or hours keeps its interval; the
 * occurrences always go forward.
 */
class ReminderDstFuzzTest {

    private lateinit var defaultZone: TimeZone

    @Before
    fun setUp() {
        defaultZone = TimeZone.getDefault()
    }

    @After
    fun tearDown() {
        TimeZone.setDefault(defaultZone)
    }

    private val zones =
        listOf(
            "Europe/Paris",
            "America/New_York",
            "Australia/Sydney",
            "America/Santiago",
            "Asia/Tokyo",
            "Pacific/Chatham",
        )

    private fun Calendar.localTime() = get(Calendar.HOUR_OF_DAY) * 60 + get(Calendar.MINUTE)

    /** Whether [minutes] (a local time) exists on the date of [day]. */
    private fun existsOn(day: Calendar, minutes: Int): Boolean {
        val probe =
            (day.clone() as Calendar).apply {
                set(Calendar.HOUR_OF_DAY, minutes / 60)
                set(Calendar.MINUTE, minutes % 60)
            }
        return probe.localTime() == minutes
    }

    private fun reminder(start: Calendar, value: Int, unit: RepetitionTimeUnit) =
        Reminder(1, start.time, Repetition(value, unit))

    // BUG-3-06

    @Test
    fun `a daily reminder keeps its time after the change of time`() {
        TimeZone.setDefault(TimeZone.getTimeZone("Europe/Paris"))
        // Every day at 02:30, from the 1st of March 2026: the 29th of March has no 02:30
        val start =
            Calendar.getInstance().apply {
                clear()
                set(2026, Calendar.MARCH, 1, 2, 30)
            }
        val reminder = reminder(start, 1, RepetitionTimeUnit.DAYS)
        val after =
            Calendar.getInstance().apply {
                clear()
                set(2026, Calendar.APRIL, 1, 12, 0)
            }

        val next = Calendar.getInstance().apply { time = reminder.nextNotification(after.time)!! }

        assertEquals("2 April 02:30", 2 * 60 + 30, next.localTime())
    }

    @Test
    fun `a monthly reminder on the 31st comes back to the 31st after a short month`() {
        TimeZone.setDefault(TimeZone.getTimeZone("Europe/Paris"))
        val start =
            Calendar.getInstance().apply {
                clear()
                set(2026, Calendar.JANUARY, 31, 9, 0)
            }
        val reminder = reminder(start, 1, RepetitionTimeUnit.MONTHS)

        var previous = start.time
        val days =
            List(3) {
                val next = reminder.nextNotification(previous)!!
                previous = next
                Calendar.getInstance().apply { time = next }.get(Calendar.DAY_OF_MONTH)
            }

        assertEquals(listOf(28, 31, 30), days)
        assertEquals(start.time, reminder.lastNotification(reminder.nextNotification(start.time)!!))
    }

    @Test
    fun `repeated reminders keep their time or their interval across the changes of time`() {
        val failures = LinkedHashMap<String, String>()
        var checked = 0
        for (seed in 0 until 120) {
            val random = Random(seed)
            val zone = zones.random(random)
            TimeZone.setDefault(TimeZone.getTimeZone(zone))
            val unit = RepetitionTimeUnit.entries.random(random)
            val value = 1 + random.nextInt(3)
            // Times around the changes of time (01:00 to 03:59) more often than the others
            val minutes =
                if (random.nextBoolean()) 60 + random.nextInt(180) else random.nextInt(24 * 60)
            val start =
                Calendar.getInstance().apply {
                    clear()
                    set(2025 + random.nextInt(2), random.nextInt(12), 1 + random.nextInt(28))
                    set(Calendar.HOUR_OF_DAY, minutes / 60)
                    set(Calendar.MINUTE, minutes % 60)
                }
            if (start.localTime() != minutes) continue // Starts in a skipped hour
            val reminder = reminder(start, value, unit)
            val steps =
                when (unit) {
                    RepetitionTimeUnit.MINUTES -> 500
                    RepetitionTimeUnit.HOURS -> 1200
                    RepetitionTimeUnit.DAYS -> 800
                    RepetitionTimeUnit.WEEKS -> 200
                    RepetitionTimeUnit.MONTHS -> 40
                    RepetitionTimeUnit.YEARS -> 5
                }
            var previous: Date = start.time
            // Whether an occurrence fell on a date where the local time did not exist
            var skipped = false
            for (step in 0 until steps) {
                val next = reminder.nextNotification(previous) ?: break
                checked++
                val calendar = Calendar.getInstance().apply { time = next }
                val case = "$zone, every $value $unit from ${start.time}"
                if (!next.after(previous)) {
                    failures.putIfAbsent(case, "${next} is not after $previous")
                    break
                }
                when (unit) {
                    RepetitionTimeUnit.MINUTES,
                    RepetitionTimeUnit.HOURS -> {
                        val interval =
                            value * if (unit == RepetitionTimeUnit.HOURS) 3_600_000L else 60_000L
                        if (next.time - previous.time != interval) {
                            failures.putIfAbsent(
                                case,
                                "${next} is ${next.time - previous.time} ms after $previous",
                            )
                            break
                        }
                    }
                    else ->
                        if (!existsOn(calendar, minutes)) {
                            skipped = true
                        } else if (calendar.localTime() != minutes) {
                            failures.putIfAbsent(
                                case,
                                (if (skipped) "after a skipped time, " else "") +
                                    "rings at ${next} (after $previous)",
                            )
                            break
                        }
                }
                previous = next
            }
        }
        // BUG-3-06: a local time of the day after one where it did not exist was moved
        if (failures.isNotEmpty()) {
            fail(failures.entries.joinToString("\n") { "${it.key}: ${it.value}" })
        }
        assertTrue("$checked occurrences", checked > 15_000)
    }
}
